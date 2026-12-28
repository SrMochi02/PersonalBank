package com.bovedalocal.ui;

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
 * Sección dedicada "Metas": lleva tus cuentas de ahorro aparte de tu dinero diario (Efectivo/Débito),
 * con soporte para múltiples metas dentro de una misma cuenta de ahorro.
 */
public final class VaultPanel extends JPanel {
    private final AppContext ctx;

    private final JLabel lblTotalSaved = BankingTheme.heroValue("$0.00", BankingTheme.EMERALD);
    private final JLabel lblSavedMonth = BankingTheme.kpiValue("$0.00", BankingTheme.ACCENT);
    private final JLabel lblTotalTarget = BankingTheme.kpiValue("$0.00", BankingTheme.TEXT);
    private final JLabel lblPotsCount = BankingTheme.mutedLabel("0 cuentas de ahorro");
    private final BankingTheme.SleekProgressBar globalBar = new BankingTheme.SleekProgressBar();
    private final JLabel lblBarCaption = BankingTheme.mutedLabel("Crea tu primera cuenta de ahorro para organizar tus metas.");

    private final DefaultTableModel potsModel = new DefaultTableModel(
            new String[]{"ID", "Cuenta de Ahorro", "Metas", "Mes", "Meta Total", "Guardado"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable potsTable = new JTable(potsModel);

    private final JLabel lblGoalsTitle = BankingTheme.sectionTitle("Metas de la Cuenta");
    private final JLabel lblGoalsSummary = BankingTheme.mutedLabel("Selecciona una cuenta a la izquierda para ver o agregar sus metas.");
    private final JPanel goalsListPanel = new JPanel();

    private final DefaultTableModel movesModel = new DefaultTableModel(
            new String[]{"ID", "Fecha", "Cuenta Ahorro", "Meta", "Movimiento", "Origen / Cuenta", "Nota", "Monto"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable movesTable = new JTable(movesModel);

    private List<SavingsPot> currentPots = List.of();
    private String selectedPotId = null;
    private String selectedGoalId = null;

    public VaultPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout(0, 14));
        setBackground(BankingTheme.BG);
        setBorder(new EmptyBorder(18, 24, 20, 24));

        // 1. HERO DE METAS
        JPanel hero = BankingTheme.card(new BorderLayout(0, 12));
        JPanel heroHead = new JPanel(new BorderLayout());
        heroHead.setOpaque(false);
        JPanel hLeft = new JPanel(new GridLayout(2, 1, 0, 2));
        hLeft.setOpaque(false);
        hLeft.add(BankingTheme.kicker("METAS · TUS CUENTAS DE AHORRO Y OBJETIVOS"));
        hLeft.add(BankingTheme.mutedLabel("Agrupa varias metas dentro de una misma cuenta de ahorro, totalmente aparte de tu gasto diario."));

        JPanel hBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        hBtns.setOpaque(false);
        JButton btnNewPot = BankingTheme.primaryButton("+ Nueva Cuenta");
        btnNewPot.addActionListener(e -> openPotDialog(null));
        JButton btnDeposit = BankingTheme.emeraldButton("+ Meter Ahorro");
        btnDeposit.addActionListener(e -> openMovementDialog("deposit"));
        JButton btnWithdraw = BankingTheme.amberButton("− Sacar");
        btnWithdraw.addActionListener(e -> openMovementDialog("withdraw"));
        hBtns.add(btnNewPot);
        hBtns.add(btnDeposit);
        hBtns.add(btnWithdraw);
        heroHead.add(hLeft, BorderLayout.WEST);
        heroHead.add(hBtns, BorderLayout.EAST);
        hero.add(heroHead, BorderLayout.NORTH);

        JPanel kpis = new JPanel(new GridLayout(1, 3, 0, 0));
        kpis.setOpaque(false);
        kpis.add(metricCol("TOTAL REAL GUARDADO", lblTotalSaved, lblPotsCount, true));
        kpis.add(metricCol("AHORRADO ESTE MES", lblSavedMonth, BankingTheme.mutedLabel("Aportes registrados en el mes"), true));
        kpis.add(metricCol("META TOTAL", lblTotalTarget, BankingTheme.mutedLabel("Suma de todas tus metas de ahorro"), false));
        hero.add(kpis, BorderLayout.CENTER);

        JPanel footBar = new JPanel(new BorderLayout(0, 5));
        footBar.setOpaque(false);
        footBar.add(globalBar, BorderLayout.NORTH);
        footBar.add(lblBarCaption, BorderLayout.SOUTH);
        hero.add(footBar, BorderLayout.SOUTH);
        add(hero, BorderLayout.NORTH);

        // 2. CENTRO: ARRIBA (CHANCHITOS | METAS DEL CHANCHITO) + ABAJO (HISTORIAL)
        JPanel centerStack = new JPanel(new GridLayout(2, 1, 0, 14));
        centerStack.setOpaque(false);

        JPanel topSplit = new JPanel(new GridLayout(1, 2, 14, 0));
        topSplit.setOpaque(false);

        // 2A. IZQUIERDA: CUENTAS DE AHORRO
        JPanel potsCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel pHead = new JPanel(new BorderLayout());
        pHead.setOpaque(false);
        pHead.add(BankingTheme.sectionTitle("Mis Cuentas de Ahorro"), BorderLayout.WEST);
        JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        pBtns.setOpaque(false);
        JButton btnEditPot = BankingTheme.secondaryButton("Editar");
        btnEditPot.addActionListener(e -> editSelectedPot());
        JButton btnDelPot = BankingTheme.dangerButton("Borrar");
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
        potsCard.add(BankingTheme.cleanScroll(potsTable), BorderLayout.CENTER);
        topSplit.add(potsCard);

        // 2B. DERECHA: METAS DENTRO DEL CHANCHITO SELECCIONADO
        JPanel goalsCard = BankingTheme.card(new BorderLayout(0, 8));
        JPanel gTop = new JPanel(new BorderLayout(0, 4));
        gTop.setOpaque(false);
        JPanel gHead = new JPanel(new BorderLayout());
        gHead.setOpaque(false);
        gHead.add(lblGoalsTitle, BorderLayout.WEST);
        JPanel gBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        gBtns.setOpaque(false);
        JButton btnNewGoal = BankingTheme.primaryButton("+ Nueva Meta");
        btnNewGoal.addActionListener(e -> openGoalDialog(getSelectedPot(), null));
        JButton btnAllocFree = BankingTheme.emeraldButton("Asignar libre");
        btnAllocFree.addActionListener(e -> allocateFreeToSelectedGoal());
        JButton btnEditGoal = BankingTheme.secondaryButton("Editar");
        btnEditGoal.addActionListener(e -> editSelectedGoal());
        JButton btnDelGoal = BankingTheme.dangerButton("Borrar");
        btnDelGoal.addActionListener(e -> deleteSelectedGoal());
        gBtns.add(btnNewGoal);
        gBtns.add(btnAllocFree);
        gBtns.add(btnEditGoal);
        gBtns.add(btnDelGoal);
        gHead.add(gBtns, BorderLayout.EAST);
        gTop.add(gHead, BorderLayout.NORTH);
        gTop.add(lblGoalsSummary, BorderLayout.SOUTH);
        goalsCard.add(gTop, BorderLayout.NORTH);

        goalsListPanel.setLayout(new BoxLayout(goalsListPanel, BoxLayout.Y_AXIS));
        goalsListPanel.setBackground(BankingTheme.CARD);
        JScrollPane goalsScroll = new JScrollPane(goalsListPanel);
        goalsScroll.setBorder(null);
        goalsScroll.getViewport().setBackground(BankingTheme.CARD);
        goalsScroll.getVerticalScrollBar().setUnitIncrement(14);
        goalsCard.add(goalsScroll, BorderLayout.CENTER);
        topSplit.add(goalsCard);

        centerStack.add(topSplit);

        // 2C. ABAJO: HISTORIAL DE MOVIMIENTOS
        JPanel movesCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel mHead = new JPanel(new BorderLayout());
        mHead.setOpaque(false);
        mHead.add(BankingTheme.sectionTitle("Historial de Depósitos y Retiros en Metas"), BorderLayout.WEST);
        JButton btnDelMove = BankingTheme.dangerButton("Eliminar registro");
        btnDelMove.addActionListener(e -> deleteSelectedMove());
        mHead.add(btnDelMove, BorderLayout.EAST);
        movesCard.add(mHead, BorderLayout.NORTH);

        BankingTheme.styleTable(movesTable);
        movesTable.getColumnModel().getColumn(0).setMinWidth(0);
        movesTable.getColumnModel().getColumn(0).setMaxWidth(0);
        movesTable.getColumnModel().getColumn(7).setCellRenderer(BankingTheme.rightMonoRenderer());
        movesCard.add(BankingTheme.cleanScroll(movesTable), BorderLayout.CENTER);
        centerStack.add(movesCard);

        add(centerStack, BorderLayout.CENTER);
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
        JDialog dlg = new JDialog(owner, existing == null ? "Nueva Cuenta de Ahorro" : "Editar Cuenta de Ahorro", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(existing == null ? "Crear Cuenta de Ahorro para Metas" : "Editar " + existing.name()));
        head.add(BankingTheme.mutedLabel("Una sola cuenta de ahorro puede tener varias metas adentro (ej. Emergencias, Teléfono, Viaje)."));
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
            tfTarget.setText(existing.targetCents() > 0 && existing.goals().isEmpty() ? Money.formatPlainUsd(existing.targetCents()) : "");
        } else {
            tfOpen.setText("0.00");
        }

        BankingTheme.addFormRow(form, 0, "Nombre (ej. Cuenta de ahorros)", tfName);
        BankingTheme.addFormRow(form, 1, "Dónde está guardado (ej. Banco, efectivo)", tfLoc);
        BankingTheme.addFormRow(form, 2, "Lo que ya tienes guardado hoy (" + Money.getActiveCurrencyCode() + ")", tfOpen);
        if (existing == null) {
            BankingTheme.addFormRow(form, 3, "Primera meta opcional (" + Money.getActiveCurrencyCode() + ")", tfTarget);
        }
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton("Cancelar");
        btnCancel.addActionListener(e -> dlg.dispose());
        JButton btnSave = BankingTheme.primaryButton(existing == null ? "Crear Cuenta" : "Guardar Cambios");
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
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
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
            JOptionPane.showMessageDialog(this, "Primero crea o selecciona una cuenta de ahorro.");
            return;
        }
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, existing == null ? "Nueva Meta en " + pot.name() : "Editar Meta", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(existing == null
                ? "Agregar Nueva Meta a «" + pot.name() + "»"
                : "Editar meta «" + existing.name() + "»"));
        long freeForThis = pot.unassignedCents() + (existing != null ? existing.allocatedCents() : 0);
        String countHint = existing == null && !pot.goals().isEmpty()
                ? "Se sumará a tus " + pot.goals().size() + (pot.goals().size() == 1 ? " meta actual" : " metas actuales") + " · "
                : "";
        head.add(BankingTheme.mutedLabel(countHint + "Saldo cuenta: " + Money.formatUsd(pot.currentBalanceCents())
                + " · Libre para asignar: " + Money.formatUsd(Math.max(0, freeForThis))));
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

        BankingTheme.addFormRow(form, 0, "Nombre de la meta (ej. Emergencias, Teléfono)", tfName);
        BankingTheme.addFormRow(form, 1, "Objetivo a juntar (" + Money.getActiveCurrencyCode() + ")", tfTarget);
        BankingTheme.addFormRow(form, 2, "Ya apartado de esta cuenta (" + Money.getActiveCurrencyCode() + ")", tfAlloc);
        BankingTheme.addFormRow(form, 3, "Nota opcional", tfNote);
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton("Cancelar");
        btnCancel.addActionListener(e -> dlg.dispose());
        JButton btnSave = BankingTheme.primaryButton(existing == null ? "Agregar Meta" : "Guardar Meta");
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
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        foot.add(btnCancel);
        foot.add(btnSave);
        root.add(foot, BorderLayout.SOUTH);

        dlg.setContentPane(root);
        BankingTheme.sizeDialogComfortably(dlg, owner, 580, 415);
        dlg.setVisible(true);
    }

    private record PotOpt(SavingsPot pot, String label) {
        @Override public String toString() { return label; }
    }

    private record GoalOpt(String id, String label) {
        @Override public String toString() { return label; }
    }

    private record SrcOpt(String id, String label) {
        @Override public String toString() { return label; }
    }

    private void openMovementDialog(String moveType) {
        if (currentPots.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Primero crea una cuenta de ahorro para tus metas.");
            openPotDialog(null);
            return;
        }
        boolean isDeposit = "deposit".equals(moveType);
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, isDeposit ? "Meter Ahorro a Metas" : "Sacar Dinero de Metas", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) dlg.setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(isDeposit ? "Registrar Ahorro en tus Metas" : "Retirar de tus Metas"));
        head.add(BankingTheme.mutedLabel(isDeposit
                ? "Puedes asignar el ahorro directamente a una meta o dejarlo libre en la cuenta."
                : "Registra cuánto sacaste y de qué meta (si aplica) se descuenta."));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());
        JComboBox<PotOpt> cbPot = new JComboBox<>();
        BankingTheme.styleCombo(cbPot);
        SavingsPot activePot = getSelectedPot();
        for (SavingsPot p : currentPots) {
            PotOpt o = new PotOpt(p, p.name() + " (" + Money.formatUsd(p.currentBalanceCents()) + ")");
            cbPot.addItem(o);
            if (activePot != null && p.id().equals(activePot.id())) cbPot.setSelectedItem(o);
        }

        JComboBox<GoalOpt> cbGoal = new JComboBox<>();
        BankingTheme.styleCombo(cbGoal);
        String preselectGoalId = selectedGoalId;

        Runnable reloadGoalsCombo = () -> {
            cbGoal.removeAllItems();
            cbGoal.addItem(new GoalOpt("", "Sin meta específica (saldo libre de la cuenta)"));
            PotOpt po = (PotOpt) cbPot.getSelectedItem();
            if (po != null) {
                for (SavingsGoal g : po.pot().goals()) {
                    GoalOpt go = new GoalOpt(g.id(), g.name() + " (" + formatPct(g.progressPct()) + " · " + Money.formatUsd(g.effectiveSavedCents()) + " / " + Money.formatUsd(g.targetCents()) + ")");
                    cbGoal.addItem(go);
                    if (g.id().equals(preselectGoalId)) cbGoal.setSelectedItem(go);
                }
            }
        };
        reloadGoalsCombo.run();
        cbPot.addActionListener(e -> reloadGoalsCombo.run());

        JComboBox<SrcOpt> cbSource = new JComboBox<>();
        BankingTheme.styleCombo(cbSource);
        cbSource.addItem(new SrcOpt("", "Otra cuenta / Externo (no tocar mi Efectivo/Débito)"));
        for (AccountBalance a : ctx.ledger.getBalancesSummary().accounts()) {
            if ("cash".equals(a.accountType()) || "debit".equals(a.accountType())) {
                cbSource.addItem(new SrcOpt(a.id(), (isDeposit ? "Descontar de " : "Enviar a ") + a.name()));
            }
        }

        JTextField tfAmt = BankingTheme.textField(12);
        JTextField tfNote = BankingTheme.textField(18);
        tfNote.setText(isDeposit ? "Ahorro del mes" : "Retiro de ahorro");
        JTextField tfDate = BankingTheme.textField(12);
        tfDate.setText(Ids.todayIso());

        BankingTheme.addFormRow(form, 0, "Cuenta de Ahorro", cbPot);
        BankingTheme.addFormRow(form, 1, "¿A qué meta va este ahorro?", cbGoal);
        BankingTheme.addFormRow(form, 2, "Monto (" + Money.getActiveCurrencyCode() + ")", tfAmt);
        BankingTheme.addFormRow(form, 3, isDeposit ? "¿De dónde viene?" : "¿A dónde va?", cbSource);
        BankingTheme.addFormRow(form, 4, "Nota", tfNote);
        BankingTheme.addFormRow(form, 5, "Fecha", tfDate);
        root.add(form, BorderLayout.CENTER);

        JPanel foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        foot.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton("Cancelar");
        btnCancel.addActionListener(e -> dlg.dispose());
        JButton btnSave = isDeposit ? BankingTheme.primaryButton("Guardar Ahorro") : BankingTheme.amberButton("Confirmar Retiro");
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
                JOptionPane.showMessageDialog(dlg, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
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
        if (p == null) {
            JOptionPane.showMessageDialog(this, "Selecciona una cuenta de ahorro de la tabla para editar.");
            return;
        }
        openPotDialog(p);
    }

    private void deleteSelectedPot() {
        SavingsPot p = getSelectedPot();
        if (p == null) {
            JOptionPane.showMessageDialog(this, "Selecciona una cuenta de ahorro para borrar.");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "¿Borrar la cuenta de ahorro '" + p.name() + "' y todas sus metas?", "Confirmar", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.vault.deletePot(p.id());
            selectedPotId = null;
            ctx.notifyDataChanged();
        }
    }

    private SavingsGoal getSelectedGoal() {
        SavingsPot pot = getSelectedPot();
        if (pot == null || pot.goals().isEmpty()) return null;
        if (selectedGoalId != null) {
            for (SavingsGoal g : pot.goals()) {
                if (g.id().equals(selectedGoalId)) return g;
            }
        }
        return pot.goals().get(0);
    }

    private void allocateFreeToSelectedGoal() {
        SavingsPot pot = getSelectedPot();
        SavingsGoal g = getSelectedGoal();
        if (pot == null || g == null) {
            JOptionPane.showMessageDialog(this, "Primero selecciona o crea una meta.");
            return;
        }
        long free = Math.max(0L, pot.unassignedCents());
        if (free <= 0) {
            JOptionPane.showMessageDialog(this, "No hay saldo libre sin asignar en esta cuenta. Usa '+ Meter Ahorro' para ingresar dinero nuevo a «" + g.name() + "».");
            return;
        }
        String input = JOptionPane.showInputDialog(
                this,
                "¿Cuánto del saldo libre (" + Money.formatUsd(free) + ") deseas asignar a «" + g.name() + "»?",
                Money.formatPlainUsd(free)
        );
        if (input == null || input.isBlank()) return;
        try {
            long amt = Money.parseUsdToCents(input);
            if (amt > free) {
                JOptionPane.showMessageDialog(this, "Solo tienes " + Money.formatUsd(free) + " libres en esta cuenta.", "Monto excedido", JOptionPane.WARNING_MESSAGE);
                return;
            }
            ctx.vault.allocateFreeBalanceToGoal(g.id(), amt);
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void editSelectedGoal() {
        SavingsPot pot = getSelectedPot();
        SavingsGoal g = getSelectedGoal();
        if (pot == null || g == null) {
            JOptionPane.showMessageDialog(this, "Primero selecciona o agrega una meta.");
            return;
        }
        openGoalDialog(pot, g);
    }

    private void deleteSelectedGoal() {
        SavingsGoal g = getSelectedGoal();
        if (g == null) {
            JOptionPane.showMessageDialog(this, "Selecciona una meta para borrar.");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "¿Borrar la meta '" + g.name() + "'? El dinero seguirá intacto en tu cuenta de ahorro.", "Confirmar", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.vault.deleteGoal(g.id());
            selectedGoalId = null;
            ctx.notifyDataChanged();
        }
    }

    private void deleteSelectedMove() {
        int r = movesTable.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona un registro del historial.");
            return;
        }
        String id = String.valueOf(movesModel.getValueAt(r, 0));
        if (JOptionPane.showConfirmDialog(this, "¿Eliminar este movimiento de Metas?", "Confirmar", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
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
            lblGoalsTitle.setText("Metas de la Cuenta");
            lblGoalsSummary.setText("Crea una cuenta de ahorro a la izquierda para empezar a agregar metas.");
            lblGoalsSummary.setForeground(BankingTheme.MUTED);
            goalsListPanel.revalidate();
            goalsListPanel.repaint();
            return;
        }
        lblGoalsTitle.setText("Metas de: " + pot.name());
        if (pot.goals().isEmpty()) {
            selectedGoalId = null;
            lblGoalsSummary.setText("Saldo guardado: " + Money.formatUsd(pot.currentBalanceCents())
                    + " · Sin metas aún. Haz clic en '+ Nueva Meta' para ver tu avance por objetivo.");
            lblGoalsSummary.setForeground(BankingTheme.MUTED);
            JLabel empty = BankingTheme.mutedLabel("Aún no hay metas en esta cuenta. Usa '+ Nueva Meta' arriba.");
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

        if (pot.unassignedCents() >= 0) {
            lblGoalsSummary.setText("Cuenta: " + Money.formatUsd(pot.currentBalanceCents())
                    + " · " + pot.goals().size() + (pot.goals().size() == 1 ? " meta" : " metas")
                    + " · Apartado dedicado: " + Money.formatUsd(pot.allocatedToGoalsCents())
                    + " · Saldo compartido libre: " + Money.formatUsd(pot.unassignedCents()));
            lblGoalsSummary.setForeground(BankingTheme.MUTED);
        } else {
            lblGoalsSummary.setText("Cuenta: " + Money.formatUsd(pot.currentBalanceCents())
                    + " · Asignado a metas: " + Money.formatUsd(pot.allocatedToGoalsCents())
                    + " · Te faltan " + Money.formatUsd(Math.abs(pot.unassignedCents())) + " para cubrir lo asignado");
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

        // Fila 1: Nombre + etiqueta modo + Porcentaje individual
        JPanel rowTop = new JPanel(new BorderLayout(8, 0));
        rowTop.setOpaque(false);
        JPanel nameBox = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        nameBox.setOpaque(false);
        JLabel lblName = new JLabel(g.name());
        lblName.setFont(BankingTheme.FONT_BOLD);
        lblName.setForeground(BankingTheme.TEXT);
        nameBox.add(lblName);
        JLabel modeTag = BankingTheme.statusPill(
                g.allocatedCents() > 0 ? "Ahorrado en esta meta" : "Sin aporte aún",
                g.allocatedCents() > 0 ? BankingTheme.EMERALD_SOFT : BankingTheme.BG,
                g.allocatedCents() > 0 ? BankingTheme.EMERALD : BankingTheme.MUTED
        );
        nameBox.add(modeTag);
        rowTop.add(nameBox, BorderLayout.WEST);

        JLabel pctPill = BankingTheme.statusPill(
                completed ? "100% ✓" : formatPct(g.progressPct()),
                completed ? BankingTheme.EMERALD_SOFT : BankingTheme.ACCENT_SOFT,
                completed ? BankingTheme.EMERALD : BankingTheme.ACCENT
        );
        rowTop.add(pctPill, BorderLayout.EAST);
        card.add(rowTop, BorderLayout.NORTH);

        // Fila 2: Barra de progreso individual de ESTA meta (100% independiente de las demás)
        BankingTheme.SleekProgressBar bar = new BankingTheme.SleekProgressBar();
        bar.setProgress((int) Math.round(g.progressPct()), completed ? BankingTheme.EMERALD : BankingTheme.ACCENT);
        card.add(bar, BorderLayout.CENTER);

        // Fila 3: Monto asignado a esta meta / Objetivo + Cuánto falta
        JPanel rowBot = new JPanel(new BorderLayout(8, 0));
        rowBot.setOpaque(false);
        JLabel lblProgress = BankingTheme.mutedLabel(
                "Asignado: " + Money.formatUsd(g.allocatedCents()) + " de " + Money.formatUsd(g.targetCents())
        );
        JLabel lblRemain = BankingTheme.mutedLabel(
                completed ? "¡Meta alcanzada!" : "Faltan " + Money.formatUsd(g.remainingCents())
        );
        lblRemain.setForeground(completed ? BankingTheme.EMERALD : BankingTheme.MUTED);
        rowBot.add(lblProgress, BorderLayout.WEST);
        rowBot.add(lblRemain, BorderLayout.EAST);
        card.add(rowBot, BorderLayout.SOUTH);

        MouseAdapter clicker = new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                selectedGoalId = g.id();
                refreshGoalsTable();
                if (e.getClickCount() == 2) {
                    openGoalDialog(getSelectedPot(), g);
                }
            }
        };
        card.addMouseListener(clicker);
        lblName.addMouseListener(clicker);
        return card;
    }

    public void refresh() {
        VaultSummary vs = ctx.vault.getVaultSummary(LocalDate.now());
        currentPots = vs.pots();

        int totalGoals = currentPots.stream().mapToInt(p -> p.goals().size()).sum();
        lblTotalSaved.setText(Money.formatUsd(vs.totalSavedCents()));
        lblSavedMonth.setText(Money.formatUsd(vs.savedThisMonthCents()));
        lblTotalTarget.setText(vs.totalTargetCents() > 0 ? Money.formatUsd(vs.totalTargetCents()) : "Sin meta");
        lblPotsCount.setText(vs.pots().size() + (vs.pots().size() == 1 ? " cuenta de ahorro" : " cuentas de ahorro")
                + " · " + totalGoals + (totalGoals == 1 ? " meta" : " metas"));

        int pct = vs.totalTargetCents() > 0
                ? (int) Math.min(100, Math.round((vs.totalSavedCents() * 100.0) / vs.totalTargetCents()))
                : (vs.totalSavedCents() > 0 ? 100 : 0);
        globalBar.setProgress(pct, BankingTheme.EMERALD);
        lblBarCaption.setText(vs.totalTargetCents() > 0
                ? "Has completado el " + pct + "% de tus metas de ahorro (" + Money.formatUsd(vs.totalSavedCents()) + " de " + Money.formatUsd(vs.totalTargetCents()) + ")."
                : (vs.pots().isEmpty()
                    ? "Usa '+ Nueva Cuenta' para registrar tu cuenta de ahorros y luego agrega todas las metas que quieras adentro."
                    : "Total real resguardado en tus cuentas de ahorro y metas: " + Money.formatUsd(vs.totalSavedCents())));

        potsModel.setRowCount(0);
        int rowToSelect = -1;
        for (int i = 0; i < vs.pots().size(); i++) {
            SavingsPot p = vs.pots().get(i);
            if (p.id().equals(selectedPotId)) rowToSelect = i;
            String goalsBadge = p.goals().isEmpty()
                    ? (p.locationNote().isBlank() ? "Sin metas" : p.locationNote())
                    : p.goals().size() + (p.goals().size() == 1 ? " meta" : " metas");
            potsModel.addRow(new Object[]{
                    p.id(),
                    p.name(),
                    goalsBadge,
                    "+" + Money.formatUsd(p.depositedThisMonthCents()),
                    p.targetCents() > 0 ? Money.formatUsd(p.targetCents()) : "Libre",
                    Money.formatUsd(p.currentBalanceCents())
            });
        }
        if (rowToSelect < 0 && !vs.pots().isEmpty()) {
            rowToSelect = 0;
            selectedPotId = vs.pots().get(0).id();
        }
        if (rowToSelect >= 0) {
            potsTable.setRowSelectionInterval(rowToSelect, rowToSelect);
        }
        refreshGoalsTable();

        movesModel.setRowCount(0);
        for (SavingsMovement m : vs.recentMovements()) {
            boolean dep = "deposit".equals(m.moveType());
            movesModel.addRow(new Object[]{
                    m.id(),
                    m.occurredAt().replace("T", " ").substring(0, Math.min(16, m.occurredAt().length())),
                    m.potName(),
                    (m.goalName() == null || m.goalName().isBlank()) ? "General" : m.goalName(),
                    dep ? "Depósito" : "Retiro",
                    m.sourceAccountName(),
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
