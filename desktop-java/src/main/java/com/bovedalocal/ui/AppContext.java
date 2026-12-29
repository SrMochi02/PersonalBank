package com.bovedalocal.ui;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Models.DeviceConfig;
import com.bovedalocal.net.LanSyncServer;
import com.bovedalocal.service.AnalyticsService;
import com.bovedalocal.service.CatalogService;
import com.bovedalocal.service.CurrencyService;
import com.bovedalocal.service.LedgerService;
import com.bovedalocal.service.QuickTrashBackupService;
import com.bovedalocal.service.SyncService;
import com.bovedalocal.service.VaultService;

import javax.swing.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Contenedor compartido de servicios y notificación reactiva para la app de escritorio Java 21.
 */
public final class AppContext {
    public final Path dataDir;
    public final DeviceConfig deviceConfig;
    public final Database db;
    public final LedgerService ledger;
    public final AnalyticsService analytics;
    public final CatalogService catalog;
    public final CurrencyService currencies;
    public final VaultService vault;
    public final SyncService sync;
    public final QuickTrashBackupService extras;
    public final LanSyncServer lanServer;

    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public AppContext(DeviceConfig config, Database db) {
        this(null, config, db);
    }

    public AppContext(Path dataDir, DeviceConfig config, Database db) {
        this.dataDir = dataDir;
        this.deviceConfig = config;
        this.db = db;
        this.ledger = new LedgerService(db, config.deviceId());
        this.analytics = new AnalyticsService(db, this.ledger, config.deviceId());
        this.catalog = new CatalogService(db, config.deviceId());
        this.currencies = new CurrencyService(db);
        this.vault = new VaultService(db, this.ledger, config.deviceId());
        this.sync = new SyncService(db, config.deviceId(), config.deviceName());
        this.extras = new QuickTrashBackupService(db, this.ledger, this.sync, config.deviceId());
        this.lanServer = new LanSyncServer(config, this.sync, this.catalog, this::notifyDataChanged);
        // Cargar moneda activa del perfil si ya existe
        this.ledger.getProfile();
    }

    public boolean hasDesktopPin() {
        if (dataDir == null) return false;
        Path f = dataDir.resolve("desktop_pin.hash");
        try {
            return Files.exists(f) && !Files.readString(f, StandardCharsets.UTF_8).isBlank();
        } catch (Exception e) {
            return false;
        }
    }

    public void setDesktopPin(String rawPin) throws Exception {
        if (dataDir == null) return;
        Path f = dataDir.resolve("desktop_pin.hash");
        if (rawPin == null || rawPin.isBlank()) {
            Files.deleteIfExists(f);
            return;
        }
        String hash = hashPin(rawPin.trim());
        Files.createDirectories(dataDir);
        Files.writeString(f, hash, StandardCharsets.UTF_8);
    }

    public boolean verifyDesktopPin(String rawPin) {
        if (!hasDesktopPin()) return true;
        if (rawPin == null) return false;
        try {
            String stored = Files.readString(dataDir.resolve("desktop_pin.hash"), StandardCharsets.UTF_8).trim();
            return stored.equals(hashPin(rawPin.trim()));
        } catch (Exception e) {
            return false;
        }
    }

    private String hashPin(String pin) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] dig = md.digest(("pb_pc_v2:" + deviceConfig.deviceId() + ":" + pin).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(dig);
    }

    public void addRefreshListener(Runnable listener) {
        listeners.add(listener);
    }

    public void notifyDataChanged() {
        SwingUtilities.invokeLater(() -> {
            for (Runnable r : listeners) {
                try { r.run(); } catch (Exception ignored) {}
            }
        });
    }
}
