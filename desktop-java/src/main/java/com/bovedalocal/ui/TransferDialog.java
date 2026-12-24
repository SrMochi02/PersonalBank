package com.bovedalocal.ui;

import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.AccountBalance;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;

/**
 * Diálogo rápido estilo Apple para mover dinero entre cuentas sin inflar gastos (dimensionado +10%, cero recortes).
 */
public final class TransferDialog extends JDialog {
    private record AccOpt(String id, String type, String label) {
        @Override public String toString() { return label; }
    }

    private final JComboBox<AccOpt> cbFrom = new JComboBox<>();
    private final JComboBox<AccOpt> cbTo = new JComboBox<>();
    private final JTextField tfAmount = BankingTheme.textField(14);
    private final JTextField tfDesc = BankingTheme.textField(18);
    private final JTextField tfDate = BankingTheme.textField(14);

    public TransferDialog(Frame owner, AppContext ctx) {
        super(owner, "Retirar Efectivo o Mover entre Cuentas", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 3));
        titles.setOpaque(false);
        titles.add(BankingTheme.sectionTitle("Mover Dinero entre Cuentas"));
        titles.add(BankingTheme.mutedLabel("No se cuenta como gasto: mantiene intacto tu saldo líquido total."));
        top.add(titles, BorderLayout.NORTH);

        JPanel presets = new JPanel(new GridLayout(1, 3, 10, 0));
        presets.setOpaque(false);
        JButton btnAtm = BankingTheme.emeraldButton("Sacar Efectivo");
        JButton btnPayCard = BankingTheme.amberButton("Pagar Tarjeta");
        JButton btnSaveAcc = BankingTheme.secondaryButton("A Ahorros");
        presets.add(btnAtm);
        presets.add(btnPayCard);
        presets.add(btnSaveAcc);
        top.add(presets, BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        BankingTheme.styleCombo(cbFrom);
        BankingTheme.styleCombo(cbTo);
        List<AccountBalance> accounts = ctx.ledger.getBalancesSummary().accounts();
        for (AccountBalance a : accounts) {
            AccOpt opt = new AccOpt(a.id(), a.accountType(), a.name() + " (" + Money.formatUsd("credit".equals(a.accountType()) ? a.debtCents() : a.balanceCents()) + ")");
            cbFrom.addItem(opt);
            cbTo.addItem(opt);
        }

        selectByType(cbFrom, "debit");
        selectByType(cbTo, "cash");
        tfDesc.setText("Retiro de efectivo");
        tfDate.setText(Ids.todayIso());

        btnAtm.addActionListener(e -> {
            selectByType(cbFrom, "debit");
            selectByType(cbTo, "cash");
            tfDesc.setText("Retiro de efectivo");
            tfAmount.requestFocusInWindow();
        });
        btnPayCard.addActionListener(e -> {
            selectByType(cbFrom, "debit");
            selectByType(cbTo, "credit");
            tfDesc.setText("Pago de tarjeta de crédito");
            tfAmount.requestFocusInWindow();
        });
        btnSaveAcc.addActionListener(e -> {
            selectByType(cbFrom, "debit");
            selectByType(cbTo, "savings");
            tfDesc.setText("Aporte a ahorros");
            tfAmount.requestFocusInWindow();
        });

        JPanel form = BankingTheme.card(new GridBagLayout());
        BankingTheme.addFormRow(form, 0, "Cuenta Origen (de donde sale)", cbFrom);
        BankingTheme.addFormRow(form, 1, "Cuenta Destino (a donde entra)", cbTo);
        BankingTheme.addFormRow(form, 2, "Monto (" + Money.getActiveCurrencyCode() + ")", tfAmount);
        BankingTheme.addFormRow(form, 3, "Concepto", tfDesc);
        BankingTheme.addFormRow(form, 4, "Fecha", tfDate);
        root.add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton("Cancelar");
        btnCancel.addActionListener(e -> dispose());
        JButton btnConfirm = BankingTheme.primaryButton("Registrar Movimiento");
        btnConfirm.addActionListener(e -> {
            try {
                AccOpt from = (AccOpt) cbFrom.getSelectedItem();
                AccOpt to = (AccOpt) cbTo.getSelectedItem();
                if (from == null || to == null) throw new IllegalStateException("Faltan cuentas configuradas");
                long cents = Money.parseUsdToCents(tfAmount.getText());
                ctx.ledger.recordTransaction(
                        "transfer", from.id(), to.id(), cents,
                        "Transferencia", "", tfDesc.getText().trim(),
                        tfDate.getText().trim() + "T12:00:00Z", false, "", null
                );
                ctx.notifyDataChanged();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        footer.add(btnCancel);
        footer.add(btnConfirm);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        BankingTheme.sizeDialogComfortably(this, owner, 560, 460);
    }

    private void selectByType(JComboBox<AccOpt> combo, String type) {
        for (int i = 0; i < combo.getItemCount(); i++) {
            if (type.equals(combo.getItemAt(i).type())) {
                combo.setSelectedIndex(i);
                return;
            }
        }
    }
}
