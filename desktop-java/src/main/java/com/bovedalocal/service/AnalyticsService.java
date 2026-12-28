package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.PayCycle;

import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Motor de análisis 100% determinista (sin IA): capacidad de ahorro, excesos por categoría y recortes.
 */
public final class AnalyticsService {
    private final Database db;
    private final LedgerService ledger;
    private final String deviceId;

    public AnalyticsService(Database db, LedgerService ledger, String deviceId) {
        this.db = db;
        this.ledger = ledger;
        this.deviceId = deviceId;
    }

    public CategoryBudget setCategoryBudget(String category, long limitCents, String periodType) {
        if (category == null || category.isBlank()) throw new IllegalArgumentException("Categoría obligatoria");
        if (!List.of("cycle", "monthly").contains(periodType)) throw new IllegalArgumentException("Periodo inválido");
        if (limitCents < 0) throw new IllegalArgumentException("El límite no puede ser negativo");

        String clean = category.trim();
        String ts = Ids.nowIso();
        String hlc = Ids.nextHlc(deviceId);

        try (Connection conn = db.open()) {
            String existingId = null;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT id FROM category_budgets WHERE LOWER(category)=LOWER(?) AND period_type=? AND deleted_at IS NULL LIMIT 1")) {
                ps.setString(1, clean);
                ps.setString(2, periodType);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) existingId = rs.getString("id");
                }
            }
            if (existingId != null) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE category_budgets SET category=?, limit_cents=?, updated_hlc=?, device_id=? WHERE id=?")) {
                    ps.setString(1, clean);
                    ps.setLong(2, limitCents);
                    ps.setString(3, hlc);
                    ps.setString(4, deviceId);
                    ps.setString(5, existingId);
                    ps.executeUpdate();
                }
                return new CategoryBudget(existingId, clean, limitCents, periodType);
            } else {
                String bid = Ids.uuidV7();
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO category_budgets (id,category,limit_cents,period_type,created_at,updated_hlc,device_id,deleted_at) " +
                                "VALUES (?,?,?,?,?,?,?,NULL)")) {
                    ps.setString(1, bid);
                    ps.setString(2, clean);
                    ps.setLong(3, limitCents);
                    ps.setString(4, periodType);
                    ps.setString(5, ts);
                    ps.setString(6, hlc);
                    ps.setString(7, deviceId);
                    ps.executeUpdate();
                }
                return new CategoryBudget(bid, clean, limitCents, periodType);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error guardando presupuesto", e);
        }
    }

    public List<CategoryBudget> listCategoryBudgets() {
        List<CategoryBudget> out = new ArrayList<>();
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM category_budgets WHERE deleted_at IS NULL ORDER BY category ASC, period_type ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new CategoryBudget(
                        rs.getString("id"), rs.getString("category"),
                        rs.getLong("limit_cents"), rs.getString("period_type")
                ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error listando presupuestos", e);
        }
        return out;
    }

    public void deleteCategoryBudget(String budgetId) {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE category_budgets SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=?")) {
            ps.setString(1, Ids.nowIso());
            ps.setString(2, Ids.nextHlc(deviceId));
            ps.setString(3, deviceId);
            ps.setString(4, budgetId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando presupuesto", e);
        }
    }

    public CycleSummary getCycleSummary(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        PayCycle cycle = ledger.getActiveCycle(target);
        Profile prof = ledger.getProfile();
        SalaryRecord sal = ledger.getActiveSalary(cycle.endDate());
        long histSal = sal != null ? sal.amountCents() : 0L;
        long baseSalary = resolveCycleBaseSalary(prof, cycle, histSal);

        List<TransactionRecord> txs = ledger.listTransactionsInRange(cycle.startDate(), cycle.endDate());
        long bonuses = 0, otherInc = 0, totalExp = 0, liquidExp = 0, creditExp = 0, antExp = 0;
        int antCount = 0;
        List<BonusEvent> bonusEvents = new ArrayList<>();

        for (TransactionRecord t : txs) {
            switch (t.txType()) {
                case "bonus" -> {
                    bonuses += t.totalCents();
                    bonusEvents.add(new BonusEvent(t.id(), t.description(), t.totalCents(), t.occurredAt(), t.accountName(), t.auditNote()));
                }
                case "income" -> otherInc += t.totalCents();
                case "expense" -> {
                    totalExp += t.totalCents();
                    if ("credit".equals(t.accountType())) creditExp += t.totalCents();
                    else liquidExp += t.totalCents();
                    if (t.isAntExpense()) {
                        antExp += t.totalCents();
                        antCount++;
                    }
                }
            }
        }

        long totalIncome = baseSalary + bonuses + otherInc;
        long available = totalIncome - totalExp;
        int elapsed = Math.max(1, cycle.elapsedDays(target));
        int remaining = Math.max(0, cycle.remainingDays(target));
        long dailyBurn = Math.round((double) totalExp / elapsed);
        // En los primeros 3 días del ciclo los pagos de inicio (alquiler, recibos, súper)
        // distorsionan la extrapolación lineal diaria; usamos saldo disponible hasta tener >= 4 días reales.
        long projSpend = elapsed < 4 ? totalExp : (totalExp + (dailyBurn * remaining));
        long projSavings = totalIncome - projSpend;
        double savingsPct = totalIncome > 0 ? Math.round((available * 1000.0) / totalIncome) / 10.0 : 0.0;
        double antShare = totalExp > 0 ? Math.round((antExp * 1000.0) / totalExp) / 10.0 : 0.0;
        long dailySafe = remaining > 0 ? Math.round((double) Math.max(0L, available) / remaining) : 0L;

        return new CycleSummary(
                cycle, cycle.elapsedDays(target), remaining,
                baseSalary, bonuses, otherInc, totalIncome,
                totalExp, liquidExp, creditExp, antExp, antCount, antShare,
                available, projSpend, projSavings, savingsPct, dailyBurn, dailySafe, bonusEvents
        );
    }

    public QuickViews getQuickViews(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        LocalDate weekStart = target.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);
        LocalDate monthStart = target.withDayOfMonth(1);
        LocalDate monthEnd = target.withDayOfMonth(target.lengthOfMonth());
        return new QuickViews(
                summarizeRange("Hoy", target, target),
                summarizeRange("Esta Semana", weekStart, weekEnd),
                summarizeRange("Este Mes", monthStart, monthEnd)
        );
    }

    private QuickView summarizeRange(String label, LocalDate start, LocalDate end) {
        List<TransactionRecord> txs = ledger.listTransactionsInRange(start, end);
        int expCount = 0;
        long exp = 0, inc = 0, ant = 0, credit = 0;
        for (TransactionRecord t : txs) {
            if ("expense".equals(t.txType())) {
                expCount++;
                exp += t.totalCents();
                if (t.isAntExpense()) ant += t.totalCents();
                if ("credit".equals(t.accountType())) credit += t.totalCents();
            } else if ("income".equals(t.txType()) || "bonus".equals(t.txType())) {
                inc += t.totalCents();
            }
        }
        return new QuickView(label, start.toString(), end.toString(), expCount, exp, inc, ant, credit);
    }

    public PeriodReport getWeeklyReport(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        LocalDate weekStart = target.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);

        CycleSummary cy = getCycleSummary(target);
        long weeklyIncome = Math.round(cy.totalIncomeCents() * (7.0 / Math.max(1, cy.cycle().totalDays())));
        List<LocalDate[]> hist = List.of(
                new LocalDate[]{weekStart.minusWeeks(1), weekEnd.minusWeeks(1)},
                new LocalDate[]{weekStart.minusWeeks(2), weekEnd.minusWeeks(2)},
                new LocalDate[]{weekStart.minusWeeks(3), weekEnd.minusWeeks(3)}
        );
        return buildReport("weekly", weekStart, weekEnd, weeklyIncome, "cycle", hist, target);
    }

    public PeriodReport getMonthlyReport(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        YearMonth ym = YearMonth.from(target);
        LocalDate monthStart = ym.atDay(1);
        LocalDate monthEnd = ym.atEndOfMonth();

        Profile prof = ledger.getProfile();
        String ctype = prof != null ? prof.cycleType() : "quincenal";
        SalaryRecord sal = ledger.getActiveSalary(monthEnd);
        long base = sal != null ? sal.amountCents() : 0L;
        long monthlySalary;
        if (prof != null && prof.monthlySalaryCents() > 0) {
            monthlySalary = prof.monthlySalaryCents();
        } else {
            monthlySalary = switch (ctype) {
                case "quincenal" -> base * 2L;
                case "catorcenal" -> Math.round(base * (30.0 / 14.0));
                default -> base;
            };
        }

        List<TransactionRecord> txs = ledger.listTransactionsInRange(monthStart, monthEnd);
        long extras = txs.stream()
                .filter(t -> "bonus".equals(t.txType()) || "income".equals(t.txType()))
                .mapToLong(TransactionRecord::totalCents)
                .sum();

        List<LocalDate[]> hist = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            YearMonth prev = ym.minusMonths(i);
            hist.add(new LocalDate[]{prev.atDay(1), prev.atEndOfMonth()});
        }
        return buildReport("monthly", monthStart, monthEnd, monthlySalary + extras, "monthly", hist, target);
    }

    private PeriodReport buildReport(
            String periodName, LocalDate start, LocalDate end, long incomeCents,
            String budgetPeriodType, List<LocalDate[]> historyRanges, LocalDate refDate
    ) {
        List<TransactionRecord> txs = ledger.listTransactionsInRange(start, end);
        long totalExp = 0, antExp = 0;
        List<TxItem> items = new ArrayList<>();

        for (TransactionRecord t : txs) {
            if (!"expense".equals(t.txType())) continue;
            totalExp += t.totalCents();
            if (t.isAntExpense()) antExp += t.totalCents();
            if (t.items() != null && !t.items().isEmpty()) {
                items.addAll(t.items());
            } else {
                items.add(new TxItem(t.id(), t.id(), t.description().isBlank() ? t.category() : t.description(),
                        1.0, t.totalCents(), t.totalCents(), t.category(), t.subcategory(), t.isAntExpense(), "", null));
            }
        }

        Map<String, Long> catSpend = new HashMap<>();
        Map<String, Long> catAnt = new HashMap<>();
        Map<String, Integer> catCount = new HashMap<>();
        for (TxItem it : items) {
            String c = (it.category() == null || it.category().isBlank()) ? "Otros" : it.category();
            catSpend.merge(c, it.subtotalCents(), Long::sum);
            catCount.merge(c, 1, Integer::sum);
            if (it.isAntExpense()) catAnt.merge(c, it.subtotalCents(), Long::sum);
        }

        List<CategoryBudget> budgets = listCategoryBudgets();
        Map<String, Long> budgetMap = new HashMap<>();
        for (CategoryBudget b : budgets) {
            String key = b.category().toLowerCase(Locale.ROOT);
            if (b.periodType().equals(budgetPeriodType)) {
                budgetMap.put(key, b.limitCents());
            } else if (!budgetMap.containsKey(key)) {
                long converted = ("monthly".equals(budgetPeriodType) && "cycle".equals(b.periodType()))
                        ? b.limitCents() * 2L
                        : Math.round(b.limitCents() / 2.0);
                budgetMap.put(key, converted);
            }
        }

        Map<String, Long> histTotals = new HashMap<>();
        Map<String, Integer> histPeriods = new HashMap<>();
        for (LocalDate[] r : historyRanges) {
            Map<String, Long> perCat = new HashMap<>();
            for (TransactionRecord t : ledger.listTransactionsInRange(r[0], r[1])) {
                if (!"expense".equals(t.txType())) continue;
                if (t.items() != null && !t.items().isEmpty()) {
                    for (TxItem it : t.items()) {
                        perCat.merge(it.category().isBlank() ? "Otros" : it.category(), it.subtotalCents(), Long::sum);
                    }
                } else {
                    perCat.merge(t.category().isBlank() ? "Otros" : t.category(), t.totalCents(), Long::sum);
                }
            }
            for (var e : perCat.entrySet()) {
                histTotals.merge(e.getKey(), e.getValue(), Long::sum);
                histPeriods.merge(e.getKey(), 1, Integer::sum);
            }
        }

        Set<String> allCats = new TreeSet<>(catSpend.keySet());
        budgets.forEach(b -> allCats.add(b.category()));

        List<CategoryStatus> breakdown = new ArrayList<>();
        List<CategoryStatus> exceeded = new ArrayList<>();
        for (String cat : allCats) {
            long spent = catSpend.getOrDefault(cat, 0L);
            Long userB = budgetMap.get(cat.toLowerCase(Locale.ROOT));
            Long histAvg = histPeriods.getOrDefault(cat, 0) > 0
                    ? Math.round((double) histTotals.get(cat) / histPeriods.get(cat))
                    : null;
            Long threshold = userB != null ? userB : histAvg;
            String source = userB != null ? "presupuesto" : (histAvg != null ? "promedio_historico" : "sin_umbral");
            long excess = (threshold != null && spent > threshold) ? (spent - threshold) : 0L;
            double excessPct = (threshold != null && threshold > 0 && spent > threshold)
                    ? Math.round(((spent - threshold) * 1000.0) / threshold) / 10.0
                    : (threshold != null && threshold == 0 && spent > 0 ? 100.0 : 0.0);

            CategoryStatus st = new CategoryStatus(
                    cat, spent, catAnt.getOrDefault(cat, 0L), catCount.getOrDefault(cat, 0),
                    threshold, source, excess > 0, excess, excessPct
            );
            breakdown.add(st);
            if (excess > 0) exceeded.add(st);
        }

        breakdown.sort(Comparator.comparingLong(CategoryStatus::spentCents).reversed());
        exceeded.sort(Comparator.comparingLong(CategoryStatus::excessCents).reversed()
                .thenComparing(Comparator.comparingDouble(CategoryStatus::excessPct).reversed()));

        List<CategoryStatus> top3 = exceeded.size() > 3 ? exceeded.subList(0, 3) : new ArrayList<>(exceeded);
        Set<String> exceededNames = new HashSet<>();
        exceeded.forEach(e -> exceededNames.add(e.category()));

        // Candidatos deterministas a recortar
        record Bucket(String productName, String category, int occ, long totalCents, boolean ant) {}
        Map<String, Bucket> buckets = new HashMap<>();
        for (TxItem it : items) {
            String cat = it.category().isBlank() ? "Otros" : it.category();
            String prod = it.productName().isBlank() ? cat : it.productName().trim();
            if (!it.isAntExpense() && !exceededNames.contains(cat)) continue;
            String key = prod.toLowerCase(Locale.ROOT) + "::" + cat;
            Bucket prev = buckets.get(key);
            if (prev == null) {
                buckets.put(key, new Bucket(prod, cat, 1, it.subtotalCents(), it.isAntExpense()));
            } else {
                buckets.put(key, new Bucket(prev.productName(), prev.category(), prev.occ() + 1,
                        prev.totalCents() + it.subtotalCents(), prev.ant() || it.isAntExpense()));
            }
        }

        List<CutCandidate> cuts = new ArrayList<>();
        for (Bucket b : buckets.values()) {
            List<String> reasons = new ArrayList<>();
            int prio = 0;
            if (b.ant()) {
                reasons.add("Gasto hormiga (" + b.occ() + "x)");
                prio += 2;
            }
            if (exceededNames.contains(b.category())) {
                reasons.add("Categoría '" + b.category() + "' excedida");
                prio += 1;
            }
            long sug = Math.round(b.totalCents() * (b.ant() ? 0.5 : 0.3));
            cuts.add(new CutCandidate(b.productName(), b.category(), b.occ(), b.totalCents(),
                    b.ant(), prio, String.join(" · ", reasons), sug));
        }
        cuts.sort(Comparator.comparingInt(CutCandidate::priorityScore).reversed()
                .thenComparing(Comparator.comparingLong(CutCandidate::totalCents).reversed())
                .thenComparing(Comparator.comparingInt(CutCandidate::occurrences).reversed()));
        if (cuts.size() > 10) cuts = cuts.subList(0, 10);

        int totalDays = (int) ChronoUnit.DAYS.between(start, end) + 1;
        int elapsed = refDate.isBefore(start) ? 1 : (refDate.isAfter(end) ? totalDays : (int) ChronoUnit.DAYS.between(start, refDate) + 1);
        int remaining = refDate.isBefore(start) ? totalDays : (refDate.isAfter(end) ? 0 : (int) ChronoUnit.DAYS.between(refDate, end));
        long dailyAvg = Math.round((double) totalExp / Math.max(1, elapsed));
        long projSpend = totalExp + (dailyAvg * remaining);
        long actualSav = incomeCents - totalExp;
        long projSav = incomeCents - projSpend;
        double rate = incomeCents > 0 ? Math.round((actualSav * 1000.0) / incomeCents) / 10.0 : 0.0;

        return new PeriodReport(
                periodName, start.toString(), end.toString(),
                incomeCents, totalExp, antExp, actualSav, projSpend, projSav, rate,
                breakdown, exceeded, top3, cuts
        );
    }

    /**
     * Resuelve el salario base exacto del ciclo activo soportando:
     * - Ciclo mensual directo (ej. $1,000/mes)
     * - Quincenas asimétricas (ej. 1ra quincena $400 y 2da quincena $600 = $1,000/mes)
     * - Catorcenal (14 días): usa el pago por catorcena configurado (firstHalfSalaryCents),
     *   o el historial si es menor que el mensual, o el proporcional 14/30 del salario mensual.
     */
    private long resolveCycleBaseSalary(Profile prof, PayCycle cycle, long histSal) {
        if (prof == null || prof.monthlySalaryCents() <= 0) return histSal;
        String ctype = prof.cycleType();
        if ("mensual".equals(ctype)) {
            return prof.monthlySalaryCents();
        }
        if ("quincenal".equals(ctype)) {
            long q1 = prof.firstHalfSalaryCents() > 0 ? prof.firstHalfSalaryCents() : (prof.monthlySalaryCents() / 2L);
            long q2 = Math.max(0L, prof.monthlySalaryCents() - q1);
            return cycle.startDate().getDayOfMonth() == 1 ? q1 : q2;
        }
        // Ciclo catorcenal (14 días): nunca mostrar el salario mensual completo en una sola catorcena
        if (prof.firstHalfSalaryCents() > 0) {
            return prof.firstHalfSalaryCents();
        }
        if (histSal > 0 && histSal < prof.monthlySalaryCents()) {
            return histSal;
        }
        return Math.round(prof.monthlySalaryCents() * (14.0 / 30.0));
    }

    /**
     * Calcula el AHORRO REAL depositado en Metas (savings_movements) y transferencias directas a Ahorros
     * dentro de un rango de fechas, evitando doble conteo y evitando confundir dinero sin gastar con ahorro.
     */
    public long computeRealSavedInRange(LocalDate start, LocalDate end) {
        long net = 0L;
        String sIso = start.toString();
        String eIso = end.toString() + "T23:59:59Z";
        try (Connection conn = db.open()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT move_type, amount_cents FROM savings_movements " +
                            "WHERE deleted_at IS NULL AND occurred_at >= ? AND occurred_at <= ?")) {
                ps.setString(1, sIso);
                ps.setString(2, eIso);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long amt = rs.getLong("amount_cents");
                        if ("deposit".equals(rs.getString("move_type"))) net += amt;
                        else net -= amt;
                    }
                }
            }
            // Sumar transferencias manuales directas a la cuenta de Ahorros que NO provengan de VaultService
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT account_id, target_account_id, total_cents, audit_note FROM transactions " +
                            "WHERE deleted_at IS NULL AND tx_type='transfer' AND occurred_at >= ? AND occurred_at <= ? " +
                            "AND (account_id=? OR target_account_id=?)")) {
                ps.setString(1, sIso);
                ps.setString(2, eIso);
                ps.setString(3, ACC_SAVINGS_ID);
                ps.setString(4, ACC_SAVINGS_ID);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String note = rs.getString("audit_note");
                        if (note != null && (note.contains("Metas") || note.contains("Bóveda"))) continue;
                        long amt = rs.getLong("total_cents");
                        if (ACC_SAVINGS_ID.equals(rs.getString("target_account_id"))) net += amt;
                        else if (ACC_SAVINGS_ID.equals(rs.getString("account_id"))) net -= amt;
                    }
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error calculando ahorro real", e);
        }
        return Math.max(0L, net);
    }

    /**
     * Proyección realista de ahorro mensual basada exclusivamente en lo que realmente apartas en Metas/Ahorros
     * (por ejemplo, si metes $30 en una quincena -> proyección realista $60/mes, NO $350 inflados).
     */
    public RealSavingsMetrics getRealSavingsMetrics(LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        PayCycle cycle = ledger.getActiveCycle(target);
        YearMonth ym = YearMonth.from(target);

        long savedCycle = computeRealSavedInRange(cycle.startDate(), cycle.endDate());
        long savedMonth = computeRealSavedInRange(ym.atDay(1), ym.atEndOfMonth());

        String ctype = cycle.cycleType().toLowerCase(Locale.ROOT);
        long projFromCycle = switch (ctype) {
            case "quincenal" -> savedCycle * 2L;
            case "catorcenal" -> Math.round(savedCycle * (30.0 / 14.0));
            default -> savedCycle;
        };
        long realisticMonth = Math.max(savedMonth, projFromCycle);
        return new RealSavingsMetrics(savedCycle, savedMonth, realisticMonth);
    }

    /**
     * Análisis determinista completo (SIN IA) disponible en cualquier momento (recomendado al fin de quincena o mes).
     * Analiza TODOS los gastos reales del periodo y genera un plan concreto de qué recortar y cuánto extra ahorrarías.
     */
    public SavingsDiagnosis runSavingsDiagnosis(String scope, LocalDate refDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        String effScope = (scope == null || scope.isBlank()) ? "cycle" : scope.toLowerCase(Locale.ROOT);
        PayCycle activeCycle = ledger.getActiveCycle(target);
        RealSavingsMetrics realMetrics = getRealSavingsMetrics(target);

        LocalDate start;
        LocalDate end;
        long incomeCents;
        String label;
        String budgetPeriod;
        List<LocalDate[]> hist = new ArrayList<>();

        if ("monthly".equals(effScope)) {
            PeriodReport mr = getMonthlyReport(target);
            start = LocalDate.parse(mr.startDate());
            end = LocalDate.parse(mr.endDate());
            incomeCents = mr.totalIncomeCents();
            label = "Este Mes (" + mr.startDate() + " a " + mr.endDate() + ")";
            budgetPeriod = "monthly";
            YearMonth ym = YearMonth.from(target);
            for (int i = 1; i <= 3; i++) {
                YearMonth prev = ym.minusMonths(i);
                hist.add(new LocalDate[]{prev.atDay(1), prev.atEndOfMonth()});
            }
        } else if ("all".equals(effScope)) {
            start = LocalDate.of(2020, 1, 1);
            end = target.plusDays(1);
            CycleSummary cy = getCycleSummary(target);
            PeriodReport mr = getMonthlyReport(target);
            incomeCents = Math.max(mr.totalIncomeCents(), cy.totalIncomeCents());
            label = "Todo tu historial registrado";
            budgetPeriod = "monthly";
        } else {
            CycleSummary cy = getCycleSummary(target);
            start = activeCycle.startDate();
            end = activeCycle.endDate();
            incomeCents = cy.totalIncomeCents();
            label = "Ciclo " + activeCycle.cycleType() + " (" + activeCycle.label() + ")";
            budgetPeriod = "cycle";
            hist.add(new LocalDate[]{start.minusDays(activeCycle.totalDays()), start.minusDays(1)});
        }

        PeriodReport baseRep = buildReport(effScope, start, end, incomeCents, budgetPeriod, hist, target);
        long realSavedPeriod = computeRealSavedInRange(start, end);

        // Construir recomendaciones deterministas a partir de TODOS los gastos del periodo (aunque no haya presupuestos)
        List<TransactionRecord> txs = ledger.listTransactionsInRange(start, end);
        record ItemBucket(String name, String category, int occ, long totalCents, boolean explicitAnt, long maxSingle) {}
        Map<String, ItemBucket> itemBuckets = new HashMap<>();
        List<TransactionRecord> expensesOnly = new ArrayList<>();

        for (TransactionRecord t : txs) {
            if (!"expense".equals(t.txType())) continue;
            expensesOnly.add(t);
            String cat = (t.category() == null || t.category().isBlank()) ? "Otros" : t.category();
            if (t.items() != null && !t.items().isEmpty()) {
                for (TxItem it : t.items()) {
                    String pName = (it.productName() == null || it.productName().isBlank()) ? cat : it.productName().trim();
                    String icat = (it.category() == null || it.category().isBlank()) ? cat : it.category();
                    String key = pName.toLowerCase(Locale.ROOT) + "::" + icat.toLowerCase(Locale.ROOT);
                    ItemBucket prev = itemBuckets.get(key);
                    itemBuckets.put(key, prev == null
                            ? new ItemBucket(pName, icat, 1, it.subtotalCents(), it.isAntExpense(), it.subtotalCents())
                            : new ItemBucket(prev.name(), prev.category(), prev.occ() + 1, prev.totalCents() + it.subtotalCents(),
                                    prev.explicitAnt() || it.isAntExpense(), Math.max(prev.maxSingle(), it.subtotalCents())));
                }
            } else {
                String pName = (t.description() == null || t.description().isBlank()) ? cat : t.description().trim();
                String key = pName.toLowerCase(Locale.ROOT) + "::" + cat.toLowerCase(Locale.ROOT);
                ItemBucket prev = itemBuckets.get(key);
                itemBuckets.put(key, prev == null
                        ? new ItemBucket(pName, cat, 1, t.totalCents(), t.isAntExpense(), t.totalCents())
                        : new ItemBucket(prev.name(), prev.category(), prev.occ() + 1, prev.totalCents() + t.totalCents(),
                                prev.explicitAnt() || t.isAntExpense(), Math.max(prev.maxSingle(), t.totalCents())));
            }
        }

        Set<String> discretionaryCats = Set.of("Café y Snacks", "Entretenimiento", "Ropa", "Otros");
        Set<String> exceededCats = new HashSet<>();
        baseRep.exceededCategories().forEach(c -> exceededCats.add(c.category()));

        List<CutCandidate> richCuts = new ArrayList<>();
        Set<String> coveredCats = new HashSet<>();

        // 1. Gastos hormiga explícitos o compras pequeñas repetidas (<= $10 y >= 2 veces)
        for (ItemBucket b : itemBuckets.values()) {
            long avgUnit = b.totalCents() / Math.max(1, b.occ());
            boolean smallRepeated = b.occ() >= 2 && avgUnit <= 1000L; // <= $10 repetido
            boolean inDiscretionary = discretionaryCats.contains(b.category());
            boolean inExceeded = exceededCats.contains(b.category());
            boolean largeNonEssential = incomeCents > 0 && b.totalCents() >= Math.round(incomeCents * 0.12) && inDiscretionary;

            if (!b.explicitAnt() && !smallRepeated && !inExceeded && !largeNonEssential) continue;

            List<String> reasons = new ArrayList<>();
            int prio = 0;
            double cutFactor = 0.25;
            if (b.explicitAnt()) {
                reasons.add("Gasto hormiga (" + b.occ() + "x)");
                prio += 4;
                cutFactor = 0.50;
            } else if (smallRepeated) {
                reasons.add("Fuga repetida (" + b.occ() + " compras pequeñas)");
                prio += 3;
                cutFactor = 0.45;
            }
            if (inExceeded) {
                reasons.add("Categoría excedida");
                prio += 2;
                cutFactor = Math.max(cutFactor, 0.35);
            }
            if (inDiscretionary) {
                reasons.add("Consumo recortable");
                prio += 1;
                cutFactor = Math.max(cutFactor, 0.30);
            }
            long sug = Math.max(100L, Math.round(b.totalCents() * cutFactor));
            if (sug > b.totalCents()) sug = b.totalCents();
            richCuts.add(new CutCandidate(b.name(), b.category(), b.occ(), b.totalCents(),
                    b.explicitAnt() || smallRepeated, prio, String.join(" · ", reasons), sug));
            coveredCats.add(b.category());
        }

        // 2. Categorías con alto peso sobre tu ingreso que aún no tenían ítems específicos sugeridos
        for (CategoryStatus st : baseRep.categoryBreakdown()) {
            if (st.spentCents() <= 0) continue;
            double sharePct = incomeCents > 0 ? (st.spentCents() * 100.0) / incomeCents : 0.0;
            boolean isDisc = discretionaryCats.contains(st.category());
            if ((isDisc && st.spentCents() >= 500L && !coveredCats.contains(st.category()))
                    || (!isDisc && sharePct >= 22.0 && !coveredCats.contains(st.category()))) {
                double cutRate = isDisc ? 0.30 : 0.15;
                long sug = Math.round(st.spentCents() * cutRate);
                String reason = String.format(Locale.US, "Consume %.1f%% de tus ingresos (reducir %d%%)", sharePct, (int) (cutRate * 100));
                richCuts.add(new CutCandidate("Total " + st.category(), st.category(), st.itemCount(),
                        st.spentCents(), false, isDisc ? 2 : 1, reason, sug));
            }
        }

        // 3. Si el usuario tiene gastos pero ninguno entró en reglas anteriores, destacar el gasto más alto para revisión
        if (richCuts.isEmpty() && !expensesOnly.isEmpty()) {
            expensesOnly.sort(Comparator.comparingLong(TransactionRecord::totalCents).reversed());
            for (int i = 0; i < Math.min(3, expensesOnly.size()); i++) {
                TransactionRecord t = expensesOnly.get(i);
                String name = t.description().isBlank() ? t.category() : t.description();
                long sug = Math.round(t.totalCents() * 0.20);
                richCuts.add(new CutCandidate(name, t.category(), 1, t.totalCents(),
                        t.isAntExpense(), 1, "Mayor gasto del periodo (evaluar reducir 20%)", sug));
            }
        }

        richCuts.sort(Comparator.comparingInt(CutCandidate::priorityScore).reversed()
                .thenComparing(Comparator.comparingLong(CutCandidate::suggestedSavingCents).reversed()));
        if (richCuts.size() > 12) richCuts = richCuts.subList(0, 12);

        long extraPotential = richCuts.stream().mapToLong(CutCandidate::suggestedSavingCents).sum();
        long monthlyExtra = "cycle".equals(effScope)
                ? ("quincenal".equals(activeCycle.cycleType()) ? extraPotential * 2L
                    : ("catorcenal".equals(activeCycle.cycleType()) ? Math.round(extraPotential * (30.0 / 14.0)) : extraPotential))
                : extraPotential;
        long projectedWithCuts = realMetrics.realisticMonthlyProjectionCents() + monthlyExtra;

        int remDays = activeCycle.remainingDays(target);
        String timingAdvice = remDays <= 3
                ? "¡Buen momento! Faltan " + remDays + " días para cerrar tu " + activeCycle.cycleType() + " — ideal para analizar tus gastos."
                : "Puedes ejecutar este análisis cuando quieras · Recomendado al cierre de tu quincena o fin de mes (faltan " + remDays + "d).";

        List<String> tips = new ArrayList<>();
        if (expensesOnly.isEmpty()) {
            tips.add("Aún no tienes gastos registrados en este periodo. Registra tus compras del día a día para generar recomendaciones.");
        } else {
            if (baseRep.antExpensesCents() > 0) {
                tips.add("Tus gastos hormiga suman " + com.bovedalocal.model.Money.formatUsd(baseRep.antExpensesCents())
                        + ". Recortarlos a la mitad libera +" + com.bovedalocal.model.Money.formatUsd(baseRep.antExpensesCents() / 2L) + ".");
            }
            if (!richCuts.isEmpty()) {
                CutCandidate top = richCuts.get(0);
                tips.add("Mayor oportunidad de ahorro: «" + top.productName() + "» (" + top.category() + ") — podrías rescatar +"
                        + com.bovedalocal.model.Money.formatUsd(top.suggestedSavingCents()) + ".");
            }
            if (realMetrics.realisticMonthlyProjectionCents() > 0) {
                tips.add("Hoy estás ahorrando aprox. " + com.bovedalocal.model.Money.formatUsd(realMetrics.realisticMonthlyProjectionCents())
                        + "/mes en Metas. Con estos recortes podrías subir a " + com.bovedalocal.model.Money.formatUsd(projectedWithCuts) + "/mes.");
            } else {
                tips.add("Aún no has depositado ahorro en Metas este mes. Recortando estos rubros podrías empezar ahorrando +"
                        + com.bovedalocal.model.Money.formatUsd(monthlyExtra) + "/mes.");
            }
        }

        return new SavingsDiagnosis(
                effScope, label, start.toString(), end.toString(),
                incomeCents, baseRep.totalExpensesCents(), baseRep.antExpensesCents(),
                realSavedPeriod, realMetrics.realisticMonthlyProjectionCents(),
                extraPotential, projectedWithCuts, timingAdvice,
                baseRep.categoryBreakdown(), baseRep.top3OverBudget(), richCuts, tips
        );
    }
}
