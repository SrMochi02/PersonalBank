package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Money;
import com.bovedalocal.service.QuickTrashBackupService.TrashItem;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/**
 * Diálogo de Papelera de Reciclaje en PC: permite restaurar (Undo) cualquier movimiento,
 * producto, meta o plantilla eliminada recientemente, o vaciar la papelera permanentemente.
 */
public final class TrashDialog extends JDialog {
    private final AppContext ctx;
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"TABLE", "ID", I18n.t("dash.col.concept"), I18n.t("dash.col.category"), I18n.t("dash.col.amount"), I18n.t("goals.col.date")}, 0) {
        @Override public boolean isCellEditable(int r, int c) { return false; }
    };
    private final JTable table = new JTable(model);

    public TrashDialog(Frame owner, AppContext ctx) {
        super(owner, I18n.t("trash.title"), true);
        this.ctx = ctx;
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 14));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(20, 24, 18, 24));

        JPanel head = new JPanel(new GridLayout(2, 1, 0, 3));
        head.setOpaque(false);
        head.add(BankingTheme.sectionTitle(I18n.t("trash.title")));
        head.add(BankingTheme.mutedLabel(I18n.t("trash.sub")));
        root.add(head, BorderLayout.NORTH);

        BankingTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setMinWidth(0);
        table.getColumnModel().getColumn(0).setMaxWidth(0);
        table.getColumnModel().getColumn(1).setMinWidth(0);
        table.getColumnModel().getColumn(1).setMaxWidth(0);
        table.getColumnModel().getColumn(4).setCellRenderer(BankingTheme.rightMonoRenderer());
        JScrollPane sp = BankingTheme.cleanScroll(table);
        sp.setPreferredSize(new Dimension(620, 300));
        root.add(sp, BorderLayout.CENTER);

        JPanel foot = new JPanel(new BorderLayout());
        foot.setOpaque(false);
        JButton btnEmpty = BankingTheme.dangerButton(I18n.t("trash.empty_btn"));
        btnEmpty.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, I18n.t("trash.conf_empty"), I18n.t("app.confirm"), JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                ctx.extras.emptyTrash();
                reload();
                ctx.notifyDataChanged();
            }
        });
        foot.add(btnEmpty, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        JButton btnClose = BankingTheme.secondaryButton(I18n.t("app.cancel"));
        btnClose.addActionListener(e -> dispose());
        JButton btnRestore = BankingTheme.primaryButton(I18n.t("trash.restore"));
        btnRestore.addActionListener(e -> {
            int r = table.getSelectedRow();
            if (r < 0) return;
            String tbl = String.valueOf(model.getValueAt(r, 0));
            String id = String.valueOf(model.getValueAt(r, 1));
            ctx.extras.restoreFromTrash(tbl, id);
            reload();
            ctx.notifyDataChanged();
            JOptionPane.showMessageDialog(this, I18n.t("trash.restored_msg"));
        });
        right.add(btnClose);
        right.add(btnRestore);
        foot.add(right, BorderLayout.EAST);
        root.add(foot, BorderLayout.SOUTH);

        setContentPane(root);
        reload();
        BankingTheme.sizeDialogComfortably(this, owner, 680, 440);
    }

    private void reload() {
        model.setRowCount(0);
        List<TrashItem> items = ctx.extras.listTrash();
        for (TrashItem it : items) {
            String when = it.deletedAt() != null ? it.deletedAt().replace("T", " ").substring(0, Math.min(16, it.deletedAt().length())) : "";
            model.addRow(new Object[]{it.table(), it.id(), it.title(), it.subtitle(), Money.formatUsd(it.amountCents()), when});
        }
    }
}
