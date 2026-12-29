package com.bovedalocal.service;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import com.bovedalocal.net.JsonCodec;

import java.sql.*;
import java.util.*;

/**
 * Motor de sincronización LAN offline-first (UUIDv7 + HLC + Tombstones + Conflict Log).
 * Compatible 1:1 con el cliente móvil Flutter (sqflite) sobre HTTP JSON en Wi-Fi local.
 */
public final class SyncService {
    private static final Map<String, List<String>> TABLE_COLUMNS = new LinkedHashMap<>();
    private static final Set<String> META_COLS = Set.of("updated_hlc", "device_id");

    static {
        TABLE_COLUMNS.put("profile", List.of(
                "id", "name", "currency", "cycle_type", "cutoff_day", "anchor_date",
                "onboarding_completed", "monthly_salary_cents", "first_half_salary_cents",
                "full_name", "birth_date", "age",
                "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("accounts", List.of(
                "id", "name", "account_type", "opening_balance_cents", "credit_limit_cents",
                "is_default", "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("salary_history", List.of(
                "id", "amount_cents", "effective_from", "note",
                "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("transactions", List.of(
                "id", "tx_type", "account_id", "target_account_id", "total_cents",
                "category", "subcategory", "description", "occurred_at",
                "is_ant_expense", "audit_note", "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("transaction_items", List.of(
                "id", "transaction_id", "product_name", "quantity", "unit_price_cents",
                "subtotal_cents", "category", "subcategory", "is_ant_expense",
                "store_name", "product_id", "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("category_budgets", List.of(
                "id", "category", "limit_cents", "period_type",
                "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("products", List.of(
                "id", "name", "normalized_name", "price_cents", "description",
                "store_name", "unit_label", "captured_at", "source",
                "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("savings_pots", List.of(
                "id", "name", "location_note", "opening_balance_cents", "target_cents",
                "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("savings_goals", List.of(
                "id", "pot_id", "name", "target_cents", "allocated_cents", "note",
                "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("savings_movements", List.of(
                "id", "pot_id", "goal_id", "move_type", "amount_cents", "note", "source_account_id",
                "occurred_at", "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
        TABLE_COLUMNS.put("quick_expenses", List.of(
                "id", "name", "amount_cents", "category", "account_id", "is_ant_expense",
                "frequency", "created_at", "updated_hlc", "device_id", "deleted_at"
        ));
    }

    private final Database db;
    private final String deviceId;
    private final String deviceName;

    public SyncService(Database db, String deviceId, String deviceName) {
        this.db = db;
        this.deviceId = deviceId;
        this.deviceName = deviceName;
    }

    public String getDeviceId() { return deviceId; }
    public String getDeviceName() { return deviceName; }

    public String getMaxHlc() {
        try (Connection conn = db.open()) {
            return getMaxHlc(conn);
        } catch (SQLException e) {
            throw new RuntimeException("Error consultando HLC", e);
        }
    }

    private String getMaxHlc(Connection conn) throws SQLException {
        String max = "";
        for (String table : Database.SYNC_TABLES) {
            try (PreparedStatement ps = conn.prepareStatement("SELECT MAX(updated_hlc) AS m FROM " + table);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String v = rs.getString("m");
                    if (v != null && v.compareTo(max) > 0) max = v;
                }
            }
        }
        return max;
    }

    public Map<String, List<Map<String, Object>>> exportChangesSince(String sinceHlc) {
        try (Connection conn = db.open()) {
            return exportChangesSince(conn, sinceHlc == null ? "" : sinceHlc);
        } catch (SQLException e) {
            throw new RuntimeException("Error exportando deltas LAN", e);
        }
    }

    private Map<String, List<Map<String, Object>>> exportChangesSince(Connection conn, String sinceHlc) throws SQLException {
        Map<String, List<Map<String, Object>>> out = new LinkedHashMap<>();
        for (String table : Database.SYNC_TABLES) {
            List<String> cols = TABLE_COLUMNS.get(table);
            List<Map<String, Object>> rows = new ArrayList<>();
            String sql = (sinceHlc != null && !sinceHlc.isBlank())
                    ? "SELECT * FROM " + table + " WHERE updated_hlc > ? ORDER BY updated_hlc ASC"
                    : "SELECT * FROM " + table + " ORDER BY updated_hlc ASC";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                if (sinceHlc != null && !sinceHlc.isBlank()) ps.setString(1, sinceHlc);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> m = new LinkedHashMap<>();
                        for (String c : cols) m.put(c, rs.getObject(c));
                        rows.add(m);
                    }
                }
            }
            out.put(table, rows);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> applySync(
            String peerDeviceId,
            String peerName,
            String sinceHlc,
            Map<String, Object> incomingChangesObj
    ) {
        if (peerDeviceId == null || peerDeviceId.isBlank()) {
            throw new IllegalArgumentException("peer_device_id es obligatorio");
        }
        String cleanSince = sinceHlc == null ? "" : sinceHlc.trim();

        int inserted = 0, updated = 0, skipped = 0, keptLocal = 0, conflictsLogged = 0;
        List<Map<String, Object>> newConflicts = new ArrayList<>();
        String maxRemoteHlc = cleanSince;

        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                Map<String, List<Map<String, Object>>> localDeltas = exportChangesSince(conn, cleanSince);
                Map<String, Set<String>> extraReturnIds = new LinkedHashMap<>();
                for (String t : Database.SYNC_TABLES) extraReturnIds.put(t, new LinkedHashSet<>());

                for (String table : Database.SYNC_TABLES) {
                    List<String> cols = TABLE_COLUMNS.get(table);
                    Object rawListObj = incomingChangesObj != null ? incomingChangesObj.get(table) : null;
                    if (!(rawListObj instanceof List<?> rawList)) continue;

                    String colList = String.join(",", cols);
                    String placeholders = String.join(",", Collections.nCopies(cols.size(), "?"));
                    String updateClause = String.join(",", cols.stream().filter(c -> !"id".equals(c)).map(c -> c + "=?").toList());

                    for (Object itemObj : rawList) {
                        if (!(itemObj instanceof Map<?, ?> rawMap)) continue;
                        Map<String, Object> raw = (Map<String, Object>) rawMap;
                        String recId = asStr(raw.get("id"));
                        String remoteHlc = asStr(raw.get("updated_hlc"));
                        if (recId.isBlank() || remoteHlc.isBlank()) continue;

                        if (remoteHlc.compareTo(maxRemoteHlc) > 0) maxRemoteHlc = remoteHlc;
                        Ids.nextHlc(deviceId, remoteHlc);

                        Map<String, Object> cleanRec = new LinkedHashMap<>();
                        for (String c : cols) cleanRec.put(c, normalizeDbValue(table, c, raw.get(c)));

                        Map<String, Object> localRec = fetchRow(conn, table, cols, recId);
                        if (localRec == null) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "INSERT INTO " + table + " (" + colList + ") VALUES (" + placeholders + ")")) {
                                for (int i = 0; i < cols.size(); i++) {
                                    ps.setObject(i + 1, cleanRec.get(cols.get(i)));
                                }
                                ps.executeUpdate();
                            }
                            inserted++;
                            continue;
                        }

                        String localHlc = asStr(localRec.get("updated_hlc"));
                        boolean differs = contentDiffers(cols, localRec, cleanRec);

                        if (!differs) {
                            if (remoteHlc.compareTo(localHlc) > 0) {
                                try (PreparedStatement ps = conn.prepareStatement(
                                        "UPDATE " + table + " SET updated_hlc=?, device_id=? WHERE id=?")) {
                                    ps.setString(1, remoteHlc);
                                    ps.setString(2, asStr(cleanRec.get("device_id")));
                                    ps.setString(3, recId);
                                    ps.executeUpdate();
                                }
                            }
                            skipped++;
                            continue;
                        }

                        String localDev = asStr(localRec.get("device_id"));
                        String remoteDev = asStr(cleanRec.get("device_id"));
                        boolean isConcurrent = (!cleanSince.isBlank() && localHlc.compareTo(cleanSince) > 0 && !localDev.equals(peerDeviceId))
                                || (cleanSince.isBlank() && !localDev.equals(remoteDev));

                        String winner = remoteHlc.compareTo(localHlc) > 0 ? "remote" : "local";

                        if (isConcurrent) {
                            String conflictId = Ids.uuidV7();
                            String ts = Ids.nowIso();
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "INSERT INTO conflict_log (id,table_name,record_id,local_device_id,remote_device_id," +
                                            "local_hlc,remote_hlc,winner,local_payload,remote_payload,resolved,created_at) " +
                                            "VALUES (?,?,?,?,?,?,?,?,?,?,0,?)")) {
                                ps.setString(1, conflictId);
                                ps.setString(2, table);
                                ps.setString(3, recId);
                                ps.setString(4, localDev);
                                ps.setString(5, remoteDev);
                                ps.setString(6, localHlc);
                                ps.setString(7, remoteHlc);
                                ps.setString(8, winner);
                                ps.setString(9, JsonCodec.stringify(localRec));
                                ps.setString(10, JsonCodec.stringify(cleanRec));
                                ps.setString(11, ts);
                                ps.executeUpdate();
                            }
                            conflictsLogged++;
                            Map<String, Object> cf = new LinkedHashMap<>();
                            cf.put("id", conflictId);
                            cf.put("table_name", table);
                            cf.put("record_id", recId);
                            cf.put("winner", winner);
                            newConflicts.add(cf);
                        }

                        if ("remote".equals(winner)) {
                            try (PreparedStatement ps = conn.prepareStatement(
                                    "UPDATE " + table + " SET " + updateClause + " WHERE id=?")) {
                                int idx = 1;
                                for (String c : cols) {
                                    if (!"id".equals(c)) ps.setObject(idx++, cleanRec.get(c));
                                }
                                ps.setString(idx, recId);
                                ps.executeUpdate();
                            }
                            updated++;
                        } else {
                            keptLocal++;
                            extraReturnIds.get(table).add(recId);
                        }
                    }
                }

                // Asegurar que registros donde ganó la versión local también regresen al peer
                for (var entry : extraReturnIds.entrySet()) {
                    if (entry.getValue().isEmpty()) continue;
                    String table = entry.getKey();
                    List<Map<String, Object>> deltaRows = localDeltas.get(table);
                    Set<String> present = new HashSet<>();
                    for (Map<String, Object> r : deltaRows) present.add(asStr(r.get("id")));
                    for (String mid : entry.getValue()) {
                        if (!present.contains(mid)) {
                            Map<String, Object> row = fetchRow(conn, table, TABLE_COLUMNS.get(table), mid);
                            if (row != null) deltaRows.add(row);
                        }
                    }
                }

                String serverMaxHlc = getMaxHlc(conn);
                String tsNow = Ids.nowIso();
                upsertPeer(conn, peerDeviceId, peerName, tsNow, maxRemoteHlc, serverMaxHlc);
                conn.commit();

                Map<String, Object> stats = new LinkedHashMap<>();
                stats.put("inserted", inserted);
                stats.put("updated", updated);
                stats.put("skipped_identical", skipped);
                stats.put("kept_local", keptLocal);
                stats.put("conflicts_logged", conflictsLogged);

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("server_device_id", deviceId);
                resp.put("server_name", deviceName);
                resp.put("server_hlc", serverMaxHlc);
                resp.put("synced_at", tsNow);
                resp.put("stats", stats);
                resp.put("conflicts", newConflicts);
                resp.put("changes", localDeltas);
                return resp;
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error aplicando sincronización LAN", e);
        }
    }

    public List<SyncPeer> listPeers() {
        List<SyncPeer> out = new ArrayList<>();
        try (Connection conn = db.open();
             PreparedStatement ps = conn.prepareStatement("SELECT * FROM sync_peers ORDER BY last_sync_at DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new SyncPeer(
                        rs.getString("peer_device_id"),
                        rs.getString("peer_name"),
                        rs.getString("last_sync_at"),
                        rs.getString("last_remote_hlc"),
                        rs.getString("last_local_hlc"),
                        rs.getInt("sync_count")
                ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error listando peers LAN", e);
        }
        return out;
    }

    public List<ConflictRecord> listConflicts(boolean includeResolved) {
        List<ConflictRecord> out = new ArrayList<>();
        String sql = includeResolved
                ? "SELECT * FROM conflict_log ORDER BY created_at DESC"
                : "SELECT * FROM conflict_log WHERE resolved = 0 ORDER BY created_at DESC";
        try (Connection conn = db.open(); PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                out.add(new ConflictRecord(
                        rs.getString("id"), rs.getString("table_name"), rs.getString("record_id"),
                        rs.getString("local_device_id"), rs.getString("remote_device_id"),
                        rs.getString("local_hlc"), rs.getString("remote_hlc"), rs.getString("winner"),
                        rs.getString("local_payload"), rs.getString("remote_payload"),
                        rs.getInt("resolved") == 1, rs.getString("created_at")
                ));
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error listando conflictos", e);
        }
        return out;
    }

    public void resolveConflict(String conflictId, String keep) {
        if (!List.of("winner", "local", "remote").contains(keep)) {
            throw new IllegalArgumentException("keep debe ser winner, local o remote");
        }
        try (Connection conn = db.open()) {
            conn.setAutoCommit(false);
            try {
                String table = null, recId = null, localJson = null, remoteJson = null;
                try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM conflict_log WHERE id=?")) {
                    ps.setString(1, conflictId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new IllegalArgumentException("Conflicto no encontrado");
                        table = rs.getString("table_name");
                        recId = rs.getString("record_id");
                        localJson = rs.getString("local_payload");
                        remoteJson = rs.getString("remote_payload");
                    }
                }
                if ("local".equals(keep) || "remote".equals(keep)) {
                    Map<String, Object> chosen = JsonCodec.parseObject("local".equals(keep) ? localJson : remoteJson);
                    List<String> cols = TABLE_COLUMNS.get(table);
                    chosen.put("updated_hlc", Ids.nextHlc(deviceId));
                    chosen.put("device_id", deviceId);
                    String updateClause = String.join(",", cols.stream().filter(c -> !"id".equals(c)).map(c -> c + "=?").toList());
                    try (PreparedStatement ps = conn.prepareStatement("UPDATE " + table + " SET " + updateClause + " WHERE id=?")) {
                        int idx = 1;
                        for (String c : cols) {
                            if (!"id".equals(c)) ps.setObject(idx++, normalizeDbValue(table, c, chosen.get(c)));
                        }
                        ps.setString(idx, recId);
                        ps.executeUpdate();
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("UPDATE conflict_log SET resolved = 1 WHERE id=?")) {
                    ps.setString(1, conflictId);
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (Exception ex) {
                conn.rollback();
                throw ex;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error resolviendo conflicto", e);
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> syncTwoNodes(SyncService nodeA, SyncService nodeB, String sinceA, String sinceB) {
        Map<String, Object> changesA = new LinkedHashMap<>(nodeA.exportChangesSince(sinceA));
        Map<String, Object> respB = nodeB.applySync(nodeA.getDeviceId(), nodeA.getDeviceName(), sinceB, changesA);
        Map<String, Object> changesFromB = (Map<String, Object>) respB.get("changes");
        Map<String, Object> respA = nodeA.applySync(nodeB.getDeviceId(), nodeB.getDeviceName(), sinceA, changesFromB);

        List<Object> allConflicts = new ArrayList<>();
        allConflicts.addAll((List<Object>) respB.get("conflicts"));
        allConflicts.addAll((List<Object>) respA.get("conflicts"));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("b_received", respB.get("stats"));
        out.put("a_received", respA.get("stats"));
        out.put("conflicts", allConflicts);
        return out;
    }

    private void upsertPeer(Connection conn, String peerId, String peerName, String ts, String remHlc, String locHlc) throws SQLException {
        boolean exists;
        try (PreparedStatement chk = conn.prepareStatement("SELECT sync_count FROM sync_peers WHERE peer_device_id=?")) {
            chk.setString(1, peerId);
            try (ResultSet rs = chk.executeQuery()) { exists = rs.next(); }
        }
        if (exists) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE sync_peers SET peer_name=COALESCE(NULLIF(?,''),peer_name), last_sync_at=?, last_remote_hlc=?, last_local_hlc=?, sync_count=sync_count+1 WHERE peer_device_id=?")) {
                ps.setString(1, peerName == null ? "" : peerName);
                ps.setString(2, ts);
                ps.setString(3, remHlc);
                ps.setString(4, locHlc);
                ps.setString(5, peerId);
                ps.executeUpdate();
            }
        } else {
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO sync_peers (peer_device_id,peer_name,last_sync_at,last_remote_hlc,last_local_hlc,sync_count) VALUES (?,?,?,?,?,1)")) {
                ps.setString(1, peerId);
                ps.setString(2, (peerName == null || peerName.isBlank()) ? peerId : peerName);
                ps.setString(3, ts);
                ps.setString(4, remHlc);
                ps.setString(5, locHlc);
                ps.executeUpdate();
            }
        }
    }

    private Map<String, Object> fetchRow(Connection conn, String table, List<String> cols, String id) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM " + table + " WHERE id=?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Map<String, Object> m = new LinkedHashMap<>();
                for (String c : cols) m.put(c, rs.getObject(c));
                return m;
            }
        }
    }

    private static boolean contentDiffers(List<String> cols, Map<String, Object> a, Map<String, Object> b) {
        for (String c : cols) {
            if (META_COLS.contains(c)) continue;
            Object va = a.get(c);
            Object vb = b.get(c);
            if (va instanceof Number na && vb instanceof Number nb) {
                if (Double.compare(na.doubleValue(), nb.doubleValue()) != 0) return true;
            } else if (!Objects.equals(va, vb)) {
                return true;
            }
        }
        return false;
    }

    private static Object normalizeDbValue(String table, String col, Object val) {
        if (val == null) return null;
        if (val instanceof Boolean b) return b ? 1 : 0;
        if ("quantity".equals(col) && val instanceof Number n) return n.doubleValue();
        if (col.endsWith("_cents") || "cutoff_day".equals(col) || "onboarding_completed".equals(col)
                || "is_default".equals(col) || "is_ant_expense".equals(col)) {
            if (val instanceof Number n) return n.longValue();
        }
        return val;
    }

    private static String asStr(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
