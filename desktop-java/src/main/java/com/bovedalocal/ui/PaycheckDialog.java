package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.AccountBalance;
import com.bovedalocal.model.Models.CycleSummary;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.time.LocalDate;

/**
 * Diálogo para registrar un pago real recibido (catorcena, quincena o salario)
 * con soporte para iniciar un nuevo ciclo desde la fecha real de pago.
 */
public final class PaycheckDialog extends JDialog {
    private record AccOpt(String id, String label) {
        @Override public String toString() { return label; }
    }

    public PaycheckDialog(Frame owner, AppContext ctx) {
        super(owner, I18n.t("pay.title"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        CycleSummary cy = ctx.analytics.getCycleSummary(LocalDate.now());
        boolean hasRecentBonusWithoutPaycheck = !cy.hasPaycheckInCycle() && cy.bonusesCents() > 0;

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(I18n.t("pay.h1")));
        head.add(BankingTheme.mutedLabel(I18n.t("pay.sub")));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());

        JTextField tfAmount = BankingTheme.textField(14);
        if (cy.expectedSalaryCents() > 0) {
            tfAmount.setText(String.format(java.util.Locale.US, "%.2f", Money.centsToUsd(cy.expectedSalaryCents())));
        }

        JComboBox<AccOpt> cbAcc = new JComboBox<>();
        BankingTheme.styleCombo(cbAcc);
        int debitIdx = 0;
        int idx = 0;
        for (AccountBalance a : ctx.ledger.getBalancesSummary().accounts()) {
            if ("debit".equals(a.accountType()) || "cash".equals(a.accountType())) {
                cbAcc.addItem(new AccOpt(a.id(), I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")"));
                if ("debit".equals(a.accountType())) debitIdx = idx;
                idx++;
            }
        }
        if (cbAcc.getItemCount() > 0) cbAcc.setSelectedIndex(debitIdx);

        JTextField tfDate = BankingTheme.textField(14);
        tfDate.setText(Ids.todayIso());

        JTextField tfDesc = BankingTheme.textField(18);
        tfDesc.setText(I18n.t("pay.def_desc"));

        JCheckBox chkStartNew = new JCheckBox(I18n.t("pay.start_new"));
        chkStartNew.setOpaque(false);
        chkStartNew.setForeground(BankingTheme.TEXT);
        chkStartNew.setFont(BankingTheme.FONT_BOLD);
        chkStartNew.setSelected(!hasRecentBonusWithoutPaycheck && cy.totalExpensesCents() == 0);

        JCheckBox chkAlreadyInBal = new JCheckBox(I18n.t("pay.already_in_bal"));
        chkAlreadyInBal.setOpaque(false);
        chkAlreadyInBal.setForeground(BankingTheme.ACCENT);
        chkAlreadyInBal.setFont(BankingTheme.FONT_BOLD);
        chkAlreadyInBal.setSelected(false);

        int r = 0;
        BankingTheme.addFormRow(form, r++, I18n.tf("pay.amount", Money.getActiveCurrencyCode()), tfAmount);
        BankingTheme.addFormRow(form, r++, I18n.t("pay.dest"), cbAcc);
        BankingTheme.addFormRow(form, r++, I18n.t("pay.date"), tfDate);
        BankingTheme.addFormRow(form, r++, I18n.t("pay.concept"), tfDesc);

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = r++;
        g.gridwidth = 2;
        g.weightx = 1.0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(10, 0, 2, 0);
        form.add(chkStartNew, g);

        GridBagConstraints gBal = new GridBagConstraints();
        gBal.gridx = 0;
        gBal.gridy = r++;
        gBal.gridwidth = 2;
        gBal.weightx = 1.0;
        gBal.fill = GridBagConstraints.HORIZONTAL;
        gBal.insets = new Insets(6, 0, 2, 0);
        form.add(chkAlreadyInBal, gBal);

        GridBagConstraints gBalHint = new GridBagConstraints();
        gBalHint.gridx = 0;
        gBalHint.gridy = r++;
        gBalHint.gridwidth = 2;
        gBalHint.weightx = 1.0;
        gBalHint.fill = GridBagConstraints.HORIZONTAL;
        gBalHint.insets = new Insets(0, 4, 4, 0);
        JLabel balHint = new JLabel("<html><body style='width:410px'>" + I18n.t("pay.already_in_bal_hint") + "</body></html>");
        balHint.setFont(BankingTheme.FONT_KICKER);
        balHint.setForeground(BankingTheme.MUTED);
        form.add(balHint, gBalHint);

        if (hasRecentBonusWithoutPaycheck) {
            GridBagConstraints g2 = new GridBagConstraints();
            g2.gridx = 0;
            g2.gridy = r;
            g2.gridwidth = 2;
            g2.weightx = 1.0;
            g2.fill = GridBagConstraints.HORIZONTAL;
            g2.insets = new Insets(2, 4, 4, 0);
            JLabel hint = new JLabel("<html><body style='width:380px'>" + I18n.t("pay.early_bonus_hint") + "</body></html>");
            hint.setFont(BankingTheme.FONT_KICKER);
            hint.setForeground(BankingTheme.EMERALD);
            form.add(hint, g2);
        }

        root.add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnCancel = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnCancel.addActionListener(e -> dispose());
        JButton btnSave = BankingTheme.emeraldButton(I18n.t("pay.save"));
        btnSave.addActionListener(e -> {
            try {
                long cents = Money.parseUsdToCents(tfAmount.getText());
                AccOpt opt = (AccOpt) cbAcc.getSelectedItem();
                ctx.ledger.recordPaycheck(
                        cents,
                        opt != null ? opt.id() : null,
                        tfDate.getText().trim(),
                        tfDesc.getText().trim(),
                        chkStartNew.isSelected(),
                        chkAlreadyInBal.isSelected()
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
        BankingTheme.sizeDialogComfortably(this, owner, 560, hasRecentBonusWithoutPaycheck ? 530 : 495);
    }
}
