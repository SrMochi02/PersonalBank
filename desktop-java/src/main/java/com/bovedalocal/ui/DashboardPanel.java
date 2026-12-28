package com.bovedalocal.ui;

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
 * Dashboard estilo Apple Wallet: lectura instantánea por la mirada, blanco cálido y jerarquía limpia.
 */
public final class DashboardPanel extends JPanel {
    private final AppContext ctx;

    // Hero del ciclo (títulos dinámicos según mensual / quincenal / catorcenal)
    private final JLabel lblCycleKicker = BankingTheme.kicker("CICLO ACTIVO");
    private final JLabel lblCycleDates = BankingTheme.sectionTitle("—");
    private final JLabel lblCycleDaysPill = BankingTheme.statusPill("—", BankingTheme.ACCENT_SOFT, BankingTheme.ACCENT);
    private final JLabel lblAvailTitle = BankingTheme.kicker("DISPONIBLE DEL CICLO");
    private final JLabel lblIncomeTitle = BankingTheme.kicker("INGRESOS DEL CICLO");
    private final JLabel lblSpentTitle = BankingTheme.kicker("GASTADO EN EL CICLO");
    private final JLabel lblHeroAvail = BankingTheme.heroValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblHeroSafe = BankingTheme.mutedLabel("Tope diario seguro: $0.00/día");
    private final JLabel lblAntPill = BankingTheme.statusPill("Hormiga: $0.00", BankingTheme.AMBER_SOFT, BankingTheme.AMBER);

    private final JLabel lblCycleIncome = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblCycleIncomeSub = BankingTheme.mutedLabel("Salario $0.00 · Bonos $0.00");
    private final JLabel lblCycleSpent = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblCycleSpentSub = BankingTheme.mutedLabel("Líquido $0.00 · Crédito $0.00");
    private final JLabel lblCycleProj = BankingTheme.kpiValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblCycleProjSub = BankingTheme.mutedLabel("Capacidad ahorro: 0%");

    private final BankingTheme.SleekProgressBar cycleProgress = new BankingTheme.SleekProgressBar();
    private final JLabel lblProgressCaption = BankingTheme.mutedLabel("Uso del presupuesto del ciclo: 0%");

    // 4 cuentas separadas
    private final JLabel lblCash = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblDebit = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblLiquidSub = BankingTheme.mutedLabel("Total líquido: $0.00");
    private final JLabel lblCreditDebt = BankingTheme.kpiValue("$0.00", BankingTheme.RED);
    private final JLabel lblCreditSub = BankingTheme.mutedLabel("Disp: $0.00 / Límite: $0.00");
    private final BankingTheme.SleekProgressBar creditBar = new BankingTheme.SleekProgressBar();
    private final JLabel lblSavings = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblNetWorth = BankingTheme.mutedLabel("Patrimonio neto: $0.00");

    // Vistas rápidas unificadas
    private final JLabel lblDayVal = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblDaySub = BankingTheme.mutedLabel("");
    private final JLabel lblWeekVal = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblWeekSub = BankingTheme.mutedLabel("");
    private final JLabel lblMonthVal = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblMonthSub = BankingTheme.mutedLabel("");

    // Registro rápido
    private final JTextField qeAmount = BankingTheme.textField(8);
    private final JTextField qeDesc = BankingTheme.textField(14);
    private final JComboBox<AccountChoice> qeAccount = new JComboBox<>();
    private final JComboBox<String> qeCategory = BankingTheme.comboBox(DEFAULT_CATEGORIES);
    private final JCheckBox qeAnt = new JCheckBox("Marcar como Gasto Hormiga");

    private final DefaultTableModel bonusModel = new DefaultTableModel(new String[]{"Fecha", "Concepto", "Cuenta", "Monto"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final DefaultTableModel recentModel = new DefaultTableModel(new String[]{"ID", "Fecha", "Concepto", "Categoría", "Cuenta", "Etiqueta", "Monto"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable recentTable = new JTable(recentModel);

    private record AccountChoice(String id, String label) {
        @Override public String toString() { return label; }
    }

    public DashboardPanel(AppContext ctx, Runnable onOpenBonus) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        JPanel stack = new JPanel();
        stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
        stack.setBackground(BankingTheme.BG);
        stack.setBorder(new EmptyBorder(20, 26, 28, 26));

        // 1. HERO CARD (Estilo Apple Wallet)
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
        heroMid.add(miniMetric(BankingTheme.kicker("AHORRO REAL DEL MES"), lblCycleProj, lblCycleProjSub));
        hero.add(heroMid, BorderLayout.CENTER);

        JPanel heroFoot = new JPanel(new BorderLayout(0, 6));
        heroFoot.setOpaque(false);
        heroFoot.add(cycleProgress, BorderLayout.NORTH);
        heroFoot.add(lblProgressCaption, BorderLayout.SOUTH);
        hero.add(heroFoot, BorderLayout.SOUTH);

        stack.add(hero);
        stack.add(Box.createVerticalStrut(16));

        // 2. CUENTAS (SEPARACIÓN ESTRICTA)
        JPanel accRow = new JPanel(new GridLayout(1, 4, 14, 0));
        accRow.setOpaque(false);
        accRow.add(accountCard("EFECTIVO", BankingTheme.EMERALD, lblCash, BankingTheme.mutedLabel("Saldo físico líquido"), null));
        accRow.add(accountCard("DÉBITO", BankingTheme.ACCENT, lblDebit, lblLiquidSub, null));
        accRow.add(accountCard("CRÉDITO (DEUDA)", BankingTheme.RED, lblCreditDebt, lblCreditSub, creditBar));
        accRow.add(accountCard("AHORROS", new Color(0x58, 0x56, 0xD6), lblSavings, lblNetWorth, null));
        stack.add(accRow);
        stack.add(Box.createVerticalStrut(16));

        // 3. RITMO DE GASTO UNIFICADO (Hoy · Esta Semana · Este Mes)
        JPanel rhythmCard = BankingTheme.card(new GridLayout(1, 3, 0, 0));
        rhythmCard.add(rhythmCol("HOY", lblDayVal, lblDaySub, true));
        rhythmCard.add(rhythmCol("ESTA SEMANA", lblWeekVal, lblWeekSub, true));
        rhythmCard.add(rhythmCol("ESTE MES", lblMonthVal, lblMonthSub, false));
        stack.add(rhythmCard);
        stack.add(Box.createVerticalStrut(16));

        // 4. REGISTRO RÁPIDO + BONOS DEL CICLO
        JPanel midRow = new JPanel(new GridLayout(1, 2, 16, 0));
        midRow.setOpaque(false);

        JPanel quickCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel qHead = new JPanel(new BorderLayout());
        qHead.setOpaque(false);
        qHead.add(BankingTheme.sectionTitle("Registro Rápido"), BorderLayout.WEST);
        qHead.add(BankingTheme.mutedLabel("En segundos"), BorderLayout.EAST);
        quickCard.add(qHead, BorderLayout.NORTH);

        JPanel qForm = new JPanel(new GridLayout(3, 2, 10, 10));
        qForm.setOpaque(false);
        BankingTheme.styleCombo(qeAccount);
        qeAnt.setBackground(BankingTheme.CARD);
        qeAnt.setForeground(BankingTheme.AMBER);
        qeAnt.setFont(BankingTheme.FONT_BOLD);

        qForm.add(labeled("Monto USD ($)", qeAmount));
        qForm.add(labeled("Producto / Concepto", qeDesc));
        qForm.add(labeled("Cuenta / Pago", qeAccount));
        qForm.add(labeled("Categoría", qeCategory));
        qForm.add(qeAnt);
        JButton btnQuickSave = BankingTheme.primaryButton("Guardar Gasto");
        btnQuickSave.addActionListener(e -> submitQuickExpense());
        qForm.add(btnQuickSave);
        quickCard.add(qForm, BorderLayout.CENTER);
        midRow.add(quickCard);

        JPanel bonusCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel bHead = new JPanel(new BorderLayout());
        bHead.setOpaque(false);
        bHead.add(BankingTheme.sectionTitle("Bonos Auditados del Ciclo"), BorderLayout.WEST);
        JButton btnAddBonus = BankingTheme.emeraldButton("+ Agregar Bono");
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

        // 5. ÚLTIMOS MOVIMIENTOS (doble clic o botón Editar para corregir todo al instante)
        JPanel recentCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel rHead = new JPanel(new BorderLayout());
        rHead.setOpaque(false);
        rHead.add(BankingTheme.sectionTitle("Movimientos Recientes (doble clic para editar)"), BorderLayout.WEST);
        JButton btnEditRecent = BankingTheme.secondaryButton("Editar seleccionado");
        btnEditRecent.addActionListener(e -> editSelectedRecent());
        rHead.add(btnEditRecent, BorderLayout.EAST);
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

        JScrollPane pageScroll = new JScrollPane(stack);
        pageScroll.setBorder(null);
        pageScroll.getVerticalScrollBar().setUnitIncrement(18);
        pageScroll.getViewport().setBackground(BankingTheme.BG);
        add(pageScroll, BorderLayout.CENTER);
    }

    public void focusQuickExpense() {
        qeAmount.requestFocusInWindow();
    }

    private void editSelectedRecent() {
        int r = recentTable.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona un movimiento reciente para editarlo.");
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
            if (acc == null) throw new IllegalStateException("Configura primero tu perfil financiero");
            if (desc.isBlank()) throw new IllegalArgumentException("Ingresa un producto o concepto");

            ctx.ledger.recordTransaction(
                    "expense", acc.id(), null, cents,
                    (String) qeCategory.getSelectedItem(), "",
                    desc, Ids.nowIso(), qeAnt.isSelected(), "", null
            );
            qeAmount.setText("");
            qeDesc.setText("");
            qeAnt.setSelected(false);
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error al registrar gasto", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void refresh() {
        LocalDate today = LocalDate.now();
        CycleSummary cy = ctx.analytics.getCycleSummary(today);
        BalancesSummary bal = ctx.ledger.getBalancesSummary();
        QuickViews qv = ctx.analytics.getQuickViews(today);

        String ctype = cy.cycle().cycleType().toLowerCase();
        String incomeLabel = switch (ctype) {
            case "mensual" -> "INGRESOS MENSUALES";
            case "quincenal" -> "INGRESOS QUINCENALES";
            case "catorcenal" -> "INGRESOS CATORCENALES";
            default -> "INGRESOS DEL CICLO";
        };
        String availLabel = switch (ctype) {
            case "mensual" -> "DISPONIBLE DEL MES";
            case "quincenal" -> "DISPONIBLE DE LA QUINCENA";
            case "catorcenal" -> "DISPONIBLE DE LA CATORCENA";
            default -> "DISPONIBLE DEL CICLO";
        };
        String spentLabel = switch (ctype) {
            case "mensual" -> "GASTADO EN EL MES";
            case "quincenal" -> "GASTADO EN LA QUINCENA";
            case "catorcenal" -> "GASTADO EN LA CATORCENA";
            default -> "GASTADO EN EL CICLO";
        };
        String incomePhrase = switch (ctype) {
            case "mensual" -> "ingresos mensuales";
            case "quincenal" -> "ingresos quincenales";
            case "catorcenal" -> "ingresos catorcenales";
            default -> "ingresos del ciclo activo";
        };

        lblCycleKicker.setText("CICLO " + cy.cycle().cycleType().toUpperCase() + " ACTIVO");
        lblAvailTitle.setText(availLabel);
        lblIncomeTitle.setText(incomeLabel);
        lblSpentTitle.setText(spentLabel);
        lblCycleDates.setText(cy.cycle().label());
        lblCycleDaysPill.setText("Día " + cy.elapsedDays() + " de " + cy.cycle().totalDays() + " · Restan " + cy.remainingDays() + "d");
        lblAntPill.setText("Hormiga: " + Money.formatUsd(cy.antExpensesCents()) + " (" + cy.antSharePct() + "%)");

        lblHeroAvail.setText(Money.formatUsd(cy.availableInCycleCents()));
        lblHeroAvail.setForeground(cy.availableInCycleCents() >= 0 ? BankingTheme.TEXT : BankingTheme.RED);
        lblHeroSafe.setText("Tope diario seguro: " + Money.formatUsd(cy.dailySafeSpendCents()) + "/día");

        lblCycleIncome.setText(Money.formatUsd(cy.totalIncomeCents()));
        lblCycleIncomeSub.setText("Salario " + Money.formatUsd(cy.baseSalaryCents()) + " · Bonos " + Money.formatUsd(cy.bonusesCents()));
        lblCycleSpent.setText(Money.formatUsd(cy.totalExpensesCents()));
        lblCycleSpentSub.setText("Líquido " + Money.formatUsd(cy.liquidExpensesCents()) + " · Crédito " + Money.formatUsd(cy.creditExpensesCents()));
        RealSavingsMetrics rsm = ctx.analytics.getRealSavingsMetrics(today);
        lblCycleProj.setText(Money.formatUsd(rsm.realSavedMonthCents()));
        lblCycleProj.setForeground(rsm.realSavedMonthCents() > 0 ? BankingTheme.EMERALD : BankingTheme.MUTED);
        if (rsm.realisticMonthlyProjectionCents() > 0) {
            lblCycleProjSub.setText("Ritmo real: ~" + Money.formatUsd(rsm.realisticMonthlyProjectionCents()) + "/mes (Metas)");
        } else {
            lblCycleProjSub.setText("Sin aportes aún a Metas este mes");
        }

        int pct = cy.totalIncomeCents() > 0 ? (int) Math.min(100, Math.round((cy.totalExpensesCents() * 100.0) / cy.totalIncomeCents())) : 0;
        cycleProgress.setProgress(pct, pct > 95 ? BankingTheme.RED : pct > 75 ? BankingTheme.AMBER : BankingTheme.ACCENT);
        lblProgressCaption.setText("Has consumido el " + pct + "% de tus " + incomePhrase + ".");

        lblCash.setText(Money.formatUsd(bal.cashCents()));
        lblDebit.setText(Money.formatUsd(bal.debitCents()));
        lblLiquidSub.setText("Líquido total: " + Money.formatUsd(bal.liquidAvailableCents()));
        lblCreditDebt.setText(Money.formatUsd(bal.creditDebtCents()));
        lblCreditSub.setText("Disp: " + Money.formatUsd(bal.creditAvailableCents()) + " / " + Money.formatUsd(bal.creditLimitCents()));
        int credPct = bal.creditLimitCents() > 0 ? (int) Math.min(100, Math.round((bal.creditDebtCents() * 100.0) / bal.creditLimitCents())) : 0;
        creditBar.setProgress(credPct, credPct >= 80 ? BankingTheme.RED : credPct >= 50 ? BankingTheme.AMBER : BankingTheme.EMERALD);
        VaultSummary vs = ctx.vault.getVaultSummary(today);
        long totalSavingsAll = bal.savingsCents() + vs.totalSavedCents();
        lblSavings.setText(Money.formatUsd(totalSavingsAll));
        lblNetWorth.setText("En Metas: " + Money.formatUsd(vs.totalSavedCents()) + " · Neto: " + Money.formatUsd(bal.netWorthCents() + vs.totalSavedCents()));

        lblDayVal.setText(Money.formatUsd(qv.day().expensesCents()));
        lblDaySub.setText(qv.day().expenseCount() + " mov · Hormiga " + Money.formatUsd(qv.day().antExpensesCents()));
        lblWeekVal.setText(Money.formatUsd(qv.week().expensesCents()));
        lblWeekSub.setText(qv.week().expenseCount() + " mov · Hormiga " + Money.formatUsd(qv.week().antExpensesCents()));
        lblMonthVal.setText(Money.formatUsd(qv.month().expensesCents()));
        lblMonthSub.setText(qv.month().expenseCount() + " mov · Crédito " + Money.formatUsd(qv.month().creditExpensesCents()));

        AccountChoice prev = (AccountChoice) qeAccount.getSelectedItem();
        qeAccount.removeAllItems();
        for (AccountBalance a : bal.accounts()) {
            qeAccount.addItem(new AccountChoice(a.id(), a.name() + " (" + a.accountType() + ")"));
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
                    b.description(), b.accountName(), "+" + Money.formatUsd(b.amountCents())
            });
        }

        recentModel.setRowCount(0);
        List<TransactionRecord> recent = ctx.ledger.listTransactions(null, null, false, 12);
        for (TransactionRecord t : recent) {
            String sign = "expense".equals(t.txType()) ? "-" : "transfer".equals(t.txType()) ? "→ " : "+";
            String label = !t.description().isBlank() ? t.description() : (!t.items().isEmpty() ? t.items().get(0).productName() : t.category());
            recentModel.addRow(new Object[]{
                    t.id(),
                    t.occurredAt().replace("T", " ").substring(0, Math.min(16, t.occurredAt().length())),
                    label, t.category(),
                    t.accountName() + (!t.targetAccountName().isBlank() ? " → " + t.targetAccountName() : ""),
                    t.isAntExpense() ? "Hormiga" : t.txType().toUpperCase(),
                    sign + Money.formatUsd(t.totalCents())
            });
        }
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
