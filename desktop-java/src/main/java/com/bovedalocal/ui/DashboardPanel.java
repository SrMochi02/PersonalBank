package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.util.List;

/**
 * Dashboard estilo Apple Wallet: lectura instantánea por la mirada, blanco cálido y soporte bilingüe ES/EN.
 */
public final class DashboardPanel extends JPanel {
    private final AppContext ctx;

    private final JLabel lblCycleKicker = BankingTheme.kicker("");
    private final JLabel lblCycleDates = BankingTheme.sectionTitle("—");
    private final JLabel lblCycleDaysPill = BankingTheme.statusPill("—", BankingTheme.ACCENT_SOFT, BankingTheme.ACCENT);
    private final JLabel lblAvailTitle = BankingTheme.kicker("");
    private final JLabel lblIncomeTitle = BankingTheme.kicker("");
    private final JLabel lblSpentTitle = BankingTheme.kicker("");
    private final JLabel lblHeroAvail = BankingTheme.heroValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblHeroSafe = BankingTheme.mutedLabel("");
    private final JLabel lblAntPill = BankingTheme.statusPill("", BankingTheme.AMBER_SOFT, BankingTheme.AMBER);

    private final JLabel lblCycleIncome = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblCycleIncomeSub = BankingTheme.mutedLabel("");
    private final JLabel lblCycleSpent = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblCycleSpentSub = BankingTheme.mutedLabel("");
    private final JLabel lblCycleProj = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblCycleProjSub = BankingTheme.mutedLabel("");

    private final BankingTheme.SleekProgressBar cycleProgress = new BankingTheme.SleekProgressBar();
    private final JLabel lblProgressCaption = BankingTheme.mutedLabel("");
    private final JPanel noPaycheckBanner = BankingTheme.softCard(new BorderLayout(12, 0));
    private final JLabel lblNoPaycheckSub = BankingTheme.mutedLabel("");

    private final JLabel lblCash = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblDebit = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblLiquidSub = BankingTheme.mutedLabel("");
    private final JLabel lblCreditDebt = BankingTheme.kpiValue("$0.00", BankingTheme.RED);
    private final JLabel lblCreditSub = BankingTheme.mutedLabel("");
    private final BankingTheme.SleekProgressBar creditBar = new BankingTheme.SleekProgressBar();
    private final JLabel lblSavings = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblNetWorth = BankingTheme.mutedLabel("");

    private final JLabel lblDayVal = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblDaySub = BankingTheme.mutedLabel("");
    private final JLabel lblWeekVal = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblWeekSub = BankingTheme.mutedLabel("");
    private final JLabel lblMonthVal = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblMonthSub = BankingTheme.mutedLabel("");

    private final JTextField qeAmount = BankingTheme.textField(8);
    private final JTextField qeDesc = BankingTheme.textField(14);
    private final JComboBox<AccountChoice> qeAccount = new JComboBox<>();
    private final JComboBox<String> qeCategory = BankingTheme.comboBox(I18n.localizedCategories(DEFAULT_CATEGORIES));
    private final JCheckBox qeAnt = new JCheckBox(I18n.t("dash.quick_ant"));

    private final DefaultTableModel bonusModel = new DefaultTableModel(
            new String[]{I18n.t("dash.col.date"), I18n.t("dash.col.concept"), I18n.t("dash.col.account"), I18n.t("dash.col.amount")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel recentModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("dash.col.date"), I18n.t("dash.col.concept"), I18n.t("dash.col.category"), I18n.t("dash.col.account"), I18n.t("dash.col.tag"), I18n.t("dash.col.amount")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable recentTable = new JTable(recentModel);
    private final JPanel quickTemplatesWrap = new JPanel(new BankingTheme.WrapLayout(FlowLayout.LEFT, 10, 8));

    private record AccountChoice(String id, String label) {
        @Override public String toString() { return label; }
    }

    public DashboardPanel(AppContext ctx, Runnable onOpenBonus, Runnable onOpenPaycheck) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        JPanel stack = BankingTheme.responsiveScrollStack(20, 26, 28, 26);

        // 0. BANNER OPCIÓN A: RECORDATORIO DE PAGO REAL CUANDO EL CICLO AÚN NO TIENE PAGO REGISTRADO
        noPaycheckBanner.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 4, 0, 0, BankingTheme.EMERALD),
                new EmptyBorder(12, 16, 12, 16)
        ));
        JPanel npLeft = new JPanel(new GridLayout(2, 1, 0, 2));
        npLeft.setOpaque(false);
        JLabel npTitle = new JLabel(I18n.t("dash.no_paycheck_title"));
        npTitle.setFont(BankingTheme.FONT_BOLD);
        npTitle.setForeground(BankingTheme.TEXT);
        npLeft.add(npTitle);
        npLeft.add(lblNoPaycheckSub);
        noPaycheckBanner.add(npLeft, BorderLayout.CENTER);
        JButton btnNoPaycheck = BankingTheme.emeraldButton(I18n.t("dash.no_paycheck_btn"));
        btnNoPaycheck.addActionListener(e -> onOpenPaycheck.run());
        noPaycheckBanner.add(btnNoPaycheck, BorderLayout.EAST);
        noPaycheckBanner.setVisible(false);
        stack.add(noPaycheckBanner);
        stack.add(Box.createVerticalStrut(12));

        // 1. HERO CARD
        JPanel hero = BankingTheme.card(new BorderLayout(0, 16));
        JPanel heroHeader = new JPanel(new BorderLayout());
        heroHeader.setOpaque(false);
        JPanel hLeft = new JPanel(new GridLayout(2, 1, 0, 2));
        hLeft.setOpaque(false);
        hLeft.add(lblCycleKicker);
        hLeft.add(lblCycleDates);
        JPanel hRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        hRight.setOpaque(false);
        hRight.add(lblAntPill);
        hRight.add(lblCycleDaysPill);
        heroHeader.add(hLeft, BorderLayout.WEST);
        heroHeader.add(hRight, BorderLayout.EAST);
        hero.add(heroHeader, BorderLayout.NORTH);

        JPanel heroMid = new JPanel(new GridLayout(1, 4, 18, 0));
        heroMid.setOpaque(false);

        JPanel mainMetric = new JPanel(new GridLayout(3, 1, 0, 2));
        mainMetric.setOpaque(false);
        mainMetric.add(lblAvailTitle);
        mainMetric.add(lblHeroAvail);
        mainMetric.add(lblHeroSafe);
        heroMid.add(mainMetric);
        heroMid.add(miniMetric(lblIncomeTitle, lblCycleIncome, lblCycleIncomeSub));
        heroMid.add(miniMetric(lblSpentTitle, lblCycleSpent, lblCycleSpentSub));
        heroMid.add(miniMetric(BankingTheme.kicker(I18n.t("dash.real_savings_month")), lblCycleProj, lblCycleProjSub));
        hero.add(heroMid, BorderLayout.CENTER);

        JPanel heroFoot = new JPanel(new BorderLayout(0, 6));
        heroFoot.setOpaque(false);
        heroFoot.add(cycleProgress, BorderLayout.NORTH);
        heroFoot.add(lblProgressCaption, BorderLayout.SOUTH);
        hero.add(heroFoot, BorderLayout.SOUTH);

        stack.add(hero);
        stack.add(Box.createVerticalStrut(16));

        // 2. CUENTAS
        JPanel accRow = new JPanel(new GridLayout(1, 4, 14, 0));
        accRow.setOpaque(false);
        accRow.add(accountCard(I18n.t("dash.card.cash"), BankingTheme.EMERALD, lblCash, BankingTheme.mutedLabel(I18n.t("dash.card.cash_sub")), null));
        accRow.add(accountCard(I18n.t("dash.card.debit"), BankingTheme.ACCENT, lblDebit, lblLiquidSub, null));
        accRow.add(accountCard(I18n.t("dash.card.credit"), BankingTheme.RED, lblCreditDebt, lblCreditSub, creditBar));
        accRow.add(accountCard(I18n.t("dash.card.savings"), new Color(0x58, 0x56, 0xD6), lblSavings, lblNetWorth, null));
        stack.add(accRow);
        stack.add(Box.createVerticalStrut(16));

        // 3. RITMO DE GASTO
        JPanel rhythmCard = BankingTheme.card(new GridLayout(1, 3, 0, 0));
        rhythmCard.add(rhythmCol(I18n.t("dash.today"), lblDayVal, lblDaySub, true));
        rhythmCard.add(rhythmCol(I18n.t("dash.this_week"), lblWeekVal, lblWeekSub, true));
        rhythmCard.add(rhythmCol(I18n.t("dash.this_month"), lblMonthVal, lblMonthSub, false));
        stack.add(rhythmCard);
        stack.add(Box.createVerticalStrut(16));

        // 4. REGISTRO RÁPIDO + BONOS
        JPanel midRow = new JPanel(new GridLayout(1, 2, 16, 0));
        midRow.setOpaque(false);

        JPanel quickCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel qHead = new JPanel(new BorderLayout());
        qHead.setOpaque(false);
        qHead.add(BankingTheme.sectionTitle(I18n.t("dash.quick_title")), BorderLayout.WEST);
        qHead.add(BankingTheme.mutedLabel(I18n.t("dash.quick_sub")), BorderLayout.EAST);
        quickCard.add(qHead, BorderLayout.NORTH);

        JPanel qForm = new JPanel(new GridLayout(3, 2, 10, 10));
        qForm.setOpaque(false);
        BankingTheme.styleCombo(qeAccount);
        qeAnt.setBackground(BankingTheme.CARD);
        qeAnt.setForeground(BankingTheme.AMBER);
        qeAnt.setFont(BankingTheme.FONT_BOLD);

        qForm.add(labeled(I18n.tf("dash.quick_amount", Money.getActiveCurrencyCode()), qeAmount));
        qForm.add(labeled(I18n.t("dash.quick_desc"), qeDesc));
        qForm.add(labeled(I18n.t("dash.quick_account"), qeAccount));
        qForm.add(labeled(I18n.t("dash.quick_category"), qeCategory));
        qForm.add(qeAnt);
        JButton btnQuickSave = BankingTheme.primaryButton(I18n.t("dash.quick_save"));
        btnQuickSave.addActionListener(e -> submitQuickExpense());
        qForm.add(btnQuickSave);
        quickCard.add(qForm, BorderLayout.CENTER);
        midRow.add(quickCard);

        JPanel bonusCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel bHead = new JPanel(new BorderLayout());
        bHead.setOpaque(false);
        bHead.add(BankingTheme.sectionTitle(I18n.t("dash.bonuses_title")), BorderLayout.WEST);
        JButton btnAddBonus = BankingTheme.emeraldButton(I18n.t("dash.bonuses_add"));
        btnAddBonus.addActionListener(e -> onOpenBonus.run());
        bHead.add(btnAddBonus, BorderLayout.EAST);
        bonusCard.add(bHead, BorderLayout.NORTH);

        JTable bonusTable = new JTable(bonusModel);
        BankingTheme.styleTable(bonusTable);
        bonusTable.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane bsp = BankingTheme.cleanScroll(bonusTable);
        bsp.setPreferredSize(new Dimension(200, 145));
        bonusCard.add(bsp, BorderLayout.CENTER);
        midRow.add(bonusCard);

        stack.add(midRow);
        stack.add(Box.createVerticalStrut(16));

        // 4.5 GASTOS RÁPIDOS / RECURRENTES (1 CLIC EN +)
        JPanel qeCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel qeHead = new JPanel(new BorderLayout(10, 0));
        qeHead.setOpaque(false);
        JPanel qeTitles = new JPanel(new GridLayout(2, 1, 0, 2));
        qeTitles.setOpaque(false);
        qeTitles.add(BankingTheme.sectionTitle(I18n.t("qe.title")));
        qeTitles.add(BankingTheme.mutedLabel(I18n.t("qe.sub")));
        qeHead.add(qeTitles, BorderLayout.CENTER);
        JButton btnNewQe = BankingTheme.primaryButton(I18n.t("qe.new_btn"));
        btnNewQe.addActionListener(e -> openNewQuickTemplateDialog());
        qeHead.add(btnNewQe, BorderLayout.EAST);
        qeCard.add(qeHead, BorderLayout.NORTH);
        quickTemplatesWrap.setOpaque(false);
        qeCard.add(quickTemplatesWrap, BorderLayout.CENTER);
        stack.add(qeCard);
        stack.add(Box.createVerticalStrut(16));

        // 5. ÚLTIMOS MOVIMIENTOS
        JPanel recentCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel rHead = new JPanel(new BorderLayout());
        rHead.setOpaque(false);
        rHead.add(BankingTheme.sectionTitle(I18n.t("dash.recent_title")), BorderLayout.WEST);
        JPanel rBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rBtns.setOpaque(false);
        JButton btnTrash = BankingTheme.amberButton(I18n.t("trash.btn"));
        btnTrash.addActionListener(e -> new TrashDialog((Frame) SwingUtilities.getWindowAncestor(this), ctx).setVisible(true));
        JButton btnEditRecent = BankingTheme.secondaryButton(I18n.t("dash.recent_edit"));
        btnEditRecent.addActionListener(e -> editSelectedRecent());
        rBtns.add(btnTrash);
        rBtns.add(btnEditRecent);
        rHead.add(rBtns, BorderLayout.EAST);
        recentCard.add(rHead, BorderLayout.NORTH);

        BankingTheme.styleTable(recentTable);
        recentTable.getColumnModel().getColumn(0).setMinWidth(0);
        recentTable.getColumnModel().getColumn(0).setMaxWidth(0);
        recentTable.getColumnModel().getColumn(6).setCellRenderer(BankingTheme.rightMonoRenderer());
        recentTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) editSelectedRecent();
            }
        });
        JScrollPane rsp = BankingTheme.cleanScroll(recentTable);
        rsp.setPreferredSize(new Dimension(400, 210));
        recentCard.add(rsp, BorderLayout.CENTER);
        stack.add(recentCard);

        add(BankingTheme.wrapResponsiveScroll(stack), BorderLayout.CENTER);
    }

    public void focusQuickExpense() {
        qeAmount.requestFocusInWindow();
    }

    private void editSelectedRecent() {
        int r = recentTable.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, I18n.t("dash.recent_select_err"));
            return;
        }
        String id = String.valueOf(recentModel.getValueAt(r, 0));
        TransactionRecord tx = ctx.ledger.getTransaction(id);
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        new EditTransactionDialog(owner, ctx, tx).setVisible(true);
    }

    private void submitQuickExpense() {
        try {
            long cents = Money.parseUsdToCents(qeAmount.getText());
            String desc = qeDesc.getText().trim();
            AccountChoice acc = (AccountChoice) qeAccount.getSelectedItem();
            if (acc == null) throw new IllegalStateException(I18n.t("dash.err_no_profile"));
            if (desc.isBlank()) throw new IllegalArgumentException(I18n.t("dash.err_no_desc"));

            ctx.ledger.recordTransaction(
                    "expense", acc.id(), null, cents,
                    I18n.categoryToCanonical(String.valueOf(qeCategory.getSelectedItem())), "",
                    desc, Ids.nowIso(), qeAnt.isSelected(), "", null
            );
            qeAmount.setText("");
            qeDesc.setText("");
            qeAnt.setSelected(false);
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("dash.err_save_title"), JOptionPane.ERROR_MESSAGE);
        }
    }

    public void refresh() {
        LocalDate today = LocalDate.now();
        CycleSummary cy = ctx.analytics.getCycleSummary(today);
        BalancesSummary bal = ctx.ledger.getBalancesSummary();
        QuickViews qv = ctx.analytics.getQuickViews(today);

        String ctype = cy.cycle().cycleType().toLowerCase();
        String keySuffix = "mensual".equals(ctype) ? "monthly" : ("quincenal".equals(ctype) ? "semimonthly" : "biweekly");

        lblCycleKicker.setText(I18n.tf("dash.cycle_active", I18n.cycleTypeLabel(ctype).toUpperCase()));
        lblAvailTitle.setText(I18n.t("dash.avail." + keySuffix));
        lblIncomeTitle.setText(I18n.t("dash.income." + keySuffix));
        lblSpentTitle.setText(I18n.t("dash.spent." + keySuffix));
        lblCycleDates.setText(cy.cycle().label());
        lblCycleDaysPill.setText(I18n.tf("dash.days_pill", cy.elapsedDays(), cy.cycle().totalDays(), cy.remainingDays()));
        lblAntPill.setText(I18n.tf("dash.ant_pill", Money.formatUsd(cy.antExpensesCents()), cy.antSharePct()));

        noPaycheckBanner.setVisible(!cy.hasPaycheckInCycle());
        if (!cy.hasPaycheckInCycle()) {
            lblNoPaycheckSub.setText(cy.expectedSalaryCents() > 0
                    ? I18n.tf("dash.no_paycheck_sub_ref", Money.formatUsd(cy.expectedSalaryCents()))
                    : I18n.t("dash.no_paycheck_sub"));
        }

        boolean pendingPaycheckWithFunds = !cy.hasPaycheckInCycle() && cy.availableInCycleCents() < 0 && bal.liquidAvailableCents() >= 0;
        if (pendingPaycheckWithFunds) {
            lblHeroAvail.setText(Money.formatUsd(bal.liquidAvailableCents()));
            lblHeroAvail.setForeground(BankingTheme.TEXT);
            lblHeroSafe.setText(I18n.t("dash.pending_pay_safe"));
        } else {
            lblHeroAvail.setText(Money.formatUsd(cy.availableInCycleCents()));
            lblHeroAvail.setForeground(cy.availableInCycleCents() >= 0 ? BankingTheme.TEXT : BankingTheme.RED);
            lblHeroSafe.setText(I18n.tf("dash.safe_daily", Money.formatUsd(cy.dailySafeSpendCents())));
        }

        lblCycleIncome.setText(Money.formatUsd(cy.totalIncomeCents()));
        lblCycleIncomeSub.setText(I18n.tf("dash.salary_bonuses", Money.formatUsd(cy.otherIncomeCents()), Money.formatUsd(cy.bonusesCents())));
        lblCycleSpent.setText(Money.formatUsd(cy.totalExpensesCents()));
        lblCycleSpentSub.setText(I18n.tf("dash.liquid_credit", Money.formatUsd(cy.liquidExpensesCents()), Money.formatUsd(cy.creditExpensesCents())));

        RealSavingsMetrics rsm = ctx.analytics.getRealSavingsMetrics(today);
        lblCycleProj.setText(Money.formatUsd(rsm.realSavedMonthCents()));
        lblCycleProj.setForeground(rsm.realSavedMonthCents() > 0 ? BankingTheme.EMERALD : BankingTheme.MUTED);
        if (rsm.realisticMonthlyProjectionCents() > 0) {
            lblCycleProjSub.setText(I18n.tf("dash.real_pace", Money.formatUsd(rsm.realisticMonthlyProjectionCents())));
        } else {
            lblCycleProjSub.setText(I18n.t("dash.no_goal_deposits"));
        }

        if (pendingPaycheckWithFunds) {
            cycleProgress.setProgress(0, BankingTheme.ACCENT);
            lblProgressCaption.setText(I18n.tf("dash.pending_pay_caption", Money.formatUsd(bal.liquidAvailableCents())));
        } else {
            int pct = cy.totalIncomeCents() > 0 ? (int) Math.min(100, Math.round((cy.totalExpensesCents() * 100.0) / cy.totalIncomeCents())) : 0;
            cycleProgress.setProgress(pct, pct > 95 ? BankingTheme.RED : pct > 75 ? BankingTheme.AMBER : BankingTheme.ACCENT);
            lblProgressCaption.setText(I18n.tf("dash.consumed_caption", pct, I18n.t("dash.phrase." + keySuffix)));
        }

        lblCash.setText(Money.formatUsd(bal.cashCents()));
        lblDebit.setText(Money.formatUsd(bal.debitCents()));
        lblLiquidSub.setText(I18n.tf("dash.card.liquid_total", Money.formatUsd(bal.liquidAvailableCents())));
        lblCreditDebt.setText(Money.formatUsd(bal.creditDebtCents()));
        lblCreditSub.setText(I18n.tf("dash.card.credit_sub", Money.formatUsd(bal.creditAvailableCents()), Money.formatUsd(bal.creditLimitCents())));
        int credPct = bal.creditLimitCents() > 0 ? (int) Math.min(100, Math.round((bal.creditDebtCents() * 100.0) / bal.creditLimitCents())) : 0;
        creditBar.setProgress(credPct, credPct >= 80 ? BankingTheme.RED : credPct >= 50 ? BankingTheme.AMBER : BankingTheme.EMERALD);
        VaultSummary vs = ctx.vault.getVaultSummary(today);
        long totalSavingsAll = bal.savingsCents() + vs.totalSavedCents();
        lblSavings.setText(Money.formatUsd(totalSavingsAll));
        lblNetWorth.setText(I18n.tf("dash.card.savings_sub", Money.formatUsd(vs.totalSavedCents()), Money.formatUsd(bal.netWorthCents() + vs.totalSavedCents())));

        lblDayVal.setText(Money.formatUsd(qv.day().expensesCents()));
        lblDaySub.setText(I18n.tf("dash.rhythm_sub", qv.day().expenseCount(), Money.formatUsd(qv.day().antExpensesCents())));
        lblWeekVal.setText(Money.formatUsd(qv.week().expensesCents()));
        lblWeekSub.setText(I18n.tf("dash.rhythm_sub", qv.week().expenseCount(), Money.formatUsd(qv.week().antExpensesCents())));
        lblMonthVal.setText(Money.formatUsd(qv.month().expensesCents()));
        lblMonthSub.setText(I18n.tf("dash.rhythm_month_sub", qv.month().expenseCount(), Money.formatUsd(qv.month().creditExpensesCents())));

        AccountChoice prev = (AccountChoice) qeAccount.getSelectedItem();
        qeAccount.removeAllItems();
        for (AccountBalance a : bal.accounts()) {
            qeAccount.addItem(new AccountChoice(a.id(), I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")"));
        }
        if (prev != null) {
            for (int i = 0; i < qeAccount.getItemCount(); i++) {
                if (qeAccount.getItemAt(i).id().equals(prev.id())) {
                    qeAccount.setSelectedIndex(i);
                    break;
                }
            }
        }

        bonusModel.setRowCount(0);
        for (BonusEvent b : cy.bonusEvents()) {
            bonusModel.addRow(new Object[]{
                    b.occurredAt().substring(0, Math.min(10, b.occurredAt().length())),
                    b.description(), I18n.accountNameLabel(b.accountName()), "+" + Money.formatUsd(b.amountCents())
            });
        }

        recentModel.setRowCount(0);
        List<TransactionRecord> recent = ctx.ledger.listTransactions(null, null, false, 12);
        for (TransactionRecord t : recent) {
            String sign = "expense".equals(t.txType()) ? "-" : "transfer".equals(t.txType()) ? "→ " : "+";
            String label = !t.description().isBlank() ? t.description() : (!t.items().isEmpty() ? t.items().get(0).productName() : I18n.categoryLabel(t.category()));
            recentModel.addRow(new Object[]{
                    t.id(),
                    t.occurredAt().replace("T", " ").substring(0, Math.min(16, t.occurredAt().length())),
                    label, I18n.categoryLabel(t.category()),
                    I18n.accountNameLabel(t.accountName()) + (!t.targetAccountName().isBlank() ? " → " + I18n.accountNameLabel(t.targetAccountName()) : ""),
                    t.isAntExpense() ? I18n.t("dash.tag.ant") : I18n.txTypeLabel(t.txType()),
                    sign + Money.formatUsd(t.totalCents())
            });
        }
        refreshQuickTemplates();
    }

    private void refreshQuickTemplates() {
        quickTemplatesWrap.removeAll();
        var list = ctx.extras.listQuickExpenses();
        if (list.isEmpty()) {
            quickTemplatesWrap.add(BankingTheme.mutedLabel(I18n.t("qe.empty")));
        } else {
            for (var q : list) {
                JPanel pill = BankingTheme.softCard(new BorderLayout(10, 0));
                pill.setBorder(new EmptyBorder(8, 12, 8, 10));
                JPanel info = new JPanel(new GridLayout(2, 1, 0, 1));
                info.setOpaque(false);
                JLabel nm = new JLabel(q.name() + " · " + Money.formatUsd(q.amountCents()));
                nm.setFont(BankingTheme.FONT_BOLD);
                nm.setForeground(BankingTheme.TEXT);
                JLabel sub = BankingTheme.mutedLabel(I18n.categoryLabel(q.category()));
                info.add(nm);
                info.add(sub);
                pill.add(info, BorderLayout.CENTER);

                JPanel acts = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
                acts.setOpaque(false);
                BankingTheme.AppleButton btnPlus = BankingTheme.primaryButton("+");
                btnPlus.setBorder(new EmptyBorder(5, 11, 5, 11));
                btnPlus.addActionListener(e -> {
                    ctx.extras.triggerQuickExpense(q.id());
                    ctx.notifyDataChanged();
                    JOptionPane.showMessageDialog(this, I18n.tf("qe.recorded", q.name(), Money.formatUsd(q.amountCents())));
                });
                BankingTheme.AppleButton btnDel = BankingTheme.dangerButton("×");
                btnDel.setBorder(new EmptyBorder(5, 9, 5, 9));
                btnDel.addActionListener(e -> {
                    ctx.extras.deleteQuickExpense(q.id());
                    ctx.notifyDataChanged();
                });
                acts.add(btnPlus);
                acts.add(btnDel);
                pill.add(acts, BorderLayout.EAST);
                quickTemplatesWrap.add(pill);
            }
        }
        quickTemplatesWrap.revalidate();
        quickTemplatesWrap.repaint();
    }

    private void openNewQuickTemplateDialog() {
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, I18n.t("qe.dlg_title"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(20, 24, 18, 24));
        root.add(BankingTheme.sectionTitle(I18n.t("qe.dlg_title")), BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());
        JTextField tfNm = BankingTheme.textField(18);
        JTextField tfAmt = BankingTheme.textField(10);
        JComboBox<String> cbC = BankingTheme.comboBox(I18n.localizedCategories(DEFAULT_CATEGORIES));
        JComboBox<AccountChoice> cbA = new JComboBox<>();
        BankingTheme.styleCombo(cbA);
        for (AccountBalance a : ctx.ledger.getBalancesSummary().accounts()) {
            cbA.addItem(new AccountChoice(a.id(), I18n.accountNameLabel(a.name())));
        }
        JCheckBox chkA = new JCheckBox(I18n.t("dash.quick_ant"));
        chkA.setBackground(BankingTheme.CARD);
        chkA.setForeground(BankingTheme.AMBER);

        BankingTheme.addFormRow(form, 0, I18n.t("qe.name"), tfNm);
        BankingTheme.addFormRow(form, 1, I18n.tf("edit.amount", Money.getActiveCurrencyCode()), tfAmt);
        BankingTheme.addFormRow(form, 2, I18n.t("dash.quick_cat"), cbC);
        BankingTheme.addFormRow(form, 3, I18n.t("dash.quick_acc"), cbA);
        BankingTheme.addFormRow(form, 4, I18n.t("edit.tag"), chkA);
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        foot.setOpaque(false);
        JButton btnC = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnC.addActionListener(e -> dlg.dispose());
        JButton btnS = BankingTheme.primaryButton(I18n.t("app.save"));
        btnS.addActionListener(e -> {
            try {
                AccountChoice ac = (AccountChoice) cbA.getSelectedItem();
                if (ac == null) return;
                ctx.extras.saveQuickExpense(
                        null, tfNm.getText(), Money.parseUsdToCents(tfAmt.getText()),
                        I18n.categoryToCanonical(String.valueOf(cbC.getSelectedItem())),
                        ac.id(), chkA.isSelected(), "monthly"
                );
                ctx.notifyDataChanged();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        foot.add(btnC);
        foot.add(btnS);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        BankingTheme.sizeDialogComfortably(dlg, owner, 520, 380);
        dlg.setVisible(true);
    }

    private JPanel miniMetric(JLabel kickerLabel, JLabel val, JLabel sub) {
        JPanel p = new JPanel(new GridLayout(3, 1, 0, 2));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 1, 0, 0, BankingTheme.BORDER),
                new EmptyBorder(0, 16, 0, 0)
        ));
        p.add(kickerLabel);
        p.add(val);
        p.add(sub);
        return p;
    }

    private JPanel accountCard(String title, Color dotColor, JLabel val, JLabel sub, JComponent extraBar) {
        JPanel c = BankingTheme.card(new BorderLayout(0, 6));
        c.add(BankingTheme.colorDotTitle(title, dotColor), BorderLayout.NORTH);
        JPanel mid = new JPanel(new GridLayout(2, 1, 0, 2));
        mid.setOpaque(false);
        mid.add(val);
        mid.add(sub);
        c.add(mid, BorderLayout.CENTER);
        if (extraBar != null) c.add(extraBar, BorderLayout.SOUTH);
        return c;
    }

    private JPanel rhythmCol(String title, JLabel val, JLabel sub, boolean rightDivider) {
        JPanel p = new JPanel(new GridLayout(3, 1, 0, 3));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 0, rightDivider ? 1 : 0, BankingTheme.BORDER),
                new EmptyBorder(2, 16, 2, 16)
        ));
        p.add(BankingTheme.kicker(title));
        p.add(val);
        p.add(sub);
        return p;
    }

    private JPanel labeled(String text, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(text);
        l.setForeground(BankingTheme.MUTED);
        l.setFont(BankingTheme.FONT_KICKER);
        p.add(l, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }
}
