package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Ids;
import com.bovedalocal.model.Models.*;
import static com.bovedalocal.model.Models.*;
import com.bovedalocal.model.Money;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

/**
 * Módulo Manual de Productos (CRUD) + Comparador de Canasta Local (ES/EN).
 */
public final class ProductsPanel extends JPanel {
    private final AppContext ctx;
    private String editingProductId = null;

    private final JLabel lblFormTitle = BankingTheme.sectionTitle(I18n.t("prod.new_title"));
    private final JTextField tfName = BankingTheme.textField(16);
    private final JTextField tfPrice = BankingTheme.textField(8);
    private final JTextField tfDesc = BankingTheme.textField(20);
    private final JComboBox<String> cbStore = BankingTheme.comboBox(SUPPORTED_STORES);
    private final JTextField tfUnit = BankingTheme.textField(8);
    private final JTextField tfDate = BankingTheme.textField(10);
    private final JButton btnSave = BankingTheme.primaryButton(I18n.t("prod.save"));
    private final JButton btnCancelEdit = BankingTheme.secondaryButton(I18n.t("prod.cancel_edit"));

    private final JTextField tfSearch = BankingTheme.textField(18);
    private final JComboBox<String> cbFilterStore;

    private final DefaultTableModel prodModel = new DefaultTableModel(
            new String[]{"ID", I18n.t("ledger.col.prod"), I18n.t("prod.desc"), I18n.t("prod.col.store"), I18n.t("prod.col.unit"), I18n.t("prod.col.captured"), I18n.t("prod.col.price")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable prodTable = new JTable(prodModel);

    private final DefaultTableModel compareModel = new DefaultTableModel(
            new String[]{I18n.t("ledger.col.prod"), I18n.t("prod.col.stores"), I18n.t("prod.col.best"), I18n.t("prod.col.min"), I18n.t("prod.col.max"), I18n.t("prod.col.savings"), "%", I18n.t("prod.col.offers")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable compareTable = new JTable(compareModel);

    public ProductsPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        String[] storeFilters = new String[SUPPORTED_STORES.length + 1];
        storeFilters[0] = I18n.t("prod.all_stores");
        System.arraycopy(SUPPORTED_STORES, 0, storeFilters, 1, SUPPORTED_STORES.length);
        cbFilterStore = BankingTheme.comboBox(storeFilters);

        JPanel stack = BankingTheme.responsiveScrollStack(18, 24, 22, 24);

        JPanel formCard = BankingTheme.card(new BorderLayout(0, 12));
        formCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel head = new JPanel(new BorderLayout(10, 0));
        head.setOpaque(false);
        head.add(lblFormTitle, BorderLayout.CENTER);

        JPanel csvBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        csvBtns.setOpaque(false);
        JButton btnExport = BankingTheme.secondaryButton(I18n.t("prod.export_csv"));
        btnExport.addActionListener(e -> exportCsv());
        JButton btnImport = BankingTheme.secondaryButton(I18n.t("prod.import_csv"));
        btnImport.addActionListener(e -> importCsv());
        csvBtns.add(btnExport);
        csvBtns.add(btnImport);
        head.add(csvBtns, BorderLayout.EAST);
        formCard.add(head, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(2, 3, 12, 10));
        grid.setOpaque(false);
        tfUnit.setText(I18n.isEnglish() ? "unit" : "unidad");
        tfDate.setText(Ids.todayIso());
        grid.add(labeled(I18n.t("prod.name"), tfName));
        grid.add(labeled(I18n.tf("prod.price", Money.getActiveCurrencyCode()), tfPrice));
        grid.add(labeled(I18n.t("prod.store"), cbStore));
        grid.add(labeled(I18n.t("prod.desc"), tfDesc));
        grid.add(labeled(I18n.t("prod.unit"), tfUnit));
        grid.add(labeled(I18n.t("prod.date"), tfDate));
        formCard.add(grid, BorderLayout.CENTER);

        JPanel formActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        formActions.setOpaque(false);
        btnCancelEdit.setVisible(false);
        btnCancelEdit.addActionListener(e -> resetForm());
        btnSave.addActionListener(e -> submitProduct());
        formActions.add(btnCancelEdit);
        formActions.add(btnSave);
        formCard.add(formActions, BorderLayout.SOUTH);
        stack.add(formCard);
        stack.add(Box.createVerticalStrut(16));

        JPanel listCard = BankingTheme.card(new BorderLayout(0, 12));
        listCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel searchBar = new JPanel(new BorderLayout(10, 6));
        searchBar.setOpaque(false);

        JPanel leftSearch = new JPanel(new BankingTheme.WrapLayout(FlowLayout.LEFT, 8, 4));
        leftSearch.setOpaque(false);
        leftSearch.add(BankingTheme.mutedLabel(I18n.t("prod.search")));
        leftSearch.add(tfSearch);
        leftSearch.add(cbFilterStore);
        JButton btnSearch = BankingTheme.secondaryButton(I18n.t("prod.filter"));
        btnSearch.addActionListener(e -> refresh());
        tfSearch.addActionListener(e -> refresh());
        cbFilterStore.addActionListener(e -> refresh());
        leftSearch.add(btnSearch);

        JPanel rightCrud = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        rightCrud.setOpaque(false);
        JButton btnEdit = BankingTheme.amberButton(I18n.t("app.edit"));
        btnEdit.addActionListener(e -> startEditSelected());
        JButton btnDelete = BankingTheme.dangerButton(I18n.t("app.delete"));
        btnDelete.addActionListener(e -> deleteSelected());
        rightCrud.add(btnEdit);
        rightCrud.add(btnDelete);

        searchBar.add(leftSearch, BorderLayout.CENTER);
        searchBar.add(rightCrud, BorderLayout.EAST);
        listCard.add(searchBar, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        BankingTheme.styleTabbedPane(tabs);

        BankingTheme.styleTable(prodTable);
        prodTable.getColumnModel().getColumn(0).setMinWidth(0);
        prodTable.getColumnModel().getColumn(0).setMaxWidth(0);
        prodTable.getColumnModel().getColumn(6).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane spProd = BankingTheme.cleanScroll(prodTable);
        spProd.setPreferredSize(new Dimension(400, 340));
        tabs.addTab(I18n.t("prod.tab_crud"), spProd);

        BankingTheme.styleTable(compareTable);
        compareTable.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        compareTable.getColumnModel().getColumn(4).setCellRenderer(BankingTheme.rightMonoRenderer());
        compareTable.getColumnModel().getColumn(5).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane spComp = BankingTheme.cleanScroll(compareTable);
        spComp.setPreferredSize(new Dimension(400, 340));
        tabs.addTab(I18n.t("prod.tab_compare"), spComp);

        listCard.add(tabs, BorderLayout.CENTER);
        stack.add(listCard);
        add(BankingTheme.wrapResponsiveScroll(stack), BorderLayout.CENTER);
    }

    private void submitProduct() {
        try {
            long priceCents = Money.parseUsdToCents(tfPrice.getText());
            if (editingProductId == null) {
                ctx.catalog.createProduct(tfName.getText(), priceCents, tfDesc.getText(),
                        (String) cbStore.getSelectedItem(), tfUnit.getText(), tfDate.getText(), "manual");
            } else {
                ctx.catalog.updateProduct(editingProductId, tfName.getText(), priceCents, tfDesc.getText(),
                        (String) cbStore.getSelectedItem(), tfUnit.getText(), tfDate.getText());
            }
            resetForm();
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void startEditSelected() {
        int r = prodTable.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this, I18n.t("prod.msg.sel_edit")); return; }
        String id = String.valueOf(prodModel.getValueAt(r, 0));
        ProductRecord p = ctx.catalog.getProduct(id);
        editingProductId = p.id();
        tfName.setText(p.name());
        tfPrice.setText(Money.formatPlainUsd(p.priceCents()));
        tfDesc.setText(p.description());
        cbStore.setSelectedItem(p.storeName());
        tfUnit.setText(p.unitLabel());
        tfDate.setText(p.capturedAt());
        lblFormTitle.setText(I18n.tf("prod.edit_title", p.name()));
        btnSave.setText(I18n.t("app.save_changes"));
        btnCancelEdit.setVisible(true);
    }

    private void deleteSelected() {
        int r = prodTable.getSelectedRow();
        if (r < 0) { JOptionPane.showMessageDialog(this, I18n.t("prod.msg.sel_del")); return; }
        String id = String.valueOf(prodModel.getValueAt(r, 0));
        String name = String.valueOf(prodModel.getValueAt(r, 1));
        if (JOptionPane.showConfirmDialog(this, I18n.tf("prod.msg.conf_del", name), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            ctx.catalog.deleteProduct(id);
            if (id.equals(editingProductId)) resetForm();
            ctx.notifyDataChanged();
        }
    }

    private void resetForm() {
        editingProductId = null;
        tfName.setText("");
        tfPrice.setText("");
        tfDesc.setText("");
        tfUnit.setText(I18n.isEnglish() ? "unit" : "unidad");
        tfDate.setText(Ids.todayIso());
        lblFormTitle.setText(I18n.t("prod.new_title"));
        btnSave.setText(I18n.t("prod.save"));
        btnCancelEdit.setVisible(false);
    }

    private void exportCsv() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("personalbank_products.csv"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                Files.writeString(fc.getSelectedFile().toPath(), ctx.catalog.exportCsv(), StandardCharsets.UTF_8);
                JOptionPane.showMessageDialog(this, I18n.t("prod.msg.exported"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void importCsv() {
        JFileChooser fc = new JFileChooser();
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                String text = Files.readString(fc.getSelectedFile().toPath(), StandardCharsets.UTF_8);
                int count = ctx.catalog.importCsv(text);
                ctx.notifyDataChanged();
                JOptionPane.showMessageDialog(this, I18n.tf("prod.msg.imported", count));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    public void refresh() {
        String q = tfSearch.getText();
        String store = (String) cbFilterStore.getSelectedItem();
        if (I18n.t("prod.all_stores").equals(store)) store = "Todas";

        prodModel.setRowCount(0);
        for (ProductRecord p : ctx.catalog.listProducts(q, store)) {
            prodModel.addRow(new Object[]{
                    p.id(), p.name(), p.description(), p.storeName(),
                    p.unitLabel(), p.capturedAt(), Money.formatUsd(p.priceCents())
            });
        }

        compareModel.setRowCount(0);
        List<BasketComparison> comps = ctx.catalog.compareBasket(q);
        for (BasketComparison bc : comps) {
            StringBuilder offers = new StringBuilder();
            for (int i = 0; i < bc.offers().size(); i++) {
                StoreOffer o = bc.offers().get(i);
                if (i > 0) offers.append("  ·  ");
                offers.append(o.storeName()).append(" ").append(Money.formatUsd(o.priceCents()));
            }
            compareModel.addRow(new Object[]{
                    bc.productName() + " (" + bc.unitLabel() + ")",
                    bc.storesCompared(), bc.cheapestStore(),
                    Money.formatUsd(bc.cheapestPriceCents()), Money.formatUsd(bc.highestPriceCents()),
                    Money.formatUsd(bc.savingsCents()), bc.savingsPct() + "%", offers.toString()
            });
        }
    }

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
