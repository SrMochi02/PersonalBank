package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import java.sql.*;
import java.util.*;

/**
 * Módulo manual de Productos (CRUD: crear, editar, borrar) + Comparador de Canasta Local + CSV (sin scraping).
 */
public final class CatalogService {
    private final Database db;
    private final String deviceId;

    public CatalogService(Database db, String deviceId) {
        this.db = db;
        this.deviceId = deviceId;
    }

    public ProductRecord createProduct(
            String name,
            long priceCents,
            String description,
            String storeName,
            String unitLabel,
            String capturedAt,
            String source
    ) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("El nombre del producto es obligatorio");
        if (priceCents < 0) throw new IllegalArgumentException("El precio no puede ser negativo");

        String id = Ids.uuidV7();
        String cleanName = name.trim();
        String cleanStore = (storeName == null || storeName.isBlank()) ? "Otro" : storeName.trim();
        String cleanUnit = (unitLabel == null || unitLabel.isBlank()) ? "unidad" : unitLabel.trim();
        String cleanDesc = description == null ? "" : description.trim();
        String cleanCap = (capturedAt == null || capturedAt.isBlank()) ? Ids.todayIso() : capturedAt.trim();
        String cleanSrc = List.of("manual", "csv", "ledger").contains(source) ? source : "manual";
        String ts = Ids.nowIso();
        String hlc = Ids.nextHlc(deviceId);

        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO products (id,name,normalized_name,price_cents,description,store_name,unit_label,captured_at,source,created_at,updated_hlc,device_id,deleted_at) " +
                             "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,NULL)")) {
            ps.setString(1, id);
            ps.setString(2, cleanName);
            ps.setString(3, Ids.normalizeProductName(cleanName));
            ps.setLong(4, priceCents);
            ps.setString(5, cleanDesc);
            ps.setString(6, cleanStore);
            ps.setString(7, cleanUnit);
            ps.setString(8, cleanCap);
            ps.setString(9, cleanSrc);
            ps.setString(10, ts);
            ps.setString(11, hlc);
            ps.setString(12, deviceId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error creando producto", e);
        }
        return getProduct(id);
    }

    public ProductRecord getProduct(String id) {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM products WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Producto no encontrado");
                return mapProduct(rs);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error consultando producto", e);
        }
    }

    public ProductRecord updateProduct(
            String id,
            String name,
            Long priceCents,
            String description,
            String storeName,
            String unitLabel,
            String capturedAt
    ) {
        ProductRecord cur = getProduct(id);
        String newName = (name != null && !name.isBlank()) ? name.trim() : cur.name();
        long newPrice = priceCents != null ? priceCents : cur.priceCents();
        if (newPrice < 0) throw new IllegalArgumentException("El precio no puede ser negativo");
        String newDesc = description != null ? description.trim() : cur.description();
        String newStore = (storeName != null && !storeName.isBlank()) ? storeName.trim() : cur.storeName();
        String newUnit = (unitLabel != null && !unitLabel.isBlank()) ? unitLabel.trim() : cur.unitLabel();
        String newCap = (capturedAt != null && !capturedAt.isBlank()) ? capturedAt.trim() : cur.capturedAt();

        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE products SET name=?, normalized_name=?, price_cents=?, description=?, store_name=?, unit_label=?, captured_at=?, updated_hlc=?, device_id=? WHERE id=?")) {
            ps.setString(1, newName);
            ps.setString(2, Ids.normalizeProductName(newName));
            ps.setLong(3, newPrice);
            ps.setString(4, newDesc);
            ps.setString(5, newStore);
            ps.setString(6, newUnit);
            ps.setString(7, newCap);
            ps.setString(8, Ids.nextHlc(deviceId));
            ps.setString(9, deviceId);
            ps.setString(10, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Error actualizando producto", e);
        }
        return getProduct(id);
    }

    public void deleteProduct(String id) {
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE products SET deleted_at=?, updated_hlc=?, device_id=? WHERE id=? AND deleted_at IS NULL")) {
            ps.setString(1, Ids.nowIso());
            ps.setString(2, Ids.nextHlc(deviceId));
            ps.setString(3, deviceId);
            ps.setString(4, id);
            int updated = ps.executeUpdate();
            if (updated == 0) throw new IllegalArgumentException("Producto no encontrado");
        } catch (SQLException e) {
            throw new RuntimeException("Error eliminando producto", e);
        }
    }

    public List<ProductRecord> listProducts(String search, String storeFilter) {
        List<String> clauses = new ArrayList<>();
        clauses.add("deleted_at IS NULL");
        List<String> params = new ArrayList<>();

        if (search != null && !search.isBlank()) {
            String norm = "%" + Ids.normalizeProductName(search) + "%";
            String raw = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            clauses.add("(normalized_name LIKE ? OR LOWER(description) LIKE ? OR LOWER(name) LIKE ?)");
            params.add(norm);
            params.add(raw);
            params.add(raw);
        }
        if (storeFilter != null && !storeFilter.isBlank() && !"Todas".equalsIgnoreCase(storeFilter)) {
            clauses.add("store_name = ?");
            params.add(storeFilter.trim());
        }

        String sql = "SELECT * FROM products WHERE " + String.join(" AND ", clauses) +
                " ORDER BY name ASC, price_cents ASC, captured_at DESC";
        List<ProductRecord> out = new ArrayList<>();
        try (Connection conn = db.open(); PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) ps.setString(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(mapProduct(rs));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error listando productos", e);
        }
        return out;
    }

    public List<BasketComparison> compareBasket(String search) {
        List<ProductRecord> list = listProducts(search, null);
        Map<String, List<ProductRecord>> grouped = new LinkedHashMap<>();
        for (ProductRecord p : list) {
            grouped.computeIfAbsent(p.normalizedName(), k -> new ArrayList<>()).add(p);
        }

        List<BasketComparison> out = new ArrayList<>();
        for (var entry : grouped.entrySet()) {
            Map<String, ProductRecord> latestByStore = new LinkedHashMap<>();
            for (ProductRecord p : entry.getValue()) {
                ProductRecord prev = latestByStore.get(p.storeName());
                if (prev == null || (p.capturedAt() + "|" + p.updatedHlc()).compareTo(prev.capturedAt() + "|" + prev.updatedHlc()) > 0) {
                    latestByStore.put(p.storeName(), p);
                }
            }
            List<ProductRecord> sorted = new ArrayList<>(latestByStore.values());
            sorted.sort(Comparator.comparingLong(ProductRecord::priceCents));

            ProductRecord cheapest = sorted.get(0);
            ProductRecord highest = sorted.get(sorted.size() - 1);
            long diff = highest.priceCents() - cheapest.priceCents();
            double pct = (highest.priceCents() > 0 && sorted.size() > 1)
                    ? Math.round((diff * 1000.0) / highest.priceCents()) / 10.0 : 0.0;

            List<StoreOffer> offers = sorted.stream()
                    .map(o -> new StoreOffer(
                            o.id(), o.storeName(), o.priceCents(), o.description(),
                            o.unitLabel(), o.capturedAt(), o.priceCents() == cheapest.priceCents()))
                    .toList();

            out.add(new BasketComparison(
                    entry.getKey(), cheapest.name(), cheapest.unitLabel(),
                    sorted.size(), cheapest.storeName(), cheapest.priceCents(),
                    highest.storeName(), highest.priceCents(), diff, pct, offers
            ));
        }
        out.sort(Comparator.comparingInt(BasketComparison::storesCompared).reversed()
                .thenComparing(Comparator.comparingLong(BasketComparison::savingsCents).reversed())
                .thenComparing(BasketComparison::productName));
        return out;
    }

    public String exportCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("nombre,precio_usd,descripcion,cadena,unidad,fecha_captura\n");
        for (ProductRecord p : listProducts("", null)) {
            sb.append(csvEscape(p.name())).append(',')
                    .append(Money.formatPlainUsd(p.priceCents())).append(',')
                    .append(csvEscape(p.description())).append(',')
                    .append(csvEscape(p.storeName())).append(',')
                    .append(csvEscape(p.unitLabel())).append(',')
                    .append(csvEscape(p.capturedAt())).append('\n');
        }
        return sb.toString();
    }

    public int importCsv(String csvText) {
        if (csvText == null || csvText.isBlank()) return 0;
        String[] lines = csvText.trim().split("\\r?\\n");
        if (lines.length < 2) return 0;
        List<String> headers = parseCsvLine(lines[0]).stream().map(s -> s.toLowerCase(Locale.ROOT).trim()).toList();
        int count = 0;
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isBlank()) continue;
            List<String> vals = parseCsvLine(lines[i]);
            Map<String, String> row = new HashMap<>();
            for (int c = 0; c < headers.size() && c < vals.size(); c++) {
                row.put(headers.get(c), vals.get(c).trim());
            }
            String name = firstNonBlank(row, "nombre", "name", "producto");
            String price = firstNonBlank(row, "precio_usd", "precio", "price");
            if (name.isBlank() || price.isBlank()) continue;
            createProduct(
                    name,
                    Money.parseUsdToCents(price),
                    firstNonBlank(row, "descripcion", "description"),
                    firstNonBlank(row, "cadena", "store", "supermercado").isBlank() ? "Otro" : firstNonBlank(row, "cadena", "store", "supermercado"),
                    firstNonBlank(row, "unidad", "unit").isBlank() ? "unidad" : firstNonBlank(row, "unidad", "unit"),
                    firstNonBlank(row, "fecha_captura", "captured_at"),
                    "csv"
            );
            count++;
        }
        return count;
    }

    private static String firstNonBlank(Map<String, String> row, String... keys) {
        for (String k : keys) {
            String v = row.get(k);
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    private static String csvEscape(String s) {
        String val = s == null ? "" : s;
        return "\"" + val.replace("\"", "\"\"") + "\"";
    }

    private static List<String> parseCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                cells.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(ch);
            }
        }
        cells.add(cur.toString());
        return cells;
    }

    private ProductRecord mapProduct(ResultSet rs) throws SQLException {
        return new ProductRecord(
                rs.getString("id"), rs.getString("name"), rs.getString("normalized_name"),
                rs.getLong("price_cents"), rs.getString("description"), rs.getString("store_name"),
                rs.getString("unit_label"), rs.getString("captured_at"), rs.getString("source"),
                rs.getString("updated_hlc")
        );
    }
}
