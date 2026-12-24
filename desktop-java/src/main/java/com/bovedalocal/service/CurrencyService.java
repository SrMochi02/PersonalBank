package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Money;
import com.bovedalocal.net.JsonCodec;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.*;
import java.time.Duration;
import java.util.*;

/**
 * Servicio multimoneda (160+ monedas ISO 4217 disponibles offline) + actualización de tasas vía API pública con caché SQLite.
 */
public final class CurrencyService {
    private static final String PRIMARY_API = "https://open.er-api.com/v6/latest/USD";
    private static final String FALLBACK_API = "https://api.exchangerate-api.com/v4/latest/USD";

    private static final List<String> PRIORITY_CODES = List.of(
            "USD", "EUR", "MXN", "GTQ", "HNL", "NIO", "CRC", "PAB",
            "COP", "PEN", "CLP", "ARS", "BRL", "DOP", "CAD", "GBP", "CHF", "JPY", "CNY"
    );

    // Semilla offline básica (se actualiza con tasas reales al presionar "Actualizar Tasas API")
    private static final Map<String, Double> OFFLINE_SEED_RATES = Map.ofEntries(
            Map.entry("USD", 1.0),
            Map.entry("EUR", 0.92),
            Map.entry("GBP", 0.79),
            Map.entry("MXN", 19.80),
            Map.entry("GTQ", 7.72),
            Map.entry("HNL", 25.10),
            Map.entry("NIO", 36.80),
            Map.entry("CRC", 510.0),
            Map.entry("PAB", 1.0),
            Map.entry("COP", 4350.0),
            Map.entry("PEN", 3.75),
            Map.entry("CLP", 955.0),
            Map.entry("ARS", 1020.0),
            Map.entry("BRL", 5.85),
            Map.entry("DOP", 60.20),
            Map.entry("CAD", 1.40),
            Map.entry("CHF", 0.88),
            Map.entry("JPY", 154.0),
            Map.entry("CNY", 7.25)
    );

    public record CurrencyOption(String code, String displayName, String symbol) {
        @Override public String toString() {
            return code + " (" + symbol.trim() + ") — " + displayName;
        }
    }

    public record SyncRatesResult(int count, String source, String updatedAt) {}

    private final Database db;

    public CurrencyService(Database db) {
        this.db = db;
        seedRatesIfEmpty();
    }

    /** Devuelve todas las monedas ISO 4217 del mundo (160+) disponibles 100% offline. */
    public List<CurrencyOption> listAllWorldCurrencies() {
        Locale es = Locale.forLanguageTag("es");
        Map<String, CurrencyOption> byCode = new TreeMap<>();

        for (Currency c : Currency.getAvailableCurrencies()) {
            String code = c.getCurrencyCode();
            if (code == null || code.length() != 3) continue;
            // Excluir códigos metálicos/prueba ISO (XAU, XTS, XXX, etc.)
            if (code.startsWith("X") && !code.equals("XCD") && !code.equals("XOF") && !code.equals("XAF") && !code.equals("XPF")) {
                continue;
            }
            String name = c.getDisplayName(es);
            if (name == null || name.isBlank()) name = code;
            name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
            byCode.put(code, new CurrencyOption(code, name, Money.resolveSymbol(code)));
        }

        // También incluir cualquier moneda recibida desde la API que esté en caché SQLite
        for (String code : getCachedRates().keySet()) {
            byCode.computeIfAbsent(code, k -> new CurrencyOption(k, k, Money.resolveSymbol(k)));
        }

        List<CurrencyOption> ordered = new ArrayList<>();
        for (String p : PRIORITY_CODES) {
            CurrencyOption opt = byCode.remove(p);
            if (opt != null) ordered.add(opt);
        }
        ordered.addAll(byCode.values());
        return ordered;
    }

    public CurrencyOption findOption(String code) {
        String target = (code == null || code.isBlank()) ? "USD" : code.trim().toUpperCase(Locale.ROOT);
        for (CurrencyOption o : listAllWorldCurrencies()) {
            if (o.code().equalsIgnoreCase(target)) return o;
        }
        return new CurrencyOption(target, target, Money.resolveSymbol(target));
    }

    /** Descarga tasas actualizadas de todas las monedas del mundo desde la API y las guarda en SQLite. */
    @SuppressWarnings("unchecked")
    public SyncRatesResult fetchAndCacheRatesFromApi() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
        Exception lastErr = null;
        for (String endpoint : List.of(PRIMARY_API, FALLBACK_API)) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(8))
                        .header("Accept", "application/json")
                        .GET().build();
                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() != 200) continue;

                Map<String, Object> root = JsonCodec.parseObject(resp.body());
                Object ratesObj = root.get("rates");
                if (!(ratesObj instanceof Map<?, ?> rawRates) || rawRates.isEmpty()) continue;

                String ts = Ids.nowIso();
                int saved = 0;
                try (Connection conn = db.open()) {
                    conn.setAutoCommit(false);
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO currency_rates (code, rate_from_usd, updated_at) VALUES (?,?,?) " +
                                    "ON CONFLICT(code) DO UPDATE SET rate_from_usd=excluded.rate_from_usd, updated_at=excluded.updated_at")) {
                        for (var e : ((Map<String, Object>) rawRates).entrySet()) {
                            String code = String.valueOf(e.getKey()).trim().toUpperCase(Locale.ROOT);
                            if (code.length() != 3 || !(e.getValue() instanceof Number n)) continue;
                            ps.setString(1, code);
                            ps.setDouble(2, n.doubleValue());
                            ps.setString(3, ts);
                            ps.addBatch();
                            saved++;
                        }
                        ps.executeBatch();
                        conn.commit();
                    } catch (Exception ex) {
                        conn.rollback();
                        throw ex;
                    }
                }
                return new SyncRatesResult(saved, endpoint, ts);
            } catch (Exception ex) {
                lastErr = ex;
            }
        }
        throw new RuntimeException("No se pudo conectar a la API de tasas (modo offline activo): "
                + (lastErr != null ? lastErr.getMessage() : "sin respuesta"));
    }

    public Map<String, Double> getCachedRates() {
        Map<String, Double> out = new TreeMap<>();
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement("SELECT code, rate_from_usd FROM currency_rates ORDER BY code ASC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.put(rs.getString("code"), rs.getDouble("rate_from_usd"));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error leyendo tasas de cambio", e);
        }
        return out;
    }

    public String getLastRatesUpdate() {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement("SELECT MAX(updated_at) AS u FROM currency_rates");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                String v = rs.getString("u");
                return v != null ? v : "Semilla offline";
            }
        } catch (SQLException ignored) {}
        return "Semilla offline";
    }

    public long convertCents(long amountCents, String fromCode, String toCode) {
        String f = fromCode.trim().toUpperCase(Locale.ROOT);
        String t = toCode.trim().toUpperCase(Locale.ROOT);
        if (f.equals(t)) return amountCents;
        Map<String, Double> rates = getCachedRates();
        Double rf = rates.get(f);
        Double rt = rates.get(t);
        if (rf == null || rt == null || rf <= 0) {
            throw new IllegalArgumentException("No hay tasa en caché para " + f + " → " + t + ". Presiona 'Actualizar Tasas API' con internet.");
        }
        double inUsd = amountCents / rf;
        return Math.round(inUsd * rt);
    }

    private void seedRatesIfEmpty() {
        try (Connection conn = db.open()) {
            int count = 0;
            try (PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) AS c FROM currency_rates");
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) count = rs.getInt("c");
            }
            if (count > 0) return;
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT OR IGNORE INTO currency_rates (code, rate_from_usd, updated_at) VALUES (?,?,?)")) {
                for (var e : OFFLINE_SEED_RATES.entrySet()) {
                    ps.setString(1, e.getKey());
                    ps.setDouble(2, e.getValue());
                    ps.setString(3, "Semilla offline");
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        } catch (SQLException ignored) {}
    }
}
