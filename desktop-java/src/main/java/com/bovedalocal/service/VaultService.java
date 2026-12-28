package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Servicio de "La Bóveda / Chanchitos": una o varias cuentas de ahorro aparte, cada una con
 * múltiples metas internas (sub-metas) que dependen del saldo real de ese chanchito. 100% sincronizable por LAN.
 */
public final class VaultService {
    private final Database db;
    private final LedgerService ledger;
    private final String deviceId;

    public VaultService(Database db, LedgerService ledger, String deviceId) {
        this.db = db;
        this.ledger = ledger;
        this.deviceId = deviceId;
    }

    public SavingsPot createPot(String name, String locationNote, long openingBalanceCents, long targetCents) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre de la cuenta de ahorro es obligatorio");
        if (openingBalanceCents < 0 || targetCents < 0) throw new IllegalArgumentException("Los montos no pueden ser negativos");

        String id = Ids.uuidV7();
        String ts = Ids.nowIso();
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                // Si la cuenta nace con una meta inicial (> 0), se crea directamente como la 1.ª meta en savings_goals
                // para que luego "+ Nueva Meta" SIEMPRE agregue metas adicionales sin reemplazar la primera.
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO savings_pots (id,name,location_note,opening_balance_cents,target_cents,created_at,updated_hlc,device_id,deleted_at) " +
                                "VALUES (?,?,?,?,0,?,?,?,NULL)")) {
                    ps.setString(1, id);
                    ps.setString(2, name.trim());
                    ps.setString(3, locationNote == null ? "" : locationNote.trim());
                    ps.setLong(4, openingBalanceCents);
                    ps.setString(5, ts);
                    ps.setString(6, Ids.nextHlc(deviceId));
                    ps.setString(7, deviceId);
                    ps.executeUpdate();
                }
                if (targetCents > 0) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO savings_goals (id,pot_id,name,target_cents,allocated_cents,note,created_at,updated_hlc,device_id,deleted_at) " +
                                    "VALUES (?,?,?,?,0,'',?,?,?,NULL)")) {
                        ps.setString(1, Ids.uuidV7());
                        ps.setString(2, id);
                        ps.setString(3, name.trim());
                        ps.setLong(4, targetCents);
                        ps.setString(5, ts);
                        ps.setString(6, Ids.nextHlc(deviceId));
                        ps.setString(7, deviceId);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error creando cuenta de ahorro", e);
        }
        return getPot(id);
    }

    public SavingsPot updatePot(String potId, String name, String locationNote, long openingBalanceCents, long targetCents) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre es obligatorio");
        if (openingBalanceCents < 0 || targetCents < 0) throw new IllegalArgumentException("Los montos no pueden ser negativos");
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE savings_pots SET name=?, location_note=?, opening_balance_cents=?, target_cents=?, updated_hlc=?, device_id=? " +
                             "WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, name.trim());
            ps.setString(2, locationNote == null ? "" : locationNote.trim());
            ps.setLong(3, openingBalanceCents);
            ps.setLong(4, targetCents);
            ps.setString(5, Ids.nextHlc(deviceId));
            ps.setString(6, deviceId);
            ps.setString(7, potId);
            int n = ps.executeUpdate();
            if (n == 0) throw new IllegalArgumentException("Cuenta de ahorro no encontrada");
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando cuenta de ahorro", e);
        }
        return getPot(potId);
    }

    public void deletePot(String potId) {
        String ts = Ids.nowIso();
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE savings_pots SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
                    ps.setString(1, ts);
                    ps.setString(2, Ids.nextHlc(deviceId));
                    ps.setString(3, deviceId);
                    ps.setString(4, potId);
                    ps.executeUpdate();
                }
                for (String childTable : List.of("savings_goals", "savings_movements")) {
                    List<String> ids = new ArrayList<>();
                    try (PreparedStatement ps = conn.prepareStatement(
                            "SELECT id FROM " + childTable + " WHERE pot_id=? AND deleted_at IS NULL")) {
                        ps.setString(1, potId);
                        try (ResultSet rs = ps.executeQuery()) {
                            while (rs.next()) ids.add(rs.getString("id"));
                        }
                    }
                    for (String cid : ids) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE " + childTable + " SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=?")) {
                            ps.setString(1, ts);
                            ps.setString(2, Ids.nextHlc(deviceId));
                            ps.setString(3, deviceId);
                            ps.setString(4, cid);
                            ps.executeUpdate();
                        }
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando chanchito", e);
        }
    }

    // ---------------- MÚLTIPLES METAS DENTRO DE UN SOLO CHANCHITO ----------------
    public SavingsGoal createGoal(String potId, String name, long targetCents, long allocatedCents, String note) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre de la meta es obligatorio");
        if (targetCents <= 0) throw new IllegalArgumentException("El objetivo de la meta debe ser mayor que cero");
        if (allocatedCents < 0) throw new IllegalArgumentException("El monto asignado no puede ser negativo");

        // Validar que la cuenta existe y preservar cualquier meta legada antes de agregar la nueva
        getPot(potId);

        String id = Ids.uuidV7();
        String ts = Ids.nowIso();
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                // Si la cuenta tenía una meta legada en savings_pots.target_cents > 0, convertirla primero en meta real
                // para que "+ Nueva Meta" SIEMPRE agregue otra meta sin reemplazar ni modificar la existente.
                preserveLegacyPotTarget(conn, potId);

                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO savings_goals (id,pot_id,name,target_cents,allocated_cents,note,created_at,updated_hlc,device_id,deleted_at) " +
                                "VALUES (?,?,?,?,?,?,?,?,?,NULL)")) {
                    ps.setString(1, id);
                    ps.setString(2, potId);
                    ps.setString(3, name.trim());
                    ps.setLong(4, targetCents);
                    ps.setLong(5, allocatedCents);
                    ps.setString(6, note == null ? "" : note.trim());
                    ps.setString(7, ts);
                    ps.setString(8, Ids.nextHlc(deviceId));
                    ps.setString(9, deviceId);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error creando meta en la cuenta de ahorro", e);
        }
        return getGoal(id);
    }

    /**
     * Si una cuenta creada en una versión anterior aún guarda su meta en savings_pots.target_cents > 0,
     * la promueve automáticamente a una fila real de savings_goals para que nunca se pierda ni se sobrescriba
     * cuando el usuario agrega nuevas metas a esa misma cuenta.
     */
    private void preserveLegacyPotTarget(Connection conn, String potId) throws SQLException {
        long legacyTarget = 0;
        String potName = "";
        String createdAt = Ids.nowIso();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT name, target_cents, created_at FROM savings_pots WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, potId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    potName = rs.getString("name");
                    legacyTarget = rs.getLong("target_cents");
                    if (rs.getString("created_at") != null) createdAt = rs.getString("created_at");
                }
            }
        }
        if (legacyTarget <= 0) return;

        int existingAnyGoals = 0;
        try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM savings_goals WHERE pot_id=?")) {
            ps.setString(1, potId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) existingAnyGoals = rs.getInt(1);
            }
        }
        if (existingAnyGoals == 0) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO savings_goals (id,pot_id,name,target_cents,allocated_cents,note,created_at,updated_hlc,device_id,deleted_at) " +
                            "VALUES (?,?,?,?,0,'',?,?,?,NULL)")) {
                ps.setString(1, Ids.uuidV7());
                ps.setString(2, potId);
                ps.setString(3, potName);
                ps.setLong(4, legacyTarget);
                ps.setString(5, createdAt);
                ps.setString(6, Ids.nextHlc(deviceId));
                ps.setString(7, deviceId);
                ps.executeUpdate();
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE savings_pots SET target_cents=0, updated_hlc=?, device_id=? WHERE id=?")) {
            ps.setString(1, Ids.nextHlc(deviceId));
            ps.setString(2, deviceId);
            ps.setString(3, potId);
            ps.executeUpdate();
        }
    }

    public SavingsGoal updateGoal(String goalId, String name, long targetCents, long allocatedCents, String note) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre de la meta es obligatorio");
        if (targetCents <= 0) throw new IllegalArgumentException("El objetivo de la meta debe ser mayor que cero");
        if (allocatedCents < 0) throw new IllegalArgumentException("El monto asignado no puede ser negativo");
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE savings_goals SET name=?, target_cents=?, allocated_cents=?, note=?, updated_hlc=?, device_id=? " +
                             "WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, name.trim());
            ps.setLong(2, targetCents);
            ps.setLong(3, allocatedCents);
            ps.setString(4, note == null ? "" : note.trim());
            ps.setString(5, Ids.nextHlc(deviceId));
            ps.setString(6, deviceId);
            ps.setString(7, goalId);
            int n = ps.executeUpdate();
            if (n == 0) throw new IllegalArgumentException("Meta no encontrada");
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando meta", e);
        }
        return getGoal(goalId);
    }

    public void deleteGoal(String goalId) {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE savings_goals SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, Ids.nowIso());
            ps.setString(2, Ids.nextHlc(deviceId));
            ps.setString(3, deviceId);
            ps.setString(4, goalId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando meta", e);
        }
    }

    public SavingsGoal getGoal(String goalId) {
        for (SavingsPot p : getVaultSummary(LocalDate.now()).pots()) {
            for (SavingsGoal g : p.goals()) {
                if (g.id().equals(goalId)) return g;
            }
        }
        throw new IllegalArgumentException("Meta no encontrada");
    }

    // ---------------- DEPÓSITOS Y RETIROS DEL CHANCHITO (CON META OPCIONAL) ----------------
    public SavingsMovement recordMovement(
            String potId,
            String moveType,
            long amountCents,
            String note,
            String sourceAccountId,
            String occurredAt
    ) {
        return recordMovement(potId, null, moveType, amountCents, note, sourceAccountId, occurredAt);
    }

    public SavingsMovement recordMovement(
            String potId,
            String goalId,
            String moveType,
            long amountCents,
            String note,
            String sourceAccountId,
            String occurredAt
    ) {
        if (!List.of("deposit", "withdraw").contains(moveType)) {
            throw new IllegalArgumentException("Tipo de movimiento inválido (deposit / withdraw)");
        }
        if (amountCents <= 0) throw new IllegalArgumentException("El monto debe ser mayor que cero");

        SavingsPot pot = getPot(potId);
        if ("withdraw".equals(moveType) && amountCents > pot.currentBalanceCents()) {
            throw new IllegalArgumentException("No puedes sacar más de lo que tiene guardado esta cuenta de ahorro");
        }

        String effGoal = (goalId == null || goalId.isBlank()) ? null : goalId.trim();
        String id = Ids.uuidV7();
        String ts = Ids.nowIso();
        String occ = (occurredAt == null || occurredAt.isBlank()) ? ts : occurredAt.trim();
        if (occ.length() == 10) occ = occ + "T12:00:00Z";
        String cleanNote = (note == null || note.isBlank())
                ? ("deposit".equals(moveType) ? "Aporte a " + pot.name() : "Retiro de " + pot.name())
                : note.trim();
        String effSrc = (sourceAccountId == null || sourceAccountId.isBlank()) ? null : sourceAccountId.trim();

        if (effSrc != null && !effSrc.equals(ACC_SAVINGS_ID)) {
            if ("deposit".equals(moveType)) {
                ledger.recordTransaction(
                        "transfer", effSrc, ACC_SAVINGS_ID, amountCents,
                        "Ahorro", pot.name(), "Ahorro -> " + pot.name() + ": " + cleanNote,
                        occ, false, "Transferencia a Metas", null
                );
            } else {
                ledger.recordTransaction(
                        "transfer", ACC_SAVINGS_ID, effSrc, amountCents,
                        "Ahorro", pot.name(), "Retiro de " + pot.name() + ": " + cleanNote,
                        occ, false, "Retiro desde Metas", null
                );
            }
        }

        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO savings_movements (id,pot_id,goal_id,move_type,amount_cents,note,source_account_id,occurred_at,created_at,updated_hlc,device_id,deleted_at) " +
                                "VALUES (?,?,?,?,?,?,?,?,?,?,?,NULL)")) {
                    ps.setString(1, id);
                    ps.setString(2, potId);
                    if (effGoal != null) ps.setString(3, effGoal);
                    else ps.setNull(3, Types.VARCHAR);
                    ps.setString(4, moveType);
                    ps.setLong(5, amountCents);
                    ps.setString(6, cleanNote);
                    if (effSrc != null) ps.setString(7, effSrc);
                    else ps.setNull(7, Types.VARCHAR);
                    ps.setString(8, occ);
                    ps.setString(9, ts);
                    ps.setString(10, Ids.nextHlc(deviceId));
                    ps.setString(11, deviceId);
                    ps.executeUpdate();
                }

                // Si el aporte/retiro se aplicó a una meta interna del chanchito, actualizar su avance automáticamente
                if (effGoal != null) {
                    long delta = "deposit".equals(moveType) ? amountCents : -amountCents;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE savings_goals SET allocated_cents = MAX(0, allocated_cents + ?), updated_hlc=?, device_id=? " +
                                    "WHERE id=? AND pot_id=? AND deleted_at IS NULL")) {
                        ps.setLong(1, delta);
                        ps.setString(2, Ids.nextHlc(deviceId));
                        ps.setString(3, deviceId);
                        ps.setString(4, effGoal);
                        ps.setString(5, potId);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error registrando movimiento de bóveda", e);
        }
        return getVaultSummary(LocalDate.now()).recentMovements().stream()
                .filter(m -> m.id().equals(id))
                .findFirst()
                .orElseThrow();
    }

    public void deleteMovement(String moveId) {
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                String potId = null, goalId = null, moveType = null;
                long amt = 0;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT pot_id, goal_id, move_type, amount_cents FROM savings_movements WHERE id=? AND deleted_at IS NULL")) {
                    ps.setString(1, moveId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            potId = rs.getString("pot_id");
                            goalId = rs.getString("goal_id");
                            moveType = rs.getString("move_type");
                            amt = rs.getLong("amount_cents");
                        }
                    }
                }
                if (potId != null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE savings_movements SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
                        ps.setString(1, Ids.nowIso());
                        ps.setString(2, Ids.nextHlc(deviceId));
                        ps.setString(3, deviceId);
                        ps.setString(4, moveId);
                        ps.executeUpdate();
                    }
                    // Revertir el avance en la meta si ese movimiento iba dirigido a una meta
                    if (goalId != null && !goalId.isBlank() && amt > 0) {
                        long reverseDelta = "deposit".equals(moveType) ? -amt : amt;
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE savings_goals SET allocated_cents = MAX(0, allocated_cents + ?), updated_hlc=?, device_id=? " +
                                        "WHERE id=? AND deleted_at IS NULL")) {
                            ps.setLong(1, reverseDelta);
                            ps.setString(2, Ids.nextHlc(deviceId));
                            ps.setString(3, deviceId);
                            ps.setString(4, goalId);
                            ps.executeUpdate();
                        }
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando movimiento de bóveda", e);
        }
    }

    /** Asigna saldo libre ya guardado en la cuenta hacia una meta específica sin crear un nuevo depósito. */
    public SavingsGoal allocateFreeBalanceToGoal(String goalId, long amountCents) {
        if (amountCents <= 0) throw new IllegalArgumentException("El monto a asignar debe ser mayor que cero");
        SavingsGoal cur = getGoal(goalId);
        return updateGoal(cur.id(), cur.name(), cur.targetCents(), cur.allocatedCents() + amountCents, cur.note());
    }

    public SavingsPot getPot(String potId) {
        return getVaultSummary(LocalDate.now()).pots().stream()
                .filter(p -> p.id().equals(potId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Cuenta de ahorro no encontrada"));
    }

    public VaultSummary getVaultSummary(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        String monthPrefix = YearMonth.from(target).toString();

        List<Object[]> rawPots = new ArrayList<>();
        Map<String, long[]> potTotals = new HashMap<>(); // [deposits, withdrawals, deposits_this_month]
        Map<String, List<Object[]>> rawGoalsByPot = new LinkedHashMap<>();
        List<SavingsMovement> movements = new ArrayList<>();

        try (Connection conn = db.open()) {
            // Auto-promover cuentas heredadas con target_cents > 0 a su fila real en savings_goals
            List<String> legacyPotIds = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM savings_pots WHERE deleted_at IS NULL AND target_cents > 0");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) legacyPotIds.add(rs.getString("id"));
            }
            for (String lpid : legacyPotIds) {
                preserveLegacyPotTarget(conn, lpid);
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM savings_pots WHERE deleted_at IS NULL ORDER BY created_at ASC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("id");
                    rawPots.add(new Object[]{
                            id, rs.getString("name"), rs.getString("location_note"),
                            rs.getLong("opening_balance_cents"), rs.getLong("target_cents")
                    });
                    potTotals.put(id, new long[3]);
                    rawGoalsByPot.put(id, new ArrayList<>());
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM savings_goals WHERE deleted_at IS NULL ORDER BY created_at ASC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String pid = rs.getString("pot_id");
                    if (!rawGoalsByPot.containsKey(pid)) continue;
                    rawGoalsByPot.get(pid).add(new Object[]{
                            rs.getString("id"), pid, rs.getString("name"),
                            rs.getLong("target_cents"), rs.getLong("allocated_cents"),
                            rs.getString("note")
                    });
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT m.*, p.name AS pot_name, g.name AS goal_name, a.name AS acc_name " +
                            "FROM savings_movements m " +
                            "LEFT JOIN savings_pots p ON p.id = m.pot_id " +
                            "LEFT JOIN savings_goals g ON g.id = m.goal_id " +
                            "LEFT JOIN accounts a ON a.id = m.source_account_id " +
                            "WHERE m.deleted_at IS NULL AND p.deleted_at IS NULL " +
                            "ORDER BY m.occurred_at DESC, m.created_at DESC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String pid = rs.getString("pot_id");
                    String mtype = rs.getString("move_type");
                    long amt = rs.getLong("amount_cents");
                    String occ = rs.getString("occurred_at");
                    long[] d = potTotals.get(pid);
                    if (d != null) {
                        if ("deposit".equals(mtype)) {
                            d[0] += amt;
                            if (occ != null && occ.startsWith(monthPrefix)) d[2] += amt;
                        } else {
                            d[1] += amt;
                        }
                    }
                    String accName = rs.getString("acc_name");
                    movements.add(new SavingsMovement(
                            rs.getString("id"), pid,
                            rs.getString("pot_name") != null ? rs.getString("pot_name") : "Cuenta de ahorro",
                            rs.getString("goal_id"),
                            rs.getString("goal_name") != null ? rs.getString("goal_name") : "General",
                            mtype, amt, rs.getString("note"),
                            rs.getString("source_account_id"),
                            accName != null ? accName : "Otra cuenta / Externo",
                            occ
                    ));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error cargando resumen de La Bóveda", e);
        }

        List<SavingsPot> pots = new ArrayList<>();
        long totalSaved = 0, savedMonth = 0, totalTarget = 0;
        for (Object[] r : rawPots) {
            String id = (String) r[0];
            String name = (String) r[1];
            String loc = (String) r[2];
            long open = (Long) r[3];
            long ownTarget = (Long) r[4];
            long[] d = potTotals.get(id);
            long curBal = open + d[0] - d[1];
            List<Object[]> rawGoals = rawGoalsByPot.getOrDefault(id, List.of());

            long allocatedSum = 0;
            for (Object[] rg : rawGoals) allocatedSum += (Long) rg[4];
            long unassigned = curBal - allocatedSum;

            List<SavingsGoal> goals = new ArrayList<>();
            long goalsTargetSum = 0;
            for (Object[] rg : rawGoals) {
                String gid = (String) rg[0];
                String gname = (String) rg[2];
                long tgt = (Long) rg[3];
                long alloc = (Long) rg[4];
                String gnote = (String) rg[5];
                // Cada meta refleja ESTRICTAMENTE el dinero asignado a esa meta (sin afectar otras metas)
                double gPct = tgt > 0
                        ? Math.min(100.0, Math.round((alloc * 1000.0) / tgt) / 10.0)
                        : (alloc > 0 ? 100.0 : 0.0);
                goals.add(new SavingsGoal(gid, id, gname, tgt, alloc, alloc, gnote, gPct));
                goalsTargetSum += tgt;
            }

            long effectiveTarget = ownTarget + goalsTargetSum;
            double pct = effectiveTarget > 0 ? Math.min(100.0, Math.round((curBal * 1000.0) / effectiveTarget) / 10.0) : 0.0;

            pots.add(new SavingsPot(id, name, loc, open, effectiveTarget, curBal, d[2], pct, allocatedSum, unassigned, goals));
            totalSaved += curBal;
            savedMonth += d[2];
            totalTarget += effectiveTarget;
        }

        return new VaultSummary(totalSaved, savedMonth, totalTarget, pots, movements);
    }
}
