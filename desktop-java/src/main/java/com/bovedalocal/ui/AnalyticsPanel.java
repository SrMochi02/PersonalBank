package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;

/**
 * Análisis Determinista (100% sin IA, ES/EN): ahorro REAL y plan concreto de recortes ejecutable en cualquier momento.
 */
public final class AnalyticsPanel extends JPanel {
    private final AppContext ctx;
    private String scope = "cycle";

    private record PeriodOpt(String code, String label) { @Override public String toString() { return label; } }

    private final BankingTheme.AppleButton btnCycle = BankingTheme.primaryButton(I18n.t("an.btn_cycle"));
    private final BankingTheme.AppleButton btnMonthly = BankingTheme.secondaryButton(I18n.t("an.btn_month"));
    private final BankingTheme.AppleButton btnAll = BankingTheme.secondaryButton(I18n.t("an.btn_all"));
    private final BankingTheme.AppleButton btnRunNow = BankingTheme.emeraldButton(I18n.t("an.btn_run"));

    private final JLabel lblTimingNote = BankingTheme.mutedLabel("");
    private final JLabel lblIncome = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblSpent = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblRealSaved = BankingTheme.kpiValue("$0.00", BankingTheme.ACCENT);
    private final JLabel lblExtraPotential = BankingTheme.kpiValue("+$0.00", BankingTheme.EMERALD);
    private final JLabel lblRange = BankingTheme.mutedLabel("");
    private final JLabel lblAnt = BankingTheme.mutedLabel("");
    private final JLabel lblRealSub = BankingTheme.mutedLabel("");
    private final JLabel lblExtraSub = BankingTheme.mutedLabel("");

    private final JPanel tipsBox = new JPanel();
    private final ChartsWidgets.DonutChartPanel donutChart = new ChartsWidgets.DonutChartPanel();
    private final ChartsWidgets.DailyBarsChartPanel barsChart = new ChartsWidgets.DailyBarsChartPanel();

    private final DefaultTableModel cutsModel = new DefaultTableModel(
            new String[]{I18n.t("an.col.cut_what"), I18n.t("dash.col.category"), I18n.t("an.col.times"), I18n.t("an.col.spent"), I18n.t("an.col.why"), I18n.t("an.col.extra")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel catModel = new DefaultTableModel(
            new String[]{I18n.t("dash.col.category"), I18n.t("an.col.spent"), I18n.t("an.col.share"), I18n.t("an.col.status")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel budgetModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("dash.col.category"), I18n.t("an.col.period"), I18n.t("an.limit").replace(":", "")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };

    private final JComboBox<String> cbBudCat = BankingTheme.comboBox(I18n.localizedCategories(DEFAULT_CATEGORIES));
    private final JTextField tfBudLimit = BankingTheme.textField(8);
    private final JComboBox<PeriodOpt> cbBudPeriod = new JComboBox<>(new PeriodOpt[]{
            new PeriodOpt("monthly", I18n.t("an.period.monthly")),
            new PeriodOpt("cycle", I18n.t("an.period.cycle"))
    });
    private final JTable budgetTable = new JTable(budgetModel);

    public AnalyticsPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);
        BankingTheme.styleCombo(cbBudPeriod);

        JPanel stack = BankingTheme.responsiveScrollStack(18, 24, 22, 24);

        JPanel topCard = BankingTheme.card(new BorderLayout(0, 12));
        topCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel head = new JPanel(new BorderLayout(10, 6));
        head.setOpaque(false);
        JPanel hLeft = new JPanel(new GridLayout(2, 1, 0, 2));
        hLeft.setOpaque(false);
        hLeft.add(BankingTheme.sectionTitle(I18n.t("an.title")));
        hLeft.add(lblTimingNote);

        JPanel toggle = new JPanel(new BankingTheme.WrapLayout(FlowLayout.RIGHT, 6, 2));
        toggle.setOpaque(false);
        btnCycle.addActionListener(e -> { scope = "cycle"; updateToggleStyle(); refresh(); });
        btnMonthly.addActionListener(e -> { scope = "monthly"; updateToggleStyle(); refresh(); });
        btnAll.addActionListener(e -> { scope = "all"; updateToggleStyle(); refresh(); });
        btnRunNow.addActionListener(e -> {
            refresh();
            JOptionPane.showMessageDialog(this, I18n.t("an.done_msg"), I18n.t("an.done_title"), JOptionPane.INFORMATION_MESSAGE);
        });
        toggle.add(btnCycle);
        toggle.add(btnMonthly);
        toggle.add(btnAll);
        toggle.add(btnRunNow);
        head.add(hLeft, BorderLayout.CENTER);
        head.add(toggle, BorderLayout.EAST);
        topCard.add(head, BorderLayout.NORTH);

        JPanel kpis = new JPanel(new GridLayout(1, 4, 0, 0));
        kpis.setOpaque(false);
        kpis.add(kpiCol(I18n.t("an.kpi.income"), lblIncome, lblRange, true));
        kpis.add(kpiCol(I18n.t("an.kpi.spent"), lblSpent, lblAnt, true));
        kpis.add(kpiCol(I18n.t("an.kpi.real_saved"), lblRealSaved, lblRealSub, true));
        kpis.add(kpiCol(I18n.t("an.kpi.extra"), lblExtraPotential, lblExtraSub, false));
        topCard.add(kpis, BorderLayout.CENTER);

        tipsBox.setLayout(new BoxLayout(tipsBox, BoxLayout.Y_AXIS));
        tipsBox.setBackground(BankingTheme.CARD_ALT);
        tipsBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BankingTheme.BORDER, 1, true),
                new EmptyBorder(8, 12, 8, 12)
        ));
        topCard.add(tipsBox, BorderLayout.SOUTH);
        stack.add(topCard);
        stack.add(Box.createVerticalStrut(14));

        // GRÁFICAS VECTORIALES NATIVAS (DONA POR CATEGORÍA + BARRAS 7 DÍAS)
        JPanel chartsGrid = new JPanel(new GridLayout(1, 2, 14, 0));
        chartsGrid.setOpaque(false);
        chartsGrid.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel donutCard = BankingTheme.card(new BorderLayout(0, 8));
        donutCard.add(BankingTheme.colorDotTitle(I18n.t("chart.donut_title"), BankingTheme.ACCENT), BorderLayout.NORTH);
        donutCard.add(donutChart, BorderLayout.CENTER);
        chartsGrid.add(donutCard);

        JPanel barsCard = BankingTheme.card(new BorderLayout(0, 8));
        barsCard.add(BankingTheme.colorDotTitle(I18n.t("chart.bars_title"), BankingTheme.EMERALD), BorderLayout.NORTH);
        barsCard.add(barsChart, BorderLayout.CENTER);
        chartsGrid.add(barsCard);

        stack.add(chartsGrid);
        stack.add(Box.createVerticalStrut(14));

        JPanel midGrid = new JPanel(new GridLayout(1, 2, 14, 0));
        midGrid.setOpaque(false);
        midGrid.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel cutsCard = BankingTheme.card(new BorderLayout(0, 8));
        cutsCard.add(BankingTheme.colorDotTitle(I18n.t("an.cuts_title"), BankingTheme.AMBER), BorderLayout.NORTH);
        JTable tc = new JTable(cutsModel);
        BankingTheme.styleTable(tc);
        tc.getColumnModel().getColumn(0).setPreferredWidth(150);
        tc.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        tc.getColumnModel().getColumn(5).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane spCuts = BankingTheme.cleanScroll(tc);
        spCuts.setPreferredSize(new Dimension(320, 260));
        cutsCard.add(spCuts, BorderLayout.CENTER);
        midGrid.add(cutsCard);

        JPanel catCard = BankingTheme.card(new BorderLayout(0, 8));
        catCard.add(BankingTheme.colorDotTitle(I18n.t("an.cats_title"), BankingTheme.ACCENT), BorderLayout.NORTH);
        JTable tcat = new JTable(catModel);
        BankingTheme.styleTable(tcat);
        tcat.getColumnModel().getColumn(1).setCellRenderer(BankingTheme.rightMonoRenderer());
        tcat.getColumnModel().getColumn(2).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane spCat = BankingTheme.cleanScroll(tcat);
        spCat.setPreferredSize(new Dimension(320, 260));
        catCard.add(spCat, BorderLayout.CENTER);
        midGrid.add(catCard);
        stack.add(midGrid);
        stack.add(Box.createVerticalStrut(14));

        JPanel budCard = BankingTheme.card(new BorderLayout(0, 8));
        budCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel budTop = new JPanel(new BankingTheme.WrapLayout(FlowLayout.LEFT, 10, 4));
        budTop.setOpaque(false);
        budTop.add(BankingTheme.sectionTitle(I18n.t("an.budgets_title")));
        budTop.add(cbBudCat);
        budTop.add(BankingTheme.mutedLabel(I18n.t("an.limit")));
        budTop.add(tfBudLimit);
        budTop.add(cbBudPeriod);
        JButton btnSaveBud = BankingTheme.primaryButton(I18n.t("app.save"));
        btnSaveBud.addActionListener(e -> {
            try {
                PeriodOpt po = (PeriodOpt) cbBudPeriod.getSelectedItem();
                ctx.analytics.setCategoryBudget(
                        I18n.categoryToCanonical(String.valueOf(cbBudCat.getSelectedItem())),
                        Money.parseUsdToCents(tfBudLimit.getText()),
                        po != null ? po.code() : "monthly"
                );
                tfBudLimit.setText("");
                ctx.notifyDataChanged();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton btnDelBud = BankingTheme.dangerButton(I18n.t("app.delete"));
        btnDelBud.addActionListener(e -> {
            int r = budgetTable.getSelectedRow();
            if (r >= 0) {
                ctx.analytics.deleteCategoryBudget(String.valueOf(budgetModel.getValueAt(r, 0)));
                ctx.notifyDataChanged();
            }
        });
        budTop.add(btnSaveBud);
        budTop.add(btnDelBud);
        budCard.add(budTop, BorderLayout.NORTH);

        BankingTheme.styleTable(budgetTable);
        budgetTable.getColumnModel().getColumn(0).setMinWidth(0);
        budgetTable.getColumnModel().getColumn(0).setMaxWidth(0);
        budgetTable.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane spBud = BankingTheme.cleanScroll(budgetTable);
        spBud.setPreferredSize(new Dimension(400, 145));
        budCard.add(spBud, BorderLayout.CENTER);
        stack.add(budCard);
        add(BankingTheme.wrapResponsiveScroll(stack), BorderLayout.CENTER);
    }

    private void updateToggleStyle() {
        setBtnActive(btnCycle, "cycle".equals(scope));
        setBtnActive(btnMonthly, "monthly".equals(scope));
        setBtnActive(btnAll, "all".equals(scope));
    }

    private void setBtnActive(BankingTheme.AppleButton b, boolean active) {
        if (active) b.setPalette(BankingTheme.ACCENT, BankingTheme.ACCENT_HOVER, Color.WHITE);
        else b.setPalette(BankingTheme.NEUTRAL_BTN, BankingTheme.NEUTRAL_HOVER, BankingTheme.TEXT);
    }

    public void refresh() {
        SavingsDiagnosis diag = ctx.analytics.runSavingsDiagnosis(scope, LocalDate.now());

        lblTimingNote.setText(diag.timingAdvice());
        lblIncome.setText(Money.formatUsd(diag.incomeCents()));
        lblRange.setText(diag.periodLabel());
        lblSpent.setText(Money.formatUsd(diag.spentCents()));
        lblAnt.setText(I18n.t("dash.tag.ant") + ": " + Money.formatUsd(diag.antCents()));

        lblRealSaved.setText(Money.formatUsd(diag.realSavedPeriodCents()));
        lblRealSub.setText(diag.realisticMonthlySavingsCents() > 0
                ? I18n.tf("an.real_pace", Money.formatUsd(diag.realisticMonthlySavingsCents()))
                : I18n.t("an.real_only"));

        lblExtraPotential.setText("+" + Money.formatUsd(diag.extraSavingsPotentialCents()));
        lblExtraSub.setText(I18n.tf("an.extra_sub", Money.formatUsd(diag.projectedMonthlyWithCutsCents())));

        tipsBox.removeAll();
        for (String tip : diag.actionTips()) {
            JLabel l = new JLabel("• " + tip);
            l.setFont(BankingTheme.FONT_BODY);
            l.setForeground(BankingTheme.TEXT);
            l.setAlignmentX(Component.LEFT_ALIGNMENT);
            tipsBox.add(l);
            tipsBox.add(Box.createVerticalStrut(3));
        }
        tipsBox.revalidate();
        tipsBox.repaint();

        cutsModel.setRowCount(0);
        for (CutCandidate cc : diag.cutCandidates()) {
            cutsModel.addRow(new Object[]{
                    cc.productName(), I18n.categoryLabel(cc.category()), cc.occurrences() + "x",
                    Money.formatUsd(cc.totalCents()), cc.reason(), "+" + Money.formatUsd(cc.suggestedSavingCents())
            });
        }

        catModel.setRowCount(0);
        java.util.List<ChartsWidgets.Slice> slices = new java.util.ArrayList<>();
        for (CategoryStatus st : diag.categoryBreakdown()) {
            if (st.spentCents() <= 0) continue;
            String localizedCat = I18n.categoryLabel(st.category());
            slices.add(new ChartsWidgets.Slice(localizedCat, st.spentCents()));
            double share = diag.incomeCents() > 0 ? Math.round((st.spentCents() * 1000.0) / diag.incomeCents()) / 10.0 : 0.0;
            String status = st.exceeded()
                    ? I18n.tf("an.status.exceeded", Money.formatUsd(st.excessCents()))
                    : (st.thresholdCents() != null ? I18n.tf("an.status.within", Money.formatUsd(st.thresholdCents())) : I18n.t("an.status.none"));
            catModel.addRow(new Object[]{
                    localizedCat, Money.formatUsd(st.spentCents()), share + "%", status
            });
        }
        donutChart.setData(slices);
        barsChart.setData(ctx.extras.getLast7DaysSpend(LocalDate.now()));

        budgetModel.setRowCount(0);
        for (CategoryBudget b : ctx.analytics.listCategoryBudgets()) {
            budgetModel.addRow(new Object[]{
                    b.id(), I18n.categoryLabel(b.category()), "monthly".equals(b.periodType()) ? I18n.t("an.period.monthly") : I18n.t("an.period.cycle"), Money.formatUsd(b.limitCents())
            });
        }
    }

    private JPanel kpiCol(String title, JLabel val, JLabel sub, boolean divider) {
        JPanel p = new JPanel(new GridLayout(3, 1, 0, 3));
        p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 0, divider ? 1 : 0, BankingTheme.BORDER),
                new EmptyBorder(0, 14, 0, 14)
        ));
        p.add(BankingTheme.kicker(title));
        p.add(val);
        p.add(sub);
        return p;
    }
}
