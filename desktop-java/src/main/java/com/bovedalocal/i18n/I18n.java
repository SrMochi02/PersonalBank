package com.bovedalocal.i18n;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Motor de internacionalización (i18n) ligero y 100% offline para PersonalBank (Java 21).
 * Soporta Español ("es") e Inglés ("en") — extensible agregando nuevos archivos messages_XX.properties.
 * Mantiene los valores canónicos de SQLite intactos para no romper categorías ni Sync LAN.
 */
public final class I18n {
    private static volatile String activeLang = detectSystemLang();
    private static volatile Path langConfigFile = null;
    private static final Map<String, Properties> BUNDLES = new HashMap<>();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

    private static final Map<String, String> CAT_EN = new LinkedHashMap<>();
    private static final Map<String, String> CAT_EN_TO_CANON = new HashMap<>();

    static {
        CAT_EN.put("Alimentación", "Food & Dining");
        CAT_EN.put("Supermercado", "Groceries");
        CAT_EN.put("Transporte", "Transport");
        CAT_EN.put("Vivienda", "Housing");
        CAT_EN.put("Servicios", "Utilities");
        CAT_EN.put("Salud", "Health");
        CAT_EN.put("Café y Snacks", "Coffee & Snacks");
        CAT_EN.put("Entretenimiento", "Entertainment");
        CAT_EN.put("Educación", "Education");
        CAT_EN.put("Ropa", "Clothing");
        CAT_EN.put("Deudas", "Debt");
        CAT_EN.put("Ahorro", "Savings");
        CAT_EN.put("Otros", "Other");
        CAT_EN.put("Transferencia", "Transfer");
        CAT_EN.put("Ingresos", "Income");
        CAT_EN.put("Bono / Ingreso Extra", "Bonus / Extra Income");

        for (var e : CAT_EN.entrySet()) {
            CAT_EN_TO_CANON.put(e.getValue().toLowerCase(Locale.ROOT), e.getKey());
        }
        loadBundle("es");
        loadBundle("en");
    }

    private I18n() {}

    private static String detectSystemLang() {
        String sys = Locale.getDefault().getLanguage();
        return "es".equalsIgnoreCase(sys) ? "es" : "en";
    }

    private static void loadBundle(String lang) {
        Properties props = new Properties();
        try (InputStream is = I18n.class.getResourceAsStream("/i18n/messages_" + lang + ".properties")) {
            if (is != null) {
                try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    props.load(reader);
                }
            }
        } catch (Exception ignored) {}
        BUNDLES.put(lang, props);
    }

    public static void init(Path dataDir) {
        if (dataDir == null) return;
        langConfigFile = dataDir.resolve("ui_lang.txt");
        try {
            if (Files.exists(langConfigFile)) {
                String saved = Files.readString(langConfigFile, StandardCharsets.UTF_8).trim().toLowerCase(Locale.ROOT);
                if ("es".equals(saved) || "en".equals(saved)) {
                    activeLang = saved;
                }
            }
        } catch (Exception ignored) {}
    }

    public static String getLang() {
        return activeLang;
    }

    public static boolean isEnglish() {
        return "en".equals(activeLang);
    }

    public static void setLang(String lang) {
        String clean = "en".equalsIgnoreCase(lang) ? "en" : "es";
        if (clean.equals(activeLang)) return;
        activeLang = clean;
        if (langConfigFile != null) {
            try {
                if (langConfigFile.getParent() != null) Files.createDirectories(langConfigFile.getParent());
                Files.writeString(langConfigFile, clean, StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
        }
        for (Runnable r : LISTENERS) {
            try { r.run(); } catch (Exception ignored) {}
        }
    }

    public static void addLanguageListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    public static String t(String key) {
        Properties active = BUNDLES.get(activeLang);
        if (active != null && active.containsKey(key)) {
            return active.getProperty(key);
        }
        Properties fallback = BUNDLES.get("es");
        if (fallback != null && fallback.containsKey(key)) {
            return fallback.getProperty(key);
        }
        return key;
    }

    public static String tf(String key, Object... args) {
        try {
            return String.format(isEnglish() ? Locale.US : Locale.forLanguageTag("es"), t(key), args);
        } catch (Exception e) {
            return t(key);
        }
    }

    /** Traduce una categoría canónica para mostrar en pantalla sin alterar su valor en SQLite. */
    public static String categoryLabel(String canonical) {
        if (canonical == null || canonical.isBlank()) return isEnglish() ? "Other" : "Otros";
        if (!isEnglish()) return canonical;
        return CAT_EN.getOrDefault(canonical, canonical);
    }

    /** Convierte una etiqueta de categoría traducida de vuelta a su valor canónico en SQLite. */
    public static String categoryToCanonical(String label) {
        if (label == null || label.isBlank()) return "Otros";
        String trimmed = label.trim();
        String canon = CAT_EN_TO_CANON.get(trimmed.toLowerCase(Locale.ROOT));
        return canon != null ? canon : trimmed;
    }

    public static String[] localizedCategories(String[] canonicalDefaults) {
        String[] out = new String[canonicalDefaults.length];
        for (int i = 0; i < canonicalDefaults.length; i++) {
            out[i] = categoryLabel(canonicalDefaults[i]);
        }
        return out;
    }

    public static String txTypeLabel(String code) {
        if (code == null) return "";
        return switch (code.toLowerCase(Locale.ROOT)) {
            case "expense" -> t("tx.expense");
            case "income" -> t("tx.income");
            case "bonus" -> t("tx.bonus");
            case "transfer" -> t("tx.transfer");
            default -> code;
        };
    }

    public static String accountTypeLabel(String code) {
        if (code == null) return "";
        return switch (code.toLowerCase(Locale.ROOT)) {
            case "cash" -> t("acc.cash");
            case "debit" -> t("acc.debit");
            case "credit" -> t("acc.credit");
            case "savings" -> t("acc.savings");
            default -> code;
        };
    }

    public static String accountNameLabel(String rawName) {
        if (rawName == null) return "";
        if (!isEnglish()) return rawName;
        return switch (rawName) {
            case "Efectivo" -> "Cash";
            case "Débito Principal" -> "Main Debit";
            case "Tarjeta de Crédito" -> "Credit Card";
            case "Ahorros" -> "Savings";
            default -> rawName;
        };
    }

    public static String cycleTypeLabel(String code) {
        if (code == null) return "";
        return switch (code.toLowerCase(Locale.ROOT)) {
            case "mensual" -> t("cycle.monthly");
            case "quincenal" -> t("cycle.semimonthly");
            case "catorcenal" -> t("cycle.biweekly");
            default -> code;
        };
    }
}
