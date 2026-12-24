package com.bovedalocal.ui;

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
 * Módulo Manual de Productos (CRUD: crear, editar, borrar) + Comparador de Canasta Local estilo Apple Light.
 */
public final class ProductsPanel extends JPanel {
    private final AppContext ctx;
    private String editingProductId = null;

    private final JLabel lblFormTitle = BankingTheme.sectionTitle("Nuevo Producto (Catálogo Manual)");
    private final JTextField tfName = BankingTheme.textField(16);
    private final JTextField tfPrice = BankingTheme.textField(8);
    private final JTextField tfDesc = BankingTheme.textField(20);
    private final JComboBox<String> cbStore = BankingTheme.comboBox(SUPPORTED_STORES);
    private final JTextField tfUnit = BankingTheme.textField(8);
    private final JTextField tfDate = BankingTheme.textField(10);
    private final JButton btnSave = BankingTheme.primaryButton("Guardar Producto");
    private final JButton btnCancelEdit = BankingTheme.secondaryButton("Cancelar Edición");

    private final JTextField tfSearch = BankingTheme.textField(18);
    private final JComboBox<String> cbFilterStore;

    private final DefaultTableModel prodModel = new DefaultTableModel(
            new String[]{"ID", "Producto", "Descripción", "Cadena", "Unidad", "Captura", "Precio"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable prodTable = new JTable(prodModel);

    private final DefaultTableModel compareModel = new DefaultTableModel(
            new String[]{"Producto", "Cadenas", "Mejor Opción", "Mínimo", "Máximo", "Ahorro", "%", "Comparativa por Cadena"}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable compareTable = new JTable(compareModel);

    public ProductsPanel(AppContext ctx) {
        this.ctx = ctx;
        setLayout(new BorderLayout(0, 16));
        setBackground(BankingTheme.BG);
        setBorder(new EmptyBorder(20, 26, 22, 26));

        String[] storeFilters = new String[SUPPORTED_STORES.length + 1];
        storeFilters[0] = "Todas";
        System.arraycopy(SUPPORTED_STORES, 0, storeFilters, 1, SUPPORTED_STORES.length);
        cbFilterStore = BankingTheme.comboBox(storeFilters);

        // 1. Formulario CRUD
        JPanel formCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(lblFormTitle, BorderLayout.WEST);

        JPanel csvBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        csvBtns.setOpaque(false);
        JButton btnExport = BankingTheme.secondaryButton("Exportar CSV");
        btnExport.addActionListener(e -> exportCsv());
        JButton btnImport = BankingTheme.secondaryButton("Importar CSV");
        btnImport.addActionListener(e -> importCsv());
        csvBtns.add(btnExport);
        csvBtns.add(btnImport);
        head.add(csvBtns, BorderLayout.EAST);
        formCard.add(head, BorderLayout.NORTH);

        JPanel grid = new JPanel(new GridLayout(2, 3, 12, 10));
        grid.setOpaque(false);
        tfUnit.setText("unidad");
        tfDate.setText(Ids.todayIso());
        grid.add(labeled("Nombre del Producto", tfName));
        grid.add(labeled("Precio USD ($)", tfPrice));
        grid.add(labeled("Cadena / Supermercado", cbStore));
        grid.add(labeled("Descripción", tfDesc));
        grid.add(labeled("Unidad / Presentación", tfUnit));
        grid.add(labeled("Fecha de captura", tfDate));
        formCard.add(grid, BorderLayout.CENTER);

        JPanel formActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        formActions.setOpaque(false);
        btnCancelEdit.setVisible(false);
        btnCancelEdit.addActionListener(e -> resetForm());
        btnSave.addActionListener(e -> submitProduct());
        formActions.add(btnCancelEdit);
        formActions.add(btnSave);
        formCard.add(formActions, BorderLayout.SOUTH);
        add(formCard, BorderLayout.NORTH);

        // 2. Catálogo CRUD + Comparador
        JPanel listCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel searchBar = new JPanel(new BorderLayout());
        searchBar.setOpaque(false);

        JPanel leftSearch = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        leftSearch.setOpaque(false);
        leftSearch.add(BankingTheme.mutedLabel("Buscar:"));
        leftSearch.add(tfSearch);
        leftSearch.add(cbFilterStore);
        JButton btnSearch = BankingTheme.secondaryButton("Filtrar");
        btnSearch.addActionListener(e -> refresh());
        tfSearch.addActionListener(e -> refresh());
        cbFilterStore.addActionListener(e -> refresh());
        leftSearch.add(btnSearch);

        JPanel rightCrud = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        rightCrud.setOpaque(false);
        JButton btnEdit = BankingTheme.amberButton("Editar");
        btnEdit.addActionListener(e -> startEditSelected());
        JButton btnDelete = BankingTheme.dangerButton("Borrar");
        btnDelete.addActionListener(e -> deleteSelected());
        rightCrud.add(btnEdit);
        rightCrud.add(btnDelete);

        searchBar.add(leftSearch, BorderLayout.WEST);
        searchBar.add(rightCrud, BorderLayout.EAST);
        listCard.add(searchBar, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(BankingTheme.FONT_BOLD);

        BankingTheme.styleTable(prodTable);
        prodTable.getColumnModel().getColumn(0).setMinWidth(0);
        prodTable.getColumnModel().getColumn(0).setMaxWidth(0);
        prodTable.getColumnModel().getColumn(6).setCellRenderer(BankingTheme.rightMonoRenderer());
        tabs.addTab("Mis Productos (CRUD)", BankingTheme.cleanScroll(prodTable));

        BankingTheme.styleTable(compareTable);
        compareTable.getColumnModel().getColumn(3).setCellRenderer(BankingTheme.rightMonoRenderer());
        compareTable.getColumnModel().getColumn(4).setCellRenderer(BankingTheme.rightMonoRenderer());
        compareTable.getColumnModel().getColumn(5).setCellRenderer(BankingTheme.rightMonoRenderer());
        tabs.addTab("Comparador de Canasta", BankingTheme.cleanScroll(compareTable));

        listCard.add(tabs, BorderLayout.CENTER);
        add(listCard, BorderLayout.CENTER);
    }

    private void submitProduct() {
        try {
            long priceCents = Money.parseUsdToCents(tfPrice.getText());
            if (editingProductId == null) {
                ctx.catalog.createProduct(
                        tfName.getText(), priceCents, tfDesc.getText(),
                        (String) cbStore.getSelectedItem(), tfUnit.getText(), tfDate.getText(), "manual"
                );
            } else {
                ctx.catalog.updateProduct(
                        editingProductId, tfName.getText(), priceCents, tfDesc.getText(),
                        (String) cbStore.getSelectedItem(), tfUnit.getText(), tfDate.getText()
                );
            }
            resetForm();
            ctx.notifyDataChanged();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error guardando producto", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void startEditSelected() {
        int r = prodTable.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona un producto de 'Mis Productos (CRUD)' para editar.");
            return;
        }
        String id = String.valueOf(prodModel.getValueAt(r, 0));
        ProductRecord p = ctx.catalog.getProduct(id);
        editingProductId = p.id();
        tfName.setText(p.name());
        tfPrice.setText(Money.formatPlainUsd(p.priceCents()));
        tfDesc.setText(p.description());
        cbStore.setSelectedItem(p.storeName());
        tfUnit.setText(p.unitLabel());
        tfDate.setText(p.capturedAt());
        lblFormTitle.setText("Editando: " + p.name());
        btnSave.setText("Guardar Cambios");
        btnCancelEdit.setVisible(true);
    }

    private void deleteSelected() {
        int r = prodTable.getSelectedRow();
        if (r < 0) {
            JOptionPane.showMessageDialog(this, "Selecciona un producto para borrar.");
            return;
        }
        String id = String.valueOf(prodModel.getValueAt(r, 0));
        String name = String.valueOf(prodModel.getValueAt(r, 1));
        int ok = JOptionPane.showConfirmDialog(this, "¿Borrar el producto '" + name + "'?", "Confirmar borrado", JOptionPane.YES_NO_OPTION);
        if (ok == JOptionPane.YES_OPTION) {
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
        tfUnit.setText("unidad");
        tfDate.setText(Ids.todayIso());
        lblFormTitle.setText("Nuevo Producto (Catálogo Manual)");
        btnSave.setText("Guardar Producto");
        btnCancelEdit.setVisible(false);
    }

    private void exportCsv() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("personalbank_productos.csv"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                Files.writeString(fc.getSelectedFile().toPath(), ctx.catalog.exportCsv(), StandardCharsets.UTF_8);
                JOptionPane.showMessageDialog(this, "Catálogo exportado a CSV.");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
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
                JOptionPane.showMessageDialog(this, "Se importaron " + count + " productos.");
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    public void refresh() {
        String q = tfSearch.getText();
        String store = (String) cbFilterStore.getSelectedItem();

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
                    bc.storesCompared(),
                    bc.cheapestStore(),
                    Money.formatUsd(bc.cheapestPriceCents()),
                    Money.formatUsd(bc.highestPriceCents()),
                    Money.formatUsd(bc.savingsCents()),
                    bc.savingsPct() + "%",
                    offers.toString()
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
