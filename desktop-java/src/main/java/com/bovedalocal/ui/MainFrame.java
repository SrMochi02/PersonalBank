package com.bovedalocal.ui;

import com.bovedalocal.model.Models.Profile;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.MatteBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ventana principal nativa de escritorio (Java 21) con diseño limpio estilo Apple macOS.
 */
public final class MainFrame extends JFrame {
    private final AppContext ctx;
    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentCards = new JPanel(cardLayout);
    private final Map<String, BankingTheme.AppleButton> navButtons = new LinkedHashMap<>();

    private final JLabel lblTopTitle = new JLabel("Resumen");
    private final JLabel lblTopSub = BankingTheme.mutedLabel("Control de flujo de caja · USD ($) · 100% sin IA");
    private final JLabel lblLanBadge = BankingTheme.statusPill("LAN Activo", BankingTheme.EMERALD_SOFT, BankingTheme.EMERALD);
    private final JLabel lblSidebarUser = new JLabel("Titular");
    private final JLabel lblSidebarPin = BankingTheme.mutedLabel("PIN LAN: —");
    private final JLabel lblBrandSub = BankingTheme.mutedLabel("Finanzas · USD");

    private final DashboardPanel dashboardPanel;
    private final VaultPanel vaultPanel;
    private final LedgerPanel ledgerPanel;
    private final AnalyticsPanel analyticsPanel;
    private final ProductsPanel productsPanel;
    private final SyncProfilePanel syncProfilePanel;

    private static final Map<String, String> SUBTITLES = Map.of(
            "dashboard", "Tu resumen financiero del ciclo activo",
            "vault", "Tus cuentas de ahorro y metas aparte de tu gasto diario",
            "ledger", "Movimientos detallados por ítem, cuentas separadas y gastos hormiga",
            "analytics", "Reglas deterministas sin IA: ahorro proyectado, Top 3 excesos y recortes",
            "products", "Catálogo manual de productos (crear, editar, borrar) y comparador de canasta",
            "sync", "Emparejamiento LAN con tu Android y configuración del ciclo de pago"
    );

    public MainFrame(AppContext ctx) {
        super("PersonalBank");
        this.ctx = ctx;
        java.util.List<Image> icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int w = Math.min(1440, (int) Math.round(screen.width * 0.94));
        int h = Math.min(920, (int) Math.round(screen.height * 0.92));
        setSize(w, h);
        setMinimumSize(new Dimension(Math.min(1120, w), Math.min(720, h)));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                ctx.lanServer.stop();
                dispose();
                System.exit(0);
            }
        });

        dashboardPanel = new DashboardPanel(ctx, this::openBonusDialog);
        vaultPanel = new VaultPanel(ctx);
        ledgerPanel = new LedgerPanel(ctx);
        analyticsPanel = new AnalyticsPanel(ctx);
        productsPanel = new ProductsPanel(ctx);
        syncProfilePanel = new SyncProfilePanel(ctx);

        contentCards.setBackground(BankingTheme.BG);
        contentCards.add(dashboardPanel, "dashboard");
        contentCards.add(vaultPanel, "vault");
        contentCards.add(ledgerPanel, "ledger");
        contentCards.add(analyticsPanel, "analytics");
        contentCards.add(productsPanel, "products");
        contentCards.add(syncProfilePanel, "sync");

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BankingTheme.BG);
        root.add(buildSidebar(), BorderLayout.WEST);

        JPanel right = new JPanel(new BorderLayout());
        right.setBackground(BankingTheme.BG);
        right.add(buildTopbar(), BorderLayout.NORTH);
        right.add(contentCards, BorderLayout.CENTER);
        root.add(right, BorderLayout.CENTER);

        setContentPane(root);

        ctx.addRefreshListener(this::refreshAll);
        selectView("dashboard", "Resumen");
        refreshAll();

        Profile prof = ctx.ledger.getProfile();
        if (prof == null || !prof.onboardingCompleted()) {
            SwingUtilities.invokeLater(() -> {
                OnboardingDialog dlg = new OnboardingDialog(this, ctx);
                dlg.setVisible(true);
                refreshAll();
            });
        }
    }

    private JPanel buildSidebar() {
        JPanel sb = new JPanel(new BorderLayout(0, 20));
        sb.setPreferredSize(new Dimension(246, 0));
        sb.setBackground(BankingTheme.SIDEBAR);
        sb.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 0, 1, BankingTheme.BORDER),
                new EmptyBorder(22, 14, 18, 14)
        ));

        // Brand con logo oficial
        JPanel brand = new JPanel(new BorderLayout(11, 0));
        brand.setOpaque(false);
        brand.setBorder(new EmptyBorder(0, 6, 4, 6));
        JComponent logo = BankingTheme.appLogoComponent(38);
        JPanel brandText = new JPanel(new GridLayout(2, 1));
        brandText.setOpaque(false);
        JLabel bTitle = new JLabel("PersonalBank");
        bTitle.setFont(BankingTheme.FONT_SUBTITLE);
        bTitle.setForeground(BankingTheme.TEXT);
        brandText.add(bTitle);
        brandText.add(lblBrandSub);
        brand.add(logo, BorderLayout.WEST);
        brand.add(brandText, BorderLayout.CENTER);
        sb.add(brand, BorderLayout.NORTH);

        // Grouped navigation
        JPanel navWrap = new JPanel();
        navWrap.setLayout(new BoxLayout(navWrap, BoxLayout.Y_AXIS));
        navWrap.setOpaque(false);

        navWrap.add(sectionHeader("PRINCIPAL"));
        navWrap.add(Box.createVerticalStrut(4));
        addNavBtn(navWrap, "dashboard", "Resumen");
        addNavBtn(navWrap, "vault", "Metas");
        addNavBtn(navWrap, "ledger", "Libro Mayor");
        addNavBtn(navWrap, "analytics", "Análisis");

        navWrap.add(Box.createVerticalStrut(16));
        navWrap.add(sectionHeader("COMPRAS Y RED"));
        navWrap.add(Box.createVerticalStrut(4));
        addNavBtn(navWrap, "products", "Productos y Canasta");
        addNavBtn(navWrap, "sync", "Sync LAN y Perfil");

        sb.add(navWrap, BorderLayout.CENTER);

        // Profile footer pill
        JPanel foot = BankingTheme.card(new GridLayout(2, 1, 0, 3));
        foot.setBorder(new EmptyBorder(12, 14, 12, 14));
        lblSidebarUser.setFont(BankingTheme.FONT_BOLD);
        lblSidebarUser.setForeground(BankingTheme.TEXT);
        foot.add(lblSidebarUser);
        foot.add(lblSidebarPin);
        sb.add(foot, BorderLayout.SOUTH);

        return sb;
    }

    private JPanel sectionHeader(String title) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 2));
        p.setOpaque(false);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        p.add(BankingTheme.kicker(title));
        return p;
    }

    private void addNavBtn(JPanel parent, String key, String label) {
        BankingTheme.AppleButton b = BankingTheme.sidebarNavButton(label);
        b.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        b.setAlignmentX(Component.LEFT_ALIGNMENT);
        b.addActionListener(e -> selectView(key, label));
        navButtons.put(key, b);
        parent.add(b);
        parent.add(Box.createVerticalStrut(4));
    }

    private JPanel buildTopbar() {
        JPanel top = new JPanel(new BorderLayout());
        top.setBackground(BankingTheme.BG);
        top.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, BankingTheme.BORDER),
                new EmptyBorder(16, 26, 14, 26)
        ));

        JPanel left = new JPanel(new GridLayout(2, 1, 0, 2));
        left.setOpaque(false);
        lblTopTitle.setFont(BankingTheme.FONT_TITLE);
        lblTopTitle.setForeground(BankingTheme.TEXT);
        left.add(lblTopTitle);
        left.add(lblTopSub);
        top.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 2));
        right.setOpaque(false);

        JButton btnTransfer = BankingTheme.secondaryButton("⇄ Retirar / Mover");
        btnTransfer.addActionListener(e -> openTransferDialog());
        JButton btnBonus = BankingTheme.emeraldButton("+ Bono");
        btnBonus.addActionListener(e -> openBonusDialog());
        JButton btnQuick = BankingTheme.primaryButton("+ Gasto Rápido");
        btnQuick.addActionListener(e -> {
            selectView("dashboard", "Resumen");
            dashboardPanel.focusQuickExpense();
        });

        right.add(lblLanBadge);
        right.add(btnTransfer);
        right.add(btnBonus);
        right.add(btnQuick);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private void selectView(String key, String title) {
        cardLayout.show(contentCards, key);
        lblTopTitle.setText(title);
        lblTopSub.setText(SUBTITLES.getOrDefault(key, ""));
        for (var e : navButtons.entrySet()) {
            boolean active = e.getKey().equals(key);
            BankingTheme.AppleButton b = e.getValue();
            if (active) {
                b.setPalette(BankingTheme.CARD, BankingTheme.CARD, BankingTheme.ACCENT);
            } else {
                b.setPalette(new Color(0, 0, 0, 0), new Color(0xE2, 0xE2, 0xEA), BankingTheme.MUTED);
            }
        }
    }

    private void openBonusDialog() {
        BonusDialog dlg = new BonusDialog(this, ctx);
        dlg.setVisible(true);
    }

    private void openTransferDialog() {
        TransferDialog dlg = new TransferDialog(this, ctx);
        dlg.setVisible(true);
    }

    public void refreshAll() {
        Profile p = ctx.ledger.getProfile();
        String curr = p != null ? p.currency() : com.bovedalocal.model.Money.getActiveCurrencyCode();
        lblSidebarUser.setText(p != null ? p.name() : "Sin configurar");
        lblBrandSub.setText("Finanzas · " + curr);
        lblSidebarPin.setText("PIN LAN: " + ctx.deviceConfig.pairingToken());
        lblLanBadge.setText("LAN · " + ctx.lanServer.getLanUrl().replace("http://", ""));
        dashboardPanel.refresh();
        vaultPanel.refresh();
        ledgerPanel.refresh();
        analyticsPanel.refresh();
        productsPanel.refresh();
        syncProfilePanel.refresh();
    }
}
