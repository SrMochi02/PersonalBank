package com.bovedalocal.ui;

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
 * Análisis Determinista (Sin IA) estilo Apple Light: limpio, claro y enfocado en decisiones de recorte.
 */
public final class AnalyticsPanel extends JPanel {
    private final AppContext ctx;
    private boolean monthlyMode = true;

    private final BankingTheme.AppleButton btnMonthly = BankingTheme.primaryButton("Reporte Mensual");
    private final BankingTheme.AppleButton btnWeekly = BankingTheme.secondaryButton("Reporte Semanal");

    private final JLabel lblIncome = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblSpent = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblActualSav = BankingTheme.kpiValue("$0.00", BankingTheme.ACCENT);
    private final JLabel lblProjSav = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblRange = BankingTheme.mutedLabel("");
    private final JLabel lblAnt = BankingTheme.mutedLabel("");

    private final DefaultTableModel top3Model = new DefaultTableModel(
            new String[]{"#", "Categoría Excedida", "Gastado", "Umbral", "Origen", "Exceso", "%"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel cutsModel = new DefaultTableModel(
            new String[]{"Producto / Ítem", "Categoría", "Veces", "Total", "Motivo", "Ahorro Est."}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel budgetModel = new DefaultTableModel(
            new String[]{"ID", "Categoría", "Periodo", "Límite USD"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };

    private final JComboBox<String> cbBudCat = BankingTheme.comboBox(DEFAULT_CATEGORIES);
    private final JTextField tfBudLimit = BankingTheme.textField(8);
    private final JComboBox<String> cbBudPeriod = BankingTheme.comboBox(new String[]{"monthly", "cycle"});
    private final JTable budgetTable = new JTable(budgetModel);

    public AnalyticsPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout(0, 16));
        setBackground(BankingTheme.BG);
        setBorder(new EmptyBorder(20, 26, 22, 26));

        JPanel topCard = BankingTheme.card(new BorderLayout(0, 14));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle("Capacidad de Ahorro y Proyección"), BorderLayout.WEST);

        JPanel toggle = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        toggle.setOpaque(false);
        btnMonthly.addActionListener(e -> { monthlyMode = true; updateToggleStyle(); refresh(); });
        btnWeekly.addActionListener(e -> { monthlyMode = false; updateToggleStyle(); refresh(); });
        toggle.add(btnMonthly);
        toggle.add(btnWeekly);
        head.add(toggle, BorderLayout.EAST);
        topCard.add(head, BorderLayout.NORTH);

        JPanel kpis = new JPanel(new GridLayout(1, 4, 0, 0));
        kpis.setOpaque(false);
        kpis.add(kpiCol("INGRESOS", lblIncome, lblRange, true));
        kpis.add(kpiCol("GASTO ACUMULADO", lblSpent, lblAnt, true));
        kpis.add(kpiCol("AHORRO ACTUAL", lblActualSav, BankingTheme.mutedLabel("Ingresos menos gastos"), true));
        kpis.add(kpiCol("AHORRO PROYECTADO", lblProjSav, BankingTheme.mutedLabel("Proyección determinista"), false));
        topCard.add(kpis, BorderLayout.CENTER);
        add(topCard, BorderLayout.NORTH);

        JPanel midGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        midGrid.setOpaque(false);

        JPanel top3Card = BankingTheme.card(new BorderLayout(0, 10));
        top3Card.add(BankingTheme.colorDotTitle("TOP 3 CATEGORÍAS POR ENCIMA DEL PRESUPUESTO", BankingTheme.RED), BorderLayout.NORTH);
        JTable t3 = new JTable(top3Model);
        BankingTheme.styleTable(t3);
        t3.getColumnModel().getColumn(2).setCellRenderer(BankingTheme.rightMonoRenderer());
        t3.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        t3.getColumnModel().getColumn(5).setCellRenderer(BankingTheme.rightMonoRenderer());
        top3Card.add(BankingTheme.cleanScroll(t3), BorderLayout.CENTER);
        midGrid.add(top3Card);

        JPanel cutsCard = BankingTheme.card(new BorderLayout(0, 10));
        cutsCard.add(BankingTheme.colorDotTitle("CANDIDATOS DETERMINISTAS A RECORTAR", BankingTheme.AMBER), BorderLayout.NORTH);
        JTable tc = new JTable(cutsModel);
        BankingTheme.styleTable(tc);
        tc.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        tc.getColumnModel().getColumn(5).setCellRenderer(BankingTheme.rightMonoRenderer());
        cutsCard.add(BankingTheme.cleanScroll(tc), BorderLayout.CENTER);
        midGrid.add(cutsCard);
        add(midGrid, BorderLayout.CENTER);

        JPanel budCard = BankingTheme.card(new BorderLayout(0, 10));
        budCard.setPreferredSize(new Dimension(400, 195));
        JPanel budTop = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        budTop.setOpaque(false);
        budTop.add(BankingTheme.sectionTitle("Umbrales por Categoría"));
        budTop.add(cbBudCat);
        budTop.add(BankingTheme.mutedLabel("Límite $:"));
        budTop.add(tfBudLimit);
        budTop.add(cbBudPeriod);
        JButton btnSaveBud = BankingTheme.primaryButton("Guardar");
        btnSaveBud.addActionListener(e -> {
            try {
                ctx.analytics.setCategoryBudget(
                        (String) cbBudCat.getSelectedItem(),
                        Money.parseUsdToCents(tfBudLimit.getText()),
                        (String) cbBudPeriod.getSelectedItem()
                );
                tfBudLimit.setText("");
                ctx.notifyDataChanged();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        JButton btnDelBud = BankingTheme.dangerButton("Borrar");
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
        budCard.add(BankingTheme.cleanScroll(budgetTable), BorderLayout.CENTER);
        add(budCard, BorderLayout.SOUTH);
    }

    private void updateToggleStyle() {
        if (monthlyMode) {
            btnMonthly.setPalette(BankingTheme.ACCENT, new Color(0x00, 0x5E, 0xC4), Color.WHITE);
            btnWeekly.setPalette(BankingTheme.NEUTRAL_BTN, new Color(0xDC, 0xDC, 0xE3), BankingTheme.TEXT);
        } else {
            btnWeekly.setPalette(BankingTheme.ACCENT, new Color(0x00, 0x5E, 0xC4), Color.WHITE);
            btnMonthly.setPalette(BankingTheme.NEUTRAL_BTN, new Color(0xDC, 0xDC, 0xE3), BankingTheme.TEXT);
        }
    }

    public void refresh() {
        PeriodReport rep = monthlyMode
                ? ctx.analytics.getMonthlyReport(LocalDate.now())
                : ctx.analytics.getWeeklyReport(LocalDate.now());

        lblIncome.setText(Money.formatUsd(rep.totalIncomeCents()));
        lblRange.setText((monthlyMode ? "Mes: " : "Semana: ") + rep.startDate() + " a " + rep.endDate());
        lblSpent.setText(Money.formatUsd(rep.totalExpensesCents()));
        lblAnt.setText("Hormiga: " + Money.formatUsd(rep.antExpensesCents()) + " · Ahorro " + rep.savingsRatePct() + "%");
        lblActualSav.setText(Money.formatUsd(rep.netSavingsActualCents()));
        lblProjSav.setText(Money.formatUsd(rep.projectedNetSavingsCents()));
        lblProjSav.setForeground(rep.projectedNetSavingsCents() >= 0 ? BankingTheme.EMERALD : BankingTheme.RED);

        top3Model.setRowCount(0);
        int rank = 1;
        for (CategoryStatus st : rep.top3OverBudget()) {
            top3Model.addRow(new Object[]{
                    "#" + rank++,
                    st.category(),
                    Money.formatUsd(st.spentCents()),
                    st.thresholdCents() != null ? Money.formatUsd(st.thresholdCents()) : "—",
                    "presupuesto".equals(st.thresholdSource()) ? "Presupuesto" : "Histórico",
                    "+" + Money.formatUsd(st.excessCents()),
                    "+" + st.excessPct() + "%"
            });
        }

        cutsModel.setRowCount(0);
        for (CutCandidate cc : rep.cutCandidates()) {
            cutsModel.addRow(new Object[]{
                    cc.productName(), cc.category(), cc.occurrences() + "x",
                    Money.formatUsd(cc.totalCents()), cc.reason(), Money.formatUsd(cc.suggestedSavingCents())
            });
        }

        budgetModel.setRowCount(0);
        for (CategoryBudget b : ctx.analytics.listCategoryBudgets()) {
            budgetModel.addRow(new Object[]{
                    b.id(), b.category(), "monthly".equals(b.periodType()) ? "Mensual" : "Por Ciclo", Money.formatUsd(b.limitCents())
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
