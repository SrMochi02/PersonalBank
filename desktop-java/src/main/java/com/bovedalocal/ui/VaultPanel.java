package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.List;

/**
 * Sección dedicada "Metas" (ES/EN): cuentas de ahorro aparte con múltiples metas independientes por cuenta.
 */
public final class VaultPanel extends JPanel {
    private final AppContext ctx;

    private final JLabel lblTotalSaved = BankingTheme.heroValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblSavedMonth = BankingTheme.kpiValue("$0.00", BankingTheme.ACCENT);
    private final JLabel lblTotalTarget = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblPotsCount = BankingTheme.mutedLabel("");
    private final BankingTheme.SleekProgressBar globalBar = new BankingTheme.SleekProgressBar();
    private final JLabel lblBarCaption = BankingTheme.mutedLabel("");

    private final DefaultTableModel potsModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("goals.col.acc"), I18n.t("goals.col.goals"), I18n.t("goals.col.month"), I18n.t("goals.col.total_target"), I18n.t("goals.col.saved")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable potsTable = new JTable(potsModel);

    private final JLabel lblGoalsTitle = BankingTheme.sectionTitle(I18n.t("goals.of_account_default"));
    private final JLabel lblGoalsSummary = BankingTheme.mutedLabel(I18n.t("goals.summary_empty"));
    private final JPanel goalsListPanel = new JPanel();

    private final DefaultTableModel movesModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("goals.col.date"), I18n.t("goals.col.acc"), I18n.t("goals.col.goal"), I18n.t("goals.col.move"), I18n.t("goals.col.origin"), I18n.t("goals.col.note"), I18n.t("goals.col.amount")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable movesTable = new JTable(movesModel);

    private List<SavingsPot> currentPots = List.of();
    private String selectedPotId = null;
    private String selectedGoalId = null;

    public VaultPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        JPanel stack = BankingTheme.responsiveScrollStack(18, 24, 22, 24);

        // 1. HERO
        JPanel hero = BankingTheme.card(new BorderLayout(0, 12));
        hero.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel heroHead = new JPanel(new BorderLayout(12, 0));
        heroHead.setOpaque(false);
        JPanel hLeft = new JPanel(new GridLayout(2, 1, 0, 2));
        hLeft.setOpaque(false);
        hLeft.add(BankingTheme.kicker(I18n.t("goals.kicker")));
        hLeft.add(BankingTheme.mutedLabel(I18n.t("goals.subtitle")));

        JPanel hBtns = new JPanel(new BankingTheme.WrapLayout(FlowLayout.RIGHT, 8, 2));
        hBtns.setOpaque(false);
        JButton btnNewPot = BankingTheme.primaryButton(I18n.t("goals.btn_new_acc"));
        btnNewPot.addActionListener(e -> openPotDialog(null));
        JButton btnDeposit = BankingTheme.emeraldButton(I18n.t("goals.btn_deposit"));
        btnDeposit.addActionListener(e -> openMovementDialog("deposit"));
        JButton btnWithdraw = BankingTheme.amberButton(I18n.t("goals.btn_withdraw"));
        btnWithdraw.addActionListener(e -> openMovementDialog("withdraw"));
        hBtns.add(btnNewPot);
        hBtns.add(btnDeposit);
        hBtns.add(btnWithdraw);
        heroHead.add(hLeft, BorderLayout.CENTER);
        heroHead.add(hBtns, BorderLayout.EAST);
        hero.add(heroHead, BorderLayout.NORTH);

        JPanel kpis = new JPanel(new GridLayout(1, 3, 0, 0));
        kpis.setOpaque(false);
        kpis.add(metricCol(I18n.t("goals.kpi.saved"), lblTotalSaved, lblPotsCount, true));
        kpis.add(metricCol(I18n.t("goals.kpi.month"), lblSavedMonth, BankingTheme.mutedLabel(I18n.t("goals.kpi.month_sub")), true));
        kpis.add(metricCol(I18n.t("goals.kpi.target"), lblTotalTarget, BankingTheme.mutedLabel(I18n.t("goals.kpi.target_sub")), false));
        hero.add(kpis, BorderLayout.CENTER);

        JPanel footBar = new JPanel(new BorderLayout(0, 5));
        footBar.setOpaque(false);
        footBar.add(globalBar, BorderLayout.NORTH);
        footBar.add(lblBarCaption, BorderLayout.SOUTH);
        hero.add(footBar, BorderLayout.SOUTH);
        stack.add(hero);
        stack.add(Box.createVerticalStrut(14));

        // 2. CENTRO
        JPanel topSplit = new JPanel(new GridLayout(1, 2, 14, 0));
        topSplit.setOpaque(false);
        topSplit.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel potsCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel pHead = new JPanel(new BorderLayout(10, 0));
        pHead.setOpaque(false);
        pHead.add(BankingTheme.sectionTitle(I18n.t("goals.my_accounts")), BorderLayout.CENTER);
        JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        pBtns.setOpaque(false);
        JButton btnEditPot = BankingTheme.secondaryButton(I18n.t("app.edit"));
        btnEditPot.addActionListener(e -> editSelectedPot());
        JButton btnDelPot = BankingTheme.dangerButton(I18n.t("app.delete"));
        btnDelPot.addActionListener(e -> deleteSelectedPot());
        pBtns.add(btnEditPot);
        pBtns.add(btnDelPot);
        pHead.add(pBtns, BorderLayout.EAST);
        potsCard.add(pHead, BorderLayout.NORTH);

        BankingTheme.styleTable(potsTable);
        potsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        potsTable.getColumnModel().getColumn(0).setMinWidth(0);
        potsTable.getColumnModel().getColumn(0).setMaxWidth(0);
        potsTable.getColumnModel().getColumn(1).setPreferredWidth(185);
        potsTable.getColumnModel().getColumn(2).setPreferredWidth(72);
        potsTable.getColumnModel().getColumn(3).setPreferredWidth(80);
        potsTable.getColumnModel().getColumn(4).setPreferredWidth(92);
        potsTable.getColumnModel().getColumn(5).setPreferredWidth(92);
        potsTable.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        potsTable.getColumnModel().getColumn(4).setCellRenderer(BankingTheme.rightMonoRenderer());
        potsTable.getColumnModel().getColumn(5).setCellRenderer(BankingTheme.rightMonoRenderer());
        potsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int r = potsTable.getSelectedRow();
                if (r >= 0) {
                    selectedPotId = String.valueOf(potsModel.getValueAt(r, 0));
                    refreshGoalsTable();
                }
            }
        });
        JScrollPane spPots = BankingTheme.cleanScroll(potsTable);
        spPots.setPreferredSize(new Dimension(320, 230));
        potsCard.add(spPots, BorderLayout.CENTER);
        topSplit.add(potsCard);

        JPanel goalsCard = BankingTheme.card(new BorderLayout(0, 8));
        JPanel gTop = new JPanel(new BorderLayout(0, 6));
        gTop.setOpaque(false);
        JPanel gText = new JPanel(new GridLayout(2, 1, 0, 2));
        gText.setOpaque(false);
        lblGoalsTitle.setMinimumSize(new Dimension(0, 22));
        lblGoalsSummary.setMinimumSize(new Dimension(0, 18));
        gText.add(lblGoalsTitle);
        gText.add(lblGoalsSummary);

        JPanel gBtns = new JPanel(new BankingTheme.WrapLayout(FlowLayout.LEFT, 6, 3));
        gBtns.setOpaque(false);
        JButton btnNewGoal = BankingTheme.primaryButton(I18n.t("goals.btn_new_goal"));
        btnNewGoal.addActionListener(e -> openGoalDialog(getSelectedPot(), null));
        JButton btnAllocFree = BankingTheme.emeraldButton(I18n.t("goals.btn_alloc_free"));
        btnAllocFree.addActionListener(e -> allocateFreeToSelectedGoal());
        JButton btnEditGoal = BankingTheme.secondaryButton(I18n.t("app.edit"));
        btnEditGoal.addActionListener(e -> editSelectedGoal());
        JButton btnDelGoal = BankingTheme.dangerButton(I18n.t("app.delete"));
        btnDelGoal.addActionListener(e -> deleteSelectedGoal());
        gBtns.add(btnNewGoal);
        gBtns.add(btnAllocFree);
        gBtns.add(btnEditGoal);
        gBtns.add(btnDelGoal);
        gTop.add(gText, BorderLayout.NORTH);
        gTop.add(gBtns, BorderLayout.SOUTH);
        goalsCard.add(gTop, BorderLayout.NORTH);

        goalsListPanel.setLayout(new BoxLayout(goalsListPanel, BoxLayout.Y_AXIS));
        goalsListPanel.setBackground(BankingTheme.CARD);
        goalsListPanel.setBorder(new EmptyBorder(0, 0, 0, 6));
        JScrollPane goalsScroll = new JScrollPane(goalsListPanel);
        goalsScroll.setBorder(null);
        goalsScroll.setPreferredSize(new Dimension(320, 230));
        goalsScroll.getVerticalScrollBar().setUnitIncrement(14);
        BankingTheme.styleScrollPane(goalsScroll, BankingTheme.CARD);
        goalsCard.add(goalsScroll, BorderLayout.CENTER);
        topSplit.add(goalsCard);

        stack.add(topSplit);
        stack.add(Box.createVerticalStrut(14));

        JPanel movesCard = BankingTheme.card(new BorderLayout(0, 10));
        movesCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel mHead = new JPanel(new BorderLayout());
        mHead.setOpaque(false);
        mHead.add(BankingTheme.sectionTitle(I18n.t("goals.history")), BorderLayout.WEST);
        JButton btnDelMove = BankingTheme.dangerButton(I18n.t("app.delete_record"));
        btnDelMove.addActionListener(e -> deleteSelectedMove());
        mHead.add(btnDelMove, BorderLayout.EAST);
        movesCard.add(mHead, BorderLayout.NORTH);

        BankingTheme.styleTable(movesTable);
        movesTable.getColumnModel().getColumn(0).setMinWidth(0);
        movesTable.getColumnModel().getColumn(0).setMaxWidth(0);
        movesTable.getColumnModel().getColumn(7).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane spMoves = BankingTheme.cleanScroll(movesTable);
        spMoves.setPreferredSize(new Dimension(400, 210));
        movesCard.add(spMoves, BorderLayout.CENTER);
        stack.add(movesCard);

        add(BankingTheme.wrapResponsiveScroll(stack), BorderLayout.CENTER);
    }

    private SavingsPot getSelectedPot() {
        if (currentPots.isEmpty()) return null;
        if (selectedPotId != null) {
            for (SavingsPot p : currentPots) {
                if (p.id().equals(selectedPotId)) return p;
            }
        }
        return currentPots.get(0);
    }

    private void openPotDialog(SavingsPot existing) {
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, existing == null ? I18n.t("goals.dlg.acc_new") : I18n.t("goals.dlg.acc_edit"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(existing == null ? I18n.t("goals.dlg.acc_h1") : I18n.t("app.edit") + " " + existing.name()));
        head.add(BankingTheme.mutedLabel(I18n.t("goals.dlg.acc_sub")));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());
        JTextField tfName = BankingTheme.textField(18);
        JTextField tfLoc = BankingTheme.textField(18);
        JTextField tfOpen = BankingTheme.textField(12);
        JTextField tfTarget = BankingTheme.textField(12);
        if (existing != null) {
            tfName.setText(existing.name());
            tfLoc.setText(existing.locationNote());
            tfOpen.setText(Money.formatPlainUsd(existing.openingBalanceCents()));
        } else {
            tfOpen.setText("0.00");
        }

        BankingTheme.addFormRow(form, 0, I18n.t("goals.dlg.acc_name"), tfName);
        BankingTheme.addFormRow(form, 1, I18n.t("goals.dlg.acc_loc"), tfLoc);
        BankingTheme.addFormRow(form, 2, I18n.tf("goals.dlg.acc_open", Money.getActiveCurrencyCode()), tfOpen);
        if (existing == null) {
            BankingTheme.addFormRow(form, 3, I18n.tf("goals.dlg.acc_first_goal", Money.getActiveCurrencyCode()), tfTarget);
        }
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dlg.dispose());
        JButton btnSave = BankingTheme.primaryButton(existing == null ? I18n.t("goals.dlg.acc_create") : I18n.t("app.save_changes"));
        btnSave.addActionListener(e -> {
            try {
                long openCents = Money.parseUsdToCents(tfOpen.getText());
                long targetCents = Money.parseUsdToCents(tfTarget.getText());
                if (existing == null) {
                    SavingsPot created = ctx.vault.createPot(tfName.getText(), tfLoc.getText(), openCents, targetCents);
                    selectedPotId = created.id();
                } else {
                    ctx.vault.updatePot(existing.id(), tfName.getText(), tfLoc.getText(), openCents, targetCents);
                }
                ctx.notifyDataChanged();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        foot.add(btnCancel);
        foot.add(btnSave);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        BankingTheme.sizeDialogComfortably(dlg, owner, 580, 410);
        dlg.setVisible(true);
    }

    private void openGoalDialog(SavingsPot pot, SavingsGoal existing) {
        if (pot == null) {
            JOptionPane.showMessageDialog(this, I18n.t("goals.msg.need_acc"));
            return;
        }
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, existing == null ? I18n.tf("goals.dlg.goal_new", pot.name()) : I18n.t("goals.dlg.goal_edit"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(existing == null
                ? I18n.tf("goals.dlg.goal_h1_new", pot.name())
                : I18n.tf("goals.dlg.goal_h1_edit", existing.name())));
        long freeForThis = pot.unassignedCents() + (existing != null ? existing.allocatedCents() : 0);
        String gCount = pot.goals().size() == 1 ? I18n.t("goals.count_goal_1") : I18n.tf("goals.count_goal_n", pot.goals().size());
        String countHint = existing == null && !pot.goals().isEmpty() ? I18n.tf("goals.dlg.goal_sub_add", gCount) : "";
        head.add(BankingTheme.mutedLabel(countHint + I18n.tf("goals.dlg.goal_sub_bal", Money.formatUsd(pot.currentBalanceCents()), Money.formatUsd(Math.max(0, freeForThis)))));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());
        JTextField tfName = BankingTheme.textField(18);
        JTextField tfTarget = BankingTheme.textField(12);
        JTextField tfAlloc = BankingTheme.textField(12);
        JTextField tfNote = BankingTheme.textField(18);
        if (existing != null) {
            tfName.setText(existing.name());
            tfTarget.setText(Money.formatPlainUsd(existing.targetCents()));
            tfAlloc.setText(Money.formatPlainUsd(existing.allocatedCents()));
            tfNote.setText(existing.note());
        } else {
            tfAlloc.setText("0.00");
        }

        BankingTheme.addFormRow(form, 0, I18n.t("goals.dlg.goal_name"), tfName);
        BankingTheme.addFormRow(form, 1, I18n.tf("goals.dlg.goal_target", Money.getActiveCurrencyCode()), tfTarget);
        BankingTheme.addFormRow(form, 2, I18n.tf("goals.dlg.goal_alloc", Money.getActiveCurrencyCode()), tfAlloc);
        BankingTheme.addFormRow(form, 3, I18n.t("goals.dlg.goal_note"), tfNote);
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dlg.dispose());
        JButton btnSave = BankingTheme.primaryButton(existing == null ? I18n.t("goals.dlg.goal_add") : I18n.t("goals.dlg.goal_save"));
        btnSave.addActionListener(e -> {
            try {
                long targetCents = Money.parseUsdToCents(tfTarget.getText());
                long allocCents = Money.parseUsdToCents(tfAlloc.getText());
                if (existing == null) {
                    ctx.vault.createGoal(pot.id(), tfName.getText(), targetCents, allocCents, tfNote.getText());
                } else {
                    ctx.vault.updateGoal(existing.id(), tfName.getText(), targetCents, allocCents, tfNote.getText());
                }
                ctx.notifyDataChanged();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        foot.add(btnCancel);
        foot.add(btnSave);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        BankingTheme.sizeDialogComfortably(dlg, owner, 580, 415);
        dlg.setVisible(true);
    }

    private record PotOpt(SavingsPot pot, String label) { @Override public String toString() { return label; } }
    private record GoalOpt(String id, String label) { @Override public String toString() { return label; } }
    private record SrcOpt(String id, String label) { @Override public String toString() { return label; } }

    private void openMovementDialog(String moveType) {
        if (currentPots.isEmpty()) {
            JOptionPane.showMessageDialog(this, I18n.t("goals.msg.need_acc"));
            openPotDialog(null);
            return;
        }
        boolean isDeposit = "deposit".equals(moveType);
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, isDeposit ? I18n.t("goals.dlg.move_dep") : I18n.t("goals.dlg.move_wdr"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(isDeposit ? I18n.t("goals.dlg.move_h1_dep") : I18n.t("goals.dlg.move_h1_wdr")));
        head.add(BankingTheme.mutedLabel(isDeposit ? I18n.t("goals.dlg.move_sub_dep") : I18n.t("goals.dlg.move_sub_wdr")));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());
        JComboBox<PotOpt> cbPot = new JComboBox<>();
        BankingTheme.styleCombo(cbPot);
        cbPot.setPreferredSize(new Dimension(320, 36));
        SavingsPot activePot = getSelectedPot();
        for (SavingsPot p : currentPots) {
            PotOpt o = new PotOpt(p, p.name() + " (" + Money.formatUsd(p.currentBalanceCents()) + ")");
            cbPot.addItem(o);
            if (activePot != null && p.id().equals(activePot.id())) cbPot.setSelectedItem(o);
        }

        JComboBox<GoalOpt> cbGoal = new JComboBox<>();
        BankingTheme.styleCombo(cbGoal);
        cbGoal.setPreferredSize(new Dimension(320, 36));
        String preselectGoalId = selectedGoalId;

        Runnable reloadGoalsCombo = () -> {
            cbGoal.removeAllItems();
            cbGoal.addItem(new GoalOpt("", I18n.t("goals.dlg.move_no_goal")));
            PotOpt po = (PotOpt) cbPot.getSelectedItem();
            if (po != null) {
                for (SavingsGoal g : po.pot().goals()) {
                    GoalOpt go = new GoalOpt(g.id(), g.name() + " (" + formatPct(g.progressPct()) + " · " + Money.formatUsd(g.allocatedCents()) + " / " + Money.formatUsd(g.targetCents()) + ")");
                    cbGoal.addItem(go);
                    if (g.id().equals(preselectGoalId)) cbGoal.setSelectedItem(go);
                }
            }
        };
        reloadGoalsCombo.run();
        cbPot.addActionListener(e -> reloadGoalsCombo.run());

        JComboBox<SrcOpt> cbSource = new JComboBox<>();
        BankingTheme.styleCombo(cbSource);
        cbSource.setPreferredSize(new Dimension(320, 36));
        cbSource.addItem(new SrcOpt("", I18n.t("goals.dlg.move_ext")));
        for (AccountBalance a : ctx.ledger.getBalancesSummary().accounts()) {
            if ("cash".equals(a.accountType()) || "debit".equals(a.accountType())) {
                String nm = I18n.accountNameLabel(a.name());
                cbSource.addItem(new SrcOpt(a.id(), isDeposit ? I18n.tf("goals.dlg.move_from", nm) : I18n.tf("goals.dlg.move_to", nm)));
            }
        }

        JTextField tfAmt = BankingTheme.textField(12);
        JTextField tfNote = BankingTheme.textField(18);
        tfNote.setText(isDeposit ? I18n.t("goals.dlg.move_def_dep") : I18n.t("goals.dlg.move_def_wdr"));
        JTextField tfDate = BankingTheme.textField(12);
        tfDate.setText(Ids.todayIso());

        BankingTheme.addFormRow(form, 0, I18n.t("goals.col.acc"), cbPot);
        BankingTheme.addFormRow(form, 1, I18n.t("goals.dlg.move_q_goal"), cbGoal);
        BankingTheme.addFormRow(form, 2, I18n.tf("edit.amount", Money.getActiveCurrencyCode()), tfAmt);
        BankingTheme.addFormRow(form, 3, isDeposit ? I18n.t("goals.dlg.move_q_src_dep") : I18n.t("goals.dlg.move_q_src_wdr"), cbSource);
        BankingTheme.addFormRow(form, 4, I18n.t("goals.col.note"), tfNote);
        BankingTheme.addFormRow(form, 5, I18n.t("goals.col.date"), tfDate);
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dlg.dispose());
        JButton btnSave = isDeposit ? BankingTheme.primaryButton(I18n.t("goals.dlg.move_save_dep")) : BankingTheme.amberButton(I18n.t("goals.dlg.move_save_wdr"));
        btnSave.addActionListener(e -> {
            try {
                PotOpt potOpt = (PotOpt) cbPot.getSelectedItem();
                GoalOpt goalOpt = (GoalOpt) cbGoal.getSelectedItem();
                SrcOpt src = (SrcOpt) cbSource.getSelectedItem();
                if (potOpt == null) return;
                String goalId = (goalOpt != null && !goalOpt.id().isBlank()) ? goalOpt.id() : null;
                ctx.vault.recordMovement(
                        potOpt.pot().id(), goalId, moveType, Money.parseUsdToCents(tfAmt.getText()),
                        tfNote.getText(), src != null && !src.id().isBlank() ? src.id() : null,
                        tfDate.getText().trim() + "T12:00:00Z"
                );
                ctx.notifyDataChanged();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        foot.add(btnCancel);
        foot.add(btnSave);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        BankingTheme.sizeDialogComfortably(dlg, owner, 590, 490);
        dlg.setVisible(true);
    }

    private void editSelectedPot() {
        SavingsPot p = getSelectedPot();
        if (p == null) { JOptionPane.showMessageDialog(this, I18n.t("goals.msg.sel_acc_edit")); return; }
        openPotDialog(p);
    }

    private void deleteSelectedPot() {
        SavingsPot p = getSelectedPot();
        if (p == null) { JOptionPane.showMessageDialog(this, I18n.t("goals.msg.sel_acc_del")); return; }
        if (JOptionPane.showConfirmDialog(this, I18n.tf("goals.msg.conf_del_acc", p.name()), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.vault.deletePot(p.id());
            selectedPotId = null;
            ctx.notifyDataChanged();
        }
    }

    private SavingsGoal getSelectedGoal() {
        SavingsPot pot = getSelectedPot();
        if (pot == null || pot.goals().isEmpty()) return null;
        if (selectedGoalId != null) {
            for (SavingsGoal g : pot.goals()) if (g.id().equals(selectedGoalId)) return g;
        }
        return pot.goals().get(0);
    }

    private void allocateFreeToSelectedGoal() {
        SavingsPot pot = getSelectedPot();
        SavingsGoal g = getSelectedGoal();
        if (pot == null || g == null) { JOptionPane.showMessageDialog(this, I18n.t("goals.msg.sel_goal")); return; }
        long free = Math.max(0L, pot.unassignedCents());
        if (free <= 0) { JOptionPane.showMessageDialog(this, I18n.tf("goals.msg.no_free", g.name())); return; }
        String input = JOptionPane.showInputDialog(this, I18n.tf("goals.msg.ask_free", Money.formatUsd(free), g.name()), Money.formatPlainUsd(free));
        if (input == null || input.isBlank()) return;
        try {
            long amt = Money.parseUsdToCents(input);
            if (amt > free) { JOptionPane.showMessageDialog(this, I18n.tf("goals.msg.free_over", Money.formatUsd(free)), I18n.t("app.error"), JOptionPane.WARNING_MESSAGE); return; }
            ctx.vault.allocateFreeBalanceToGoal(g.id(), amt);
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void editSelectedGoal() {
        SavingsPot pot = getSelectedPot();
        SavingsGoal g = getSelectedGoal();
        if (pot == null || g == null) { JOptionPane.showMessageDialog(this, I18n.t("goals.msg.sel_goal")); return; }
        openGoalDialog(pot, g);
    }

    private void deleteSelectedGoal() {
        SavingsGoal g = getSelectedGoal();
        if (g == null) { JOptionPane.showMessageDialog(this, I18n.t("goals.msg.sel_goal")); return; }
        if (JOptionPane.showConfirmDialog(this, I18n.tf("goals.msg.conf_del_goal", g.name()), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.vault.deleteGoal(g.id());
            selectedGoalId = null;
            ctx.notifyDataChanged();
        }
    }

    private void deleteSelectedMove() {
        int r = movesTable.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this, I18n.t("goals.msg.sel_move")); return; }
        String id = String.valueOf(movesModel.getValueAt(r, 0));
        if (JOptionPane.showConfirmDialog(this, I18n.t("goals.msg.conf_del_move"), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.vault.deleteMovement(id);
            ctx.notifyDataChanged();
        }
    }

    private static String formatPct(double pct) {
        if (pct == Math.floor(pct)) return ((long) pct) + "%";
        return String.format(java.util.Locale.US, "%.1f%%", pct);
    }

    private void refreshGoalsTable() {
        goalsListPanel.removeAll();
        SavingsPot pot = getSelectedPot();
        if (pot == null) {
            lblGoalsTitle.setText(I18n.t("goals.of_account_default"));
            lblGoalsSummary.setText(I18n.t("goals.summary_empty"));
            lblGoalsSummary.setForeground(BankingTheme.MUTED);
            goalsListPanel.revalidate();
            goalsListPanel.repaint();
            return;
        }
        String fullTitle = I18n.tf("goals.of_account", pot.name());
        lblGoalsTitle.setText(fullTitle);
        lblGoalsTitle.setToolTipText(fullTitle);
        if (pot.goals().isEmpty()) {
            selectedGoalId = null;
            lblGoalsSummary.setText(I18n.tf("goals.summary_no_goals", Money.formatUsd(pot.currentBalanceCents())));
            lblGoalsSummary.setForeground(BankingTheme.MUTED);
            JLabel empty = BankingTheme.mutedLabel(I18n.t("goals.summary_empty_list"));
            empty.setBorder(new EmptyBorder(18, 6, 8, 6));
            empty.setAlignmentX(Component.LEFT_ALIGNMENT);
            goalsListPanel.add(empty);
            goalsListPanel.revalidate();
            goalsListPanel.repaint();
            return;
        }

        if (selectedGoalId == null || pot.goals().stream().noneMatch(g -> g.id().equals(selectedGoalId))) {
            selectedGoalId = pot.goals().get(0).id();
        }

        String gCount = pot.goals().size() == 1 ? I18n.t("goals.count_goal_1") : I18n.tf("goals.count_goal_n", pot.goals().size());
        if (pot.unassignedCents() >= 0) {
            lblGoalsSummary.setText(I18n.tf("goals.summary_ok", Money.formatUsd(pot.currentBalanceCents()), gCount, Money.formatUsd(pot.allocatedToGoalsCents()), Money.formatUsd(pot.unassignedCents())));
            lblGoalsSummary.setForeground(BankingTheme.MUTED);
        } else {
            lblGoalsSummary.setText(I18n.tf("goals.summary_over", Money.formatUsd(pot.currentBalanceCents()), Money.formatUsd(pot.allocatedToGoalsCents()), Money.formatUsd(Math.abs(pot.unassignedCents()))));
            lblGoalsSummary.setForeground(BankingTheme.AMBER);
        }

        for (SavingsGoal g : pot.goals()) {
            goalsListPanel.add(buildGoalProgressCard(g));
            goalsListPanel.add(Box.createVerticalStrut(8));
        }
        goalsListPanel.revalidate();
        goalsListPanel.repaint();
    }

    private JPanel buildGoalProgressCard(SavingsGoal g) {
        boolean selected = g.id().equals(selectedGoalId);
        boolean completed = g.progressPct() >= 100.0;

        JPanel card = new JPanel(new BorderLayout(0, 6));
        card.setBackground(selected ? BankingTheme.CARD_ALT : BankingTheme.CARD);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(selected ? BankingTheme.ACCENT : BankingTheme.BORDER, selected ? 2 : 1, true),
                new EmptyBorder(10, 12, 10, 12)
        ));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        JPanel rowTop = new JPanel(new BorderLayout(8, 0));
        rowTop.setOpaque(false);
        JPanel nameBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        nameBox.setOpaque(false);
        JLabel lblName = new JLabel(g.name());
        lblName.setFont(BankingTheme.FONT_BOLD);
        lblName.setForeground(BankingTheme.TEXT);
        nameBox.add(lblName);
        JLabel modeTag = BankingTheme.statusPill(
                g.allocatedCents() > 0 ? I18n.t("goals.tag_saved") : I18n.t("goals.tag_none"),
                g.allocatedCents() > 0 ? BankingTheme.EMERALD_SOFT : BankingTheme.BG,
                g.allocatedCents() > 0 ? BankingTheme.EMERALD : BankingTheme.MUTED
        );
        nameBox.add(modeTag);
        rowTop.add(nameBox, BorderLayout.CENTER);

        JLabel pctPill = BankingTheme.statusPill(
                completed ? "100% ✓" : formatPct(g.progressPct()),
                completed ? BankingTheme.EMERALD_SOFT : BankingTheme.ACCENT_SOFT,
                completed ? BankingTheme.EMERALD : BankingTheme.ACCENT
        );
        rowTop.add(pctPill, BorderLayout.EAST);
        card.add(rowTop, BorderLayout.NORTH);

        BankingTheme.SleekProgressBar bar = new BankingTheme.SleekProgressBar();
        bar.setProgress((int) Math.round(g.progressPct()), completed ? BankingTheme.EMERALD : BankingTheme.ACCENT);
        card.add(bar, BorderLayout.CENTER);

        JPanel rowBot = new JPanel(new BorderLayout(8, 0));
        rowBot.setOpaque(false);
        JLabel lblProgress = BankingTheme.mutedLabel(I18n.tf("goals.assigned_of", Money.formatUsd(g.allocatedCents()), Money.formatUsd(g.targetCents())));
        JLabel lblRemain = BankingTheme.mutedLabel(completed ? I18n.t("goals.reached") : I18n.tf("goals.remaining", Money.formatUsd(g.remainingCents())));
        lblRemain.setForeground(completed ? BankingTheme.EMERALD : BankingTheme.MUTED);
        rowBot.add(lblProgress, BorderLayout.WEST);
        rowBot.add(lblRemain, BorderLayout.EAST);
        card.add(rowBot, BorderLayout.SOUTH);

        MouseAdapter clicker = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                selectedGoalId = g.id();
                refreshGoalsTable();
                if (e.getClickCount() == 2) openGoalDialog(getSelectedPot(), g);
            }
        };
        for (Component comp : new Component[]{card, rowTop, nameBox, lblName, modeTag, pctPill, bar, rowBot, lblProgress, lblRemain}) {
            comp.addMouseListener(clicker);
        }
        return card;
    }

    public void refresh() {
        VaultSummary vs = ctx.vault.getVaultSummary(LocalDate.now());
        currentPots = vs.pots();

        int totalGoals = currentPots.stream().mapToInt(p -> p.goals().size()).sum();
        String accStr = vs.pots().size() == 1 ? I18n.t("goals.count_acc_1") : I18n.tf("goals.count_acc_n", vs.pots().size());
        String goalStr = totalGoals == 1 ? I18n.t("goals.count_goal_1") : I18n.tf("goals.count_goal_n", totalGoals);
        lblTotalSaved.setText(Money.formatUsd(vs.totalSavedCents()));
        lblSavedMonth.setText(Money.formatUsd(vs.savedThisMonthCents()));
        lblTotalTarget.setText(vs.totalTargetCents() > 0 ? Money.formatUsd(vs.totalTargetCents()) : I18n.t("goals.no_target"));
        lblPotsCount.setText(accStr + " · " + goalStr);

        int pct = vs.totalTargetCents() > 0
                ? (int) Math.min(100, Math.round((vs.totalSavedCents() * 100.0) / vs.totalTargetCents()))
                : (vs.totalSavedCents() > 0 ? 100 : 0);
        globalBar.setProgress(pct, BankingTheme.EMERALD);
        lblBarCaption.setText(vs.totalTargetCents() > 0
                ? I18n.tf("goals.bar_pct", pct, Money.formatUsd(vs.totalSavedCents()), Money.formatUsd(vs.totalTargetCents()))
                : (vs.pots().isEmpty() ? I18n.t("goals.bar_empty") : I18n.tf("goals.bar_total", Money.formatUsd(vs.totalSavedCents()))));

        potsModel.setRowCount(0);
        int rowToSelect = -1;
        for (int i = 0; i < vs.pots().size(); i++) {
            SavingsPot p = vs.pots().get(i);
            if (p.id().equals(selectedPotId)) rowToSelect = i;
            String goalsBadge = p.goals().isEmpty()
                    ? (p.locationNote().isBlank() ? I18n.t("goals.no_goals") : p.locationNote())
                    : (p.goals().size() == 1 ? I18n.t("goals.count_goal_1") : I18n.tf("goals.count_goal_n", p.goals().size()));
            potsModel.addRow(new Object[]{
                    p.id(), p.name(), goalsBadge, "+" + Money.formatUsd(p.depositedThisMonthCents()),
                    p.targetCents() > 0 ? Money.formatUsd(p.targetCents()) : I18n.t("goals.free_label"),
                    Money.formatUsd(p.currentBalanceCents())
            });
        }
        if (rowToSelect < 0 && !vs.pots().isEmpty()) {
            rowToSelect = 0;
            selectedPotId = vs.pots().get(0).id();
        }
        if (rowToSelect >= 0) potsTable.setRowSelectionInterval(rowToSelect, rowToSelect);
        refreshGoalsTable();

        movesModel.setRowCount(0);
        for (SavingsMovement m : vs.recentMovements()) {
            boolean dep = "deposit".equals(m.moveType());
            movesModel.addRow(new Object[]{
                    m.id(),
                    m.occurredAt().replace("T", " ").substring(0, Math.min(16, m.occurredAt().length())),
                    m.potName(),
                    (m.goalName() == null || m.goalName().isBlank() || "General".equals(m.goalName())) ? I18n.t("goals.move.general") : m.goalName(),
                    dep ? I18n.t("goals.move.deposit") : I18n.t("goals.move.withdraw"),
                    I18n.accountNameLabel(m.sourceAccountName()),
                    m.note(),
                    (dep ? "+" : "-") + Money.formatUsd(m.amountCents())
            });
        }
    }

    private JPanel metricCol(String title, JLabel val, JLabel sub, boolean divider) {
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
