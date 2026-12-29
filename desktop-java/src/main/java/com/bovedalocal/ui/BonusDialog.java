package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.AccountBalance;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Diálogo limpio estilo Apple para Bonos / Ingresos Extraordinarios auditados (ES/EN).
 */
public final class BonusDialog extends JDialog {
    private record AccOpt(String id, String label) {
        @Override public String toString() { return label; }
    }

    public BonusDialog(Frame owner, AppContext ctx) {
        super(owner, I18n.t("bonus.title"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(I18n.t("bonus.h1")));
        head.add(BankingTheme.mutedLabel(I18n.t("bonus.sub")));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());

        JTextField tfAmount = BankingTheme.textField(14);
        JTextField tfDesc = BankingTheme.textField(18);
        JComboBox<AccOpt> cbAcc = new JComboBox<>();
        BankingTheme.styleCombo(cbAcc);
        for (AccountBalance a : ctx.ledger.getBalancesSummary().accounts()) {
            if (!"credit".equals(a.accountType())) {
                cbAcc.addItem(new AccOpt(a.id(), I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")"));
            }
        }
        JTextField tfDate = BankingTheme.textField(14);
        tfDate.setText(Ids.todayIso());
        JTextField tfAudit = BankingTheme.textField(18);
        JCheckBox chkNextCycle = new JCheckBox(I18n.t("bonus.next_cycle"));
        chkNextCycle.setOpaque(false);
        chkNextCycle.setForeground(BankingTheme.TEXT);
        chkNextCycle.setFont(BankingTheme.FONT_BOLD);

        BankingTheme.addFormRow(form, 0, I18n.tf("edit.amount", Money.getActiveCurrencyCode()), tfAmount);
        BankingTheme.addFormRow(form, 1, I18n.t("dash.col.concept"), tfDesc);
        BankingTheme.addFormRow(form, 2, I18n.t("bonus.dest"), cbAcc);
        BankingTheme.addFormRow(form, 3, I18n.t("dash.col.date"), tfDate);
        BankingTheme.addFormRow(form, 4, I18n.t("bonus.audit"), tfAudit);
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0; g.gridy = 5; g.gridwidth = 2; g.weightx = 1.0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(10, 0, 2, 0);
        form.add(chkNextCycle, g);
        root.add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dispose());
        JButton btnSave = BankingTheme.primaryButton(I18n.t("bonus.save"));
        btnSave.addActionListener(e -> {
            try {
                long cents = Money.parseUsdToCents(tfAmount.getText());
                AccOpt opt = (AccOpt) cbAcc.getSelectedItem();
                ctx.ledger.recordBonus(
                        cents,
                        tfDesc.getText().trim(),
                        opt != null ? opt.id() : null,
                        tfDate.getText().trim() + "T12:00:00",
                        tfAudit.getText().trim(),
                        chkNextCycle.isSelected()
                );
                ctx.notifyDataChanged();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        footer.add(btnCancel);
        footer.add(btnSave);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        BankingTheme.sizeDialogComfortably(this, owner, 540, 460);
    }
}
