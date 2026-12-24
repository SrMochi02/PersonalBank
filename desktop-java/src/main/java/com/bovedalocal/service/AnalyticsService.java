package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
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
}
