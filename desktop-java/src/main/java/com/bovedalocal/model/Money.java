package com.bovedalocal.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Currency;
import java.util.Locale;
import java.util.Map;

/**
 * Aritmética monetaria bancaria estricta en centavos (long) usando BigDecimal.
 * Soporta todas las monedas ISO 4217 del mundo con formato dinámico según la moneda base del perfil.
 */
public final class Money {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final DecimalFormatSymbols US_SYMBOLS = DecimalFormatSymbols.getInstance(Locale.US);

    private static final Map<String, String> FRIENDLY_SYMBOLS = Map.ofEntries(
            Map.entry("USD", "$"),
            Map.entry("EUR", "€"),
            Map.entry("GBP", "£"),
            Map.entry("JPY", "¥"),
            Map.entry("CNY", "¥"),
            Map.entry("MXN", "MX$"),
            Map.entry("CAD", "CA$"),
            Map.entry("GTQ", "Q"),
            Map.entry("HNL", "L"),
            Map.entry("NIO", "C$"),
            Map.entry("CRC", "₡"),
            Map.entry("COP", "COP$"),
            Map.entry("PEN", "S/"),
            Map.entry("BRL", "R$"),
            Map.entry("ARS", "AR$"),
            Map.entry("CLP", "CL$"),
            Map.entry("DOP", "RD$"),
            Map.entry("PAB", "B/."),
            Map.entry("CHF", "CHF ")
    );

    private static volatile String activeCurrencyCode = "USD";
    private static volatile String activeSymbol = "$";

    private Money() {}

    public static void setActiveCurrency(String isoCode) {
        if (isoCode == null || isoCode.isBlank()) {
            activeCurrencyCode = "USD";
            activeSymbol = "$";
            return;
        }
        String code = isoCode.trim().toUpperCase(Locale.ROOT);
        activeCurrencyCode = code;
        activeSymbol = resolveSymbol(code);
    }

    public static String getActiveCurrencyCode() {
        return activeCurrencyCode;
    }

    public static String getActiveSymbol() {
        return activeSymbol;
    }

    public static String resolveSymbol(String isoCode) {
        if (isoCode == null || isoCode.isBlank()) return "$";
        String code = isoCode.trim().toUpperCase(Locale.ROOT);
        if (FRIENDLY_SYMBOLS.containsKey(code)) return FRIENDLY_SYMBOLS.get(code);
        try {
            String sym = Currency.getInstance(code).getSymbol(Locale.US);
            return (sym == null || sym.isBlank() || sym.equals(code)) ? (code + " ") : sym;
        } catch (Exception e) {
            return code + " ";
        }
    }

    public static long parseUsdToCents(String raw) {
        if (raw == null || raw.isBlank()) return 0L;
        String cleaned = raw.trim().replaceAll("[^0-9.\\-]", "");
        if (cleaned.isEmpty() || "-".equals(cleaned) || ".".equals(cleaned)) return 0L;
        BigDecimal bd = new BigDecimal(cleaned);
        return bd.multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public static long usdToCents(double amount) {
        return BigDecimal.valueOf(amount).multiply(HUNDRED).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    public static double centsToUsd(long cents) {
        return BigDecimal.valueOf(cents).divide(HUNDRED, 2, RoundingMode.HALF_UP).doubleValue();
    }

    public static String formatUsd(long cents) {
        return format(cents, activeSymbol);
    }

    public static String formatWithCode(long cents, String isoCode) {
        return format(cents, resolveSymbol(isoCode));
    }

    public static String format(long cents, String symbol) {
        boolean neg = cents < 0;
        long abs = Math.abs(cents);
        DecimalFormat df = new DecimalFormat("#,##0.00", US_SYMBOLS);
        BigDecimal val = BigDecimal.valueOf(abs).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        return (neg ? "-" : "") + symbol + df.format(val);
    }

    public static String formatPlainUsd(long cents) {
        BigDecimal val = BigDecimal.valueOf(cents).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        return val.toPlainString();
    }
}
