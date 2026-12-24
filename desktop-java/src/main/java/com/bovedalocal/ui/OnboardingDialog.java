package com.bovedalocal.ui;

import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Money;
import com.bovedalocal.service.CurrencyService.CurrencyOption;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.List;

/**
 * Asistente de primera entrada estilo Apple (dimensionado +10%, selector de todas las monedas ISO 4217).
 */
public final class OnboardingDialog extends JDialog {
    private boolean saved = false;

    public OnboardingDialog(Frame owner, AppContext ctx) {
        super(owner, "Configurar PersonalBank", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(24, 28, 22, 28));

        JPanel header = new JPanel(new GridLayout(2, 1, 0, 4));
        header.setOpaque(false);
        JLabel title = new JLabel("Bienvenido a PersonalBank");
        title.setFont(BankingTheme.FONT_TITLE);
        title.setForeground(BankingTheme.TEXT);
        JLabel sub = BankingTheme.mutedLabel("Elige tu moneda base (160+ monedas), tu ciclo de pago y tus cuentas separadas.");
        header.add(title);
        header.add(sub);
        root.add(header, BorderLayout.NORTH);

        JPanel formCard = BankingTheme.card(new GridBagLayout());

        JTextField tfName = BankingTheme.textField(18);
        List<CurrencyOption> allCurrencies = ctx.currencies.listAllWorldCurrencies();
        JComboBox<CurrencyOption> cbCurrency = new JComboBox<>(allCurrencies.toArray(new CurrencyOption[0]));
        BankingTheme.styleCombo(cbCurrency);

        JComboBox<String> cbCycle = BankingTheme.comboBox(new String[]{"quincenal", "catorcenal", "mensual"});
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
        BankingTheme.addFormRow(formCard, r++, "Tu nombre", tfName);
        BankingTheme.addFormRow(formCard, r++, "Moneda base (ISO 4217)", cbCurrency);
        BankingTheme.addFormRow(formCard, r++, "Ciclo de pago", cbCycle);
        BankingTheme.addFormRow(formCard, r++, "Día de corte (1–28)", tfCutoff);
        BankingTheme.addFormRow(formCard, r++, "Fecha ancla (catorcenal)", tfAnchor);
        BankingTheme.addFormRow(formCard, r++, "Salario base por ciclo", tfSalary);
        BankingTheme.addFormRow(formCard, r++, "Efectivo inicial", tfCash);
        BankingTheme.addFormRow(formCard, r++, "Débito inicial", tfDebit);
        BankingTheme.addFormRow(formCard, r++, "Límite tarjeta crédito", tfCreditLimit);
        BankingTheme.addFormRow(formCard, r++, "Deuda actual crédito", tfCreditDebt);
        BankingTheme.addFormRow(formCard, r, "Ahorros actuales", tfSavings);

        JScrollPane scroll = new JScrollPane(formCard);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BankingTheme.BG);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        root.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        footer.setOpaque(false);
        JButton btnStart = BankingTheme.primaryButton("Comenzar");
        btnStart.addActionListener(e -> {
            try {
                CurrencyOption selCurr = (CurrencyOption) cbCurrency.getSelectedItem();
                String code = selCurr != null ? selCurr.code() : "USD";
                ctx.ledger.saveOnboarding(
                        tfName.getText(),
                        code,
                        (String) cbCycle.getSelectedItem(),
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
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Revisa los datos", JOptionPane.ERROR_MESSAGE);
            }
        });
        footer.add(btnStart);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        BankingTheme.sizeDialogComfortably(this, owner, 620, 680);
    }

    public boolean isSaved() {
        return saved;
    }
}
