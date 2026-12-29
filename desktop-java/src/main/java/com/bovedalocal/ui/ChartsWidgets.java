package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Money;
import com.bovedalocal.service.QuickTrashBackupService.DailySpend;

import javax.swing.*;
import java.awt.*;
import java.awt.geom.Arc2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * Gráficos vectoriales nativos (Java2D anti-aliased) 100% deterministas para Modo Claro y Modo Oscuro:
 * - DonutChartPanel: distribución de gastos por categoría
 * - DailyBarsChartPanel: gasto diario de los últimos 7 días
 */
public final class ChartsWidgets {
    private ChartsWidgets() {}

    public record Slice(String label, long valueCents) {}

    private static final Color[] PALETTE = {
            new Color(0x0A, 0x84, 0xFF),
            new Color(0x30, 0xD1, 0x58),
            new Color(0xFF, 0x9F, 0x0A),
            new Color(0x5E, 0x5C, 0xE6),
            new Color(0xFF, 0x45, 0x3A),
            new Color(0x64, 0xD2, 0xFF),
            new Color(0xBF, 0x5A, 0xF2),
            new Color(0xFF, 0x37, 0x5F)
    };

    public static final class DonutChartPanel extends JComponent {
        private List<Slice> slices = List.of();

        public DonutChartPanel() {
            setPreferredSize(new Dimension(340, 210));
            setMinimumSize(new Dimension(240, 180));
        }

        public void setData(List<Slice> slices) {
            this.slices = slices != null ? slices : List.of();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth(), h = getHeight();
            long total = 0;
            for (Slice s : slices) total += Math.max(0L, s.valueCents());

            int dia = Math.max(96, Math.min(h - 24, w / 2 - 20));
            int cx = 14 + dia / 2;
            int cy = h / 2;
            int strokeW = Math.max(18, dia / 5);
            int arcX = cx - dia / 2 + strokeW / 2;
            int arcY = cy - dia / 2 + strokeW / 2;
            int arcD = Math.max(20, dia - strokeW);

            g2.setStroke(new BasicStroke(strokeW, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
            if (total <= 0) {
                g2.setColor(BankingTheme.PROGRESS_TRACK);
                g2.drawOval(arcX, arcY, arcD, arcD);
                g2.setFont(BankingTheme.FONT_CAPTION);
                g2.setColor(BankingTheme.MUTED);
                String empty = I18n.t("chart.no_data");
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(empty, cx - fm.stringWidth(empty) / 2, cy + fm.getAscent() / 2);
                g2.dispose();
                return;
            }

            double startAngle = 90.0;
            int limit = Math.min(slices.size(), 6);
            for (int i = 0; i < limit; i++) {
                Slice s = slices.get(i);
                double extent = -(s.valueCents() * 360.0 / total);
                g2.setColor(PALETTE[i % PALETTE.length]);
                g2.draw(new Arc2D.Double(arcX, arcY, arcD, arcD, startAngle, extent, Arc2D.OPEN));
                startAngle += extent;
            }

            // Total en el centro de la dona
            g2.setFont(BankingTheme.FONT_KICKER);
            g2.setColor(BankingTheme.SUBTLE);
            String cap = I18n.t("chart.total");
            FontMetrics fmCap = g2.getFontMetrics();
            g2.drawString(cap, cx - fmCap.stringWidth(cap) / 2, cy - 6);

            g2.setFont(BankingTheme.FONT_BOLD);
            g2.setColor(BankingTheme.TEXT);
            String val = Money.formatUsd(total);
            FontMetrics fmVal = g2.getFontMetrics();
            g2.drawString(val, cx - fmVal.stringWidth(val) / 2, cy + 12);

            // Leyenda a la derecha
            int lx = 28 + dia;
            int ly = Math.max(18, (h - limit * 26) / 2);
            for (int i = 0; i < limit; i++) {
                Slice s = slices.get(i);
                double pct = (s.valueCents() * 100.0) / total;
                g2.setColor(PALETTE[i % PALETTE.length]);
                g2.fillOval(lx, ly + 3, 10, 10);
                g2.setFont(BankingTheme.FONT_CAPTION);
                g2.setColor(BankingTheme.TEXT);
                String name = s.label().length() > 16 ? s.label().substring(0, 15) + "…" : s.label();
                String line = String.format("%s · %.0f%% (%s)", name, pct, Money.formatUsd(s.valueCents()));
                g2.drawString(line, lx + 16, ly + 12);
                ly += 25;
            }
            g2.dispose();
        }
    }

    public static final class DailyBarsChartPanel extends JComponent {
        private List<DailySpend> days = List.of();

        public DailyBarsChartPanel() {
            setPreferredSize(new Dimension(340, 210));
            setMinimumSize(new Dimension(240, 180));
        }

        public void setData(List<DailySpend> days) {
            this.days = days != null ? days : List.of();
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth(), h = getHeight();
            if (days.isEmpty()) {
                g2.dispose();
                return;
            }
            long max = 1L;
            for (DailySpend d : days) max = Math.max(max, d.spentCents());

            int topPad = 24;
            int botPad = 26;
            int chartH = Math.max(40, h - topPad - botPad);
            int n = days.size();
            int slotW = Math.max(30, (w - 20) / n);
            int barW = Math.max(16, Math.min(34, slotW - 14));

            // Línea base sutil
            g2.setColor(BankingTheme.BORDER);
            g2.drawLine(10, topPad + chartH, w - 10, topPad + chartH);

            for (int i = 0; i < n; i++) {
                DailySpend d = days.get(i);
                int cx = 10 + i * slotW + slotW / 2;
                int bh = d.spentCents() > 0 ? Math.max(8, (int) Math.round((d.spentCents() * 1.0 / max) * chartH)) : 4;
                int bx = cx - barW / 2;
                int by = topPad + chartH - bh;

                g2.setColor(d.spentCents() > 0 ? (i == n - 1 ? BankingTheme.ACCENT : new Color(0x5E, 0x5C, 0xE6)) : BankingTheme.PROGRESS_TRACK);
                g2.fill(new RoundRectangle2D.Float(bx, by, barW, bh, 8, 8));

                if (d.spentCents() > 0) {
                    g2.setFont(BankingTheme.FONT_KICKER);
                    g2.setColor(BankingTheme.MUTED);
                    String amt = Money.formatUsd(d.spentCents());
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString(amt, cx - fm.stringWidth(amt) / 2, Math.max(14, by - 5));
                }

                g2.setFont(BankingTheme.FONT_CAPTION);
                g2.setColor(i == n - 1 ? BankingTheme.TEXT : BankingTheme.SUBTLE);
                FontMetrics fml = g2.getFontMetrics();
                g2.drawString(d.shortLabel(), cx - fml.stringWidth(d.shortLabel()) / 2, h - 8);
            }
            g2.dispose();
        }
    }
}
