package com.bovedalocal.ui;

import com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;
import com.bovedalocal.net.LanSyncServer;
import com.bovedalocal.service.CurrencyService.CurrencyOption;
import com.bovedalocal.service.CurrencyService.SyncRatesResult;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Panel de Sincronización LAN, Perfil Financiero (160+ monedas ISO 4217) y Conversor con API de tasas en caché SQLite.
 */
public final class SyncProfilePanel extends JPanel {
    private final AppContext ctx;

    private final JLabel lblLanUrl = BankingTheme.kpiValue("—", BankingTheme.ACCENT);
    private final JLabel lblLanPin = BankingTheme.kpiValue("—", BankingTheme.TEXT);
    private final JLabel lblDeviceInfo = BankingTheme.mutedLabel("");

    private final JTextField tfName = BankingTheme.textField(16);
    private final JComboBox<CurrencyOption> cbCurrency;
    private final JComboBox<String> cbCycle = BankingTheme.comboBox(new String[]{"mensual", "quincenal", "catorcenal"});
    private final JTextField tfMonthlySalary = BankingTheme.textField(12);
    private final JTextField tfFirstHalfSalary = BankingTheme.textField(12);
    private final JLabel lblSecondHalfHint = BankingTheme.mutedLabel("2.ª quincena calculada automáticamente");
    private final JTextField tfCutoff = BankingTheme.textField(8);
    private final JTextField tfAnchor = BankingTheme.textField(14);

    // Conversor multimoneda con API + caché SQLite
    private final JTextField tfConvAmt = BankingTheme.textField(10);
    private final JComboBox<CurrencyOption> cbConvFrom;
    private final JComboBox<CurrencyOption> cbConvTo;
    private final JLabel lblConvResult = BankingTheme.kpiValue("—", BankingTheme.EMERALD);
    private final JLabel lblRatesMeta = BankingTheme.mutedLabel("");

    private final DefaultTableModel peersModel = new DefaultTableModel(
            new String[]{"Dispositivo Móvil", "ID", "Última Sync", "Syncs"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel conflictsModel = new DefaultTableModel(
            new String[]{"ID", "Qué cambió", "Detalle (PC vs Celular)", "Estado actual", "Cuándo"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable conflictsTable = new JTable(conflictsModel);
    private java.util.List<ConflictRecord> activeConflicts = java.util.List.of();

    public SyncProfilePanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        List<CurrencyOption> allCurrencies = ctx.currencies.listAllWorldCurrencies();
        CurrencyOption[] currArray = allCurrencies.toArray(new CurrencyOption[0]);
        cbCurrency = new JComboBox<>(currArray);
        cbConvFrom = new JComboBox<>(currArray);
        cbConvTo = new JComboBox<>(currArray);
        BankingTheme.styleCombo(cbCurrency);
        BankingTheme.styleCombo(cbConvFrom);
        BankingTheme.styleCombo(cbConvTo);

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setBackground(BankingTheme.BG);
        stack.setBorder(new EmptyBorder(20, 26, 26, 26));

        // 1. Fila superior: Emparejamiento LAN + Perfil Financiero Multimoneda
        JPanel topGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        topGrid.setOpaque(false);

        JPanel lanCard = BankingTheme.card(new BorderLayout(0, 12));
        lanCard.add(BankingTheme.sectionTitle("Emparejamiento LAN (Wi-Fi de Casa)"), BorderLayout.NORTH);
        JPanel lanBody = new JPanel(new GridLayout(3, 1, 0, 10));
        lanBody.setOpaque(false);
        lanBody.add(BankingTheme.mutedLabel("Conecta tu Android al mismo Wi-Fi, abre PersonalBank en tu teléfono y usa 'Descubrir PC' + este PIN:"));

        JPanel pairRow = new JPanel(new GridLayout(1, 2, 12, 0));
        pairRow.setOpaque(false);
        JPanel urlBox = BankingTheme.softCard(new GridLayout(2, 1, 0, 3));
        urlBox.add(BankingTheme.kicker("URL LAN DE ESTA PC"));
        urlBox.add(lblLanUrl);
        JPanel pinBox = BankingTheme.softCard(new GridLayout(2, 1, 0, 3));
        pinBox.add(BankingTheme.kicker("PIN DE 6 DÍGITOS"));
        pinBox.add(lblLanPin);
        pairRow.add(urlBox);
        pairRow.add(pinBox);
        lanBody.add(pairRow);
        lanBody.add(lblDeviceInfo);
        lanCard.add(lanBody, BorderLayout.CENTER);
        topGrid.add(lanCard);

        JPanel profCard = BankingTheme.card(new BorderLayout(0, 12));
        profCard.add(BankingTheme.sectionTitle("Perfil Financiero y Moneda Base"), BorderLayout.NORTH);
        JPanel pf = new JPanel(new GridBagLayout());
        pf.setOpaque(false);
        BankingTheme.addFormRow(pf, 0, "Titular", tfName);
        BankingTheme.addFormRow(pf, 1, "Moneda base (160+ ISO)", cbCurrency);
        BankingTheme.addFormRow(pf, 2, "Ciclo de pago", cbCycle);
        BankingTheme.addFormRow(pf, 3, "Salario base mensual", tfMonthlySalary);
        BankingTheme.addFormRow(pf, 4, "Pago 1.ª quincena o catorcena (opc.)", tfFirstHalfSalary);
        BankingTheme.addFormRow(pf, 5, "Distribución calculada", lblSecondHalfHint);
        BankingTheme.addFormRow(pf, 6, "Día de corte (1–28)", tfCutoff);
        BankingTheme.addFormRow(pf, 7, "Fecha ancla (catorcenal)", tfAnchor);
        profCard.add(pf, BorderLayout.CENTER);

        JButton btnSaveProf = BankingTheme.primaryButton("Guardar Perfil y Salario");
        btnSaveProf.addActionListener(e -> {
            try {
                CurrencyOption cOpt = (CurrencyOption) cbCurrency.getSelectedItem();
                long monthlyCents = Money.parseUsdToCents(tfMonthlySalary.getText());
                long q1Cents = Money.parseUsdToCents(tfFirstHalfSalary.getText());
                ctx.ledger.updateProfileSettings(
                        tfName.getText(),
                        cOpt != null ? cOpt.code() : "USD",
                        (String) cbCycle.getSelectedItem(),
                        Integer.parseInt(tfCutoff.getText().trim()),
                        tfAnchor.getText().trim(),
                        monthlyCents,
                        q1Cents
                );
                ctx.notifyDataChanged();
                JOptionPane.showMessageDialog(this, "Perfil, ciclo y salario base actualizados.");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        JPanel pfFoot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        pfFoot.setOpaque(false);
        pfFoot.add(btnSaveProf);
        profCard.add(pfFoot, BorderLayout.SOUTH);
        topGrid.add(profCard);

        stack.add(topGrid);
        stack.add(Box.createVerticalStrut(16));

        // 2. Conversor y API de Tasas de Cambio (Todas las monedas del mundo)
        JPanel fxCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel fxHead = new JPanel(new BorderLayout());
        fxHead.setOpaque(false);
        fxHead.add(BankingTheme.sectionTitle("Todas las Monedas del Mundo · Conversor y Tasas API"), BorderLayout.WEST);
        JPanel fxRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        fxRight.setOpaque(false);
        fxRight.add(lblRatesMeta);
        JButton btnFetchRates = BankingTheme.emeraldButton("Actualizar Tasas API");
        btnFetchRates.addActionListener(e -> fetchRatesAsync(btnFetchRates));
        fxRight.add(btnFetchRates);
        fxHead.add(fxRight, BorderLayout.EAST);
        fxCard.add(fxHead, BorderLayout.NORTH);

        JPanel fxForm = new JPanel(new GridBagLayout());
        fxForm.setOpaque(false);
        tfConvAmt.setText("100.00");
        selectCurrency(cbConvFrom, "USD");
        selectCurrency(cbConvTo, "EUR");
        BankingTheme.addFormRow(fxForm, 0, "Monto a convertir", tfConvAmt);
        BankingTheme.addFormRow(fxForm, 1, "De moneda", cbConvFrom);
        BankingTheme.addFormRow(fxForm, 2, "A moneda", cbConvTo);

        JPanel fxMid = new JPanel(new BorderLayout(20, 0));
        fxMid.setOpaque(false);
        fxMid.add(fxForm, BorderLayout.CENTER);

        JPanel fxResBox = BankingTheme.softCard(new GridLayout(3, 1, 0, 6));
        fxResBox.setPreferredSize(new Dimension(280, 120));
        fxResBox.add(BankingTheme.kicker("CONVERSIÓN ESTIMADA"));
        fxResBox.add(lblConvResult);
        JButton btnConvert = BankingTheme.primaryButton("Convertir");
        btnConvert.addActionListener(e -> runConversion());
        fxResBox.add(btnConvert);
        fxMid.add(fxResBox, BorderLayout.EAST);
        fxCard.add(fxMid, BorderLayout.CENTER);

        stack.add(fxCard);
        stack.add(Box.createVerticalStrut(16));

        // 3. Dispositivos sincronizados + Bandeja de conflictos
        JPanel bottomGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        bottomGrid.setOpaque(false);

        JPanel peersCard = BankingTheme.card(new BorderLayout(0, 10));
        peersCard.add(BankingTheme.sectionTitle("Teléfonos Sincronizados"), BorderLayout.NORTH);
        JTable pt = new JTable(peersModel);
        BankingTheme.styleTable(pt);
        JScrollPane psp = BankingTheme.cleanScroll(pt);
        psp.setPreferredSize(new Dimension(300, 180));
        peersCard.add(psp, BorderLayout.CENTER);
        bottomGrid.add(peersCard);

        JPanel cfCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel cfHead = new JPanel(new BorderLayout(0, 4));
        cfHead.setOpaque(false);
        JPanel cfTitleBox = new JPanel(new GridLayout(2, 1, 0, 2));
        cfTitleBox.setOpaque(false);
        cfTitleBox.add(BankingTheme.sectionTitle("Diferencias al Sincronizar (Opcional)"));
        cfTitleBox.add(BankingTheme.mutedLabel("Solo aparece si editas el mismo registro en PC y celular antes de sincronizar."));
        cfHead.add(cfTitleBox, BorderLayout.WEST);
        JPanel cfBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        cfBtns.setOpaque(false);
        JButton btnInspect = BankingTheme.primaryButton("Ver y Elegir");
        btnInspect.addActionListener(e -> inspectSelectedConflict());
        JButton btnKeepWinner = BankingTheme.secondaryButton("Está bien así");
        btnKeepWinner.addActionListener(e -> resolveSelected("winner"));
        cfBtns.add(btnInspect);
        cfBtns.add(btnKeepWinner);
        cfHead.add(cfBtns, BorderLayout.EAST);
        cfCard.add(cfHead, BorderLayout.NORTH);

        BankingTheme.styleTable(conflictsTable);
        conflictsTable.getColumnModel().getColumn(0).setMinWidth(0);
        conflictsTable.getColumnModel().getColumn(0).setMaxWidth(0);
        JScrollPane csp = BankingTheme.cleanScroll(conflictsTable);
        csp.setPreferredSize(new Dimension(300, 180));
        cfCard.add(csp, BorderLayout.CENTER);
        bottomGrid.add(cfCard);

        stack.add(bottomGrid);

        JScrollPane scroll = new JScrollPane(stack);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.getViewport().setBackground(BankingTheme.BG);
        add(scroll, BorderLayout.CENTER);
    }

    private void fetchRatesAsync(JButton btn) {
        btn.setEnabled(false);
        btn.setText("Actualizando…");
        Thread.ofVirtual().start(() -> {
            try {
                SyncRatesResult res = ctx.currencies.fetchAndCacheRatesFromApi();
                SwingUtilities.invokeLater(() -> {
                    btn.setEnabled(true);
                    btn.setText("Actualizar Tasas API");
                    refresh();
                    runConversion();
                    JOptionPane.showMessageDialog(this,
                            "Se actualizaron " + res.count() + " monedas mundiales desde la API y quedaron guardadas offline en SQLite.",
                            "Tasas actualizadas", JOptionPane.INFORMATION_MESSAGE);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    btn.setEnabled(true);
                    btn.setText("Actualizar Tasas API");
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Modo Offline", JOptionPane.WARNING_MESSAGE);
                });
            }
        });
    }

    private void runConversion() {
        try {
            CurrencyOption f = (CurrencyOption) cbConvFrom.getSelectedItem();
            CurrencyOption t = (CurrencyOption) cbConvTo.getSelectedItem();
            if (f == null || t == null) return;
            long amt = Money.parseUsdToCents(tfConvAmt.getText());
            long res = ctx.currencies.convertCents(amt, f.code(), t.code());
            lblConvResult.setText(Money.formatWithCode(res, t.code()));
        } catch (Exception ex) {
            lblConvResult.setText("Sin tasa en caché");
        }
    }

    private void selectCurrency(JComboBox<CurrencyOption> combo, String code) {
        if (code == null) return;
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (code.equalsIgnoreCase(combo.getItemAt(i).code())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }

    private void inspectSelectedConflict() {
        int r = conflictsTable.getSelectedRow();
        if (r < 0 && conflictsModel.getRowCount() > 0) r = 0;
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "No hay diferencias pendientes. ¡Todo está sincronizado!");
            return;
        }
        String id = String.valueOf(conflictsModel.getValueAt(r, 0));
        ConflictRecord found = activeConflicts.stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
        if (found == null) return;
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        ConflictDetailDialog dlg = new ConflictDetailDialog(owner, ctx, found);
        dlg.setVisible(true);
    }

    private void resolveSelected(String keep) {
        int r = conflictsTable.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona una fila de la lista.");
            return;
        }
        String id = String.valueOf(conflictsModel.getValueAt(r, 0));
        ctx.sync.resolveConflict(id, keep);
        ctx.notifyDataChanged();
    }

    public void refresh() {
        lblLanUrl.setText(ctx.lanServer.getLanUrl());
        lblLanPin.setText(ctx.deviceConfig.pairingToken());
        lblDeviceInfo.setText("PC: " + ctx.deviceConfig.deviceName() + " (" + ctx.deviceConfig.deviceId() + ") · Descubrimiento UDP :" + LanSyncServer.DISCOVERY_UDP_PORT);

        int cachedCount = ctx.currencies.getCachedRates().size();
        lblRatesMeta.setText(cachedCount + " tasas en caché · " + ctx.currencies.getLastRatesUpdate());

        Profile p = ctx.ledger.getProfile();
        if (p != null) {
            tfName.setText(p.name());
            selectCurrency(cbCurrency, p.currency());
            cbCycle.setSelectedItem(p.cycleType());
            tfMonthlySalary.setText(p.monthlySalaryCents() > 0 ? Money.formatPlainUsd(p.monthlySalaryCents()) : "");
            tfFirstHalfSalary.setText(p.firstHalfSalaryCents() > 0 ? Money.formatPlainUsd(p.firstHalfSalaryCents()) : "");
            if (p.monthlySalaryCents() > 0) {
                if ("catorcenal".equals(p.cycleType())) {
                    long catPay = p.firstHalfSalaryCents() > 0 ? p.firstHalfSalaryCents() : Math.round(p.monthlySalaryCents() * (14.0 / 30.0));
                    lblSecondHalfHint.setText("Mensual: " + Money.formatUsd(p.monthlySalaryCents())
                            + " · Pago por catorcena: " + Money.formatUsd(catPay));
                } else if ("mensual".equals(p.cycleType())) {
                    lblSecondHalfHint.setText("Ciclo mensual completo: " + Money.formatUsd(p.monthlySalaryCents()));
                } else {
                    long q1 = p.firstHalfSalaryCents() > 0 ? p.firstHalfSalaryCents() : (p.monthlySalaryCents() / 2L);
                    long q2 = p.secondHalfSalaryCents();
                    lblSecondHalfHint.setText("Mensual: " + Money.formatUsd(p.monthlySalaryCents())
                            + " (1.ª Q: " + Money.formatUsd(q1) + " · 2.ª Q: " + Money.formatUsd(q2) + ")");
                }
            } else {
                lblSecondHalfHint.setText("Ingresa tu salario mensual para calcular automáticamente");
            }
            tfCutoff.setText(String.valueOf(p.cutoffDay()));
            tfAnchor.setText(p.anchorDate());
        }

        runConversion();

        peersModel.setRowCount(0);
        for (SyncPeer sp : ctx.sync.listPeers()) {
            peersModel.addRow(new Object[]{sp.peerName(), sp.peerDeviceId(), sp.lastSyncAt(), sp.syncCount()});
        }

        conflictsModel.setRowCount(0);
        activeConflicts = ctx.sync.listConflicts(false);
        for (ConflictRecord cf : activeConflicts) {
            String when = cf.createdAt().replace("T", " ").substring(0, Math.min(16, cf.createdAt().length()));
            conflictsModel.addRow(new Object[]{
                    cf.id(),
                    ConflictDetailDialog.humanTableName(cf.tableName()),
                    ConflictDetailDialog.summarizeConflictItem(cf),
                    ConflictDetailDialog.humanWinner(cf),
                    when
            });
        }
    }
}
