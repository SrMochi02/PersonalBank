package com.bovedalocal.net;

import com.bovedalocal.model.Models.*;
import com.bovedalocal.service.CatalogService;
import com.bovedalocal.service.SyncService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Servidor embebido LAN en Java 21 (HttpServer + Beacon UDP 8788) para sincronizar con Flutter Android en Wi-Fi local.
 */
public final class LanSyncServer {
    public static final int DEFAULT_PORT = 8787;
    public static final int DISCOVERY_UDP_PORT = 8788;
    public static final String DISCOVERY_MAGIC = "BOVEDALOCAL_DISCOVER_V1";

    private final DeviceConfig config;
    private final SyncService syncService;
    private final CatalogService catalogService;
    private final Runnable onSyncCallback;
    private HttpServer httpServer;
    private Thread udpThread;
    private DatagramSocket udpSocket;
    private final AtomicBoolean running = new AtomicBoolean(false);

    public LanSyncServer(DeviceConfig config, SyncService syncService, CatalogService catalogService, Runnable onSyncCallback) {
        this.config = config;
        this.syncService = syncService;
        this.catalogService = catalogService;
        this.onSyncCallback = onSyncCallback;
    }

    public static DeviceConfig loadOrCreateConfig(Path configFile) {
        try {
            if (Files.exists(configFile)) {
                Map<String, Object> map = JsonCodec.parseObject(Files.readString(configFile, StandardCharsets.UTF_8));
                String id = String.valueOf(map.getOrDefault("device_id", ""));
                String name = String.valueOf(map.getOrDefault("device_name", "PC-PersonalBank"));
                String pin = String.valueOf(map.getOrDefault("pairing_token", ""));
                int port = map.get("port") instanceof Number n ? n.intValue() : DEFAULT_PORT;
                if (!id.isBlank() && !pin.isBlank()) {
                    return new DeviceConfig(id, name, pin, port);
                }
            }
            if (configFile.getParent() != null) Files.createDirectories(configFile.getParent());
            SecureRandom rng = new SecureRandom();
            String devId = "pc-" + String.format("%08x", rng.nextInt());
            String host = "PC-PersonalBank";
            try { host = InetAddress.getLocalHost().getHostName(); } catch (Exception ignored) {}
            String pin = String.valueOf(100000 + rng.nextInt(900000));
            DeviceConfig cfg = new DeviceConfig(devId, host, pin, DEFAULT_PORT);

            Map<String, Object> out = new LinkedHashMap<>();
            out.put("device_id", cfg.deviceId());
            out.put("device_name", cfg.deviceName());
            out.put("pairing_token", cfg.pairingToken());
            out.put("port", cfg.port());
            Files.writeString(configFile, JsonCodec.stringify(out), StandardCharsets.UTF_8);
            return cfg;
        } catch (IOException e) {
            throw new RuntimeException("Error cargando configuración de dispositivo", e);
        }
    }

    public static String detectLanIp() {
        try (DatagramSocket sock = new DatagramSocket()) {
            sock.connect(InetAddress.getByName("10.255.255.255"), 1);
            String ip = sock.getLocalAddress().getHostAddress();
            if (ip != null && !ip.startsWith("127.") && !ip.equals("0.0.0.0")) return ip;
        } catch (Exception ignored) {}
        try {
            var ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                var addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {}
        return "127.0.0.1";
    }

    public void start() throws IOException {
        int[] candidates = { config.port(), 8789, 8790, 8791, 0 };
        IOException lastEx = null;
        for (int p : candidates) {
            try {
                start("0.0.0.0", p, true);
                return;
            } catch (IOException ex) {
                lastEx = ex;
                running.set(false);
            }
        }
        if (lastEx != null) throw lastEx;
    }

    public void start(String bindHost, int port, boolean enableUdpBeacon) throws IOException {
        if (!running.compareAndSet(false, true)) return;
        httpServer = HttpServer.create(new InetSocketAddress(bindHost, port), 0);
        httpServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        httpServer.createContext("/api/health", this::handleHealth);
        httpServer.createContext("/api/sync", this::handleSync);
        httpServer.createContext("/api/sync/conflicts", this::handleConflicts);
        httpServer.createContext("/api/products", this::handleProducts);

        httpServer.start();
        if (enableUdpBeacon) {
            startUdpBeacon();
        }
    }

    public int getBoundPort() {
        return httpServer != null ? httpServer.getAddress().getPort() : config.port();
    }

    public String getLanUrl() {
        return "http://" + detectLanIp() + ":" + getBoundPort();
    }

    public DeviceConfig getConfig() {
        return config;
    }

    public void stop() {
        running.set(false);
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
        if (udpSocket != null && !udpSocket.isClosed()) {
            udpSocket.close();
        }
    }

    private void startUdpBeacon() {
        udpThread = Thread.ofVirtual().name("boveda-udp-beacon").start(() -> {
            try (DatagramSocket sock = new DatagramSocket(DISCOVERY_UDP_PORT)) {
                udpSocket = sock;
                sock.setSoTimeout(1000);
                byte[] buf = new byte[512];
                while (running.get()) {
                    DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                    try {
                        sock.receive(pkt);
                    } catch (SocketTimeoutException ste) {
                        continue;
                    }
                    String msg = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8).trim();
                    if (DISCOVERY_MAGIC.equals(msg)) {
                        Map<String, Object> info = new LinkedHashMap<>();
                        info.put("app", "PersonalBank-Java");
                        info.put("device_id", config.deviceId());
                        info.put("device_name", config.deviceName());
                        info.put("lan_ip", detectLanIp());
                        info.put("port", getBoundPort());
                        info.put("lan_url", getLanUrl());
                        byte[] resp = JsonCodec.stringify(info).getBytes(StandardCharsets.UTF_8);
                        sock.send(new DatagramPacket(resp, resp.length, pkt.getAddress(), pkt.getPort()));
                    }
                }
            } catch (IOException ignored) {
            }
        });
    }

    private void handleHealth(HttpExchange ex) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { sendEmpty(ex, 204); return; }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", true);
        body.put("engine", "Java 21 LTS + SQLite");
        body.put("device_id", config.deviceId());
        body.put("device_name", config.deviceName());
        body.put("lan_ip", detectLanIp());
        body.put("port", getBoundPort());
        body.put("lan_url", getLanUrl());
        body.put("current_hlc", syncService.getMaxHlc());
        sendJson(ex, 200, body);
    }

    @SuppressWarnings("unchecked")
    private void handleSync(HttpExchange ex) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { sendEmpty(ex, 204); return; }
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, Map.of("error", "Método no permitido"));
            return;
        }
        try {
            String raw = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            Map<String, Object> payload = JsonCodec.parseObject(raw);
            if (!isAuthorized(ex, payload)) {
                sendJson(ex, 401, Map.of("error", "PIN LAN inválido. Verifica el código de 6 dígitos en PersonalBank PC."));
                return;
            }
            String peerId = String.valueOf(payload.getOrDefault("peer_device_id", ""));
            String peerName = String.valueOf(payload.getOrDefault("peer_name", ""));
            String sinceHlc = String.valueOf(payload.getOrDefault("since_hlc", ""));
            Map<String, Object> changes = payload.get("changes") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m : Map.of();

            Map<String, Object> result = syncService.applySync(peerId, peerName, sinceHlc, changes);
            if (onSyncCallback != null) onSyncCallback.run();
            sendJson(ex, 200, result);
        } catch (Exception e) {
            sendJson(ex, 400, Map.of("error", e.getMessage() != null ? e.getMessage() : "Error de sincronización"));
        }
    }

    private void handleConflicts(HttpExchange ex) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { sendEmpty(ex, 204); return; }
        if (!isAuthorized(ex, null)) {
            sendJson(ex, 401, Map.of("error", "No autorizado"));
            return;
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (ConflictRecord cf : syncService.listConflicts(false)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", cf.id());
            m.put("table_name", cf.tableName());
            m.put("record_id", cf.recordId());
            m.put("local_device_id", cf.localDeviceId());
            m.put("remote_device_id", cf.remoteDeviceId());
            m.put("winner", cf.winner());
            m.put("created_at", cf.createdAt());
            list.add(m);
        }
        sendJson(ex, 200, list);
    }

    private void handleProducts(HttpExchange ex) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) { sendEmpty(ex, 204); return; }
        if (!isAuthorized(ex, null)) {
            sendJson(ex, 401, Map.of("error", "No autorizado"));
            return;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (ProductRecord p : catalogService.listProducts("", null)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.id());
            m.put("name", p.name());
            m.put("price_cents", p.priceCents());
            m.put("description", p.description());
            m.put("store_name", p.storeName());
            m.put("unit_label", p.unitLabel());
            m.put("captured_at", p.capturedAt());
            out.add(m);
        }
        sendJson(ex, 200, out);
    }

    private boolean isAuthorized(HttpExchange ex, Map<String, Object> payload) {
        String headerPin = ex.getRequestHeaders().getFirst("X-Pairing-Token");
        if (headerPin != null && headerPin.trim().equals(config.pairingToken())) return true;
        if (payload != null) {
            Object p = payload.get("pairing_token");
            if (p != null && String.valueOf(p).trim().equals(config.pairingToken())) return true;
        }
        InetAddress addr = ex.getRemoteAddress().getAddress();
        return addr != null && addr.isLoopbackAddress();
    }

    private void sendEmpty(HttpExchange ex, int code) throws IOException {
        addCors(ex);
        ex.sendResponseHeaders(code, -1);
        ex.close();
    }

    private void sendJson(HttpExchange ex, int code, Object obj) throws IOException {
        addCors(ex);
        byte[] bytes = JsonCodec.stringify(obj).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, X-Pairing-Token");
    }
}
