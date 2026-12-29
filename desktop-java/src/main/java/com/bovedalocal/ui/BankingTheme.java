package com.bovedalocal.ui;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Sistema de diseño Apple Soft-White & Apple macOS Dark Mode (cambio en vivo sin reiniciar).
 */
public final class BankingTheme {
    private static volatile boolean darkMode = false;
    private static volatile double uiScale = 1.0;
    private static volatile Path themeConfigFile = null;
    private static volatile Path scaleConfigFile = null;
    private static final List<Runnable> THEME_LISTENERS = new CopyOnWriteArrayList<>();

    // Paleta activa (Light por defecto, mutable en vivo para Dark Mode macOS)
    public static Color BG = new Color(0xF5, 0xF5, 0xF7);
    public static Color SIDEBAR = new Color(0xEE, 0xEE, 0xF2);
    public static Color CARD = new Color(0xFF, 0xFF, 0xFF);
    public static Color CARD_ALT = new Color(0xF9, 0xF9, 0xFB);
    public static Color INPUT_BG = new Color(0xFF, 0xFF, 0xFF);
    public static Color BORDER = new Color(0xE5, 0xE5, 0xEA);
    public static Color BORDER_STRONG = new Color(0xD2, 0xD2, 0xD7);
    public static Color TABLE_ALT = new Color(0xFC, 0xFC, 0xFD);
    public static Color TABLE_GRID = new Color(0xEF, 0xEF, 0xF4);
    public static Color PROGRESS_TRACK = new Color(0xE8, 0xE8, 0xED);
    public static Color NAV_HOVER = new Color(0xE2, 0xE2, 0xEA);

    public static Color TEXT = new Color(0x1D, 0x1D, 0x1F);
    public static Color MUTED = new Color(0x6E, 0x6E, 0x73);
    public static Color SUBTLE = new Color(0x86, 0x86, 0x8B);

    public static Color ACCENT = new Color(0x00, 0x71, 0xE3);
    public static Color ACCENT_HOVER = new Color(0x00, 0x5E, 0xC4);
    public static Color ACCENT_SOFT = new Color(0xE8, 0xF2, 0xFF);
    public static Color EMERALD = new Color(0x1E, 0x82, 0x4C);
    public static Color EMERALD_SOFT = new Color(0xEA, 0xF7, 0xEE);
    public static Color EMERALD_HOVER = new Color(0xD8, 0xF0, 0xDF);
    public static Color BLUE = new Color(0x00, 0x71, 0xE3);
    public static Color AMBER = new Color(0xB2, 0x59, 0x00);
    public static Color AMBER_SOFT = new Color(0xFF, 0xF4, 0xE5);
    public static Color AMBER_HOVER = new Color(0xFF, 0xE8, 0xCC);
    public static Color RED = new Color(0xD7, 0x00, 0x15);
    public static Color RED_SOFT = new Color(0xFD, 0xEC, 0xEC);
    public static Color RED_HOVER = new Color(0xFA, 0xD9, 0xD9);
    public static Color NEUTRAL_BTN = new Color(0xE8, 0xE8, 0xED);
    public static Color NEUTRAL_HOVER = new Color(0xDC, 0xDC, 0xE3);

    public static void init(Path dataDir) {
        if (dataDir == null) return;
        themeConfigFile = dataDir.resolve("ui_theme.txt");
        scaleConfigFile = dataDir.resolve("ui_scale.txt");
        try {
            if (Files.exists(themeConfigFile)) {
                String saved = Files.readString(themeConfigFile, StandardCharsets.UTF_8).trim().toLowerCase();
                applyPalette("dark".equals(saved));
            }
        } catch (Exception ignored) {}
        try {
            if (Files.exists(scaleConfigFile)) {
                double s = Double.parseDouble(Files.readString(scaleConfigFile, StandardCharsets.UTF_8).trim());
                if (s >= 0.85 && s <= 1.35) {
                    uiScale = s;
                    rebuildFonts();
                }
            }
        } catch (Exception ignored) {}
    }

    public static double getUiScale() {
        return uiScale;
    }

    public static void setUiScale(double scale) {
        double clamped = Math.max(0.85, Math.min(1.35, Math.round(scale * 20.0) / 20.0));
        if (Math.abs(clamped - uiScale) < 0.001) return;
        uiScale = clamped;
        rebuildFonts();
        if (scaleConfigFile != null) {
            try {
                if (scaleConfigFile.getParent() != null) Files.createDirectories(scaleConfigFile.getParent());
                Files.writeString(scaleConfigFile, String.format(java.util.Locale.US, "%.2f", uiScale), StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
        }
        applyGlobalLookAndFeel();
        for (Runnable r : THEME_LISTENERS) {
            try { r.run(); } catch (Exception ignored) {}
        }
    }

    public static void zoomIn() { setUiScale(uiScale + 0.10); }
    public static void zoomOut() { setUiScale(uiScale - 0.10); }
    public static void resetZoom() { setUiScale(1.0); }

    public static boolean isDarkMode() {
        return darkMode;
    }

    public static void addThemeListener(Runnable listener) {
        THEME_LISTENERS.add(listener);
    }

    public static void setDarkMode(boolean dark) {
        if (dark == darkMode) return;
        applyPalette(dark);
        if (themeConfigFile != null) {
            try {
                if (themeConfigFile.getParent() != null) Files.createDirectories(themeConfigFile.getParent());
                Files.writeString(themeConfigFile, dark ? "dark" : "light", StandardCharsets.UTF_8);
            } catch (Exception ignored) {}
        }
        applyGlobalLookAndFeel();
        for (Runnable r : THEME_LISTENERS) {
            try { r.run(); } catch (Exception ignored) {}
        }
    }

    private static void applyPalette(boolean dark) {
        darkMode = dark;
        if (dark) {
            BG = new Color(0x12, 0x12, 0x14);
            SIDEBAR = new Color(0x18, 0x18, 0x1C);
            CARD = new Color(0x1E, 0x1E, 0x22);
            CARD_ALT = new Color(0x26, 0x26, 0x2C);
            INPUT_BG = new Color(0x2A, 0x2A, 0x30);
            BORDER = new Color(0x32, 0x32, 0x3A);
            BORDER_STRONG = new Color(0x45, 0x45, 0x50);
            TABLE_ALT = new Color(0x23, 0x23, 0x28);
            TABLE_GRID = new Color(0x2E, 0x2E, 0x36);
            PROGRESS_TRACK = new Color(0x2F, 0x2F, 0x38);
            NAV_HOVER = new Color(0x2A, 0x2A, 0x32);

            TEXT = new Color(0xF5, 0xF5, 0xF7);
            MUTED = new Color(0xAE, 0xAE, 0xB2);
            SUBTLE = new Color(0x8E, 0x8E, 0x93);

            ACCENT = new Color(0x0A, 0x84, 0xFF);
            ACCENT_HOVER = new Color(0x2A, 0x96, 0xFF);
            ACCENT_SOFT = new Color(0x15, 0x2A, 0x45);
            EMERALD = new Color(0x30, 0xD1, 0x58);
            EMERALD_SOFT = new Color(0x13, 0x2E, 0x1D);
            EMERALD_HOVER = new Color(0x1A, 0x3D, 0x26);
            BLUE = new Color(0x0A, 0x84, 0xFF);
            AMBER = new Color(0xFF, 0x9F, 0x0A);
            AMBER_SOFT = new Color(0x36, 0x25, 0x10);
            AMBER_HOVER = new Color(0x47, 0x31, 0x15);
            RED = new Color(0xFF, 0x45, 0x3A);
            RED_SOFT = new Color(0x38, 0x18, 0x1A);
            RED_HOVER = new Color(0x4B, 0x20, 0x22);
            NEUTRAL_BTN = new Color(0x2C, 0x2C, 0x34);
            NEUTRAL_HOVER = new Color(0x38, 0x38, 0x42);
        } else {
            BG = new Color(0xF5, 0xF5, 0xF7);
            SIDEBAR = new Color(0xEE, 0xEE, 0xF2);
            CARD = new Color(0xFF, 0xFF, 0xFF);
            CARD_ALT = new Color(0xF9, 0xF9, 0xFB);
            INPUT_BG = new Color(0xFF, 0xFF, 0xFF);
            BORDER = new Color(0xE5, 0xE5, 0xEA);
            BORDER_STRONG = new Color(0xD2, 0xD2, 0xD7);
            TABLE_ALT = new Color(0xFC, 0xFC, 0xFD);
            TABLE_GRID = new Color(0xEF, 0xEF, 0xF4);
            PROGRESS_TRACK = new Color(0xE8, 0xE8, 0xED);
            NAV_HOVER = new Color(0xE2, 0xE2, 0xEA);

            TEXT = new Color(0x1D, 0x1D, 0x1F);
            MUTED = new Color(0x6E, 0x6E, 0x73);
            SUBTLE = new Color(0x86, 0x86, 0x8B);

            ACCENT = new Color(0x00, 0x71, 0xE3);
            ACCENT_HOVER = new Color(0x00, 0x5E, 0xC4);
            ACCENT_SOFT = new Color(0xE8, 0xF2, 0xFF);
            EMERALD = new Color(0x1E, 0x82, 0x4C);
            EMERALD_SOFT = new Color(0xEA, 0xF7, 0xEE);
            EMERALD_HOVER = new Color(0xD8, 0xF0, 0xDF);
            BLUE = new Color(0x00, 0x71, 0xE3);
            AMBER = new Color(0xB2, 0x59, 0x00);
            AMBER_SOFT = new Color(0xFF, 0xF4, 0xE5);
            AMBER_HOVER = new Color(0xFF, 0xE8, 0xCC);
            RED = new Color(0xD7, 0x00, 0x15);
            RED_SOFT = new Color(0xFD, 0xEC, 0xEC);
            RED_HOVER = new Color(0xFA, 0xD9, 0xD9);
            NEUTRAL_BTN = new Color(0xE8, 0xE8, 0xED);
            NEUTRAL_HOVER = new Color(0xDC, 0xDC, 0xE3);
        }
    }

    // Escala tipográfica limpia (dinámica según zoom / escala UI)
    private static final String FONT_FAMILY = resolveFontFamily();
    public static Font FONT_HERO = new Font(FONT_FAMILY, Font.BOLD, 30);
    public static Font FONT_TITLE = new Font(FONT_FAMILY, Font.BOLD, 21);
    public static Font FONT_SUBTITLE = new Font(FONT_FAMILY, Font.BOLD, 15);
    public static Font FONT_KPI = new Font(FONT_FAMILY, Font.BOLD, 22);
    public static Font FONT_BODY = new Font(FONT_FAMILY, Font.PLAIN, 13);
    public static Font FONT_BOLD = new Font(FONT_FAMILY, Font.BOLD, 13);
    public static Font FONT_CAPTION = new Font(FONT_FAMILY, Font.PLAIN, 12);
    public static Font FONT_KICKER = new Font(FONT_FAMILY, Font.BOLD, 11);
    public static Font FONT_MONO = new Font("Consolas", Font.BOLD, 13);

    private static int sc(int px) {
        return Math.max(9, (int) Math.round(px * uiScale));
    }

    private static void rebuildFonts() {
        FONT_HERO = new Font(FONT_FAMILY, Font.BOLD, sc(30));
        FONT_TITLE = new Font(FONT_FAMILY, Font.BOLD, sc(21));
        FONT_SUBTITLE = new Font(FONT_FAMILY, Font.BOLD, sc(15));
        FONT_KPI = new Font(FONT_FAMILY, Font.BOLD, sc(22));
        FONT_BODY = new Font(FONT_FAMILY, Font.PLAIN, sc(13));
        FONT_BOLD = new Font(FONT_FAMILY, Font.BOLD, sc(13));
        FONT_CAPTION = new Font(FONT_FAMILY, Font.PLAIN, sc(12));
        FONT_KICKER = new Font(FONT_FAMILY, Font.BOLD, sc(11));
        FONT_MONO = new Font("Consolas", Font.BOLD, sc(13));
    }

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
        UIManager.put("PasswordField.background", INPUT_BG);
        UIManager.put("PasswordField.foreground", TEXT);
        UIManager.put("PasswordField.caretForeground", ACCENT);
        UIManager.put("TextArea.background", INPUT_BG);
        UIManager.put("TextArea.foreground", TEXT);
        UIManager.put("ComboBox.background", INPUT_BG);
        UIManager.put("ComboBox.foreground", TEXT);
        UIManager.put("ComboBox.selectionBackground", ACCENT_SOFT);
        UIManager.put("ComboBox.selectionForeground", TEXT);
        UIManager.put("List.background", CARD);
        UIManager.put("List.foreground", TEXT);
        UIManager.put("List.selectionBackground", ACCENT_SOFT);
        UIManager.put("List.selectionForeground", TEXT);
        UIManager.put("PopupMenu.background", CARD);
        UIManager.put("PopupMenu.border", BorderFactory.createLineBorder(BORDER_STRONG));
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
        return new AppleButton(text, ACCENT, ACCENT_HOVER, Color.WHITE, 10);
    }

    public static AppleButton secondaryButton(String text) {
        return new AppleButton(text, NEUTRAL_BTN, NEUTRAL_HOVER, TEXT, 10);
    }

    public static AppleButton emeraldButton(String text) {
        return new AppleButton(text, EMERALD_SOFT, EMERALD_HOVER, EMERALD, 10);
    }

    public static AppleButton amberButton(String text) {
        return new AppleButton(text, AMBER_SOFT, AMBER_HOVER, AMBER, 10);
    }

    public static AppleButton dangerButton(String text) {
        return new AppleButton(text, RED_SOFT, RED_HOVER, RED, 10);
    }

    public static AppleButton sidebarNavButton(String text) {
        AppleButton b = new AppleButton(text, new Color(0, 0, 0, 0), NAV_HOVER, MUTED, 10);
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
            g2.setColor(PROGRESS_TRACK);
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
        cb.setOpaque(false);
        cb.setUI(new BasicComboBoxUI() {
            @Override
            protected JButton createArrowButton() {
                JButton b = new JButton() {
                    @Override
                    protected void paintComponent(Graphics g) {
                        Graphics2D g2 = (Graphics2D) g.create();
                        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                        int cx = getWidth() / 2;
                        int cy = getHeight() / 2;
                        g2.setColor(MUTED);
                        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g2.drawLine(cx - 4, cy - 2, cx, cy + 2);
                        g2.drawLine(cx, cy + 2, cx + 4, cy - 2);
                        g2.dispose();
                    }
                };
                b.setOpaque(false);
                b.setContentAreaFilled(false);
                b.setBorderPainted(false);
                b.setFocusPainted(false);
                b.setPreferredSize(new Dimension(28, 28));
                return b;
            }

            @Override
            public void paint(Graphics g, JComponent c) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int w = c.getWidth();
                int h = c.getHeight();
                g2.setColor(INPUT_BG);
                g2.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, 9, 9));
                g2.setColor(c.hasFocus() ? ACCENT : BORDER_STRONG);
                g2.setStroke(new BasicStroke(c.hasFocus() ? 1.4f : 1f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 2f, h - 2f, 9, 9));
                g2.dispose();
                super.paint(g, c);
            }

            @Override
            public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean hasFocus) {
                // Fondo ya pintado redondeado en paint()
            }
        });
        cb.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                JLabel lbl = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                lbl.setFont(FONT_BODY);
                lbl.setBorder(new EmptyBorder(5, 10, 5, 8));
                if (index == -1) {
                    lbl.setOpaque(false);
                    lbl.setForeground(TEXT);
                } else {
                    lbl.setOpaque(true);
                    lbl.setBackground(isSelected ? ACCENT_SOFT : CARD);
                    lbl.setForeground(isSelected ? (darkMode ? Color.WHITE : TEXT) : TEXT);
                }
                return lbl;
            }
        });
        cb.setBorder(new EmptyBorder(2, 4, 2, 4));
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
        table.setGridColor(TABLE_GRID);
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
                if (!sel) {
                    lbl.setBackground(r % 2 == 0 ? CARD : TABLE_ALT);
                    lbl.setForeground(TEXT);
                }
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
        h.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                lbl.setOpaque(true);
                lbl.setBackground(CARD_ALT);
                lbl.setForeground(SUBTLE);
                lbl.setFont(FONT_KICKER);
                lbl.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                        new EmptyBorder(0, 12, 0, 12)
                ));
                return lbl;
            }
        });
    }

    public static DefaultTableCellRenderer rightMonoRenderer() {
        return new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object v, boolean sel, boolean foc, int r, int c) {
                JLabel lbl = (JLabel) super.getTableCellRendererComponent(t, v, sel, foc, r, c);
                lbl.setHorizontalAlignment(SwingConstants.RIGHT);
                lbl.setFont(FONT_MONO);
                lbl.setBorder(new EmptyBorder(0, 12, 0, 12));
                if (!sel) lbl.setBackground(r % 2 == 0 ? CARD : TABLE_ALT);
                String s = v == null ? "" : String.valueOf(v);
                if (s.startsWith("+") && !s.endsWith("%")) lbl.setForeground(EMERALD);
                else if (s.startsWith("-")) lbl.setForeground(RED);
                else lbl.setForeground(TEXT);
                return lbl;
            }
        };
    }

    public static void styleScrollPane(JScrollPane sp, Color trackBg) {
        sp.setBackground(trackBg);
        sp.getViewport().setBackground(trackBg);
        sp.getVerticalScrollBar().setUI(new AppleScrollBarUI(trackBg));
        sp.getHorizontalScrollBar().setUI(new AppleScrollBarUI(trackBg));
        sp.getVerticalScrollBar().setPreferredSize(new Dimension(10, Integer.MAX_VALUE));
        sp.getHorizontalScrollBar().setPreferredSize(new Dimension(Integer.MAX_VALUE, 10));
        sp.getVerticalScrollBar().setOpaque(true);
        sp.getHorizontalScrollBar().setOpaque(true);
        JPanel corner = new JPanel();
        corner.setBackground(trackBg);
        sp.setCorner(ScrollPaneConstants.LOWER_RIGHT_CORNER, corner);
    }

    private static final class AppleScrollBarUI extends BasicScrollBarUI {
        private final Color trackBg;
        AppleScrollBarUI(Color trackBg) { this.trackBg = trackBg; }

        @Override protected void configureScrollBarColors() {
            this.trackColor = trackBg;
            this.thumbColor = BORDER_STRONG;
        }

        @Override protected JButton createDecreaseButton(int orientation) { return zeroButton(); }
        @Override protected JButton createIncreaseButton(int orientation) { return zeroButton(); }

        private JButton zeroButton() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            b.setMinimumSize(new Dimension(0, 0));
            b.setMaximumSize(new Dimension(0, 0));
            return b;
        }

        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle trackBounds) {
            g.setColor(trackBg);
            g.fillRect(trackBounds.x, trackBounds.y, trackBounds.width, trackBounds.height);
        }

        @Override protected void paintThumb(Graphics g, JComponent c, Rectangle thumbBounds) {
            if (thumbBounds.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isDragging ? MUTED : BORDER_STRONG);
            int pad = 2;
            g2.fill(new RoundRectangle2D.Float(
                    thumbBounds.x + pad, thumbBounds.y + pad,
                    Math.max(4, thumbBounds.width - pad * 2),
                    Math.max(16, thumbBounds.height - pad * 2),
                    6, 6
            ));
            g2.dispose();
        }
    }

    public static JScrollPane cleanScroll(Component view) {
        JScrollPane sp = new JScrollPane(view);
        sp.setBorder(new RoundedLineBorder(BORDER, 10));
        sp.getVerticalScrollBar().setUnitIncrement(16);
        styleScrollPane(sp, CARD);
        return sp;
    }

    /** Estiliza JTabbedPane estilo Apple macOS (sin pestañas blancas de Windows L&F en Modo Oscuro). */
    public static void styleTabbedPane(JTabbedPane tabs) {
        tabs.setFont(FONT_BOLD);
        tabs.setBackground(CARD);
        tabs.setForeground(TEXT);
        tabs.setOpaque(false);
        tabs.setBorder(null);
        tabs.setUI(new BasicTabbedPaneUI() {
            @Override
            protected void installDefaults() {
                super.installDefaults();
                tabAreaInsets = new Insets(2, 0, 10, 0);
                contentBorderInsets = new Insets(0, 0, 0, 0);
                tabInsets = new Insets(7, 16, 7, 16);
                selectedTabPadInsets = new Insets(0, 0, 0, 0);
            }

            @Override
            protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex, int x, int y, int w, int h, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(isSelected ? ACCENT_SOFT : CARD_ALT);
                g2.fill(new RoundRectangle2D.Float(x + 2, y + 1, w - 6, h - 2, 10, 10));
                if (isSelected) {
                    g2.setColor(ACCENT);
                    g2.setStroke(new BasicStroke(1.2f));
                    g2.draw(new RoundRectangle2D.Float(x + 2.5f, y + 1.5f, w - 7f, h - 3f, 10, 10));
                }
                g2.dispose();
            }

            @Override
            protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex, int x, int y, int w, int h, boolean isSelected) {
                // Borde ya dibujado en paintTabBackground
            }

            @Override
            protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
                // Sin bordes blancos de Windows L&F
            }

            @Override
            protected void paintFocusIndicator(Graphics g, int tabPlacement, Rectangle[] rects, int tabIndex, Rectangle iconRect, Rectangle textRect, boolean isSelected) {
                // Sin borde punteado
            }

            @Override
            protected void paintText(Graphics g, int tabPlacement, Font font, FontMetrics metrics, int tabIndex, String title, Rectangle textRect, boolean isSelected) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setFont(font);
                g2.setColor(isSelected ? ACCENT : MUTED);
                g2.drawString(title, textRect.x, textRect.y + metrics.getAscent());
                g2.dispose();
            }
        });
    }

    /** Stack vertical que siempre se ajusta al 100% del ancho visible de la ventana al redimensionar o hacer zoom. */
    public static final class ResponsiveStackPanel extends JPanel implements Scrollable {
        public ResponsiveStackPanel(Insets pad) {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(BG);
            setBorder(new EmptyBorder(pad));
        }

        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int d) { return 20; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int d) { return 80; }
        @Override public boolean getScrollableTracksViewportWidth() { return true; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }

    public static ResponsiveStackPanel responsiveScrollStack(int top, int left, int bottom, int right) {
        return new ResponsiveStackPanel(new Insets(top, left, bottom, right));
    }

    public static JScrollPane wrapResponsiveScroll(JComponent content) {
        JScrollPane sp = new JScrollPane(
                content,
                ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
        );
        sp.setBorder(null);
        sp.getVerticalScrollBar().setUnitIncrement(20);
        styleScrollPane(sp, BG);
        return sp;
    }

    /** FlowLayout que salta de línea automáticamente y reporta su altura real cuando la ventana se estrecha. */
    public static final class WrapLayout extends FlowLayout {
        public WrapLayout(int align, int hgap, int vgap) {
            super(align, hgap, vgap);
        }

        @Override public Dimension preferredLayoutSize(Container target) { return layoutSize(target, true); }
        @Override public Dimension minimumLayoutSize(Container target) {
            Dimension min = layoutSize(target, false);
            min.width -= (getHgap() + 1);
            return min;
        }

        private Dimension layoutSize(Container target, boolean preferred) {
            synchronized (target.getTreeLock()) {
                int targetWidth = target.getSize().width;
                Container container = target;
                while (targetWidth == 0 && container.getParent() != null) {
                    container = container.getParent();
                    targetWidth = container.getSize().width;
                }
                if (targetWidth <= 0) targetWidth = Integer.MAX_VALUE;
                int hgap = getHgap(), vgap = getVgap();
                Insets insets = target.getInsets();
                int maxWidth = targetWidth - (insets.left + insets.right + hgap * 2);
                Dimension dim = new Dimension(0, 0);
                int rowWidth = 0, rowHeight = 0;
                int count = target.getComponentCount();
                for (int i = 0; i < count; i++) {
                    Component m = target.getComponent(i);
                    if (!m.isVisible()) continue;
                    Dimension d = preferred ? m.getPreferredSize() : m.getMinimumSize();
                    if (rowWidth + d.width > maxWidth && rowWidth > 0) {
                        dim.width = Math.max(dim.width, rowWidth);
                        if (dim.height > 0) dim.height += vgap;
                        dim.height += rowHeight;
                        rowWidth = 0;
                        rowHeight = 0;
                    }
                    if (rowWidth != 0) rowWidth += hgap;
                    rowWidth += d.width;
                    rowHeight = Math.max(rowHeight, d.height);
                }
                dim.width = Math.max(dim.width, rowWidth) + insets.left + insets.right + hgap * 2;
                if (dim.height > 0) dim.height += vgap;
                dim.height += rowHeight + insets.top + insets.bottom + vgap * 2;
                return dim;
            }
        }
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

    /** Carga la foto de perfil local del usuario desde dataDir/avatar.png si existe. */
    public static BufferedImage loadLocalAvatar(Path dataDir) {
        if (dataDir == null) return null;
        try {
            Path p = dataDir.resolve("avatar.png");
            if (Files.exists(p)) return ImageIO.read(p.toFile());
        } catch (Exception ignored) {}
        return null;
    }

    /** Copia y recorta en cuadrado 256x256 una imagen local elegida por el usuario a dataDir/avatar.png. */
    public static void saveLocalAvatar(Path dataDir, File source) throws Exception {
        if (dataDir == null || source == null || !source.exists()) return;
        BufferedImage raw = ImageIO.read(source);
        if (raw == null) throw new IllegalArgumentException("Formato de imagen no soportado (usa PNG o JPG).");
        int side = Math.min(raw.getWidth(), raw.getHeight());
        int x = (raw.getWidth() - side) / 2;
        int y = (raw.getHeight() - side) / 2;
        BufferedImage cropped = raw.getSubimage(x, y, side, side);
        BufferedImage scaled = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = scaled.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.drawImage(cropped, 0, 0, 256, 256, null);
        g2.dispose();
        Files.createDirectories(dataDir);
        ImageIO.write(scaled, "png", dataDir.resolve("avatar.png").toFile());
    }

    public static void clearLocalAvatar(Path dataDir) {
        if (dataDir == null) return;
        try { Files.deleteIfExists(dataDir.resolve("avatar.png")); } catch (Exception ignored) {}
    }

    /** Avatar circular estilo Apple (muestra foto local o inicial elegante). */
    public static JComponent avatarComponent(BufferedImage img, String label, int size) {
        String ch = (label != null && !label.isBlank()) ? label.trim().substring(0, 1).toUpperCase() : "P";
        return new JComponent() {
            @Override public Dimension getPreferredSize() { return new Dimension(size, size); }
            @Override public Dimension getMinimumSize() { return new Dimension(size, size); }
            @Override public Dimension getMaximumSize() { return new Dimension(size, size); }
            @Override protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                Shape clip = new Ellipse2D.Float(0, 0, size, size);
                if (img != null) {
                    g2.setClip(clip);
                    g2.drawImage(img, 0, 0, size, size, null);
                    g2.setClip(null);
                    g2.setColor(BORDER);
                    g2.setStroke(new BasicStroke(1.2f));
                    g2.draw(new Ellipse2D.Float(0.6f, 0.6f, size - 1.2f, size - 1.2f));
                } else {
                    g2.setColor(ACCENT);
                    g2.fill(clip);
                    g2.setColor(Color.WHITE);
                    g2.setFont(new Font(FONT_FAMILY, Font.BOLD, Math.max(12, size / 2)));
                    FontMetrics fm = g2.getFontMetrics();
                    int tx = (size - fm.stringWidth(ch)) / 2;
                    int ty = (size - fm.getHeight()) / 2 + fm.getAscent();
                    g2.drawString(ch, tx, ty);
                }
                g2.dispose();
            }
        };
    }
}
