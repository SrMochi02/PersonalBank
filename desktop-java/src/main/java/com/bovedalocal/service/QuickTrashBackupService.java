package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.net.JsonCodec;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Servicio unificado para v2.1.0:
 * - Gastos Rápidos / Plantillas recurrentes (Luz, Agua, Vivienda, Comida...) con registro en 1 clic (+)
 * - Papelera de registros eliminados (Undo / Restaurar / Vaciar permanentemente)
 * - Copia de seguridad y restauración local (Backup JSON portable)
 * - Serie diaria de los últimos 7 días para gráficas nativas
 */
public final class QuickTrashBackupService {
    public record QuickExpense(
            String id,
            String name,
            long amountCents,
            String category,
            String accountId,
            boolean isAntExpense,
            String frequency
    ) {}

    public record TrashItem(
            String table,
            String id,
            String title,
            String subtitle,
            long amountCents,
            String deletedAt
    ) {}

    public record DailySpend(String dateIso, String shortLabel, long spentCents) {}

    private final Database db;
    private final LedgerService ledger;
    private final SyncService sync;
    private final String deviceId;

    public QuickTrashBackupService(Database db, LedgerService ledger, SyncService sync, String deviceId) {
        this.db = db;
        this.ledger = ledger;
        this.sync = sync;
        this.deviceId = deviceId;
    }

    // ---------------- GASTOS RÁPIDOS / RECURRENTES ----------------
    public List<QuickExpense> listQuickExpenses() {
        List<QuickExpense> out = new ArrayList<>();
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM quick_expenses WHERE deleted_at IS NULL ORDER BY created_at ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new QuickExpense(
                        rs.getString("id"),
                        rs.getString("name"),
                        rs.getLong("amount_cents"),
                        rs.getString("category"),
                        rs.getString("account_id"),
                        rs.getInt("is_ant_expense") == 1,
                        rs.getString("frequency")
                ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error leyendo gastos rápidos", e);
        }
        return out;
    }

    public QuickExpense saveQuickExpense(String id, String name, long amountCents, String category, String accountId, boolean isAnt, String frequency) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre del gasto rápido es obligatorio");
        if (amountCents <= 0) throw new IllegalArgumentException("El monto debe ser mayor que cero");
        String recId = (id == null || id.isBlank()) ? Ids.uuidV7() : id;
        String cat = (category == null || category.isBlank()) ? "Otros" : category.trim();
        String freq = (frequency == null || frequency.isBlank()) ? "monthly" : frequency.trim();
        String ts = Ids.nowIso();
        try (Connection conn = db.open()) {
            boolean exists = false;
            try (PreparedStatement chk = conn.prepareStatement("SELECT id FROM quick_expenses WHERE id=?")) {
                chk.setString(1, recId);
                try (ResultSet rs = chk.executeQuery()) { exists = rs.next(); }
            }
            if (exists) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE quick_expenses SET name=?, amount_cents=?, category=?, account_id=?, is_ant_expense=?, frequency=?, updated_hlc=?, device_id=?, deleted_at=NULL WHERE id=?")) {
                    ps.setString(1, name.trim());
                    ps.setLong(2, amountCents);
                    ps.setString(3, cat);
                    ps.setString(4, accountId);
                    ps.setInt(5, isAnt ? 1 : 0);
                    ps.setString(6, freq);
                    ps.setString(7, Ids.nextHlc(deviceId));
                    ps.setString(8, deviceId);
                    ps.setString(9, recId);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO quick_expenses (id,name,amount_cents,category,account_id,is_ant_expense,frequency,created_at,updated_hlc,device_id,deleted_at) " +
                                "VALUES (?,?,?,?,?,?,?,?,?,?,NULL)")) {
                    ps.setString(1, recId);
                    ps.setString(2, name.trim());
                    ps.setLong(3, amountCents);
                    ps.setString(4, cat);
                    ps.setString(5, accountId);
                    ps.setInt(6, isAnt ? 1 : 0);
                    ps.setString(7, freq);
                    ps.setString(8, ts);
                    ps.setString(9, Ids.nextHlc(deviceId));
                    ps.setString(10, deviceId);
                    ps.executeUpdate();
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error guardando gasto rápido", e);
        }
        return new QuickExpense(recId, name.trim(), amountCents, cat, accountId, isAnt, freq);
    }

    public void deleteQuickExpense(String id) {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE quick_expenses SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, Ids.nowIso());
            ps.setString(2, Ids.nextHlc(deviceId));
            ps.setString(3, deviceId);
            ps.setString(4, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando gasto rápido", e);
        }
    }

    /** Ejecuta en 1 clic una plantilla de gasto rápido y la registra como gasto real de hoy. */
    public String triggerQuickExpense(String quickId) {
        QuickExpense qe = listQuickExpenses().stream()
                .filter(q -> q.id().equals(quickId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Gasto rápido no encontrado"));
        String localNow = java.time.LocalDateTime.now().withNano(0).toString();
        var tx = ledger.recordTransaction(
                "expense", qe.accountId(), null, qe.amountCents(),
                qe.category(), "", qe.name(), localNow, qe.isAntExpense(), "Gasto rápido", null
        );
        return tx.id();
    }

    // ---------------- PAPELERA (UNDO / RESTAURAR REGISTROS ELIMINADOS) ----------------
    public List<TrashItem> listTrash() {
        List<TrashItem> out = new ArrayList<>();
        try (Connection conn = db.open()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, tx_type, description, category, total_cents, deleted_at FROM transactions WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 60");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String desc = rs.getString("description");
                    String cat = rs.getString("category");
                    out.add(new TrashItem("transactions", rs.getString("id"),
                            (desc != null && !desc.isBlank()) ? desc : cat,
                            rs.getString("tx_type") + " · " + cat,
                            rs.getLong("total_cents"), rs.getString("deleted_at")));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name, store_name, price_cents, deleted_at FROM products WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 30");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TrashItem("products", rs.getString("id"),
                            rs.getString("name"), rs.getString("store_name"),
                            rs.getLong("price_cents"), rs.getString("deleted_at")));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name, target_cents, deleted_at FROM savings_goals WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 20");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TrashItem("savings_goals", rs.getString("id"),
                            rs.getString("name"), "Meta",
                            rs.getLong("target_cents"), rs.getString("deleted_at")));
                }
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id, name, category, amount_cents, deleted_at FROM quick_expenses WHERE deleted_at IS NOT NULL ORDER BY deleted_at DESC LIMIT 20");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TrashItem("quick_expenses", rs.getString("id"),
                            rs.getString("name"), rs.getString("category"),
                            rs.getLong("amount_cents"), rs.getString("deleted_at")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error leyendo papelera", e);
        }
        out.sort((a, b) -> String.valueOf(b.deletedAt()).compareTo(String.valueOf(a.deletedAt())));
        return out;
    }

    public void restoreFromTrash(String table, String id) {
        if (!List.of("transactions", "products", "savings_goals", "savings_pots", "savings_movements", "quick_expenses").contains(table)) {
            throw new IllegalArgumentException("Tabla no restaurable");
        }
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE " + table + " SET deleted_at=NULL, updated_hlc=?, device_id=? WHERE id=?")) {
                    ps.setString(1, Ids.nextHlc(deviceId));
                    ps.setString(2, deviceId);
                    ps.setString(3, id);
                    ps.executeUpdate();
                }
                if ("transactions".equals(table)) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE transaction_items SET deleted_at=NULL, updated_hlc=?, device_id=? WHERE transaction_id=?")) {
                        ps.setString(1, Ids.nextHlc(deviceId));
                        ps.setString(2, deviceId);
                        ps.setString(3, id);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error restaurando elemento", e);
        }
    }

    public void emptyTrash() {
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                for (String t : List.of("transaction_items", "transactions", "products", "savings_movements", "savings_goals", "savings_pots", "quick_expenses")) {
                    try (PreparedStatement ps = conn.prepareStatement("DELETE FROM " + t + " WHERE deleted_at IS NOT NULL")) {
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error vaciando papelera", e);
        }
    }

    // ---------------- BACKUP Y RESTAURACIÓN JSON ----------------
    public void exportBackupToFile(Path targetFile) throws Exception {
        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("app", "PersonalBank");
        bundle.put("schema_version", 6);
        bundle.put("exported_at", Ids.nowIso());
        bundle.put("changes", sync.exportChangesSince(""));
        Files.writeString(targetFile, JsonCodec.stringify(bundle), StandardCharsets.UTF_8);
    }

    @SuppressWarnings("unchecked")
    public int importBackupFromFile(Path sourceFile) throws Exception {
        String raw = Files.readString(sourceFile, StandardCharsets.UTF_8);
        Map<String, Object> parsed = (Map<String, Object>) JsonCodec.parse(raw);
        Object changesObj = parsed.get("changes");
        if (!(changesObj instanceof Map<?, ?> changesMap)) {
            throw new IllegalArgumentException("Archivo de backup inválido");
        }
        Map<String, Object> res = sync.applySync("backup-import", "Backup", "", (Map<String, Object>) changesMap);
        Object sumObj = res.get("stats");
        if (sumObj instanceof Map<?, ?> sumMap) {
            Object insO = sumMap.get("inserted");
            Object updO = sumMap.get("updated");
            int ins = insO instanceof Number n ? n.intValue() : 0;
            int upd = updO instanceof Number n ? n.intValue() : 0;
            return ins + upd;
        }
        int ins = ((Number) res.getOrDefault("inserted", 0)).intValue();
        int upd = ((Number) res.getOrDefault("updated", 0)).intValue();
        return ins + upd;
    }

    // ---------------- SERIE DIARIA (ÚLTIMOS 7 DÍAS) PARA GRÁFICAS ----------------
    public List<DailySpend> getLast7DaysSpend(LocalDate refDate) {
        LocalDate end = refDate != null ? refDate : LocalDate.now();
        LocalDate start = end.minusDays(6);
        Map<String, Long> byDay = new LinkedHashMap<>();
        for (int i = 0; i < 7; i++) {
            byDay.put(start.plusDays(i).toString(), 0L);
        }
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT substr(occurred_at, 1, 10) AS d, COALESCE(SUM(total_cents), 0) AS s " +
                             "FROM transactions WHERE deleted_at IS NULL AND tx_type='expense' " +
                             "AND substr(occurred_at, 1, 10) >= ? AND substr(occurred_at, 1, 10) <= ? GROUP BY d")) {
            ps.setString(1, start.toString());
            ps.setString(2, end.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String d = rs.getString("d");
                    if (byDay.containsKey(d)) byDay.put(d, rs.getLong("s"));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error calculando gastos diarios", e);
        }
        List<DailySpend> out = new ArrayList<>();
        for (var e : byDay.entrySet()) {
            LocalDate ld = LocalDate.parse(e.getKey());
            String lbl = String.format("%02d/%02d", ld.getDayOfMonth(), ld.getMonthValue());
            out.add(new DailySpend(e.getKey(), lbl, e.getValue()));
        }
        return out;
    }
}
