package com.bovedalocal.model;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Cálculo determinista de ciclos de pago: quincenal, catorcenal (14 días exactos) y mensual.
 */
public record PayCycle(
        String cycleType,
        LocalDate startDate,
        LocalDate endDate
) {
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public int totalDays() {
        return (int) ChronoUnit.DAYS.between(startDate, endDate) + 1;
    }

    public int elapsedDays(LocalDate ref) {
        if (ref.isBefore(startDate)) return 0;
        if (ref.isAfter(endDate)) return totalDays();
        return (int) ChronoUnit.DAYS.between(startDate, ref) + 1;
    }

    public int remainingDays(LocalDate ref) {
        if (ref.isBefore(startDate)) return totalDays();
        if (ref.isAfter(endDate)) return 0;
        return (int) ChronoUnit.DAYS.between(ref, endDate);
    }

    public String label() {
        return startDate.format(DMY) + " - " + endDate.format(DMY);
    }

    public static PayCycle compute(String cycleType, LocalDate refDate, int cutoffDay, LocalDate anchorDate) {
        LocalDate target = refDate != null ? refDate : LocalDate.now();
        String ctype = (cycleType == null || cycleType.isBlank()) ? "quincenal" : cycleType.trim().toLowerCase();

        if ("catorcenal".equals(ctype)) {
            LocalDate anchor = anchorDate != null ? anchorDate : target.withDayOfMonth(1);
            long diff = ChronoUnit.DAYS.between(anchor, target);
            long periodIdx = Math.floorDiv(diff, 14L);
            LocalDate start = anchor.plusDays(periodIdx * 14L);
            LocalDate end = start.plusDays(13L);
            return new PayCycle("catorcenal", start, end);
        }

        if ("mensual".equals(ctype)) {
            int cday = Math.max(1, Math.min(cutoffDay <= 0 ? 1 : cutoffDay, 28));
            if (cday == 1) {
                LocalDate start = target.withDayOfMonth(1);
                LocalDate end = target.withDayOfMonth(target.lengthOfMonth());
                return new PayCycle("mensual", start, end);
            }
            if (target.getDayOfMonth() >= cday) {
                LocalDate start = clampDay(target.getYear(), target.getMonthValue(), cday);
                YearMonth nextYm = YearMonth.of(target.getYear(), target.getMonthValue()).plusMonths(1);
                LocalDate nextStart = clampDay(nextYm.getYear(), nextYm.getMonthValue(), cday);
                return new PayCycle("mensual", start, nextStart.minusDays(1));
            } else {
                YearMonth prevYm = YearMonth.of(target.getYear(), target.getMonthValue()).minusMonths(1);
                LocalDate start = clampDay(prevYm.getYear(), prevYm.getMonthValue(), cday);
                LocalDate nextStart = clampDay(target.getYear(), target.getMonthValue(), cday);
                return new PayCycle("mensual", start, nextStart.minusDays(1));
            }
        }

        // Quincenal: [1..splitDay] y [splitDay+1..fin de mes], con soporte para inicio adelantado por anchorDate
        // (por ejemplo, cuando un bono o pago cae 1-3 días antes del 1 o del 16).
        int split = (cutoffDay >= 10 && cutoffDay <= 20) ? cutoffDay : 15;
        if (anchorDate != null && !target.isBefore(anchorDate)) {
            long daysFromAnchor = ChronoUnit.DAYS.between(anchorDate, target);
            int aDay = anchorDate.getDayOfMonth();
            boolean isCustomAnchor = aDay != 1 && aDay != (split + 1);
            if (isCustomAnchor && daysFromAnchor <= 17) {
                LocalDate customEnd;
                if (aDay <= split && aDay >= split - 4) {
                    // Bono/pago adelantado justo antes de la 2da quincena -> cierra al fin de ese mes
                    customEnd = anchorDate.withDayOfMonth(anchorDate.lengthOfMonth());
                } else if (aDay >= anchorDate.lengthOfMonth() - 4) {
                    // Bono/pago adelantado justo antes del día 1 -> cierra en el corte del mes siguiente
                    YearMonth nextYm = YearMonth.from(anchorDate).plusMonths(1);
                    customEnd = nextYm.atDay(Math.min(split, nextYm.lengthOfMonth()));
                } else {
                    customEnd = anchorDate.plusDays(14);
                }
                if (!target.isAfter(customEnd)) {
                    return new PayCycle("quincenal", anchorDate, customEnd);
                }
            }
        }
        if (target.getDayOfMonth() <= split) {
            return new PayCycle("quincenal", target.withDayOfMonth(1), target.withDayOfMonth(split));
        } else {
            return new PayCycle("quincenal", target.withDayOfMonth(split + 1), target.withDayOfMonth(target.lengthOfMonth()));
        }
    }

    private static LocalDate clampDay(int year, int month, int day) {
        int last = YearMonth.of(year, month).lengthOfMonth();
        return LocalDate.of(year, month, Math.max(1, Math.min(day, last)));
    }
}
