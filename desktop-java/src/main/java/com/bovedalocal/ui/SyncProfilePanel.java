package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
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
 * Panel de Sincronización LAN, Idioma (ES/EN), Perfil Financiero (160+ monedas) y Conversor API.
 */
public final class SyncProfilePanel extends JPanel {
    private final AppContext ctx;

    private record LangOpt(String code, String label) { @Override public String toString() { return label; } }
    private record CycleOpt(String code, String label) { @Override public String toString() { return label; } }

    private final JLabel lblLanUrl = BankingTheme.kpiValue("—", BankingTheme.ACCENT);
    private final JLabel lblLanPin = BankingTheme.kpiValue("—", BankingTheme.TEXT);
    private final JLabel lblDeviceInfo = BankingTheme.mutedLabel("");

    private final JComboBox<LangOpt> cbLang = new JComboBox<>(new LangOpt[]{
            new LangOpt("es", "Español"),
            new LangOpt("en", "English")
    });
    private final JTextField tfName = BankingTheme.textField(16);
    private final JComboBox<CurrencyOption> cbCurrency;
    private final JComboBox<CycleOpt> cbCycle = new JComboBox<>(new CycleOpt[]{
            new CycleOpt("mensual", I18n.t("cycle.monthly")),
            new CycleOpt("quincenal", I18n.t("cycle.semimonthly")),
            new CycleOpt("catorcenal", I18n.t("cycle.biweekly"))
    });
    private final JTextField tfMonthlySalary = BankingTheme.textField(12);
    private final JTextField tfFirstHalfSalary = BankingTheme.textField(12);
    private final JLabel lblSecondHalfHint = BankingTheme.mutedLabel("");
    private final JTextField tfCutoff = BankingTheme.textField(8);
    private final JTextField tfAnchor = BankingTheme.textField(14);

    private final JTextField tfConvAmt = BankingTheme.textField(10);
    private final JComboBox<CurrencyOption> cbConvFrom;
    private final JComboBox<CurrencyOption> cbConvTo;
    private final JLabel lblConvResult = BankingTheme.kpiValue("—", BankingTheme.EMERALD);
    private final JLabel lblRatesMeta = BankingTheme.mutedLabel("");

    private final DefaultTableModel peersModel = new DefaultTableModel(
            new String[]{I18n.t("sync.col.mobile"), "ID", I18n.t("sync.col.last_sync"), I18n.t("sync.col.syncs")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel conflictsModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("sync.col.what"), I18n.t("sync.col.detail"), I18n.t("sync.col.state"), I18n.t("sync.col.when")}, 0) {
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
        BankingTheme.styleCombo(cbLang);
        BankingTheme.styleCombo(cbCycle);
        BankingTheme.styleCombo(cbCurrency);
        BankingTheme.styleCombo(cbConvFrom);
        BankingTheme.styleCombo(cbConvTo);
        cbLang.setSelectedIndex(I18n.isEnglish() ? 1 : 0);

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setBackground(BankingTheme.BG);
        stack.setBorder(new EmptyBorder(20, 26, 26, 26));

        JPanel topGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        topGrid.setOpaque(false);

        JPanel lanCard = BankingTheme.card(new BorderLayout(0, 12));
        lanCard.add(BankingTheme.sectionTitle(I18n.t("sync.lan_title")), BorderLayout.NORTH);
        JPanel lanBody = new JPanel(new GridLayout(3, 1, 0, 10));
        lanBody.setOpaque(false);
        lanBody.add(BankingTheme.mutedLabel(I18n.t("sync.lan_sub")));

        JPanel pairRow = new JPanel(new GridLayout(1, 2, 12, 0));
        pairRow.setOpaque(false);
        JPanel urlBox = BankingTheme.softCard(new GridLayout(2, 1, 0, 3));
        urlBox.add(BankingTheme.kicker(I18n.t("sync.lan_url")));
        urlBox.add(lblLanUrl);
        JPanel pinBox = BankingTheme.softCard(new GridLayout(2, 1, 0, 3));
        pinBox.add(BankingTheme.kicker(I18n.t("sync.lan_pin")));
        pinBox.add(lblLanPin);
        pairRow.add(urlBox);
        pairRow.add(pinBox);
        lanBody.add(pairRow);
        lanBody.add(lblDeviceInfo);
        lanCard.add(lanBody, BorderLayout.CENTER);
        topGrid.add(lanCard);

        JPanel profCard = BankingTheme.card(new BorderLayout(0, 12));
        profCard.add(BankingTheme.sectionTitle(I18n.t("sync.prof_title")), BorderLayout.NORTH);
        JPanel pf = new JPanel(new GridBagLayout());
        pf.setOpaque(false);
        BankingTheme.addFormRow(pf, 0, I18n.t("sync.lang"), cbLang);
        BankingTheme.addFormRow(pf, 1, I18n.t("sync.holder"), tfName);
        BankingTheme.addFormRow(pf, 2, I18n.t("sync.currency"), cbCurrency);
        BankingTheme.addFormRow(pf, 3, I18n.t("sync.cycle"), cbCycle);
        BankingTheme.addFormRow(pf, 4, I18n.t("sync.monthly_sal"), tfMonthlySalary);
        BankingTheme.addFormRow(pf, 5, I18n.t("sync.half_sal"), tfFirstHalfSalary);
        BankingTheme.addFormRow(pf, 6, I18n.t("sync.dist"), lblSecondHalfHint);
        BankingTheme.addFormRow(pf, 7, I18n.t("sync.cutoff"), tfCutoff);
        BankingTheme.addFormRow(pf, 8, I18n.t("sync.anchor"), tfAnchor);
        profCard.add(pf, BorderLayout.CENTER);

        JButton btnSaveProf = BankingTheme.primaryButton(I18n.t("sync.save_prof"));
        btnSaveProf.addActionListener(e -> {
            try {
                CurrencyOption cOpt = (CurrencyOption) cbCurrency.getSelectedItem();
                CycleOpt cyOpt = (CycleOpt) cbCycle.getSelectedItem();
                LangOpt lOpt = (LangOpt) cbLang.getSelectedItem();
                long monthlyCents = Money.parseUsdToCents(tfMonthlySalary.getText());
                long q1Cents = Money.parseUsdToCents(tfFirstHalfSalary.getText());
                ctx.ledger.updateProfileSettings(
                        tfName.getText(),
                        cOpt != null ? cOpt.code() : "USD",
                        cyOpt != null ? cyOpt.code() : "mensual",
                        Integer.parseInt(tfCutoff.getText().trim()),
                        tfAnchor.getText().trim(),
                        monthlyCents,
                        q1Cents
                );
                if (lOpt != null && !lOpt.code().equals(I18n.getLang())) {
                    I18n.setLang(lOpt.code());
                } else {
                    ctx.notifyDataChanged();
                }
                JOptionPane.showMessageDialog(this, I18n.t("sync.prof_saved"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        JPanel pfFoot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        pfFoot.setOpaque(false);
        pfFoot.add(btnSaveProf);
        profCard.add(pfFoot, BorderLayout.SOUTH);
        topGrid.add(profCard);

        stack.add(topGrid);
        stack.add(Box.createVerticalStrut(16));

        JPanel fxCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel fxHead = new JPanel(new BorderLayout());
        fxHead.setOpaque(false);
        fxHead.add(BankingTheme.sectionTitle(I18n.t("sync.fx_title")), BorderLayout.WEST);
        JPanel fxRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        fxRight.setOpaque(false);
        fxRight.add(lblRatesMeta);
        JButton btnFetchRates = BankingTheme.emeraldButton(I18n.t("sync.fx_update"));
        btnFetchRates.addActionListener(e -> fetchRatesAsync(btnFetchRates));
        fxRight.add(btnFetchRates);
        fxHead.add(fxRight, BorderLayout.EAST);
        fxCard.add(fxHead, BorderLayout.NORTH);

        JPanel fxForm = new JPanel(new GridBagLayout());
        fxForm.setOpaque(false);
        tfConvAmt.setText("100.00");
        selectCurrency(cbConvFrom, "USD");
        selectCurrency(cbConvTo, "EUR");
        BankingTheme.addFormRow(fxForm, 0, I18n.t("sync.fx_amount"), tfConvAmt);
        BankingTheme.addFormRow(fxForm, 1, I18n.t("sync.fx_from"), cbConvFrom);
        BankingTheme.addFormRow(fxForm, 2, I18n.t("sync.fx_to"), cbConvTo);

        JPanel fxMid = new JPanel(new BorderLayout(20, 0));
        fxMid.setOpaque(false);
        fxMid.add(fxForm, BorderLayout.CENTER);

        JPanel fxResBox = BankingTheme.softCard(new GridLayout(3, 1, 0, 6));
        fxResBox.setPreferredSize(new Dimension(280, 120));
        fxResBox.add(BankingTheme.kicker(I18n.t("sync.fx_est")));
        fxResBox.add(lblConvResult);
        JButton btnConvert = BankingTheme.primaryButton(I18n.t("sync.fx_btn"));
        btnConvert.addActionListener(e -> runConversion());
        fxResBox.add(btnConvert);
        fxMid.add(fxResBox, BorderLayout.EAST);
        fxCard.add(fxMid, BorderLayout.CENTER);

        stack.add(fxCard);
        stack.add(Box.createVerticalStrut(16));

        JPanel bottomGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        bottomGrid.setOpaque(false);

        JPanel peersCard = BankingTheme.card(new BorderLayout(0, 10));
        peersCard.add(BankingTheme.sectionTitle(I18n.t("sync.peers_title")), BorderLayout.NORTH);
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
        cfTitleBox.add(BankingTheme.sectionTitle(I18n.t("sync.cf_title")));
        cfTitleBox.add(BankingTheme.mutedLabel(I18n.t("sync.cf_sub")));
        cfHead.add(cfTitleBox, BorderLayout.WEST);
        JPanel cfBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        cfBtns.setOpaque(false);
        JButton btnInspect = BankingTheme.primaryButton(I18n.t("sync.cf_inspect"));
        btnInspect.addActionListener(e -> inspectSelectedConflict());
        JButton btnKeepWinner = BankingTheme.secondaryButton(I18n.t("sync.cf_keep"));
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
        BankingTheme.styleScrollPane(scroll, BankingTheme.BG);
        add(scroll, BorderLayout.CENTER);
    }

    private void fetchRatesAsync(JButton btn) {
        btn.setEnabled(false);
        btn.setText(I18n.t("sync.fx_updating"));
        Thread.ofVirtual().start(() -> {
            try {
                SyncRatesResult res = ctx.currencies.fetchAndCacheRatesFromApi();
                SwingUtilities.invokeLater(() -> {
                    btn.setEnabled(true);
                    btn.setText(I18n.t("sync.fx_update"));
                    refresh();
                    runConversion();
                    JOptionPane.showMessageDialog(this, I18n.tf("sync.fx_updated", res.count()), I18n.t("sync.fx_updated_title"), JOptionPane.INFORMATION_MESSAGE);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    btn.setEnabled(true);
                    btn.setText(I18n.t("sync.fx_update"));
                    JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("sync.fx_offline"), JOptionPane.WARNING_MESSAGE);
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
            lblConvResult.setText(I18n.t("sync.fx_nocache"));
        }
    }

    private void selectCurrency(JComboBox<CurrencyOption> combo, String code) {
        if (code == null) return;
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (code.equalsIgnoreCase(combo.getItemAt(i).code())) { combo.setSelectedIndex(i); return; }
        }
    }

    private void selectCycle(String code) {
        for (int i = 0; i < cbCycle.getItemCount(); i++) {
            if (cbCycle.getItemAt(i).code().equalsIgnoreCase(code)) { cbCycle.setSelectedIndex(i); return; }
        }
    }

    private void inspectSelectedConflict() {
        int r = conflictsTable.getSelectedRow();
        if (r < 0 && conflictsModel.getRowCount() > 0) r = 0;
        if (r < 0) { JOptionPane.showMessageDialog(this, I18n.t("sync.cf_none")); return; }
        String id = String.valueOf(conflictsModel.getValueAt(r, 0));
        ConflictRecord found = activeConflicts.stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
        if (found == null) return;
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        new ConflictDetailDialog(owner, ctx, found).setVisible(true);
    }

    private void resolveSelected(String keep) {
        int r = conflictsTable.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this, I18n.t("sync.cf_pick")); return; }
        String id = String.valueOf(conflictsModel.getValueAt(r, 0));
        ctx.sync.resolveConflict(id, keep);
        ctx.notifyDataChanged();
    }

    public void refresh() {
        lblLanUrl.setText(ctx.lanServer.getLanUrl());
        lblLanPin.setText(ctx.deviceConfig.pairingToken());
        lblDeviceInfo.setText("PC: " + ctx.deviceConfig.deviceName() + " (" + ctx.deviceConfig.deviceId() + ") · UDP :" + LanSyncServer.DISCOVERY_UDP_PORT);

        int cachedCount = ctx.currencies.getCachedRates().size();
        lblRatesMeta.setText(cachedCount + " · " + ctx.currencies.getLastRatesUpdate());

        Profile p = ctx.ledger.getProfile();
        if (p != null) {
            tfName.setText(p.name());
            selectCurrency(cbCurrency, p.currency());
            selectCycle(p.cycleType());
            tfMonthlySalary.setText(p.monthlySalaryCents() > 0 ? Money.formatPlainUsd(p.monthlySalaryCents()) : "");
            tfFirstHalfSalary.setText(p.firstHalfSalaryCents() > 0 ? Money.formatPlainUsd(p.firstHalfSalaryCents()) : "");
            if (p.monthlySalaryCents() > 0) {
                if ("catorcenal".equals(p.cycleType())) {
                    long catPay = p.firstHalfSalaryCents() > 0 ? p.firstHalfSalaryCents() : Math.round(p.monthlySalaryCents() * (14.0 / 30.0));
                    lblSecondHalfHint.setText(I18n.tf("sync.dist.cat", Money.formatUsd(p.monthlySalaryCents()), Money.formatUsd(catPay)));
                } else if ("mensual".equals(p.cycleType())) {
                    lblSecondHalfHint.setText(I18n.tf("sync.dist.month", Money.formatUsd(p.monthlySalaryCents())));
                } else {
                    long q1 = p.firstHalfSalaryCents() > 0 ? p.firstHalfSalaryCents() : (p.monthlySalaryCents() / 2L);
                    long q2 = p.secondHalfSalaryCents();
                    lblSecondHalfHint.setText(I18n.tf("sync.dist.semi", Money.formatUsd(p.monthlySalaryCents()), Money.formatUsd(q1), Money.formatUsd(q2)));
                }
            } else {
                lblSecondHalfHint.setText(I18n.t("sync.dist.hint"));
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
