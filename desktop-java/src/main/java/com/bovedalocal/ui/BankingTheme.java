package com.bovedalocal.ui;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Sistema de diseño Apple Soft-White (inspirado en macOS Sonoma / Apple Wallet).
 * Blanco cálido sin deslumbramiento (#F5F5F7), tarjetas limpias (#FFFFFF), tipografía jerárquica y cero ruido visual.
 */
public final class BankingTheme {
    // Paleta base Apple Light (descansa la vista)
    public static final Color BG = new Color(0xF5, 0xF5, 0xF7);           // Alabaster canvas
    public static final Color SIDEBAR = new Color(0xEE, 0xEE, 0xF2);      // Soft macOS sidebar
    public static final Color CARD = new Color(0xFF, 0xFF, 0xFF);         // Pure elevated card
    public static final Color CARD_ALT = new Color(0xF9, 0xF9, 0xFB);     // Subtle nested tint
    public static final Color INPUT_BG = new Color(0xFF, 0xFF, 0xFF);
    public static final Color BORDER = new Color(0xE5, 0xE5, 0xEA);       // Hairline divider
    public static final Color BORDER_STRONG = new Color(0xD2, 0xD2, 0xD7);

    // Tinta legible sin contraste agresivo
    public static final Color TEXT = new Color(0x1D, 0x1D, 0x1F);         // Apple Charcoal
    public static final Color MUTED = new Color(0x6E, 0x6E, 0x73);        // Apple Secondary Gray
    public static final Color SUBTLE = new Color(0x86, 0x86, 0x8B);       // Apple Tertiary Gray

    // Acentos semánticos sobrios estilo Apple
    public static final Color ACCENT = new Color(0x00, 0x71, 0xE3);       // Apple Blue
    public static final Color ACCENT_SOFT = new Color(0xE8, 0xF2, 0xFF);
    public static final Color EMERALD = new Color(0x1E, 0x82, 0x4C);      // Apple Finance Green
    public static final Color EMERALD_SOFT = new Color(0xEA, 0xF7, 0xEE);
    public static final Color BLUE = new Color(0x00, 0x71, 0xE3);
    public static final Color AMBER = new Color(0xB2, 0x59, 0x00);        // Warm Amber
    public static final Color AMBER_SOFT = new Color(0xFF, 0xF4, 0xE5);
    public static final Color RED = new Color(0xD7, 0x00, 0x15);          // Apple System Red
    public static final Color RED_SOFT = new Color(0xFD, 0xEC, 0xEC);
    public static final Color NEUTRAL_BTN = new Color(0xE8, 0xE8, 0xED);

    // Escala tipográfica limpia
    private static final String FONT_FAMILY = resolveFontFamily();
    public static final Font FONT_HERO = new Font(FONT_FAMILY, Font.BOLD, 30);
    public static final Font FONT_TITLE = new Font(FONT_FAMILY, Font.BOLD, 21);
    public static final Font FONT_SUBTITLE = new Font(FONT_FAMILY, Font.BOLD, 15);
    public static final Font FONT_KPI = new Font(FONT_FAMILY, Font.BOLD, 22);
    public static final Font FONT_BODY = new Font(FONT_FAMILY, Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font(FONT_FAMILY, Font.BOLD, 13);
    public static final Font FONT_CAPTION = new Font(FONT_FAMILY, Font.PLAIN, 12);
    public static final Font FONT_KICKER = new Font(FONT_FAMILY, Font.BOLD, 11);
    public static final Font FONT_MONO = new Font("Consolas", Font.BOLD, 13);

    private BankingTheme() {}

    private static String resolveFontFamily() {
        String[] prefs = {"Segoe UI Variable", "Segoe UI", "SF Pro Display", "Inter", "SansSerif"};
        String[] available = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        for (String p : prefs) {
            for (String a : available) {
                if (a.equalsIgnoreCase(p)) return a;
            }
        }
        return "SansSerif";
    }

    public static void applyGlobalLookAndFeel() {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        UIManager.put("Panel.background", BG);
        UIManager.put("OptionPane.background", CARD);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("Label.font", FONT_BODY);
        UIManager.put("TextField.background", INPUT_BG);
        UIManager.put("TextField.foreground", TEXT);
        UIManager.put("TextField.caretForeground", ACCENT);
        UIManager.put("ComboBox.background", INPUT_BG);
        UIManager.put("ComboBox.foreground", TEXT);
        UIManager.put("CheckBox.background", CARD);
        UIManager.put("CheckBox.foreground", TEXT);
        UIManager.put("ScrollPane.background", CARD);
        UIManager.put("Viewport.background", CARD);
        UIManager.put("TabbedPane.background", CARD);
        UIManager.put("TabbedPane.foreground", TEXT);
        UIManager.put("TabbedPane.contentBorderInsets", new Insets(8, 0, 0, 0));
    }

    // ---------------- TARJETA REDONDEADA CON SOMBRA SUTIL ESTILO APPLE ----------------
    public static final class RoundedCard extends JPanel {
        private final int radius;
        private final Color fillColor;
        private final Color strokeColor;

        public RoundedCard(LayoutManager layout, int radius, Color fillColor, Color strokeColor, Insets pad) {
            super(layout);
            this.radius = radius;
            this.fillColor = fillColor;
            this.strokeColor = strokeColor;
            setOpaque(false);
            setBorder(new EmptyBorder(pad));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            // Sombra ambiental ultra-suave (estilo tarjeta macOS)
            g2.setColor(new Color(0, 0, 0, 10));
            g2.fill(new RoundRectangle2D.Float(1, 2, w - 2, h - 2, radius, radius));

            // Superficie blanca elevada
            g2.setColor(fillColor);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 2, radius, radius));

            // Borde hairline sutil
            g2.setColor(strokeColor);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 2f, h - 3f, radius, radius));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static JPanel card() {
        return new RoundedCard(new BorderLayout(), 16, CARD, BORDER, new Insets(18, 20, 18, 20));
    }

    public static JPanel card(LayoutManager layout) {
        return new RoundedCard(layout, 16, CARD, BORDER, new Insets(18, 20, 18, 20));
    }

    public static JPanel softCard(LayoutManager layout) {
        return new RoundedCard(layout, 12, CARD_ALT, BORDER, new Insets(14, 16, 14, 16));
    }

    // ---------------- BOTONES REDONDEADOS ANTI-ALIASED ESTILO APPLE ----------------
    public static final class AppleButton extends JButton {
        private Color baseBg;
        private Color hoverBg;
        private Color textColor;
        private final int radius;
        private boolean hovered = false;

        public AppleButton(String text, Color baseBg, Color hoverBg, Color textColor, int radius) {
            super(text);
            this.baseBg = baseBg;
            this.hoverBg = hoverBg;
            this.textColor = textColor;
            this.radius = radius;
            setFont(FONT_BOLD);
            setForeground(textColor);
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(new EmptyBorder(8, 16, 8, 16));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        public void setPalette(Color bg, Color hover, Color fg) {
            this.baseBg = bg;
            this.hoverBg = hover;
            this.textColor = fg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(hovered ? hoverBg : baseBg);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius, radius));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static AppleButton primaryButton(String text) {
        return new AppleButton(text, ACCENT, new Color(0x00, 0x5E, 0xC4), Color.WHITE, 10);
    }

    public static AppleButton secondaryButton(String text) {
        return new AppleButton(text, NEUTRAL_BTN, new Color(0xDC, 0xDC, 0xE3), TEXT, 10);
    }

    public static AppleButton emeraldButton(String text) {
        return new AppleButton(text, EMERALD_SOFT, new Color(0xD8, 0xF0, 0xDF), EMERALD, 10);
    }

    public static AppleButton amberButton(String text) {
        return new AppleButton(text, AMBER_SOFT, new Color(0xFF, 0xE8, 0xCC), AMBER, 10);
    }

    public static AppleButton dangerButton(String text) {
        return new AppleButton(text, RED_SOFT, new Color(0xFA, 0xD9, 0xD9), RED, 10);
    }

    public static AppleButton sidebarNavButton(String text) {
        AppleButton b = new AppleButton(text, new Color(0, 0, 0, 0), new Color(0xE2, 0xE2, 0xEA), MUTED, 10);
        b.setHorizontalAlignment(SwingConstants.LEFT);
        b.setBorder(new EmptyBorder(10, 14, 10, 14));
        return b;
    }

    // ---------------- INSIGNIA PILL Y BARRA DE PROGRESO ELEGANTE ----------------
    public static JLabel statusPill(String text, Color bg, Color fg) {
        JLabel pill = new JLabel(text) {
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
                g2.dispose();
                super.paintComponent(g);
            }
        };
        pill.setOpaque(false);
        pill.setBackground(bg);
        pill.setForeground(fg);
        pill.setFont(FONT_KICKER);
        pill.setBorder(new EmptyBorder(5, 11, 5, 11));
        return pill;
    }

    public static final class SleekProgressBar extends JComponent {
        private int value = 0;
        private Color fill = ACCENT;

        public SleekProgressBar() {
            setPreferredSize(new Dimension(100, 8));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 8));
        }

        public void setProgress(int pct, Color color) {
            this.value = Math.max(0, Math.min(100, pct));
            this.fill = color;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(new Color(0xE8, 0xE8, 0xED));
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, h, h));
            if (value > 0) {
                int fw = Math.max(h, (int) Math.round(w * (value / 100.0)));
                g2.setColor(fill);
                g2.fill(new RoundRectangle2D.Float(0, 0, Math.min(w, fw), h, h, h));
            }
            g2.dispose();
        }
    }

    public static JPanel colorDotTitle(String text, Color dotColor) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
        p.setOpaque(false);
        JComponent dot = new JComponent() {
            @Override public Dimension getPreferredSize() { return new Dimension(9, 9); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(dotColor);
                g2.fillOval(0, 0, 9, 9);
                g2.dispose();
            }
        };
        JLabel lbl = kicker(text);
        p.add(dot);
        p.add(lbl);
        return p;
    }

    // ---------------- TIPOGRAFÍA ----------------
    public static JLabel kicker(String text) {
        JLabel l = new JLabel(text.toUpperCase());
        l.setFont(FONT_KICKER);
        l.setForeground(SUBTLE);
        return l;
    }

    public static JLabel sectionTitle(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_SUBTITLE);
        l.setForeground(TEXT);
        return l;
    }

    public static JLabel heroValue(String text, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_HERO);
        l.setForeground(color);
        return l;
    }

    public static JLabel kpiValue(String text, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_KPI);
        l.setForeground(color);
        return l;
    }

    public static JLabel mutedLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(FONT_CAPTION);
        l.setForeground(MUTED);
        return l;
    }

    // ---------------- INPUTS Y TABLAS LIMPIAS ----------------
    private static final class RoundedLineBorder extends AbstractBorder {
        private final Color color;
        private final int radius;
        RoundedLineBorder(Color color, int radius) { this.color = color; this.radius = radius; }
        @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.draw(new RoundRectangle2D.Float(x + 0.5f, y + 0.5f, w - 1f, h - 1f, radius, radius));
            g2.dispose();
        }
        @Override public Insets getBorderInsets(Component c) { return new Insets(1, 1, 1, 1); }
    }

    public static JTextField textField(int cols) {
        JTextField tf = new JTextField(cols);
        styleInput(tf);
        return tf;
    }

    public static void styleInput(JComponent c) {
        c.setBackground(INPUT_BG);
        c.setForeground(TEXT);
        c.setFont(FONT_BODY);
        CompoundBorder idle = new CompoundBorder(new RoundedLineBorder(BORDER_STRONG, 9), new EmptyBorder(5, 10, 5, 10));
        CompoundBorder focused = new CompoundBorder(new RoundedLineBorder(ACCENT, 9), new EmptyBorder(5, 10, 5, 10));
        c.setBorder(idle);
        Dimension pref = c.getPreferredSize();
        int h = Math.max(36, pref.height + 4);
        c.setPreferredSize(new Dimension(Math.max(120, pref.width), h));
        c.setMinimumSize(new Dimension(90, 34));
        c.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { c.setBorder(focused); }
            @Override public void focusLost(FocusEvent e) { c.setBorder(idle); }
        });
    }

    public static <T> JComboBox<T> comboBox(T[] items) {
        JComboBox<T> cb = new JComboBox<>(items);
        styleCombo(cb);
        return cb;
    }

    public static void styleCombo(JComboBox<?> cb) {
        cb.setBackground(INPUT_BG);
        cb.setForeground(TEXT);
        cb.setFont(FONT_BODY);
        Dimension pref = cb.getPreferredSize();
        cb.setPreferredSize(new Dimension(Math.max(130, pref.width), Math.max(36, pref.height)));
        cb.setMinimumSize(new Dimension(90, 34));
    }

    /** Agrega una fila etiqueta + campo con GridBagLayout para que ningún input se recorte verticalmente. */
    public static void addFormRow(JPanel container, int row, String labelText, JComponent field) {
        GridBagConstraints lc = new GridBagConstraints();
        lc.gridx = 0;
        lc.gridy = row;
        lc.anchor = GridBagConstraints.WEST;
        lc.insets = new Insets(6, 2, 6, 14);
        lc.weightx = 0.0;
        JLabel l = new JLabel(labelText);
        l.setForeground(MUTED);
        l.setFont(FONT_BOLD);
        container.add(l, lc);

        GridBagConstraints fc = new GridBagConstraints();
        fc.gridx = 1;
        fc.gridy = row;
        fc.fill = GridBagConstraints.HORIZONTAL;
        fc.weightx = 1.0;
        fc.insets = new Insets(6, 0, 6, 2);
        container.add(field, fc);
    }

    /** Ajusta un diálogo a su tamaño natural + 10% extra de margen para que nada quede cortado. */
    public static void sizeDialogComfortably(JDialog dlg, Frame owner, int minW, int minH) {
        dlg.pack();
        Dimension packed = dlg.getPreferredSize();
        int targetW = Math.max(minW, (int) Math.round(packed.width * 1.10));
        int targetH = Math.max(minH, (int) Math.round(packed.height * 1.10));
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        targetW = Math.min(targetW, (int) (screen.width * 0.92));
        targetH = Math.min(targetH, (int) (screen.height * 0.90));
        dlg.setSize(targetW, targetH);
        dlg.setMinimumSize(new Dimension(Math.min(minW, targetW), Math.min(minH, targetH)));
        dlg.setResizable(true);
        dlg.setLocationRelativeTo(owner);
    }

    public static void styleTable(JTable table) {
        table.setBackground(CARD);
        table.setForeground(TEXT);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(new Color(0xEF, 0xEF, 0xF4));
        table.setRowHeight(36);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setFont(FONT_BODY);
        table.setSelectionBackground(ACCENT_SOFT);
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);

        DefaultTableCellRenderer padded = new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                lbl.setBorder(new EmptyBorder(0, 12, 0, 12));
                if (!sel) lbl.setBackground(r % 2 == 0 ? CARD : new Color(0xFC, 0xFC, 0xFD));
                return lbl;
            }
        };
        table.setDefaultRenderer(Object.class, padded);

        JTableHeader h = table.getTableHeader();
        h.setBackground(CARD_ALT);
        h.setForeground(SUBTLE);
        h.setFont(FONT_KICKER);
        h.setPreferredSize(new Dimension(h.getPreferredSize().width, 34));
        h.setReorderingAllowed(false);
        h.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER));
    }

    public static DefaultTableCellRenderer rightMonoRenderer() {
        return new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                lbl.setHorizontalAlignment(SwingConstants.RIGHT);
                lbl.setFont(FONT_MONO);
                lbl.setBorder(new EmptyBorder(0, 12, 0, 12));
                if (!sel) lbl.setBackground(r % 2 == 0 ? CARD : new Color(0xFC, 0xFC, 0xFD));
                String s = v == null ? "" : String.valueOf(v);
                if (s.startsWith("+") && !s.endsWith("%")) lbl.setForeground(EMERALD);
                else if (s.startsWith("-")) lbl.setForeground(RED);
                else lbl.setForeground(TEXT);
                return lbl;
            }
        };
    }

    public static JScrollPane cleanScroll(Component view) {
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(new RoundedLineBorder(BORDER, 10));
        sp.getViewport().setBackground(CARD);
        sp.setBackground(CARD);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
    }

    public static JScrollPane darkScroll(Component view) {
        return cleanScroll(view);
    }

    /** Carga los íconos oficiales multi-resolución de BóvedaLocal desde recursos embebidos. */
    public static List<Image> loadAppIcons() {
        int[] sizes = {16, 32, 48, 64, 128, 256};
        List<Image> imgs = new ArrayList<>();
        for (int s : sizes) {
            try (InputStream is = BankingTheme.class.getResourceAsStream("/icons/bovedalocal_" + s + "x" + s + ".png")) {
                if (is != null) {
                    BufferedImage bi = ImageIO.read(is);
                    if (bi != null) imgs.add(bi);
                }
            } catch (Exception ignored) {}
        }
        return imgs;
    }

    /** Componente vectorial/bicúbico con el logo oficial de BóvedaLocal para barras y pantallas. */
    public static JComponent appLogoComponent(int size) {
        BufferedImage loaded = null;
        try (InputStream is = BankingTheme.class.getResourceAsStream("/icons/bovedalocal_256x256.png")) {
            if (is != null) loaded = ImageIO.read(is);
        } catch (Exception ignored) {}
        final BufferedImage img = loaded;
        return new JComponent() {
            @Override public Dimension getPreferredSize() { return new Dimension(size, size); }
            @Override public Dimension getMinimumSize() { return new Dimension(size, size); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                if (img != null) {
                    g2.drawImage(img, 0, 0, size, size, null);
                } else {
                    g2.setColor(TEXT);
                    g2.fillRoundRect(0, 0, size, size, 10, 10);
                }
                g2.dispose();
            }
        };
    }
}
