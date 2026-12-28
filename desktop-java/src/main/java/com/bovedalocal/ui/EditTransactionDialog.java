package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Diálogo estilo Apple para editar TODOS los campos de cualquier gasto o movimiento ya realizado (ES/EN).
 */
public final class EditTransactionDialog extends JDialog {
    private record AccOpt(String id, String label) {
        @Override public String toString() { return label; }
    }

    private record TypeOpt(String code, String label) {
        @Override public String toString() { return label; }
    }

    public EditTransactionDialog(Frame owner, AppContext ctx, TransactionRecord tx) {
        super(owner, I18n.t("edit.title"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(I18n.t("edit.h1")));
        head.add(BankingTheme.mutedLabel(I18n.t("edit.sub")));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());

        TypeOpt[] types = {
                new TypeOpt("expense", I18n.t("tx.expense")),
                new TypeOpt("income", I18n.t("tx.income")),
                new TypeOpt("bonus", I18n.t("tx.bonus")),
                new TypeOpt("transfer", I18n.t("tx.transfer"))
        };
        JComboBox<TypeOpt> cbType = new JComboBox<>(types);
        BankingTheme.styleCombo(cbType);
        for (TypeOpt t : types) {
            if (t.code().equals(tx.txType())) cbType.setSelectedItem(t);
        }

        JComboBox<AccOpt> cbAcc = new JComboBox<>();
        JComboBox<AccOpt> cbTgt = new JComboBox<>();
        BankingTheme.styleCombo(cbAcc);
        BankingTheme.styleCombo(cbTgt);
        for (AccountBalance a : ctx.ledger.getBalancesSummary().accounts()) {
            AccOpt o = new AccOpt(a.id(), I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")");
            cbAcc.addItem(o);
            cbTgt.addItem(o);
            if (a.id().equals(tx.accountId())) cbAcc.setSelectedItem(o);
            if (a.id().equals(tx.targetAccountId())) cbTgt.setSelectedItem(o);
        }

        JTextField tfAmount = BankingTheme.textField(14);
        tfAmount.setText(Money.formatPlainUsd(tx.totalCents()));
        JComboBox<String> cbCat = BankingTheme.comboBox(I18n.localizedCategories(DEFAULT_CATEGORIES));
        cbCat.setEditable(true);
        cbCat.setSelectedItem(I18n.categoryLabel(tx.category()));
        JTextField tfSub = BankingTheme.textField(16);
        tfSub.setText(tx.subcategory());
        JTextField tfDesc = BankingTheme.textField(18);
        tfDesc.setText(tx.description());
        JTextField tfDate = BankingTheme.textField(16);
        tfDate.setText(tx.occurredAt().replace("T", " ").substring(0, Math.min(16, tx.occurredAt().length())));
        JTextField tfAudit = BankingTheme.textField(18);
        tfAudit.setText(tx.auditNote());
        JCheckBox chkAnt = new JCheckBox(I18n.t("dash.quick_ant"), tx.isAntExpense());
        chkAnt.setBackground(BankingTheme.CARD);
        chkAnt.setForeground(BankingTheme.AMBER);
        chkAnt.setFont(BankingTheme.FONT_BOLD);

        Runnable syncVisibility = () -> {
            TypeOpt sel = (TypeOpt) cbType.getSelectedItem();
            String code = sel != null ? sel.code() : tx.txType();
            cbTgt.setEnabled("transfer".equals(code));
            chkAnt.setEnabled("expense".equals(code));
            if (!"expense".equals(code)) chkAnt.setSelected(false);
        };
        cbType.addActionListener(e -> syncVisibility.run());
        syncVisibility.run();

        int r = 0;
        BankingTheme.addFormRow(form, r++, I18n.t("edit.type"), cbType);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.acc_from"), cbAcc);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.acc_to"), cbTgt);
        BankingTheme.addFormRow(form, r++, I18n.tf("edit.amount", Money.getActiveCurrencyCode()), tfAmount);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.desc"), tfDesc);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.cat"), cbCat);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.subcat"), tfSub);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.datetime"), tfDate);
        BankingTheme.addFormRow(form, r++, I18n.t("edit.note"), tfAudit);
        BankingTheme.addFormRow(form, r, I18n.t("edit.tag"), chkAnt);
        root.add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnDelete = BankingTheme.dangerButton(I18n.t("edit.delete"));
        btnDelete.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, I18n.t("ledger.msg.conf_del"), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                ctx.ledger.deleteTransaction(tx.id());
                ctx.notifyDataChanged();
                dispose();
            }
        });
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dispose());
        JButton btnSave = BankingTheme.primaryButton(I18n.t("app.save_changes"));
        btnSave.addActionListener(e -> {
            try {
                TypeOpt selType = (TypeOpt) cbType.getSelectedItem();
                String newType = selType != null ? selType.code() : tx.txType();
                AccOpt acc = (AccOpt) cbAcc.getSelectedItem();
                AccOpt tgt = (AccOpt) cbTgt.getSelectedItem();
                String rawDate = tfDate.getText().trim().replace(" ", "T");
                if (rawDate.length() == 16) rawDate += ":00Z";
                ctx.ledger.updateTransaction(
                        tx.id(),
                        newType,
                        acc != null ? acc.id() : tx.accountId(),
                        "transfer".equals(newType) && tgt != null ? tgt.id() : null,
                        Money.parseUsdToCents(tfAmount.getText()),
                        I18n.categoryToCanonical(String.valueOf(cbCat.getSelectedItem())),
                        tfSub.getText(),
                        tfDesc.getText(),
                        rawDate,
                        chkAnt.isSelected(),
                        tfAudit.getText()
                );
                ctx.notifyDataChanged();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("edit.save_err"), JOptionPane.ERROR_MESSAGE);
            }
        });
        footer.add(btnDelete);
        footer.add(btnCancel);
        footer.add(btnSave);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        BankingTheme.sizeDialogComfortably(this, owner, 600, 610);
    }
}
