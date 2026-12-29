package com.bovedalocal.model;

import java.util.List;

/**
 * Registros inmutables (Java 21 records) del dominio financiero BóvedaLocal.
 */
public final class Models {
    private Models() {}

    public static final String DEFAULT_PROFILE_ID = "01900000-0000-7000-8000-000000000001";
    public static final String ACC_CASH_ID = "01900000-0000-7000-8000-000000000010";
    public static final String ACC_DEBIT_ID = "01900000-0000-7000-8000-000000000011";
    public static final String ACC_CREDIT_ID = "01900000-0000-7000-8000-000000000012";
    public static final String ACC_SAVINGS_ID = "01900000-0000-7000-8000-000000000013";

    public static final String[] SUPPORTED_STORES = {
            "Super Selectos", "Walmart", "Despensa Familiar", "Don Juan", "Otro"
    };

    public static final String[] DEFAULT_CATEGORIES = {
            "Alimentación", "Supermercado", "Transporte", "Vivienda", "Servicios",
            "Salud", "Café y Snacks", "Entretenimiento", "Educación", "Ropa",
            "Deudas", "Ahorro", "Otros"
    };

    public record DeviceConfig(
            String deviceId,
            String deviceName,
            String pairingToken,
            int port
    ) {}

    public record Profile(
            String id,
            String name,
            String currency,
            String cycleType,
            int cutoffDay,
            String anchorDate,
            boolean onboardingCompleted,
            long currentSalaryCents,
            long monthlySalaryCents,
            long firstHalfSalaryCents,
            String fullName,
            String birthDate,
            int age
    ) {
        public Profile(
                String id, String name, String currency, String cycleType, int cutoffDay,
                String anchorDate, boolean onboardingCompleted, long currentSalaryCents,
                long monthlySalaryCents, long firstHalfSalaryCents
        ) {
            this(id, name, currency, cycleType, cutoffDay, anchorDate, onboardingCompleted,
                    currentSalaryCents, monthlySalaryCents, firstHalfSalaryCents, "", "", 0);
        }

        public String displayName() {
            return (fullName != null && !fullName.isBlank()) ? fullName : name;
        }

        public long secondHalfSalaryCents() {
            if (monthlySalaryCents <= 0) return currentSalaryCents;
            long q1 = firstHalfSalaryCents > 0 ? firstHalfSalaryCents : (monthlySalaryCents / 2L);
            return Math.max(0L, monthlySalaryCents - q1);
        }
    }

    public record SalaryRecord(
            String id,
            long amountCents,
            String effectiveFrom,
            String note,
            String createdAt
    ) {}

    public record AccountBalance(
            String id,
            String name,
            String accountType,
            long openingBalanceCents,
            long balanceCents,
            long debtCents,
            long creditLimitCents,
            long availableCreditCents,
            double utilizationPct,
            boolean isDefault
    ) {}

    public record BalancesSummary(
            long cashCents,
            long debitCents,
            long liquidAvailableCents,
            long savingsCents,
            long creditDebtCents,
            long creditLimitCents,
            long creditAvailableCents,
            long netWorthCents,
            List<AccountBalance> accounts
    ) {}

    public record TxItem(
            String id,
            String transactionId,
            String productName,
            double quantity,
            long unitPriceCents,
            long subtotalCents,
            String category,
            String subcategory,
            boolean isAntExpense,
            String storeName,
            String productId
    ) {}

    public record TransactionRecord(
            String id,
            String txType,
            String accountId,
            String accountName,
            String accountType,
            String targetAccountId,
            String targetAccountName,
            long totalCents,
            String category,
            String subcategory,
            String description,
            String occurredAt,
            boolean isAntExpense,
            String auditNote,
            List<TxItem> items
    ) {}

    public record CategoryBudget(
            String id,
            String category,
            long limitCents,
            String periodType
    ) {}

    public record BonusEvent(
            String id,
            String description,
            long amountCents,
            String occurredAt,
            String accountName,
            String auditNote
    ) {}

    public record CycleSummary(
            PayCycle cycle,
            int elapsedDays,
            int remainingDays,
            long baseSalaryCents,
            long bonusesCents,
            long otherIncomeCents,
            long totalIncomeCents,
            long totalExpensesCents,
            long liquidExpensesCents,
            long creditExpensesCents,
            long antExpensesCents,
            int antCount,
            double antSharePct,
            long availableInCycleCents,
            long projectedCycleSpendCents,
            long projectedNetSavingsCents,
            double savingsCapacityPct,
            long dailyBurnCents,
            long dailySafeSpendCents,
            List<BonusEvent> bonusEvents,
            long expectedSalaryCents,
            boolean hasPaycheckInCycle
    ) {}

    public record QuickView(
            String label,
            String startDate,
            String endDate,
            int expenseCount,
            long expensesCents,
            long incomeCents,
            long antExpensesCents,
            long creditExpensesCents
    ) {}

    public record QuickViews(
            QuickView day,
            QuickView week,
            QuickView month
    ) {}

    public record CategoryStatus(
            String category,
            long spentCents,
            long antCents,
            int itemCount,
            Long thresholdCents,
            String thresholdSource,
            boolean exceeded,
            long excessCents,
            double excessPct
    ) {}

    public record CutCandidate(
            String productName,
            String category,
            int occurrences,
            long totalCents,
            boolean isAntExpense,
            int priorityScore,
            String reason,
            long suggestedSavingCents
    ) {}

    public record PeriodReport(
            String period,
            String startDate,
            String endDate,
            long totalIncomeCents,
            long totalExpensesCents,
            long antExpensesCents,
            long netSavingsActualCents,
            long projectedSpendCents,
            long projectedNetSavingsCents,
            double savingsRatePct,
            List<CategoryStatus> categoryBreakdown,
            List<CategoryStatus> exceededCategories,
            List<CategoryStatus> top3OverBudget,
            List<CutCandidate> cutCandidates
    ) {}

    public record RealSavingsMetrics(
            long realSavedCycleCents,
            long realSavedMonthCents,
            long realisticMonthlyProjectionCents
    ) {}

    public record SavingsDiagnosis(
            String scope,
            String periodLabel,
            String startDate,
            String endDate,
            long incomeCents,
            long spentCents,
            long antCents,
            long realSavedPeriodCents,
            long realisticMonthlySavingsCents,
            long extraSavingsPotentialCents,
            long projectedMonthlyWithCutsCents,
            String timingAdvice,
            List<CategoryStatus> categoryBreakdown,
            List<CategoryStatus> top3OverBudget,
            List<CutCandidate> cutCandidates,
            List<String> actionTips
    ) {}

    public record ProductRecord(
            String id,
            String name,
            String normalizedName,
            long priceCents,
            String description,
            String storeName,
            String unitLabel,
            String capturedAt,
            String source,
            String updatedHlc
    ) {}

    public record StoreOffer(
            String productId,
            String storeName,
            long priceCents,
            String description,
            String unitLabel,
            String capturedAt,
            boolean cheapest
    ) {}

    public record BasketComparison(
            String normalizedName,
            String productName,
            String unitLabel,
            int storesCompared,
            String cheapestStore,
            long cheapestPriceCents,
            String highestStore,
            long highestPriceCents,
            long savingsCents,
            double savingsPct,
            List<StoreOffer> offers
    ) {}

    public record SavingsGoal(
            String id,
            String potId,
            String name,
            long targetCents,
            long allocatedCents,
            long effectiveSavedCents,
            String note,
            double progressPct
    ) {
        public long remainingCents() {
            return Math.max(0L, targetCents - effectiveSavedCents);
        }

        public boolean isDedicated() {
            return allocatedCents > 0L;
        }
    }

    public record SavingsPot(
            String id,
            String name,
            String locationNote,
            long openingBalanceCents,
            long targetCents,
            long currentBalanceCents,
            long depositedThisMonthCents,
            double progressPct,
            long allocatedToGoalsCents,
            long unassignedCents,
            List<SavingsGoal> goals
    ) {}

    public record SavingsMovement(
            String id,
            String potId,
            String potName,
            String goalId,
            String goalName,
            String moveType,
            long amountCents,
            String note,
            String sourceAccountId,
            String sourceAccountName,
            String occurredAt
    ) {}

    public record VaultSummary(
            long totalSavedCents,
            long savedThisMonthCents,
            long totalTargetCents,
            List<SavingsPot> pots,
            List<SavingsMovement> recentMovements
    ) {}

    public record SyncPeer(
            String peerDeviceId,
            String peerName,
            String lastSyncAt,
            String lastRemoteHlc,
            String lastLocalHlc,
            int syncCount
    ) {}

    public record ConflictRecord(
            String id,
            String tableName,
            String recordId,
            String localDeviceId,
            String remoteDeviceId,
            String localHlc,
            String remoteHlc,
            String winner,
            String localPayloadJson,
            String remotePayloadJson,
            boolean resolved,
            String createdAt
    ) {}
}
