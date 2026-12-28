package com.bovedalocal.ui;

import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * Diálogo estilo Apple para editar LITERALMENTE TODOS los campos de cualquier gasto o movimiento ya realizado:
 * tipo, cuenta origen/destino, monto, concepto, categoría, subcategoría, fecha/hora, nota y marca hormiga.
 */
public final class EditTransactionDialog extends JDialog {
    private record AccOpt(String id, String label) {
        @Override public String toString() { return label; }
    }

    private record TypeOpt(String code, String label) {
        @Override public String toString() { return label; }
    }

    public EditTransactionDialog(Frame owner, AppContext ctx, TransactionRecord tx) {
        super(owner, "Editar Movimiento Completo", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle("Editar Movimiento"));
        head.add(BankingTheme.mutedLabel("Puedes corregir categoría, monto, cuenta, tipo, fecha o cualquier detalle. Se sincroniza por LAN."));
        root.add(head, BorderLayout.NORTH);

        JPanel form = BankingTheme.card(new GridBagLayout());

        TypeOpt[] types = {
                new TypeOpt("expense", "Gasto"),
                new TypeOpt("income", "Ingreso"),
                new TypeOpt("bonus", "Bono / Extra"),
                new TypeOpt("transfer", "Transferencia / Retiro")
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
            AccOpt o = new AccOpt(a.id(), a.name() + " (" + a.accountType() + ")");
            cbAcc.addItem(o);
            cbTgt.addItem(o);
            if (a.id().equals(tx.accountId())) cbAcc.setSelectedItem(o);
            if (a.id().equals(tx.targetAccountId())) cbTgt.setSelectedItem(o);
        }

        JTextField tfAmount = BankingTheme.textField(14);
        tfAmount.setText(Money.formatPlainUsd(tx.totalCents()));
        JComboBox<String> cbCat = BankingTheme.comboBox(DEFAULT_CATEGORIES);
        cbCat.setEditable(true);
        cbCat.setSelectedItem(tx.category());
        JTextField tfSub = BankingTheme.textField(16);
        tfSub.setText(tx.subcategory());
        JTextField tfDesc = BankingTheme.textField(18);
        tfDesc.setText(tx.description());
        JTextField tfDate = BankingTheme.textField(16);
        tfDate.setText(tx.occurredAt().replace("T", " ").substring(0, Math.min(16, tx.occurredAt().length())));
        JTextField tfAudit = BankingTheme.textField(18);
        tfAudit.setText(tx.auditNote());
        JCheckBox chkAnt = new JCheckBox("Marcar como Gasto Hormiga", tx.isAntExpense());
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
        BankingTheme.addFormRow(form, r++, "Tipo de movimiento", cbType);
        BankingTheme.addFormRow(form, r++, "Cuenta Origen", cbAcc);
        BankingTheme.addFormRow(form, r++, "Cuenta Destino (si es transferencia)", cbTgt);
        BankingTheme.addFormRow(form, r++, "Monto (" + Money.getActiveCurrencyCode() + ")", tfAmount);
        BankingTheme.addFormRow(form, r++, "Concepto / Descripción", tfDesc);
        BankingTheme.addFormRow(form, r++, "Categoría", cbCat);
        BankingTheme.addFormRow(form, r++, "Subcategoría", tfSub);
        BankingTheme.addFormRow(form, r++, "Fecha / Hora (AAAA-MM-DD HH:mm)", tfDate);
        BankingTheme.addFormRow(form, r++, "Nota", tfAudit);
        BankingTheme.addFormRow(form, r, "Etiqueta", chkAnt);
        root.add(form, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnDelete = BankingTheme.dangerButton("Eliminar");
        btnDelete.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, "¿Eliminar este movimiento?", "Confirmar", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                ctx.ledger.deleteTransaction(tx.id());
                ctx.notifyDataChanged();
                dispose();
            }
        });
        JButton btnCancel = BankingTheme.secondaryButton("Cancelar");
        btnCancel.addActionListener(e -> dispose());
        JButton btnSave = BankingTheme.primaryButton("Guardar Cambios");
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
                        String.valueOf(cbCat.getSelectedItem()),
                        tfSub.getText(),
                        tfDesc.getText(),
                        rawDate,
                        chkAnt.isSelected(),
                        tfAudit.getText()
                );
                ctx.notifyDataChanged();
                dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error al guardar", JOptionPane.ERROR_MESSAGE);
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
