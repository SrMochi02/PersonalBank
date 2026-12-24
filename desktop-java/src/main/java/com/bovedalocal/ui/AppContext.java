package com.bovedalocal.ui;

import com.bovedalocal.db.Database;
import com.bovedalocal.model.Models.DeviceConfig;
import com.bovedalocal.net.LanSyncServer;
import com.bovedalocal.service.AnalyticsService;
import com.bovedalocal.service.CatalogService;
import com.bovedalocal.service.CurrencyService;
import com.bovedalocal.service.LedgerService;
import com.bovedalocal.service.SyncService;
import com.bovedalocal.service.VaultService;

import javax.swing.*;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Contenedor compartido de servicios y notificación reactiva para la app de escritorio Java 21.
 */
public final class AppContext {
    public final DeviceConfig deviceConfig;
    public final Database db;
    public final LedgerService ledger;
    public final AnalyticsService analytics;
    public final CatalogService catalog;
    public final CurrencyService currencies;
    public final VaultService vault;
    public final SyncService sync;
    public final LanSyncServer lanServer;

    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public AppContext(DeviceConfig config, Database db) {
        this.deviceConfig = config;
        this.db = db;
        this.ledger = new LedgerService(db, config.deviceId());
        this.analytics = new AnalyticsService(db, this.ledger, config.deviceId());
        this.catalog = new CatalogService(db, config.deviceId());
        this.currencies = new CurrencyService(db);
        this.vault = new VaultService(db, this.ledger, config.deviceId());
        this.sync = new SyncService(db, config.deviceId(), config.deviceName());
        this.lanServer = new LanSyncServer(config, this.sync, this.catalog, this::notifyDataChanged);
        // Cargar moneda activa del perfil si ya existe
        this.ledger.getProfile();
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
