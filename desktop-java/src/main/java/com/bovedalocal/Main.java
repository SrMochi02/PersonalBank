package com.bovedalocal;

import com.bovedalocal.db.Database;
import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Models.DeviceConfig;
import com.bovedalocal.net.LanSyncServer;
import com.bovedalocal.ui.AppContext;
import com.bovedalocal.ui.BankingTheme;
import com.bovedalocal.ui.MainFrame;

import javax.swing.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Punto de entrada oficial de PersonalBank (App nativa de escritorio Java 21 + SQLite, sin consola).
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        boolean headless = false;
        for (String a : args) {
            if ("--headless".equalsIgnoreCase(a)) headless = true;
        }

        try {
            Path dataDir = resolvePersistentDataDir();
            I18n.init(dataDir);
            BankingTheme.init(dataDir);
            DeviceConfig cfg = LanSyncServer.loadOrCreateConfig(dataDir.resolve("device_config.json"));
            Database db = new Database(dataDir.resolve("bovedalocal.db"));
            AppContext ctx = new AppContext(dataDir, cfg, db);

            try {
                ctx.lanServer.start();
            } catch (Exception lanEx) {
                System.err.println("[AVISO] No se pudo iniciar el servidor LAN: " + lanEx.getMessage());
            }

            // Actualizar tasas de monedas en segundo plano si hay internet (nunca bloquea modo offline)
            Thread.ofVirtual().name("boveda-fx-warmup").start(() -> {
                try {
                    if ("Semilla offline".equals(ctx.currencies.getLastRatesUpdate())) {
                        ctx.currencies.fetchAndCacheRatesFromApi();
                        ctx.notifyDataChanged();
                    }
                } catch (Exception ignored) {}
            });

            if (headless) {
                System.out.println("PersonalBank LAN Server activo en " + ctx.lanServer.getLanUrl() + " | PIN " + cfg.pairingToken());
                Thread.currentThread().join();
                return;
            }

            SwingUtilities.invokeLater(() -> {
                try {
                    BankingTheme.applyGlobalLookAndFeel();
                    if (ctx.hasDesktopPin()) {
                        boolean ok = false;
                        while (!ok) {
                            JPasswordField pf = new JPasswordField(12);
                            int opt = JOptionPane.showConfirmDialog(
                                    null,
                                    new Object[]{I18n.t("sec.pc_prompt"), pf},
                                    "PersonalBank — " + I18n.t("sec.title"),
                                    JOptionPane.OK_CANCEL_OPTION,
                                    JOptionPane.PLAIN_MESSAGE
                            );
                            if (opt != JOptionPane.OK_OPTION) {
                                ctx.lanServer.stop();
                                System.exit(0);
                                return;
                            }
                            if (ctx.verifyDesktopPin(new String(pf.getPassword()))) {
                                ok = true;
                            } else {
                                JOptionPane.showMessageDialog(null, I18n.t("sec.pin_wrong"), "PersonalBank", JOptionPane.ERROR_MESSAGE);
                            }
                        }
                    }
                    MainFrame frame = new MainFrame(ctx);
                    frame.setVisible(true);
                    frame.toFront();
                    frame.requestFocus();
                } catch (Throwable uiEx) {
                    uiEx.printStackTrace();
                    JOptionPane.showMessageDialog(
                            null,
                            "Error abriendo PersonalBank:\n" + uiEx.getClass().getSimpleName() + ": " + uiEx.getMessage(),
                            "PersonalBank — Error",
                            JOptionPane.ERROR_MESSAGE
                    );
                }
            });
        } catch (Throwable ex) {
            ex.printStackTrace();
            if (!headless) {
                try {
                    JOptionPane.showMessageDialog(
                            null,
                            "Error iniciando PersonalBank:\n" + ex.getClass().getSimpleName() + ": " + ex.getMessage(),
                            "PersonalBank — Error",
                            JOptionPane.ERROR_MESSAGE
                    );
                } catch (Throwable ignored) {}
            }
            System.exit(1);
        }
    }

    /**
     * Resuelve el directorio persistente de SQLite para que PersonalBank.exe funcione desde cualquier carpeta
     * y conserve automáticamente cualquier base previa creada en versiones anteriores.
     */
    private static Path resolvePersistentDataDir() {
        String env = System.getenv("PERSONALBANK_DATA_DIR");
        if (env == null || env.isBlank()) env = System.getenv("BOVEDA_DATA_DIR");
        if (env != null && !env.isBlank()) return Path.of(env).toAbsolutePath();

        String localAppData = System.getenv("LOCALAPPDATA");
        Path canonical = (localAppData != null && !localAppData.isBlank())
                ? Path.of(localAppData, "PersonalBank", "data")
                : Path.of(System.getProperty("user.home"), "PersonalBankData");

        try {
            Files.createDirectories(canonical);
            Path targetDb = canonical.resolve("bovedalocal.db");
            if (!Files.exists(targetDb)) {
                Path[] legacyCandidates = {
                        (localAppData != null && !localAppData.isBlank())
                                ? Path.of(localAppData, "BovedaLocal", "data", "bovedalocal.db")
                                : Path.of(System.getProperty("user.home"), "BovedaLocalData", "bovedalocal.db"),
                        Path.of("data", "bovedalocal.db").toAbsolutePath(),
                        Path.of("..", "..", "desktop-java", "data", "bovedalocal.db").toAbsolutePath().normalize(),
                        Path.of("desktop-java", "data", "bovedalocal.db").toAbsolutePath()
                };
                for (Path cand : legacyCandidates) {
                    if (Files.exists(cand)) {
                        Files.copy(cand, targetDb, StandardCopyOption.REPLACE_EXISTING);
                        Path candCfg = cand.getParent().resolve("device_config.json");
                        if (Files.exists(candCfg) && !Files.exists(canonical.resolve("device_config.json"))) {
                            Files.copy(candCfg, canonical.resolve("device_config.json"), StandardCopyOption.REPLACE_EXISTING);
                        }
                        break;
                    }
                }
            }
        } catch (Exception ignored) {}
        return canonical;
    }
}
