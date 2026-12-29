package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;
import com.bovedalocal.model.PayCycle;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/**
 * Motor contable estricto (Libro Mayor / Ledger) en Java 21 + SQLite.
 */
public final class LedgerService {
    private final Database db;
    private final String deviceId;

    public LedgerService(Database db, String deviceId) {
        this.db = db;
        this.deviceId = deviceId;
    }

    public Profile getProfile() {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM profile WHERE deleted_at IS NULL ORDER BY updated_hlc DESC LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) return null;
            SalaryRecord sal = getActiveSalary(conn, LocalDate.now());
            Profile prof = new Profile(
                    rs.getString("id"),
                    rs.getString("name"),
                    rs.getString("currency"),
                    rs.getString("cycle_type"),
                    rs.getInt("cutoff_day"),
                    rs.getString("anchor_date"),
                    rs.getInt("onboarding_completed") == 1,
                    sal != null ? sal.amountCents() : 0L,
                    rs.getLong("monthly_salary_cents"),
                    rs.getLong("first_half_salary_cents"),
                    rs.getString("full_name") != null ? rs.getString("full_name") : "",
                    rs.getString("birth_date") != null ? rs.getString("birth_date") : "",
                    rs.getInt("age")
            );
            Money.setActiveCurrency(prof.currency());
            return prof;
        } catch (SQLException e) {
            throw new RuntimeException("Error leyendo perfil", e);
        }
    }

    public Profile saveOnboarding(
            String name,
            String cycleType,
            int cutoffDay,
            String anchorDate,
            long baseSalaryCents,
            long cashOpeningCents,
            long debitOpeningCents,
            long creditLimitCents,
            long creditDebtCents,
            long savingsOpeningCents
    ) {
        return saveOnboarding(name, "USD", cycleType, cutoffDay, anchorDate, baseSalaryCents,
                cashOpeningCents, debitOpeningCents, creditLimitCents, creditDebtCents, savingsOpeningCents, false);
    }

    public Profile saveOnboarding(
            String name,
            String currency,
            String cycleType,
            int cutoffDay,
            String anchorDate,
            long baseSalaryCents,
            long cashOpeningCents,
            long debitOpeningCents,
            long creditLimitCents,
            long creditDebtCents,
            long savingsOpeningCents
    ) {
        return saveOnboarding(name, currency, cycleType, cutoffDay, anchorDate, baseSalaryCents,
                cashOpeningCents, debitOpeningCents, creditLimitCents, creditDebtCents, savingsOpeningCents, false);
    }

    public Profile saveOnboarding(
            String name,
            String currency,
            String cycleType,
            int cutoffDay,
            String anchorDate,
            long baseSalaryCents,
            long cashOpeningCents,
            long debitOpeningCents,
            long creditLimitCents,
            long creditDebtCents,
            long savingsOpeningCents,
            boolean salaryAlreadyReceived
    ) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre es obligatorio");
        if (!List.of("quincenal", "catorcenal", "mensual").contains(cycleType)) {
            throw new IllegalArgumentException("cycleType debe ser quincenal, catorcenal o mensual");
        }
        String effCurrency = (currency == null || currency.trim().length() != 3) ? "USD" : currency.trim().toUpperCase(Locale.ROOT);
        String today = Ids.todayIso();
        String effAnchor = (anchorDate != null && !anchorDate.isBlank()) ? Ids.parseDate(anchorDate).toString() : today;
        String ts = Ids.nowIso();

        // Si el usuario indica que su saldo inicial YA incluye el pago de este ciclo,
        // evitamos duplicar el saldo descontándolo del opening_balance de la cuenta receptora
        // y registrándolo como transacción real 'income' del ciclo activo.
        boolean recordInitialPaycheck = salaryAlreadyReceived && baseSalaryCents > 0;
        String paycheckAccount = (debitOpeningCents == 0 && cashOpeningCents >= baseSalaryCents) ? ACC_CASH_ID : ACC_DEBIT_ID;
        long effCashOpen = (recordInitialPaycheck && ACC_CASH_ID.equals(paycheckAccount))
                ? (cashOpeningCents - baseSalaryCents) : cashOpeningCents;
        long effDebitOpen = (recordInitialPaycheck && ACC_DEBIT_ID.equals(paycheckAccount))
                ? (debitOpeningCents - baseSalaryCents) : debitOpeningCents;

        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                String existingId = null;
                try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM profile WHERE deleted_at IS NULL LIMIT 1");
                     ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) existingId = rs.getString("id");
                }
                String profileId = existingId != null ? existingId : DEFAULT_PROFILE_ID;
                String hlc = Ids.nextHlc(deviceId);

                if (existingId != null) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE profile SET name=?, currency=?, cycle_type=?, cutoff_day=?, anchor_date=?, " +
                                    "onboarding_completed=1, updated_hlc=?, device_id=?, deleted_at=NULL WHERE id=?")) {
                        ps.setString(1, name.trim());
                        ps.setString(2, effCurrency);
                        ps.setString(3, cycleType);
                        ps.setInt(4, cutoffDay);
                        ps.setString(5, effAnchor);
                        ps.setString(6, hlc);
                        ps.setString(7, deviceId);
                        ps.setString(8, profileId);
                        ps.executeUpdate();
                    }
                } else {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO profile (id,name,currency,cycle_type,cutoff_day,anchor_date,onboarding_completed,created_at,updated_hlc,device_id,deleted_at) " +
                                    "VALUES (?,?,?,?,?,?,1,?,?,?,NULL)")) {
                        ps.setString(1, profileId);
                        ps.setString(2, name.trim());
                        ps.setString(3, effCurrency);
                        ps.setString(4, cycleType);
                        ps.setInt(5, cutoffDay);
                        ps.setString(6, effAnchor);
                        ps.setString(7, ts);
                        ps.setString(8, hlc);
                        ps.setString(9, deviceId);
                        ps.executeUpdate();
                    }
                }

                upsertDefaultAccount(conn, ACC_CASH_ID, "Efectivo", "cash", effCashOpen, 0L, ts);
                upsertDefaultAccount(conn, ACC_DEBIT_ID, "Débito Principal", "debit", effDebitOpen, 0L, ts);
                upsertDefaultAccount(conn, ACC_CREDIT_ID, "Tarjeta de Crédito", "credit", creditDebtCents, creditLimitCents, ts);
                upsertDefaultAccount(conn, ACC_SAVINGS_ID, "Ahorros", "savings", savingsOpeningCents, 0L, ts);

                SalaryRecord curSal = getActiveSalary(conn, LocalDate.now());
                if (curSal == null || curSal.amountCents() != baseSalaryCents) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO salary_history (id,amount_cents,effective_from,note,created_at,updated_hlc,device_id,deleted_at) " +
                                    "VALUES (?,?,?,?,?,?,?,NULL)")) {
                        ps.setString(1, Ids.uuidV7());
                        ps.setLong(2, Math.max(0L, baseSalaryCents));
                        ps.setString(3, today);
                        ps.setString(4, curSal == null ? "Salario de referencia inicial" : "Actualización de salario de referencia");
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
            throw new RuntimeException("Error guardando onboarding", e);
        }
        if (recordInitialPaycheck) {
            recordTransaction(
                    "income", paycheckAccount, null, baseSalaryCents,
                    "Ingresos", "Pago / Salario", "Pago inicial del ciclo",
                    effAnchor + "T09:00:00", false,
                    "Pago inicial incluido en saldo de apertura", null
            );
        }
        return getProfile();
    }

    public Profile updateProfileSettings(String name, String cycleType, int cutoffDay, String anchorDate) {
        Profile cur = getProfile();
        return updateProfileSettings(name, cur != null ? cur.currency() : "USD", cycleType, cutoffDay, anchorDate);
    }

    public Profile updateProfileSettings(String name, String currency, String cycleType, int cutoffDay, String anchorDate) {
        Profile cur = getProfile();
        return updateProfileSettings(name, currency, cycleType, cutoffDay, anchorDate,
                cur != null ? cur.monthlySalaryCents() : 0L,
                cur != null ? cur.firstHalfSalaryCents() : 0L);
    }

    public Profile updateProfileSettings(
            String name, String currency, String cycleType, int cutoffDay, String anchorDate,
            long monthlySalaryCents, long firstHalfSalaryCents
    ) {
        Profile cur = getProfile();
        if (cur == null) throw new IllegalStateException("Aún no se completa el onboarding");
        String effCurrency = (currency == null || currency.trim().length() != 3) ? cur.currency() : currency.trim().toUpperCase(Locale.ROOT);
        String effAnchor = (anchorDate != null && !anchorDate.isBlank()) ? Ids.parseDate(anchorDate).toString() : cur.anchorDate();
        long effMonthly = Math.max(0L, monthlySalaryCents);
        long effQ1 = Math.max(0L, Math.min(firstHalfSalaryCents, effMonthly > 0 ? effMonthly : firstHalfSalaryCents));
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE profile SET name=?, currency=?, cycle_type=?, cutoff_day=?, anchor_date=?, " +
                             "monthly_salary_cents=?, first_half_salary_cents=?, updated_hlc=?, device_id=? WHERE id=?")) {
            ps.setString(1, name.trim());
            ps.setString(2, effCurrency);
            ps.setString(3, cycleType);
            ps.setInt(4, cutoffDay);
            ps.setString(5, effAnchor);
            ps.setLong(6, effMonthly);
            ps.setLong(7, effQ1);
            ps.setString(8, Ids.nextHlc(deviceId));
            ps.setString(9, deviceId);
            ps.setString(10, cur.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando perfil", e);
        }
        Money.setActiveCurrency(effCurrency);
        return getProfile();
    }

    public Profile updateProfileIdentity(String name, String fullName, String birthDate, int age) {
        Profile cur = getProfile();
        if (cur == null) throw new IllegalStateException("Aún no se completa el onboarding");
        String cleanName = (name == null || name.isBlank()) ? cur.name() : name.trim();
        String cleanFull = fullName == null ? "" : fullName.trim();
        String cleanBirth = birthDate == null ? "" : birthDate.trim();
        int effAge = Math.max(0, Math.min(130, age));
        if (!cleanBirth.isBlank() && effAge == 0) {
            try {
                LocalDate bd = LocalDate.parse(cleanBirth);
                int calc = java.time.Period.between(bd, LocalDate.now()).getYears();
                if (calc > 0 && calc < 130) effAge = calc;
            } catch (Exception ignored) {}
        }
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE profile SET name=?, full_name=?, birth_date=?, age=?, updated_hlc=?, device_id=? WHERE id=?")) {
            ps.setString(1, cleanName);
            ps.setString(2, cleanFull);
            ps.setString(3, cleanBirth);
            ps.setInt(4, effAge);
            ps.setString(5, Ids.nextHlc(deviceId));
            ps.setString(6, deviceId);
            ps.setString(7, cur.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando identidad del perfil", e);
        }
        return getProfile();
    }

    private void upsertDefaultAccount(Connection conn, String id, String name, String type, long openCents, long limitCents, String ts) throws SQLException {
        boolean exists;
        try (PreparedStatement chk = conn.prepareStatement("SELECT id FROM accounts WHERE id=?")) {
            chk.setString(1, id);
            try (ResultSet rs = chk.executeQuery()) {
                exists = rs.next();
            }
        }
        String hlc = Ids.nextHlc(deviceId);
        if (exists) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE accounts SET opening_balance_cents=?, credit_limit_cents=?, updated_hlc=?, device_id=?, deleted_at=NULL WHERE id=?")) {
                ps.setLong(1, openCents);
                ps.setLong(2, limitCents);
                ps.setString(3, hlc);
                ps.setString(4, deviceId);
                ps.setString(5, id);
                ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO accounts (id,name,account_type,opening_balance_cents,credit_limit_cents,is_default,created_at,updated_hlc,device_id,deleted_at) " +
                            "VALUES (?,?,?,?,?,1,?,?,?,NULL)")) {
                ps.setString(1, id);
                ps.setString(2, name);
                ps.setString(3, type);
                ps.setLong(4, openCents);
                ps.setLong(5, limitCents);
                ps.setString(6, ts);
                ps.setString(7, hlc);
                ps.setString(8, deviceId);
                ps.executeUpdate();
            }
        }
    }

    public SalaryRecord updateSalary(long amountCents, String effectiveFrom, String note) {
        if (amountCents < 0) throw new IllegalArgumentException("El salario no puede ser negativo");
        String eff = (effectiveFrom != null && !effectiveFrom.isBlank()) ? Ids.parseDate(effectiveFrom).toString() : Ids.todayIso();
        String id = Ids.uuidV7();
        String ts = Ids.nowIso();
        String cleanNote = (note == null || note.isBlank()) ? "Actualización de salario base" : note.trim();

        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO salary_history (id,amount_cents,effective_from,note,created_at,updated_hlc,device_id,deleted_at) " +
                             "VALUES (?,?,?,?,?,?,?,NULL)")) {
            ps.setString(1, id);
            ps.setLong(2, amountCents);
            ps.setString(3, eff);
            ps.setString(4, cleanNote);
            ps.setString(5, ts);
            ps.setString(6, Ids.nextHlc(deviceId));
            ps.setString(7, deviceId);
            ps.executeUpdate();
            return new SalaryRecord(id, amountCents, eff, cleanNote, ts);
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando salario", e);
        }
    }

    /** Corrige un registro específico del historial de salario (por error de digitación) dejando nota de auditoría. */
    public SalaryRecord correctSalaryRecord(String salaryId, long newAmountCents, String note) {
        if (newAmountCents < 0) throw new IllegalArgumentException("El salario no puede ser negativo");
        String cleanNote = (note == null || note.isBlank()) ? "Corrección de monto de salario" : note.trim();
        try (Connection conn = db.open()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE salary_history SET amount_cents=?, note=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
                ps.setLong(1, newAmountCents);
                ps.setString(2, cleanNote);
                ps.setString(3, Ids.nextHlc(deviceId));
                ps.setString(4, deviceId);
                ps.setString(5, salaryId);
                int n = ps.executeUpdate();
                if (n == 0) throw new IllegalArgumentException("Registro de salario no encontrado");
            }
            try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM salary_history WHERE id=?")) {
                ps.setString(1, salaryId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) return mapSalary(rs);
                }
            }
            throw new IllegalStateException("No se pudo recargar el salario corregido");
        } catch (SQLException e) {
            throw new RuntimeException("Error corrigiendo salario", e);
        }
    }

    /** Ajusta nombre, saldo inicial o límite de crédito de una cuenta (útil si te equivocaste en el onboarding). */
    public void updateAccount(String accountId, String newName, Long openingBalanceCents, Long creditLimitCents) {
        try (Connection conn = db.open()) {
            String curName = null, accType = null;
            long curOpen = 0, curLimit = 0;
            try (PreparedStatement ps = conn.prepareStatement("SELECT name, account_type, opening_balance_cents, credit_limit_cents FROM accounts WHERE id=? AND deleted_at IS NULL")) {
                ps.setString(1, accountId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new IllegalArgumentException("Cuenta no encontrada");
                    curName = rs.getString("name");
                    accType = rs.getString("account_type");
                    curOpen = rs.getLong("opening_balance_cents");
                    curLimit = rs.getLong("credit_limit_cents");
                }
            }
            String effName = (newName != null && !newName.isBlank()) ? newName.trim() : curName;
            long effOpen = openingBalanceCents != null ? openingBalanceCents : curOpen;
            long effLimit = (creditLimitCents != null && "credit".equals(accType)) ? creditLimitCents : curLimit;
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE accounts SET name=?, opening_balance_cents=?, credit_limit_cents=?, updated_hlc=?, device_id=? WHERE id=?")) {
                ps.setString(1, effName);
                ps.setLong(2, effOpen);
                ps.setLong(3, effLimit);
                ps.setString(4, Ids.nextHlc(deviceId));
                ps.setString(5, deviceId);
                ps.setString(6, accountId);
                ps.executeUpdate();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando cuenta", e);
        }
    }

    /** Edita una transacción existente (monto, cuenta, categoría, descripción, fecha o marca hormiga) sincronizable por LAN. */
    public TransactionRecord updateTransaction(
            String txId,
            String accountId,
            String targetAccountId,
            long newTotalCents,
            String category,
            String subcategory,
            String description,
            String occurredAt,
            boolean isAntExpense,
            String auditNote
    ) {
        return updateTransaction(txId, null, accountId, targetAccountId, newTotalCents, category, subcategory, description, occurredAt, isAntExpense, auditNote);
    }

    /** Edita TODOS los campos de una transacción existente (incluyendo tipo de movimiento) sincronizable por LAN. */
    public TransactionRecord updateTransaction(
            String txId,
            String newTxType,
            String accountId,
            String targetAccountId,
            long newTotalCents,
            String category,
            String subcategory,
            String description,
            String occurredAt,
            boolean isAntExpense,
            String auditNote
    ) {
        if (newTotalCents <= 0) throw new IllegalArgumentException("El monto debe ser mayor que $0.00");
        TransactionRecord cur = getTransaction(txId);
        String effType = (newTxType == null || newTxType.isBlank()) ? cur.txType() : newTxType.trim().toLowerCase(Locale.ROOT);
        if (!List.of("expense", "income", "bonus", "transfer").contains(effType)) {
            throw new IllegalArgumentException("Tipo de movimiento inválido: " + effType);
        }
        if ("transfer".equals(effType) && (targetAccountId == null || targetAccountId.isBlank() || targetAccountId.equals(accountId))) {
            throw new IllegalArgumentException("La cuenta destino debe ser distinta a la cuenta origen");
        }
        String effOcc = (occurredAt == null || occurredAt.isBlank()) ? cur.occurredAt() : occurredAt.trim();
        if (effOcc.length() == 10) effOcc = effOcc + "T12:00:00Z";
        String effCat = (category == null || category.isBlank()) ? cur.category() : category.trim();
        String effSub = subcategory == null ? "" : subcategory.trim();
        String effDesc = description == null ? "" : description.trim();
        boolean effAnt = "expense".equals(effType) && isAntExpense;
        String effAudit = (auditNote == null || auditNote.isBlank())
                ? (cur.auditNote().isBlank() ? "Editado el " + Ids.todayIso() : cur.auditNote())
                : auditNote.trim();

        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE transactions SET tx_type=?, account_id=?, target_account_id=?, total_cents=?, category=?, subcategory=?, " +
                                "description=?, occurred_at=?, is_ant_expense=?, audit_note=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
                    ps.setString(1, effType);
                    ps.setString(2, accountId);
                    if ("transfer".equals(effType) && targetAccountId != null && !targetAccountId.isBlank()) ps.setString(3, targetAccountId);
                    else ps.setNull(3, Types.VARCHAR);
                    ps.setLong(4, newTotalCents);
                    ps.setString(5, effCat);
                    ps.setString(6, effSub);
                    ps.setString(7, effDesc);
                    ps.setString(8, effOcc);
                    ps.setInt(9, effAnt ? 1 : 0);
                    ps.setString(10, effAudit);
                    ps.setString(11, Ids.nextHlc(deviceId));
                    ps.setString(12, deviceId);
                    ps.setString(13, txId);
                    ps.executeUpdate();
                }

                // Sincronizar ítems asociados para que la nueva categoría, concepto y marca hormiga se reflejen en Análisis
                if ("expense".equals(effType) && cur.items().size() == 1) {
                    TxItem only = cur.items().get(0);
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE transaction_items SET product_name=?, quantity=1, unit_price_cents=?, subtotal_cents=?, " +
                                    "category=?, subcategory=?, is_ant_expense=?, updated_hlc=?, device_id=? WHERE id=?")) {
                        ps.setString(1, effDesc.isBlank() ? effCat : effDesc);
                        ps.setLong(2, newTotalCents);
                        ps.setLong(3, newTotalCents);
                        ps.setString(4, effCat);
                        ps.setString(5, effSub);
                        ps.setInt(6, effAnt ? 1 : 0);
                        ps.setString(7, Ids.nextHlc(deviceId));
                        ps.setString(8, deviceId);
                        ps.setString(9, only.id());
                        ps.executeUpdate();
                    }
                } else if ("expense".equals(effType) && cur.items().size() > 1) {
                    for (TxItem it : cur.items()) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "UPDATE transaction_items SET category=?, subcategory=?, is_ant_expense=?, updated_hlc=?, device_id=? WHERE id=?")) {
                            ps.setString(1, effCat);
                            ps.setString(2, effSub);
                            ps.setInt(3, effAnt ? 1 : 0);
                            ps.setString(4, Ids.nextHlc(deviceId));
                            ps.setString(5, deviceId);
                            ps.setString(6, it.id());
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
            throw new RuntimeException("Error editando transacción", e);
        }
        return getTransaction(txId);
    }

    public SalaryRecord getActiveSalary(LocalDate asOf) {
        try (Connection conn = db.open()) {
            return getActiveSalary(conn, asOf);
        } catch (SQLException e) {
            throw new RuntimeException("Error consultando salario", e);
        }
    }

    private SalaryRecord getActiveSalary(Connection conn, LocalDate asOf) throws SQLException {
        String ref = (asOf != null ? asOf : LocalDate.now()).toString();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM salary_history WHERE deleted_at IS NULL AND effective_from <= ? " +
                        "ORDER BY effective_from DESC, created_at DESC, updated_hlc DESC LIMIT 1")) {
            ps.setString(1, ref);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapSalary(rs);
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM salary_history WHERE deleted_at IS NULL ORDER BY effective_from ASC, created_at ASC LIMIT 1");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return mapSalary(rs);
        }
        return null;
    }

    private SalaryRecord mapSalary(ResultSet rs) throws SQLException {
        return new SalaryRecord(
                rs.getString("id"),
                rs.getLong("amount_cents"),
                rs.getString("effective_from"),
                rs.getString("note"),
                rs.getString("created_at")
        );
    }

    public List<SalaryRecord> listSalaryHistory() {
        List<SalaryRecord> list = new ArrayList<>();
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM salary_history WHERE deleted_at IS NULL ORDER BY effective_from DESC, created_at DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapSalary(rs));
        } catch (SQLException e) {
            throw new RuntimeException("Error listando historial de salario", e);
        }
        return list;
    }

    public PayCycle getActiveCycle(LocalDate refDate) {
        Profile p = getProfile();
        if (p == null) {
            return PayCycle.compute("quincenal", refDate, 15, LocalDate.now());
        }
        return PayCycle.compute(p.cycleType(), refDate, p.cutoffDay(), Ids.parseDate(p.anchorDate()));
    }

    public BalancesSummary getBalancesSummary() {
        List<AccountBalance> result = new ArrayList<>();
        Map<String, long[]> deltas = new HashMap<>(); // [income, expense, transfer_in, transfer_out]

        try (Connection conn = db.open()) {
            List<Object[]> rawAccs = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT * FROM accounts WHERE deleted_at IS NULL " +
                            "ORDER BY CASE account_type WHEN 'cash' THEN 1 WHEN 'debit' THEN 2 WHEN 'credit' THEN 3 WHEN 'savings' THEN 4 ELSE 5 END, name ASC");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("id");
                    rawAccs.add(new Object[]{
                            id, rs.getString("name"), rs.getString("account_type"),
                            rs.getLong("opening_balance_cents"), rs.getLong("credit_limit_cents"),
                            rs.getInt("is_default") == 1
                    });
                    deltas.put(id, new long[4]);
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT tx_type, account_id, target_account_id, total_cents FROM transactions WHERE deleted_at IS NULL");
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String ttype = rs.getString("tx_type");
                    String accId = rs.getString("account_id");
                    String tgtId = rs.getString("target_account_id");
                    long amt = rs.getLong("total_cents");
                    if ("income".equals(ttype) || "bonus".equals(ttype)) {
                        if (deltas.containsKey(accId)) deltas.get(accId)[0] += amt;
                    } else if ("expense".equals(ttype)) {
                        if (deltas.containsKey(accId)) deltas.get(accId)[1] += amt;
                    } else if ("transfer".equals(ttype)) {
                        if (deltas.containsKey(accId)) deltas.get(accId)[3] += amt;
                        if (tgtId != null && deltas.containsKey(tgtId)) deltas.get(tgtId)[2] += amt;
                    }
                }
            }

            long cash = 0, debit = 0, savings = 0, creditDebt = 0, creditLimit = 0, creditAvail = 0;
            for (Object[] a : rawAccs) {
                String id = (String) a[0];
                String name = (String) a[1];
                String type = (String) a[2];
                long open = (Long) a[3];
                long limit = (Long) a[4];
                boolean isDef = (Boolean) a[5];
                long[] d = deltas.get(id);

                if ("credit".equals(type)) {
                    long debt = open + d[1] - d[2] - d[0] + d[3];
                    long avail = limit - debt;
                    double util = limit > 0 ? Math.round((debt * 1000.0) / limit) / 10.0 : 0.0;
                    result.add(new AccountBalance(id, name, type, open, -debt, debt, limit, avail, util, isDef));
                    creditDebt += debt;
                    creditLimit += limit;
                    creditAvail += avail;
                } else {
                    long bal = open + d[0] + d[2] - d[1] - d[3];
                    result.add(new AccountBalance(id, name, type, open, bal, 0L, 0L, 0L, 0.0, isDef));
                    switch (type) {
                        case "cash" -> cash += bal;
                        case "debit" -> debit += bal;
                        case "savings" -> savings += bal;
                    }
                }
            }
            long liquid = cash + debit;
            long netWorth = liquid + savings - creditDebt;
            return new BalancesSummary(cash, debit, liquid, savings, creditDebt, creditLimit, creditAvail, netWorth, result);
        } catch (SQLException e) {
            throw new RuntimeException("Error calculando saldos", e);
        }
    }

    public record ItemInput(
            String productName,
            double quantity,
            long unitPriceCents,
            String category,
            String subcategory,
            boolean isAntExpense,
            String storeName,
            String productId
    ) {}

    public TransactionRecord recordTransaction(
            String txType,
            String accountId,
            String targetAccountId,
            Long explicitTotalCents,
            String category,
            String subcategory,
            String description,
            String occurredAt,
            boolean isAntExpense,
            String auditNote,
            List<ItemInput> items
    ) {
        if (!List.of("expense", "income", "bonus", "transfer").contains(txType)) {
            throw new IllegalArgumentException("Tipo de transacción inválido");
        }
        if ("transfer".equals(txType) && (targetAccountId == null || targetAccountId.isBlank() || targetAccountId.equals(accountId))) {
            throw new IllegalArgumentException("La transferencia requiere una cuenta destino distinta");
        }

        String ts = Ids.nowIso();
        String occ = (occurredAt == null || occurredAt.isBlank()) ? ts : occurredAt.trim();
        if (occ.length() == 10) occ = occ + "T12:00:00Z";

        String effCat = (category == null || category.isBlank())
                ? ("bonus".equals(txType) ? "Bono / Ingreso Extra" : "transfer".equals(txType) ? "Transferencia" : "Otros")
                : category.trim();
        String effSub = subcategory == null ? "" : subcategory.trim();
        String effDesc = description == null ? "" : description.trim();

        List<TxItem> finalItems = new ArrayList<>();
        long itemsTotal = 0L;
        String txId = Ids.uuidV7();

        if (items != null && !items.isEmpty()) {
            for (ItemInput it : items) {
                if (it.productName() == null || it.productName().isBlank()) {
                    throw new IllegalArgumentException("Cada ítem requiere nombre de producto");
                }
                if (it.quantity() <= 0) throw new IllegalArgumentException("La cantidad debe ser > 0");
                long sub = Math.round(it.quantity() * it.unitPriceCents());
                itemsTotal += sub;
                finalItems.add(new TxItem(
                        Ids.uuidV7(),
                        txId,
                        it.productName().trim(),
                        it.quantity(),
                        it.unitPriceCents(),
                        sub,
                        (it.category() == null || it.category().isBlank()) ? effCat : it.category().trim(),
                        it.subcategory() == null ? effSub : it.subcategory().trim(),
                        it.isAntExpense() || isAntExpense,
                        it.storeName() == null ? "" : it.storeName().trim(),
                        it.productId()
                ));
            }
        }

        long totalCents = !finalItems.isEmpty()
                ? (explicitTotalCents != null && explicitTotalCents > 0 ? explicitTotalCents : itemsTotal)
                : (explicitTotalCents != null ? explicitTotalCents : 0L);

        if (totalCents <= 0) throw new IllegalArgumentException("El monto debe ser mayor que $0.00");

        boolean txAnt = "expense".equals(txType) && (isAntExpense || finalItems.stream().anyMatch(TxItem::isAntExpense));

        if ("expense".equals(txType) && finalItems.isEmpty()) {
            finalItems.add(new TxItem(
                    Ids.uuidV7(), txId,
                    !effDesc.isBlank() ? effDesc : effCat,
                    1.0, totalCents, totalCents,
                    effCat, effSub, txAnt, "", null
            ));
        }

        String effAudit = auditNote == null ? "" : auditNote.trim();
        if ("bonus".equals(txType) && effAudit.isBlank()) {
            effAudit = "Bono auditado el " + Ids.todayIso() + " sin alterar salario base histórico";
        }

        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO transactions (id,tx_type,account_id,target_account_id,total_cents,category,subcategory," +
                                "description,occurred_at,is_ant_expense,audit_note,created_at,updated_hlc,device_id,deleted_at) " +
                                "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,NULL)")) {
                    ps.setString(1, txId);
                    ps.setString(2, txType);
                    ps.setString(3, accountId);
                    if (targetAccountId != null && !targetAccountId.isBlank()) ps.setString(4, targetAccountId);
                    else ps.setNull(4, Types.VARCHAR);
                    ps.setLong(5, totalCents);
                    ps.setString(6, effCat);
                    ps.setString(7, effSub);
                    ps.setString(8, effDesc);
                    ps.setString(9, occ);
                    ps.setInt(10, txAnt ? 1 : 0);
                    ps.setString(11, effAudit);
                    ps.setString(12, ts);
                    ps.setString(13, Ids.nextHlc(deviceId));
                    ps.setString(14, deviceId);
                    ps.executeUpdate();
                }

                for (TxItem it : finalItems) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO transaction_items (id,transaction_id,product_name,quantity,unit_price_cents,subtotal_cents," +
                                    "category,subcategory,is_ant_expense,store_name,product_id,created_at,updated_hlc,device_id,deleted_at) " +
                                    "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,NULL)")) {
                        ps.setString(1, it.id());
                        ps.setString(2, txId);
                        ps.setString(3, it.productName());
                        ps.setDouble(4, it.quantity());
                        ps.setLong(5, it.unitPriceCents());
                        ps.setLong(6, it.subtotalCents());
                        ps.setString(7, it.category());
                        ps.setString(8, it.subcategory());
                        ps.setInt(9, it.isAntExpense() ? 1 : 0);
                        ps.setString(10, it.storeName());
                        if (it.productId() != null) ps.setString(11, it.productId());
                        else ps.setNull(11, Types.VARCHAR);
                        ps.setString(12, ts);
                        ps.setString(13, Ids.nextHlc(deviceId));
                        ps.setString(14, deviceId);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error guardando transacción", e);
        }
        return getTransaction(txId);
    }

    /**
     * Inicia un nuevo ciclo real desde la fecha dada (ej. al recibir pago en día irregular o un bono 1 día antes del pago).
     */
    public void advanceCycleAnchor(String dateIso) {
        Profile cur = getProfile();
        if (cur == null) return;
        LocalDate d = (dateIso != null && !dateIso.isBlank()) ? Ids.parseDate(dateIso) : LocalDate.now();
        int newCutoff = cur.cutoffDay();
        if ("mensual".equalsIgnoreCase(cur.cycleType())) {
            newCutoff = Math.max(1, Math.min(28, d.getDayOfMonth()));
        }
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE profile SET anchor_date=?, cutoff_day=?, updated_hlc=?, device_id=? WHERE id=?")) {
            ps.setString(1, d.toString());
            ps.setInt(2, newCutoff);
            ps.setString(3, Ids.nextHlc(deviceId));
            ps.setString(4, deviceId);
            ps.setString(5, cur.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando inicio de ciclo", e);
        }
    }

    public TransactionRecord recordPaycheck(
            long amountCents,
            String accountId,
            String occurredDateIso,
            String description,
            boolean startNewCycle
    ) {
        return recordPaycheck(amountCents, accountId, occurredDateIso, description, startNewCycle, false);
    }

    /**
     * Registra un pago real recibido (catorcena, quincena, salario o abono) acreditando la cuenta real elegida.
     * Si startNewCycle es true, alinea el inicio del ciclo activo exactamente a la fecha real de pago.
     * Si alreadyInBalance es true, descuenta amountCents del opening_balance_cents de la cuenta para que el
     * saldo actual de la cuenta NO se duplique (ideal al actualizar de v2.1.0 o si el pago ya estaba en el saldo inicial).
     */
    public TransactionRecord recordPaycheck(
            long amountCents,
            String accountId,
            String occurredDateIso,
            String description,
            boolean startNewCycle,
            boolean alreadyInBalance
    ) {
        if (amountCents <= 0) throw new IllegalArgumentException("El monto del pago debe ser mayor que $0.00");
        String target = accountId;
        if (target == null || target.isBlank()) {
            BalancesSummary sum = getBalancesSummary();
            target = sum.accounts().stream()
                    .filter(a -> "debit".equals(a.accountType()) || "cash".equals(a.accountType()))
                    .map(AccountBalance::id)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("No hay cuenta líquida disponible"));
        }
        LocalDate payDate = (occurredDateIso != null && !occurredDateIso.isBlank())
                ? Ids.parseDate(occurredDateIso) : LocalDate.now();
        String occTs = payDate.equals(LocalDate.now())
                ? java.time.LocalDateTime.now().withNano(0).toString()
                : payDate + "T09:00:00";
        String cleanDesc = (description == null || description.isBlank()) ? "Pago de salario recibido" : description.trim();
        if (startNewCycle) {
            advanceCycleAnchor(payDate.toString());
        }
        if (alreadyInBalance) {
            try (Connection conn = db.open();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE accounts SET opening_balance_cents = opening_balance_cents - ?, updated_hlc = ?, device_id = ? WHERE id = ? AND deleted_at IS NULL")) {
                ps.setLong(1, amountCents);
                ps.setString(2, Ids.nextHlc(deviceId));
                ps.setString(3, deviceId);
                ps.setString(4, target);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new RuntimeException("Error ajustando saldo de apertura para evitar duplicado", e);
            }
        }
        String audit = alreadyInBalance
                ? "Pago real ya incluido en saldo actual (sin duplicar saldo)"
                : (startNewCycle ? "Pago real · inició nuevo ciclo el " + payDate : "Pago real sumado al ciclo activo");
        return recordTransaction(
                "income", target, null, amountCents,
                "Ingresos", "Pago / Salario", cleanDesc, occTs, false,
                audit, null
        );
    }

    public TransactionRecord recordBonus(long amountCents, String description, String accountId, String occurredAt, String auditNote) {
        return recordBonus(amountCents, description, accountId, occurredAt, auditNote, false);
    }

    public TransactionRecord recordBonus(
            long amountCents, String description, String accountId,
            String occurredAt, String auditNote, boolean startNewCycle
    ) {
        String target = accountId;
        if (target == null || target.isBlank()) {
            BalancesSummary sum = getBalancesSummary();
            target = sum.accounts().stream()
                    .filter(a -> "debit".equals(a.accountType()) || "cash".equals(a.accountType()))
                    .map(AccountBalance::id)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("No hay cuenta líquida disponible"));
        }
        String effOcc = (occurredAt == null || occurredAt.isBlank())
                ? java.time.LocalDateTime.now().withNano(0).toString()
                : occurredAt.trim();
        if (startNewCycle) {
            String dateOnly = effOcc.length() >= 10 ? effOcc.substring(0, 10) : LocalDate.now().toString();
            advanceCycleAnchor(dateOnly);
        }
        String effAudit = auditNote == null ? "" : auditNote.trim();
        if (effAudit.isBlank() && startNewCycle) {
            effAudit = "Bono adelantado · inició nuevo ciclo";
        }
        return recordTransaction(
                "bonus", target, null, amountCents,
                "Bono / Ingreso Extra", "Extraordinario",
                (description == null || description.isBlank()) ? "Bono extraordinario" : description.trim(),
                effOcc, false, effAudit, null
        );
    }

    public void deleteTransaction(String txId) {
        String ts = Ids.nowIso();
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE transactions SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
                    ps.setString(1, ts);
                    ps.setString(2, Ids.nextHlc(deviceId));
                    ps.setString(3, deviceId);
                    ps.setString(4, txId);
                    ps.executeUpdate();
                }
                List<String> itemIds = new ArrayList<>();
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT id FROM transaction_items WHERE transaction_id=? AND deleted_at IS NULL")) {
                    ps.setString(1, txId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) itemIds.add(rs.getString("id"));
                    }
                }
                for (String iid : itemIds) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE transaction_items SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=?")) {
                        ps.setString(1, ts);
                        ps.setString(2, Ids.nextHlc(deviceId));
                        ps.setString(3, deviceId);
                        ps.setString(4, iid);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando transacción", e);
        }
    }

    public TransactionRecord getTransaction(String txId) {
        List<TransactionRecord> list = queryTransactions("t.id = ?", List.of(txId), 1);
        if (list.isEmpty()) throw new IllegalArgumentException("Transacción no encontrada: " + txId);
        return list.get(0);
    }

    public List<TransactionRecord> listTransactions(String accountId, String txType, boolean antOnly, int limit) {
        List<String> clauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (accountId != null && !accountId.isBlank()) {
            clauses.add("(t.account_id = ? OR t.target_account_id = ?)");
            params.add(accountId);
            params.add(accountId);
        }
        if (txType != null && !txType.isBlank()) {
            clauses.add("t.tx_type = ?");
            params.add(txType);
        }
        if (antOnly) {
            clauses.add("t.is_ant_expense = 1");
        }
        String extraWhere = clauses.isEmpty() ? "" : String.join(" AND ", clauses);
        return queryTransactions(extraWhere, params, limit);
    }

    public List<TransactionRecord> listTransactionsInRange(LocalDate start, LocalDate end) {
        return queryTransactions(
                "substr(t.occurred_at, 1, 10) >= ? AND substr(t.occurred_at, 1, 10) <= ?",
                List.of(start.toString(), end.toString()),
                5000
        );
    }

    private List<TransactionRecord> queryTransactions(String extraWhere, List<Object> params, int limit) {
        String sql = "SELECT t.*, a.name AS account_name, a.account_type AS account_type, " +
                "ta.name AS target_account_name " +
                "FROM transactions t " +
                "LEFT JOIN accounts a ON a.id = t.account_id " +
                "LEFT JOIN accounts ta ON ta.id = t.target_account_id " +
                "WHERE t.deleted_at IS NULL " +
                (extraWhere.isBlank() ? "" : "AND " + extraWhere + " ") +
                "ORDER BY t.occurred_at DESC, t.created_at DESC LIMIT ?";

        List<TransactionRecord> out = new ArrayList<>();
        try (Connection conn = db.open(); PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            for (Object p : params) ps.setObject(idx++, p);
            ps.setInt(idx, limit);

            Map<String, List<TxItem>> itemsByTx = new LinkedHashMap<>();
            List<Object[]> rawRows = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("id");
                    itemsByTx.put(id, new ArrayList<>());
                    rawRows.add(new Object[]{
                            id, rs.getString("tx_type"), rs.getString("account_id"),
                            rs.getString("account_name"), rs.getString("account_type"),
                            rs.getString("target_account_id"), rs.getString("target_account_name"),
                            rs.getLong("total_cents"), rs.getString("category"), rs.getString("subcategory"),
                            rs.getString("description"), rs.getString("occurred_at"),
                            rs.getInt("is_ant_expense") == 1, rs.getString("audit_note")
                    });
                }
            }

            if (!itemsByTx.isEmpty()) {
                String ph = String.join(",", Collections.nCopies(itemsByTx.size(), "?"));
                try (PreparedStatement ips = conn.prepareStatement(
                        "SELECT * FROM transaction_items WHERE transaction_id IN (" + ph + ") AND deleted_at IS NULL ORDER BY created_at ASC")) {
                    int i = 1;
                    for (String tid : itemsByTx.keySet()) ips.setString(i++, tid);
                    try (ResultSet irs = ips.executeQuery()) {
                        while (irs.next()) {
                            String tid = irs.getString("transaction_id");
                            itemsByTx.get(tid).add(new TxItem(
                                    irs.getString("id"), tid, irs.getString("product_name"),
                                    irs.getDouble("quantity"), irs.getLong("unit_price_cents"),
                                    irs.getLong("subtotal_cents"), irs.getString("category"),
                                    irs.getString("subcategory"), irs.getInt("is_ant_expense") == 1,
                                    irs.getString("store_name"), irs.getString("product_id")
                            ));
                        }
                    }
                }
            }

            for (Object[] r : rawRows) {
                String id = (String) r[0];
                out.add(new TransactionRecord(
                        id, (String) r[1], (String) r[2],
                        r[3] != null ? (String) r[3] : "Cuenta",
                        r[4] != null ? (String) r[4] : "cash",
                        (String) r[5],
                        r[6] != null ? (String) r[6] : "",
                        (Long) r[7], (String) r[8], (String) r[9],
                        (String) r[10], (String) r[11], (Boolean) r[12],
                        r[13] != null ? (String) r[13] : "",
                        itemsByTx.getOrDefault(id, List.of())
                ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error consultando libro mayor", e);
        }
        return out;
    }
}
