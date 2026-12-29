package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Money;
import com.bovedalocal.service.CurrencyService.CurrencyOption;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;

/**
 * Asistente de primera entrada estilo Apple (ES/EN, selector de idioma y 160+ monedas ISO 4217).
 */
public final class OnboardingDialog extends JDialog {
    private boolean saved = false;

    private record LangOpt(String code, String label) {
        @Override public String toString() { return label; }
    }

    private record CycleOpt(String code, String label) {
        @Override public String toString() { return label; }
    }

    public OnboardingDialog(Frame owner, AppContext ctx) {
        super(owner, I18n.t("onb.title"), true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(24, 28, 22, 28));

        JPanel header = new JPanel(new GridLayout(2, 1, 0, 4));
        header.setOpaque(false);
        JLabel title = new JLabel(I18n.t("onb.h1"));
        title.setFont(BankingTheme.FONT_TITLE);
        title.setForeground(BankingTheme.TEXT);
        JLabel sub = BankingTheme.mutedLabel(I18n.t("onb.sub"));
        header.add(title);
        header.add(sub);
        root.add(header, BorderLayout.NORTH);

        JPanel formCard = BankingTheme.card(new GridBagLayout());

        LangOpt[] langs = {new LangOpt("es", "Español"), new LangOpt("en", "English")};
        JComboBox<LangOpt> cbLang = new JComboBox<>(langs);
        BankingTheme.styleCombo(cbLang);
        cbLang.setSelectedIndex(I18n.isEnglish() ? 1 : 0);
        cbLang.addActionListener(e -> {
            LangOpt sel = (LangOpt) cbLang.getSelectedItem();
            if (sel != null && !sel.code().equals(I18n.getLang())) {
                I18n.setLang(sel.code());
                dispose();
                SwingUtilities.invokeLater(() -> new OnboardingDialog(owner, ctx).setVisible(true));
            }
        });

        JTextField tfName = BankingTheme.textField(18);
        List<CurrencyOption> allCurrencies = ctx.currencies.listAllWorldCurrencies();
        JComboBox<CurrencyOption> cbCurrency = new JComboBox<>(allCurrencies.toArray(new CurrencyOption[0]));
        BankingTheme.styleCombo(cbCurrency);

        CycleOpt[] cycles = {
                new CycleOpt("quincenal", I18n.t("cycle.semimonthly")),
                new CycleOpt("catorcenal", I18n.t("cycle.biweekly")),
                new CycleOpt("mensual", I18n.t("cycle.monthly"))
        };
        JComboBox<CycleOpt> cbCycle = new JComboBox<>(cycles);
        BankingTheme.styleCombo(cbCycle);
        JTextField tfCutoff = BankingTheme.textField(8);
        tfCutoff.setText("15");
        JTextField tfAnchor = BankingTheme.textField(14);
        tfAnchor.setText(Ids.todayIso());
        JTextField tfSalary = BankingTheme.textField(14);
        tfSalary.setText("600.00");

        JTextField tfCash = BankingTheme.textField(14);
        tfCash.setText("0.00");
        JTextField tfDebit = BankingTheme.textField(14);
        tfDebit.setText("0.00");
        JTextField tfCreditLimit = BankingTheme.textField(14);
        tfCreditLimit.setText("500.00");
        JTextField tfCreditDebt = BankingTheme.textField(14);
        tfCreditDebt.setText("0.00");
        JTextField tfSavings = BankingTheme.textField(14);
        tfSavings.setText("0.00");

        int r = 0;
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.lang"), cbLang);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.name"), tfName);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.currency"), cbCurrency);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.cycle"), cbCycle);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.cutoff"), tfCutoff);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.anchor"), tfAnchor);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.salary"), tfSalary);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.cash"), tfCash);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.debit"), tfDebit);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.credit_lim"), tfCreditLimit);
        BankingTheme.addFormRow(formCard, r++, I18n.t("onb.credit_debt"), tfCreditDebt);
        BankingTheme.addFormRow(formCard, r, I18n.t("onb.savings"), tfSavings);

        JScrollPane scroll = new JScrollPane(formCard);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        BankingTheme.styleScrollPane(scroll, BankingTheme.BG);
        root.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        footer.setOpaque(false);
        JButton btnStart = BankingTheme.primaryButton(I18n.t("onb.start"));
        btnStart.addActionListener(e -> {
            try {
                CurrencyOption selCurr = (CurrencyOption) cbCurrency.getSelectedItem();
                CycleOpt selCycle = (CycleOpt) cbCycle.getSelectedItem();
                String code = selCurr != null ? selCurr.code() : "USD";
                ctx.ledger.saveOnboarding(
                        tfName.getText(),
                        code,
                        selCycle != null ? selCycle.code() : "quincenal",
                        Integer.parseInt(tfCutoff.getText().trim()),
                        tfAnchor.getText().trim(),
                        Money.parseUsdToCents(tfSalary.getText()),
                        Money.parseUsdToCents(tfCash.getText()),
                        Money.parseUsdToCents(tfDebit.getText()),
                        Money.parseUsdToCents(tfCreditLimit.getText()),
                        Money.parseUsdToCents(tfCreditDebt.getText()),
                        Money.parseUsdToCents(tfSavings.getText())
                );
                saved = true;
                ctx.notifyDataChanged();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("onb.check_data"), JOptionPane.ERROR_MESSAGE);
            }
        });
        footer.add(btnStart);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        BankingTheme.sizeDialogComfortably(this, owner, 630, 710);
    }

    public boolean isSaved() {
        return saved;
    }
}
