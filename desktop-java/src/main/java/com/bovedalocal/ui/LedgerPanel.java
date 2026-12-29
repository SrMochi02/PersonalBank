package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;
import com.bovedalocal.service.LedgerService.ItemInput;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Libro Mayor detallado estilo Apple Light (ES/EN): ítems, gasto hormiga, transferencias y salario histórico.
 */
public final class LedgerPanel extends JPanel {
    private final AppContext ctx;

    private record AccOpt(String id, String label) { @Override public String toString() { return label; } }
    private record TypeOpt(String code, String label) { @Override public String toString() { return label; } }

    private final JComboBox<TypeOpt> cbTxType = new JComboBox<>(new TypeOpt[]{
            new TypeOpt("expense", I18n.t("tx.expense")),
            new TypeOpt("income", I18n.t("tx.income")),
            new TypeOpt("bonus", I18n.t("tx.bonus")),
            new TypeOpt("transfer", I18n.t("tx.transfer"))
    });
    private final JComboBox<AccOpt> cbAcc = new JComboBox<>();
    private final JComboBox<AccOpt> cbTargetAcc = new JComboBox<>();
    private final JComboBox<String> cbCat = BankingTheme.comboBox(I18n.localizedCategories(DEFAULT_CATEGORIES));
    private final JTextField tfSubcat = BankingTheme.textField(10);
    private final JTextField tfDesc = BankingTheme.textField(14);
    private final JTextField tfDate = BankingTheme.textField(14);
    private final JTextField tfTotal = BankingTheme.textField(8);
    private final JCheckBox chkAnt = new JCheckBox(I18n.t("ledger.mark_ant"));

    private final DefaultTableModel itemsModel = new DefaultTableModel(
            new String[]{I18n.t("ledger.col.prod"), I18n.t("ledger.col.qty"), I18n.t("ledger.col.unit"), I18n.t("ledger.cat"), I18n.t("ledger.subcat"), I18n.t("ledger.col.ant_yn")}, 0);
    private final JTable itemsTable = new JTable(itemsModel);

    private final JCheckBox chkFilterAnt = new JCheckBox(I18n.t("ledger.only_ant"));
    private final JComboBox<TypeOpt> cbFilterType = new JComboBox<>(new TypeOpt[]{
            new TypeOpt("", I18n.t("ledger.all")),
            new TypeOpt("expense", I18n.t("tx.expense")),
            new TypeOpt("income", I18n.t("tx.income")),
            new TypeOpt("bonus", I18n.t("tx.bonus")),
            new TypeOpt("transfer", I18n.t("tx.transfer"))
    });
    private final DefaultTableModel txModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("ledger.datetime"), I18n.t("ledger.type"), I18n.t("ledger.col.items"), I18n.t("ledger.cat"), I18n.t("dash.col.account"), I18n.t("dash.col.tag"), I18n.t("dash.col.amount")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable txTable = new JTable(txModel);

    private final JTextField tfNewSalary = BankingTheme.textField(8);
    private final JTextField tfSalDate = BankingTheme.textField(10);
    private final JTextField tfSalNote = BankingTheme.textField(12);
    private final DefaultTableModel salModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("ledger.col.since"), I18n.t("ledger.col.salary"), I18n.t("ledger.salary_note")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable salTable = new JTable(salModel);

    public LedgerPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        JPanel stack = BankingTheme.responsiveScrollStack(18, 24, 22, 24);

        JPanel formCard = BankingTheme.card(new BorderLayout(0, 12));
        formCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        formCard.add(BankingTheme.sectionTitle(I18n.t("ledger.new_title")), BorderLayout.NORTH);

        JPanel fields = new JPanel(new GridLayout(2, 4, 12, 10));
        fields.setOpaque(false);
        tfDate.setText(Ids.nowIso().substring(0, 16).replace("T", " "));
        BankingTheme.styleCombo(cbTxType);
        BankingTheme.styleCombo(cbAcc);
        BankingTheme.styleCombo(cbTargetAcc);
        BankingTheme.styleCombo(cbFilterType);
        chkAnt.setBackground(BankingTheme.CARD);
        chkAnt.setForeground(BankingTheme.AMBER);
        chkAnt.setFont(BankingTheme.FONT_BOLD);

        fields.add(labeled(I18n.t("ledger.type"), cbTxType));
        fields.add(labeled(I18n.t("ledger.acc_from"), cbAcc));
        fields.add(labeled(I18n.t("ledger.acc_to"), cbTargetAcc));
        fields.add(labeled(I18n.t("ledger.datetime"), tfDate));
        fields.add(labeled(I18n.t("ledger.cat"), cbCat));
        fields.add(labeled(I18n.t("ledger.subcat"), tfSubcat));
        fields.add(labeled(I18n.t("ledger.desc"), tfDesc));
        fields.add(labeled(I18n.t("ledger.total_hint"), tfTotal));

        JPanel centerForm = new JPanel(new BorderLayout(0, 10));
        centerForm.setOpaque(false);
        centerForm.add(fields, BorderLayout.NORTH);

        BankingTheme.styleTable(itemsTable);
        itemsTable.setRowHeight(30);
        itemsModel.addRow(new Object[]{"", "1", "", I18n.categoryLabel("Supermercado"), "", "no"});
        JScrollPane isp = BankingTheme.cleanScroll(itemsTable);
        isp.setPreferredSize(new Dimension(400, 96));
        centerForm.add(isp, BorderLayout.CENTER);

        JPanel itemActions = new JPanel(new BorderLayout());
        itemActions.setOpaque(false);
        JPanel leftItemBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftItemBtns.setOpaque(false);
        JButton btnAddItem = BankingTheme.secondaryButton(I18n.t("ledger.add_item"));
        btnAddItem.addActionListener(e -> itemsModel.addRow(new Object[]{"", "1", "", cbCat.getSelectedItem(), tfSubcat.getText(), chkAnt.isSelected() ? "si" : "no"}));
        JButton btnRemItem = BankingTheme.dangerButton(I18n.t("ledger.rem_item"));
        btnRemItem.addActionListener(e -> {
            int r = itemsTable.getSelectedRow();
            if (r >= 0 && itemsModel.getRowCount() > 1) itemsModel.removeRow(r);
        });
        leftItemBtns.add(btnAddItem);
        leftItemBtns.add(btnRemItem);
        leftItemBtns.add(chkAnt);

        JButton btnSaveTx = BankingTheme.primaryButton(I18n.t("ledger.save_tx"));
        btnSaveTx.addActionListener(e -> submitTransaction());
        itemActions.add(leftItemBtns, BorderLayout.WEST);
        itemActions.add(btnSaveTx, BorderLayout.EAST);
        centerForm.add(itemActions, BorderLayout.SOUTH);

        formCard.add(centerForm, BorderLayout.CENTER);
        stack.add(formCard);
        stack.add(Box.createVerticalStrut(14));

        JPanel bottomGrid = new JPanel(new BorderLayout(16, 0));
        bottomGrid.setOpaque(false);
        bottomGrid.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel histCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel histHead = new JPanel(new BorderLayout(10, 4));
        histHead.setOpaque(false);
        histHead.add(BankingTheme.sectionTitle(I18n.t("ledger.history")), BorderLayout.CENTER);
        JPanel filters = new JPanel(new BankingTheme.WrapLayout(FlowLayout.RIGHT, 8, 2));
        filters.setOpaque(false);
        chkFilterAnt.setBackground(BankingTheme.CARD);
        chkFilterAnt.setForeground(BankingTheme.AMBER);
        chkFilterAnt.setFont(BankingTheme.FONT_BOLD);
        chkFilterAnt.addActionListener(e -> refresh());
        cbFilterType.addActionListener(e -> refresh());
        JButton btnEditTx = BankingTheme.amberButton(I18n.t("app.edit"));
        btnEditTx.addActionListener(e -> editSelectedTx());
        JButton btnAdjustAcc = BankingTheme.secondaryButton(I18n.t("ledger.adjust_acc"));
        btnAdjustAcc.addActionListener(e -> openAdjustAccountDialog());
        JButton btnDelTx = BankingTheme.dangerButton(I18n.t("app.delete"));
        btnDelTx.addActionListener(e -> deleteSelectedTx());
        filters.add(cbFilterType);
        filters.add(chkFilterAnt);
        filters.add(btnAdjustAcc);
        filters.add(btnEditTx);
        filters.add(btnDelTx);
        histHead.add(filters, BorderLayout.EAST);
        histCard.add(histHead, BorderLayout.NORTH);

        BankingTheme.styleTable(txTable);
        txTable.getColumnModel().getColumn(0).setMinWidth(0);
        txTable.getColumnModel().getColumn(0).setMaxWidth(0);
        txTable.getColumnModel().getColumn(7).setCellRenderer(BankingTheme.rightMonoRenderer());
        txTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) editSelectedTx();
            }
        });
        histCard.add(BankingTheme.cleanScroll(txTable), BorderLayout.CENTER);
        bottomGrid.add(histCard, BorderLayout.CENTER);

        JPanel salCard = BankingTheme.card(new BorderLayout(0, 10));
        salCard.setPreferredSize(new Dimension(290, 0));
        JPanel salHead = new JPanel(new BorderLayout());
        salHead.setOpaque(false);
        salHead.add(BankingTheme.sectionTitle(I18n.t("ledger.salary_title")), BorderLayout.WEST);
        JButton btnFixSal = BankingTheme.amberButton(I18n.t("ledger.salary_fix"));
        btnFixSal.addActionListener(e -> correctSelectedSalary());
        salHead.add(btnFixSal, BorderLayout.EAST);
        salCard.add(salHead, BorderLayout.NORTH);

        BankingTheme.styleTable(salTable);
        salTable.getColumnModel().getColumn(0).setMinWidth(0);
        salTable.getColumnModel().getColumn(0).setMaxWidth(0);
        salTable.getColumnModel().getColumn(2).setCellRenderer(BankingTheme.rightMonoRenderer());
        salCard.add(BankingTheme.cleanScroll(salTable), BorderLayout.CENTER);

        JPanel salForm = new JPanel(new GridLayout(4, 1, 0, 8));
        salForm.setOpaque(false);
        tfSalDate.setText(Ids.todayIso());
        salForm.add(labeled(I18n.t("ledger.salary_new"), tfNewSalary));
        salForm.add(labeled(I18n.t("ledger.salary_from"), tfSalDate));
        salForm.add(labeled(I18n.t("ledger.salary_note"), tfSalNote));
        JButton btnAddSal = BankingTheme.secondaryButton(I18n.t("ledger.salary_save"));
        btnAddSal.addActionListener(e -> {
            try {
                ctx.ledger.updateSalary(Money.parseUsdToCents(tfNewSalary.getText()), tfSalDate.getText(), tfSalNote.getText());
                tfNewSalary.setText("");
                tfSalNote.setText("");
                ctx.notifyDataChanged();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        });
        salForm.add(btnAddSal);
        salCard.add(salForm, BorderLayout.SOUTH);
        bottomGrid.add(salCard, BorderLayout.EAST);
        bottomGrid.setPreferredSize(new Dimension(600, 340));

        stack.add(bottomGrid);
        add(BankingTheme.wrapResponsiveScroll(stack), BorderLayout.CENTER);
    }

    private void submitTransaction() {
        if (itemsTable.isEditing()) itemsTable.getCellEditor().stopCellEditing();
        try {
            TypeOpt selType = (TypeOpt) cbTxType.getSelectedItem();
            String type = selType != null ? selType.code() : "expense";
            AccOpt acc = (AccOpt) cbAcc.getSelectedItem();
            AccOpt tgt = (AccOpt) cbTargetAcc.getSelectedItem();
            if (acc == null) throw new IllegalStateException(I18n.t("dash.err_no_profile"));

            String rawDate = tfDate.getText().trim().replace(" ", "T");
            if (rawDate.length() == 16) rawDate += ":00Z";

            List<ItemInput> items = new ArrayList<>();
            if ("expense".equals(type)) {
                for (int r = 0; r < itemsModel.getRowCount(); r++) {
                    String pname = strAt(itemsModel.getValueAt(r, 0));
                    String qtyStr = strAt(itemsModel.getValueAt(r, 1));
                    String priceStr = strAt(itemsModel.getValueAt(r, 2));
                    if (pname.isBlank() && priceStr.isBlank()) continue;
                    double qty = qtyStr.isBlank() ? 1.0 : Double.parseDouble(qtyStr);
                    long unitCents = Money.parseUsdToCents(priceStr);
                    String cat = I18n.categoryToCanonical(strAt(itemsModel.getValueAt(r, 3)));
                    String sub = strAt(itemsModel.getValueAt(r, 4));
                    String aVal = strAt(itemsModel.getValueAt(r, 5));
                    boolean ant = "si".equalsIgnoreCase(aVal) || "sí".equalsIgnoreCase(aVal) || "yes".equalsIgnoreCase(aVal) || chkAnt.isSelected();
                    items.add(new ItemInput(pname.isBlank() ? tfDesc.getText() : pname, qty, unitCents, cat, sub, ant, "", null));
                }
            }

            Long explicitTotal = tfTotal.getText().isBlank() ? null : Money.parseUsdToCents(tfTotal.getText());
            ctx.ledger.recordTransaction(
                    type, acc.id(), "transfer".equals(type) && tgt != null ? tgt.id() : null,
                    explicitTotal, I18n.categoryToCanonical(String.valueOf(cbCat.getSelectedItem())), tfSubcat.getText(),
                    tfDesc.getText(), rawDate, chkAnt.isSelected(), "", items.isEmpty() ? null : items
            );

            tfDesc.setText("");
            tfSubcat.setText("");
            tfTotal.setText("");
            chkAnt.setSelected(false);
            itemsModel.setRowCount(0);
            itemsModel.addRow(new Object[]{"", "1", "", cbCat.getSelectedItem(), "", "no"});
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void editSelectedTx() {
        int row = txTable.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, I18n.t("ledger.msg.sel_edit")); return; }
        String id = String.valueOf(txModel.getValueAt(row, 0));
        TransactionRecord tx = ctx.ledger.getTransaction(id);
        Frame owner = (Frame) SwingUtilities.getWindowAncestor(this);
        new EditTransactionDialog(owner, ctx, tx).setVisible(true);
    }

    private void correctSelectedSalary() {
        int row = salTable.getSelectedRow();
        if (row < 0 && salModel.getRowCount() > 0) row = 0;
        if (row < 0) { JOptionPane.showMessageDialog(this, I18n.t("ledger.msg.no_sal")); return; }
        String salId = String.valueOf(salModel.getValueAt(row, 0));
        String curAmt = String.valueOf(salModel.getValueAt(row, 2)).replaceAll("[^0-9.]", "");
        String input = JOptionPane.showInputDialog(this, I18n.t("ledger.msg.fix_sal"), curAmt);
        if (input == null || input.isBlank()) return;
        try {
            ctx.ledger.correctSalaryRecord(salId, Money.parseUsdToCents(input), "Salary adjustment -> " + input.trim());
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openAdjustAccountDialog() {
        List<AccountBalance> accs = ctx.ledger.getBalancesSummary().accounts();
        if (accs.isEmpty()) return;
        String[] labels = accs.stream().map(a -> I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")").toArray(String[]::new);
        String chosen = (String) JOptionPane.showInputDialog(this, I18n.t("ledger.msg.adj_acc_pick"), I18n.t("ledger.msg.adj_acc_title"),
                JOptionPane.PLAIN_MESSAGE, null, labels, labels[0]);
        if (chosen == null) return;
        AccountBalance target = accs.stream().filter(a -> (I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")").equals(chosen)).findFirst().orElse(null);
        if (target == null) return;

        String prompt = "credit".equals(target.accountType())
                ? I18n.tf("ledger.msg.adj_debt", I18n.accountNameLabel(target.name()))
                : I18n.tf("ledger.msg.adj_open", I18n.accountNameLabel(target.name()));
        String openStr = JOptionPane.showInputDialog(this, prompt, Money.formatPlainUsd(target.openingBalanceCents()));
        if (openStr == null || openStr.isBlank()) return;
        Long newLimit = null;
        if ("credit".equals(target.accountType())) {
            String limStr = JOptionPane.showInputDialog(this, I18n.t("ledger.msg.adj_limit"), Money.formatPlainUsd(target.creditLimitCents()));
            if (limStr != null && !limStr.isBlank()) newLimit = Money.parseUsdToCents(limStr);
        }
        try {
            ctx.ledger.updateAccount(target.id(), null, Money.parseUsdToCents(openStr), newLimit);
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void deleteSelectedTx() {
        int row = txTable.getSelectedRow();
        if (row < 0) { JOptionPane.showMessageDialog(this, I18n.t("ledger.msg.sel_del")); return; }
        String id = String.valueOf(txModel.getValueAt(row, 0));
        if (JOptionPane.showConfirmDialog(this, I18n.t("ledger.msg.conf_del"), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.ledger.deleteTransaction(id);
            ctx.notifyDataChanged();
        }
    }

    public void refresh() {
        BalancesSummary bal = ctx.ledger.getBalancesSummary();
        refreshCombo(cbAcc, bal.accounts());
        refreshCombo(cbTargetAcc, bal.accounts());

        TypeOpt fOpt = (TypeOpt) cbFilterType.getSelectedItem();
        String typeFilter = (fOpt == null || fOpt.code().isBlank()) ? null : fOpt.code();
        List<TransactionRecord> list = ctx.ledger.listTransactions(null, typeFilter, chkFilterAnt.isSelected(), 300);

        txModel.setRowCount(0);
        for (TransactionRecord t : list) {
            String sign = "expense".equals(t.txType()) ? "-" : "transfer".equals(t.txType()) ? "→ " : "+";
            StringBuilder detail = new StringBuilder();
            if (!t.items().isEmpty()) {
                for (int i = 0; i < t.items().size(); i++) {
                    TxItem it = t.items().get(i);
                    if (i > 0) detail.append(" · ");
                    detail.append(it.productName()).append(" (").append(it.quantity()).append(" × ").append(Money.formatUsd(it.unitPriceCents())).append(")");
                }
            } else {
                detail.append(t.description());
            }
            txModel.addRow(new Object[]{
                    t.id(),
                    t.occurredAt().replace("T", " ").substring(0, Math.min(16, t.occurredAt().length())),
                    I18n.txTypeLabel(t.txType()),
                    detail.toString(),
                    I18n.categoryLabel(t.category()) + (t.subcategory().isBlank() ? "" : " / " + t.subcategory()),
                    I18n.accountNameLabel(t.accountName()) + (t.targetAccountName().isBlank() ? "" : " → " + I18n.accountNameLabel(t.targetAccountName())),
                    t.isAntExpense() ? I18n.t("dash.tag.ant") : (t.auditNote().isBlank() ? "—" : t.auditNote()),
                    sign + Money.formatUsd(t.totalCents())
            });
        }

        salModel.setRowCount(0);
        for (SalaryRecord s : ctx.ledger.listSalaryHistory()) {
            salModel.addRow(new Object[]{s.id(), s.effectiveFrom(), Money.formatUsd(s.amountCents()), s.note()});
        }
    }

    private void refreshCombo(JComboBox<AccOpt> combo, List<AccountBalance> accs) {
        AccOpt prev = (AccOpt) combo.getSelectedItem();
        combo.removeAllItems();
        for (AccountBalance a : accs) combo.addItem(new AccOpt(a.id(), I18n.accountNameLabel(a.name()) + " (" + I18n.accountTypeLabel(a.accountType()) + ")"));
        if (prev != null) {
            for (int i = 0; i < combo.getItemCount(); i++) {
                if (combo.getItemAt(i).id().equals(prev.id())) { combo.setSelectedIndex(i); break; }
            }
        }
    }

    private static String strAt(Object v) { return v == null ? "" : String.valueOf(v).trim(); }

    private JPanel labeled(String text, JComponent field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(text);
        l.setForeground(BankingTheme.MUTED);
        l.setFont(BankingTheme.FONT_KICKER);
        p.add(l, BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }
}
