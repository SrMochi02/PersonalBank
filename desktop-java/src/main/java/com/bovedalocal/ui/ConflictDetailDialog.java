package com.bovedalocal.ui;

import com.bovedalocal.model.Models.ConflictRecord;
import com.bovedalocal.model.Money;
import com.bovedalocal.net.JsonCodec;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Visor humano de conflictos estilo Apple: compara en español claro la versión de tu PC vs tu Celular
 * sin mostrar IDs técnicos ni JSON crudo.
 */
public final class ConflictDetailDialog extends JDialog {
    public ConflictDetailDialog(Frame owner, AppContext ctx, ConflictRecord cf) {
        super(owner, "Revisar Diferencia entre tu PC y tu Celular", true);
        var icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        JPanel root = new JPanel(new BorderLayout(0, 16));
        root.setBackground(BankingTheme.BG);
        root.setBorder(new EmptyBorder(22, 26, 20, 26));

        String kind = humanTableName(cf.tableName());
        String summary = summarizeConflictItem(cf);
        String keptLabel = "local".equals(cf.winner())
                ? "Actualmente está guardada la versión de tu PC."
                : "Actualmente está guardada la versión de tu Celular.";

        JPanel head = new JPanel(new GridLayout(3, 1, 0, 4));
        head.setOpaque(false);
        head.add(BankingTheme.kicker("DIFERENCIA DETECTADA AL SINCRONIZAR · " + kind.toUpperCase()));
        head.add(BankingTheme.sectionTitle(summary));
        head.add(BankingTheme.mutedLabel("Editaste el mismo dato en ambos dispositivos antes de sincronizar. " + keptLabel + " Elige cuál quieres dejar:"));
        root.add(head, BorderLayout.NORTH);

        Map<String, Object> pcMap = safeParse(cf.localPayloadJson());
        Map<String, Object> mobileMap = safeParse(cf.remotePayloadJson());

        JPanel compareGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        compareGrid.setOpaque(false);
        compareGrid.add(versionCard("Versión en tu PC", "local".equals(cf.winner()), BankingTheme.ACCENT, cf.tableName(), pcMap));
        compareGrid.add(versionCard("Versión en tu Celular", "remote".equals(cf.winner()), BankingTheme.EMERALD, cf.tableName(), mobileMap));
        root.add(compareGrid, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        footer.setOpaque(false);
        JButton btnOk = BankingTheme.secondaryButton("Dejar como está");
        btnOk.addActionListener(e -> {
            ctx.sync.resolveConflict(cf.id(), "winner");
            ctx.notifyDataChanged();
            dispose();
        });
        JButton btnUsePc = BankingTheme.primaryButton("Usar versión de mi PC");
        btnUsePc.addActionListener(e -> {
            ctx.sync.resolveConflict(cf.id(), "local");
            ctx.notifyDataChanged();
            dispose();
        });
        JButton btnUsePhone = BankingTheme.emeraldButton("Usar versión de mi Celular");
        btnUsePhone.addActionListener(e -> {
            ctx.sync.resolveConflict(cf.id(), "remote");
            ctx.notifyDataChanged();
            dispose();
        });
        footer.add(btnOk);
        footer.add(btnUsePc);
        footer.add(btnUsePhone);
        root.add(footer, BorderLayout.SOUTH);

        setContentPane(root);
        BankingTheme.sizeDialogComfortably(this, owner, 680, 440);
    }

    private JPanel versionCard(String title, boolean isCurrent, Color dotColor, String table, Map<String, Object> data) {
        JPanel card = BankingTheme.card(new BorderLayout(0, 12));
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(BankingTheme.colorDotTitle(title, dotColor), BorderLayout.WEST);
        if (isCurrent) {
            head.add(BankingTheme.statusPill("Activa ahora", BankingTheme.EMERALD_SOFT, BankingTheme.EMERALD), BorderLayout.EAST);
        }
        card.add(head, BorderLayout.NORTH);

        List<String[]> rows = humanRows(table, data);
        JPanel body = new JPanel(new GridBagLayout());
        body.setOpaque(false);
        for (int i = 0; i < rows.size(); i++) {
            JLabel val = new JLabel("<html><body style='width:180px'>" + escape(rows.get(i)[1]) + "</body></html>");
            val.setFont(BankingTheme.FONT_BOLD);
            val.setForeground(BankingTheme.TEXT);
            BankingTheme.addFormRow(body, i, rows.get(i)[0], val);
        }
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    public static String humanTableName(String table) {
        return switch (table == null ? "" : table) {
            case "transactions" -> "Movimiento";
            case "transaction_items" -> "Ítem de gasto";
            case "products" -> "Producto";
            case "accounts" -> "Cuenta";
            case "salary_history" -> "Salario base";
            case "category_budgets" -> "Presupuesto";
            case "profile" -> "Perfil financiero";
            case "savings_pots" -> "Cuenta de ahorro (Metas)";
            case "savings_goals" -> "Meta de ahorro";
            case "savings_movements" -> "Movimiento de Metas";
            default -> "Registro";
        };
    }

    public static String summarizeConflictItem(ConflictRecord cf) {
        Map<String, Object> local = safeParse(cf.localPayloadJson());
        Map<String, Object> remote = safeParse(cf.remotePayloadJson());
        return switch (cf.tableName()) {
            case "products" -> {
                String name = str(local.get("name"), str(remote.get("name"), "Producto"));
                String store = str(local.get("store_name"), str(remote.get("store_name"), ""));
                yield name + (store.isBlank() ? "" : " (" + store + ")")
                        + " · PC: " + fmtMoney(local.get("price_cents"))
                        + " vs Celular: " + fmtMoney(remote.get("price_cents"));
            }
            case "transactions" -> {
                String desc = str(local.get("description"), str(local.get("category"), "Movimiento"));
                yield desc + " · PC: " + fmtMoney(local.get("total_cents"))
                        + " vs Celular: " + fmtMoney(remote.get("total_cents"));
            }
            case "accounts" -> {
                String name = str(local.get("name"), "Cuenta");
                yield name + " · Saldo PC: " + fmtMoney(local.get("opening_balance_cents"))
                        + " vs Celular: " + fmtMoney(remote.get("opening_balance_cents"));
            }
            case "salary_history" -> "Salario base · PC: " + fmtMoney(local.get("amount_cents"))
                    + " vs Celular: " + fmtMoney(remote.get("amount_cents"));
            case "category_budgets" -> {
                String cat = str(local.get("category"), "Categoría");
                yield "Presupuesto " + cat + " · PC: " + fmtMoney(local.get("limit_cents"))
                        + " vs Celular: " + fmtMoney(remote.get("limit_cents"));
            }
            case "profile" -> "Perfil de " + str(local.get("name"), "Usuario")
                    + " (" + str(local.get("cycle_type"), "") + ")";
            case "savings_pots" -> str(local.get("name"), "Cuenta de ahorro")
                    + " · Saldo inicial PC: " + fmtMoney(local.get("opening_balance_cents"))
                    + " vs Celular: " + fmtMoney(remote.get("opening_balance_cents"));
            case "savings_goals" -> "Meta " + str(local.get("name"), "Ahorro")
                    + " · Asignado PC: " + fmtMoney(local.get("allocated_cents"))
                    + " vs Celular: " + fmtMoney(remote.get("allocated_cents"));
            case "savings_movements" -> str(local.get("note"), "Aporte")
                    + " · PC: " + fmtMoney(local.get("amount_cents"))
                    + " vs Celular: " + fmtMoney(remote.get("amount_cents"));
            default -> humanTableName(cf.tableName());
        };
    }

    public static String humanWinner(ConflictRecord cf) {
        return "local".equals(cf.winner()) ? "Guardada versión de PC" : "Guardada versión de Celular";
    }

    private static List<String[]> humanRows(String table, Map<String, Object> d) {
        List<String[]> out = new ArrayList<>();
        boolean deleted = d.get("deleted_at") != null && !String.valueOf(d.get("deleted_at")).isBlank();
        if (deleted) {
            out.add(new String[]{"Estado", "Eliminado en este dispositivo"});
        }
        switch (table) {
            case "products" -> {
                out.add(new String[]{"Producto", str(d.get("name"), "—")});
                out.add(new String[]{"Precio", fmtMoney(d.get("price_cents"))});
                out.add(new String[]{"Supermercado", str(d.get("store_name"), "—")});
                out.add(new String[]{"Descripción", str(d.get("description"), "Sin descripción")});
                out.add(new String[]{"Presentación", str(d.get("unit_label"), "unidad")});
                out.add(new String[]{"Fecha captura", str(d.get("captured_at"), "—")});
            }
            case "transactions" -> {
                out.add(new String[]{"Concepto", str(d.get("description"), "—")});
                out.add(new String[]{"Monto", fmtMoney(d.get("total_cents"))});
                out.add(new String[]{"Tipo", humanTxType(str(d.get("tx_type"), ""))});
                out.add(new String[]{"Categoría", str(d.get("category"), "—")});
                out.add(new String[]{"Gasto Hormiga", isOne(d.get("is_ant_expense")) ? "Sí" : "No"});
                out.add(new String[]{"Fecha", str(d.get("occurred_at"), "—").replace("T", " ").replace("Z", "")});
            }
            case "accounts" -> {
                out.add(new String[]{"Cuenta", str(d.get("name"), "—")});
                out.add(new String[]{"Saldo inicial", fmtMoney(d.get("opening_balance_cents"))});
                if ("credit".equals(d.get("account_type"))) {
                    out.add(new String[]{"Límite crédito", fmtMoney(d.get("credit_limit_cents"))});
                }
            }
            case "salary_history" -> {
                out.add(new String[]{"Salario", fmtMoney(d.get("amount_cents"))});
                out.add(new String[]{"Vigente desde", str(d.get("effective_from"), "—")});
                out.add(new String[]{"Nota", str(d.get("note"), "—")});
            }
            case "category_budgets" -> {
                out.add(new String[]{"Categoría", str(d.get("category"), "—")});
                out.add(new String[]{"Límite", fmtMoney(d.get("limit_cents"))});
                out.add(new String[]{"Periodo", "monthly".equals(d.get("period_type")) ? "Mensual" : "Por ciclo"});
            }
            case "profile" -> {
                out.add(new String[]{"Nombre", str(d.get("name"), "—")});
                out.add(new String[]{"Moneda", str(d.get("currency"), "USD")});
                out.add(new String[]{"Ciclo", str(d.get("cycle_type"), "—")});
                out.add(new String[]{"Día corte", str(d.get("cutoff_day"), "—")});
            }
            case "savings_goals" -> {
                out.add(new String[]{"Meta", str(d.get("name"), "—")});
                out.add(new String[]{"Objetivo", fmtMoney(d.get("target_cents"))});
                out.add(new String[]{"Asignado", fmtMoney(d.get("allocated_cents"))});
                out.add(new String[]{"Nota", str(d.get("note"), "—")});
            }
            default -> d.forEach((k, v) -> {
                if (!k.equals("id") && !k.equals("updated_hlc") && !k.equals("device_id")) {
                    out.add(new String[]{k, str(v, "—")});
                }
            });
        }
        return out;
    }

    private static String humanTxType(String t) {
        return switch (t) {
            case "expense" -> "Gasto";
            case "income" -> "Ingreso";
            case "bonus" -> "Bono / Extra";
            case "transfer" -> "Retiro / Transferencia";
            default -> t;
        };
    }

    private static Map<String, Object> safeParse(String json) {
        try { return JsonCodec.parseObject(json); } catch (Exception e) { return Map.of(); }
    }

    private static String fmtMoney(Object raw) {
        if (raw instanceof Number n) return Money.formatUsd(n.longValue());
        return "—";
    }

    private static boolean isOne(Object raw) {
        return raw instanceof Number n && n.intValue() == 1;
    }

    private static String str(Object o, String fallback) {
        if (o == null) return fallback;
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? fallback : s;
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
