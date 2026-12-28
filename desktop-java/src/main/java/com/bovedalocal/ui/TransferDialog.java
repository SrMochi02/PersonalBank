package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.AccountBalance;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;

/**
 * Diálogo rápido estilo Apple para mover dinero entre cuentas sin inflar gastos (ES/EN).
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
        super(owner, I18n.t("transfer.title"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.setOpaque(false);
        JPanel titles = new JPanel(new GridLayout(2, 1, 0, 3));
        titles.setOpaque(false);
        titles.add(BankingTheme.sectionTitle(I18n.t("transfer.h1")));
        titles.add(BankingTheme.mutedLabel(I18n.t("transfer.sub")));
        top.add(titles, BorderLayout.NORTH);

        JPanel presets = new JPanel(new GridLayout(1, 3, 10, 0));
        presets.setOpaque(false);
        JButton btnAtm = BankingTheme.emeraldButton(I18n.t("transfer.preset_atm"));
        JButton btnPayCard = BankingTheme.amberButton(I18n.t("transfer.preset_card"));
        JButton btnSaveAcc = BankingTheme.secondaryButton(I18n.t("transfer.preset_sav"));
        presets.add(btnAtm);
        presets.add(btnPayCard);
        presets.add(btnSaveAcc);
        top.add(presets, BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        BankingTheme.styleCombo(cbFrom);
        BankingTheme.styleCombo(cbTo);
        List<AccountBalance> accounts = ctx.ledger.getBalancesSummary().accounts();
        for (AccountBalance a : accounts) {
            AccOpt opt = new AccOpt(a.id(), a.accountType(),
                    I18n.accountNameLabel(a.name()) + " (" + Money.formatUsd("credit".equals(a.accountType()) ? a.debtCents() : a.balanceCents()) + ")");
            cbFrom.addItem(opt);
            cbTo.addItem(opt);
        }

        selectByType(cbFrom, "debit");
        selectByType(cbTo, "cash");
        tfDesc.setText(I18n.t("transfer.def_atm"));
        tfDate.setText(Ids.todayIso());

        btnAtm.addActionListener(e -> {
            selectByType(cbFrom, "debit");
            selectByType(cbTo, "cash");
            tfDesc.setText(I18n.t("transfer.def_atm"));
            tfAmount.requestFocusInWindow();
        });
        btnPayCard.addActionListener(e -> {
            selectByType(cbFrom, "debit");
            selectByType(cbTo, "credit");
            tfDesc.setText(I18n.t("transfer.def_card"));
            tfAmount.requestFocusInWindow();
        });
        btnSaveAcc.addActionListener(e -> {
            selectByType(cbFrom, "debit");
            selectByType(cbTo, "savings");
            tfDesc.setText(I18n.t("transfer.def_sav"));
            tfAmount.requestFocusInWindow();
        });

        JPanel form = BankingTheme.card(new GridBagLayout());
        BankingTheme.addFormRow(form, 0, I18n.t("transfer.from"), cbFrom);
        BankingTheme.addFormRow(form, 1, I18n.t("transfer.to"), cbTo);
        BankingTheme.addFormRow(form, 2, I18n.tf("edit.amount", Money.getActiveCurrencyCode()), tfAmount);
        BankingTheme.addFormRow(form, 3, I18n.t("dash.col.concept"), tfDesc);
        BankingTheme.addFormRow(form, 4, I18n.t("dash.col.date"), tfDate);
        root.add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dispose());
        JButton btnConfirm = BankingTheme.primaryButton(I18n.t("transfer.save"));
        btnConfirm.addActionListener(e -> {
            try {
                AccOpt from = (AccOpt) cbFrom.getSelectedItem();
                AccOpt to = (AccOpt) cbTo.getSelectedItem();
                if (from == null || to == null) throw new IllegalStateException(I18n.t("dash.err_no_profile"));
                long cents = Money.parseUsdToCents(tfAmount.getText());
                ctx.ledger.recordTransaction(
                        "transfer", from.id(), to.id(), cents,
                        "Transferencia", "", tfDesc.getText().trim(),
                        tfDate.getText().trim() + "T12:00:00Z", false, "", null
                );
                ctx.notifyDataChanged();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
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
