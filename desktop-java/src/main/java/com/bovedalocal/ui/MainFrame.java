package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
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
 * Ventana principal nativa de escritorio (Java 21) con diseño limpio estilo Apple macOS y soporte bilingüe ES/EN en vivo.
 */
public final class MainFrame extends JFrame {
    private final AppContext ctx;
    private CardLayout cardLayout;
    private JPanel contentCards;
    private final Map<String, BankingTheme.AppleButton> navButtons = new LinkedHashMap<>();

    private JLabel lblTopTitle;
    private JLabel lblTopSub;
    private JLabel lblLanBadge;
    private JLabel lblSidebarUser;
    private JLabel lblSidebarPin;
    private JLabel lblBrandSub;
    private JPanel sidebarAvatarHolder;

    private DashboardPanel dashboardPanel;
    private VaultPanel vaultPanel;
    private LedgerPanel ledgerPanel;
    private AnalyticsPanel analyticsPanel;
    private ProductsPanel productsPanel;
    private SyncProfilePanel syncProfilePanel;
    private SettingsPanel settingsPanel;

    private String currentViewKey = "dashboard";

    public MainFrame(AppContext ctx) {
        super("PersonalBank");
        this.ctx = ctx;
        java.util.List<Image> icons = BankingTheme.loadAppIcons();
        if (!icons.isEmpty()) setIconImages(icons);

        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int w = Math.min(1440, (int) Math.round(screen.width * 0.94));
        int h = Math.min(920, (int) Math.round(screen.height * 0.92));
        setSize(w, h);
        setMinimumSize(new Dimension(Math.min(860, w), Math.min(560, h)));
        setLocationRelativeTo(null);
        installZoomShortcuts();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) {
                ctx.lanServer.stop();
                dispose();
                System.exit(0);
            }
        });

        buildUiTree();

        ctx.addRefreshListener(this::refreshAll);
        I18n.addLanguageListener(() -> SwingUtilities.invokeLater(this::buildUiTree));
        BankingTheme.addThemeListener(() -> SwingUtilities.invokeLater(this::buildUiTree));

        Profile prof = ctx.ledger.getProfile();
        if (prof == null || !prof.onboardingCompleted()) {
            SwingUtilities.invokeLater(() -> {
                OnboardingDialog dlg = new OnboardingDialog(this, ctx);
                dlg.setVisible(true);
                refreshAll();
            });
        }
    }

    private void buildUiTree() {
        navButtons.clear();
        cardLayout = new CardLayout();
        contentCards = new JPanel(cardLayout);

        lblTopTitle = new JLabel(I18n.t("nav.dashboard"));
        lblTopSub = BankingTheme.mutedLabel(I18n.t("nav.sub.dashboard"));
        lblLanBadge = BankingTheme.statusPill(I18n.t("app.lan_active"), BankingTheme.EMERALD_SOFT, BankingTheme.EMERALD);
        lblSidebarUser = new JLabel("—");
        lblSidebarPin = BankingTheme.mutedLabel("PIN LAN: —");
        lblBrandSub = BankingTheme.mutedLabel(I18n.t("app.finance") + " · USD");
        sidebarAvatarHolder = new JPanel(new BorderLayout());
        sidebarAvatarHolder.setOpaque(false);

        dashboardPanel = new DashboardPanel(ctx, this::openBonusDialog, this::openPaycheckDialog);
        vaultPanel = new VaultPanel(ctx);
        ledgerPanel = new LedgerPanel(ctx);
        analyticsPanel = new AnalyticsPanel(ctx);
        productsPanel = new ProductsPanel(ctx);
        syncProfilePanel = new SyncProfilePanel(ctx);
        settingsPanel = new SettingsPanel(ctx, this::refreshSidebarAvatar);

        contentCards.setBackground(BankingTheme.BG);
        contentCards.add(dashboardPanel, "dashboard");
        contentCards.add(vaultPanel, "vault");
        contentCards.add(ledgerPanel, "ledger");
        contentCards.add(analyticsPanel, "analytics");
        contentCards.add(productsPanel, "products");
        contentCards.add(syncProfilePanel, "sync");
        contentCards.add(settingsPanel, "settings");

        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(BankingTheme.BG);
        root.add(buildSidebar(), BorderLayout.WEST);

        JPanel right = new JPanel(new BorderLayout());
        right.setBackground(BankingTheme.BG);
        right.add(buildTopbar(), BorderLayout.NORTH);
        right.add(contentCards, BorderLayout.CENTER);
        root.add(right, BorderLayout.CENTER);

        setContentPane(root);
        selectView(currentViewKey);
        refreshAll();
        revalidate();
        repaint();
    }

    private String viewTitle(String key) {
        return switch (key) {
            case "vault" -> I18n.t("nav.goals");
            case "ledger" -> I18n.t("nav.ledger");
            case "analytics" -> I18n.t("nav.analytics");
            case "products" -> I18n.t("nav.products");
            case "sync" -> I18n.t("nav.sync");
            case "settings" -> I18n.t("nav.settings");
            default -> I18n.t("nav.dashboard");
        };
    }

    private String viewSubtitle(String key) {
        return switch (key) {
            case "vault" -> I18n.t("nav.sub.goals");
            case "ledger" -> I18n.t("nav.sub.ledger");
            case "analytics" -> I18n.t("nav.sub.analytics");
            case "products" -> I18n.t("nav.sub.products");
            case "sync" -> I18n.t("nav.sub.sync");
            case "settings" -> I18n.t("nav.sub.settings");
            default -> I18n.t("nav.sub.dashboard");
        };
    }

    private JPanel buildSidebar() {
        JPanel sb = new JPanel(new BorderLayout(0, 14));
        int sbW = Math.max(204, Math.min(265, (int) Math.round(228 * BankingTheme.getUiScale())));
        sb.setPreferredSize(new Dimension(sbW, 0));
        sb.setBackground(BankingTheme.SIDEBAR);
        sb.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 0, 1, BankingTheme.BORDER),
                new EmptyBorder(22, 14, 18, 14)
        ));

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

        JPanel navWrap = new JPanel();
        navWrap.setLayout(new BoxLayout(navWrap, BoxLayout.Y_AXIS));
        navWrap.setOpaque(false);

        navWrap.add(sectionHeader(I18n.t("nav.section.main")));
        navWrap.add(Box.createVerticalStrut(4));
        addNavBtn(navWrap, "dashboard", I18n.t("nav.dashboard"));
        addNavBtn(navWrap, "vault", I18n.t("nav.goals"));
        addNavBtn(navWrap, "ledger", I18n.t("nav.ledger"));
        addNavBtn(navWrap, "analytics", I18n.t("nav.analytics"));

        navWrap.add(Box.createVerticalStrut(16));
        navWrap.add(sectionHeader(I18n.t("nav.section.shop_net")));
        navWrap.add(Box.createVerticalStrut(4));
        addNavBtn(navWrap, "products", I18n.t("nav.products"));
        addNavBtn(navWrap, "sync", I18n.t("nav.sync"));
        addNavBtn(navWrap, "settings", I18n.t("nav.settings"));

        sb.add(navWrap, BorderLayout.CENTER);

        // Footer: controles rápidos (Claro/Oscuro + ES/EN) + tarjeta de perfil con avatar local
        JPanel footWrap = new JPanel(new BorderLayout(0, 8));
        footWrap.setOpaque(false);

        JPanel quickToggles = new JPanel(new GridLayout(2, 1, 0, 6));
        quickToggles.setOpaque(false);

        JPanel themeRow = new JPanel(new GridLayout(1, 2, 6, 0));
        themeRow.setOpaque(false);
        BankingTheme.AppleButton btnLight = BankingTheme.isDarkMode()
                ? BankingTheme.secondaryButton(I18n.t("set.theme_light_short"))
                : BankingTheme.primaryButton(I18n.t("set.theme_light_short"));
        BankingTheme.AppleButton btnDark = BankingTheme.isDarkMode()
                ? BankingTheme.primaryButton(I18n.t("set.theme_dark_short"))
                : BankingTheme.secondaryButton(I18n.t("set.theme_dark_short"));
        btnLight.addActionListener(e -> BankingTheme.setDarkMode(false));
        btnDark.addActionListener(e -> BankingTheme.setDarkMode(true));
        themeRow.add(btnLight);
        themeRow.add(btnDark);

        JPanel langRow = new JPanel(new GridLayout(1, 2, 6, 0));
        langRow.setOpaque(false);
        BankingTheme.AppleButton btnEs = I18n.isEnglish() ? BankingTheme.secondaryButton("Español") : BankingTheme.primaryButton("Español");
        BankingTheme.AppleButton btnEn = I18n.isEnglish() ? BankingTheme.primaryButton("English") : BankingTheme.secondaryButton("English");
        btnEs.addActionListener(e -> I18n.setLang("es"));
        btnEn.addActionListener(e -> I18n.setLang("en"));
        langRow.add(btnEs);
        langRow.add(btnEn);

        quickToggles.add(themeRow);
        quickToggles.add(langRow);
        footWrap.add(quickToggles, BorderLayout.NORTH);

        JPanel foot = BankingTheme.card(new BorderLayout(10, 0));
        foot.setBorder(new EmptyBorder(10, 12, 10, 12));
        foot.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        foot.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) { selectView("settings"); }
        });
        sidebarAvatarHolder.setPreferredSize(new Dimension(38, 38));
        foot.add(sidebarAvatarHolder, BorderLayout.WEST);
        JPanel footText = new JPanel(new GridLayout(2, 1, 0, 2));
        footText.setOpaque(false);
        lblSidebarUser.setFont(BankingTheme.FONT_BOLD);
        lblSidebarUser.setForeground(BankingTheme.TEXT);
        footText.add(lblSidebarUser);
        footText.add(lblSidebarPin);
        foot.add(footText, BorderLayout.CENTER);
        footWrap.add(foot, BorderLayout.SOUTH);

        sb.add(footWrap, BorderLayout.SOUTH);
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
        b.addActionListener(e -> selectView(key));
        navButtons.put(key, b);
        parent.add(b);
        parent.add(Box.createVerticalStrut(4));
    }

    private JPanel buildTopbar() {
        JPanel top = new JPanel(new BorderLayout(12, 4));
        top.setBackground(BankingTheme.BG);
        top.setBorder(BorderFactory.createCompoundBorder(
                new MatteBorder(0, 0, 1, 0, BankingTheme.BORDER),
                new EmptyBorder(14, 22, 12, 22)
        ));

        JPanel left = new JPanel(new GridLayout(2, 1, 0, 2));
        left.setOpaque(false);
        lblTopTitle.setFont(BankingTheme.FONT_TITLE);
        lblTopTitle.setForeground(BankingTheme.TEXT);
        left.add(lblTopTitle);
        left.add(lblTopSub);
        top.add(left, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        right.setOpaque(false);

        JButton btnTransfer = BankingTheme.secondaryButton(I18n.t("top.transfer"));
        btnTransfer.addActionListener(e -> openTransferDialog());
        JButton btnPaycheck = BankingTheme.emeraldButton(I18n.t("top.paycheck"));
        btnPaycheck.addActionListener(e -> openPaycheckDialog());
        JButton btnBonus = BankingTheme.secondaryButton(I18n.t("top.bonus"));
        btnBonus.addActionListener(e -> openBonusDialog());
        JButton btnQuick = BankingTheme.primaryButton(I18n.t("top.quick_expense"));
        btnQuick.addActionListener(e -> {
            selectView("dashboard");
            dashboardPanel.focusQuickExpense();
        });

        right.add(lblLanBadge);
        right.add(btnTransfer);
        right.add(btnPaycheck);
        right.add(btnBonus);
        right.add(btnQuick);
        top.add(right, BorderLayout.EAST);
        return top;
    }

    private void selectView(String key) {
        currentViewKey = key;
        cardLayout.show(contentCards, key);
        lblTopTitle.setText(viewTitle(key));
        lblTopSub.setText(viewSubtitle(key));
        for (var e : navButtons.entrySet()) {
            boolean active = e.getKey().equals(key);
            BankingTheme.AppleButton b = e.getValue();
            if (active) {
                Color activeBg = BankingTheme.isDarkMode() ? BankingTheme.CARD_ALT : BankingTheme.CARD;
                b.setPalette(activeBg, activeBg, BankingTheme.ACCENT);
            } else {
                b.setPalette(new Color(0, 0, 0, 0), BankingTheme.NAV_HOVER, BankingTheme.MUTED);
            }
        }
    }

    private void installZoomShortcuts() {
        JRootPane rp = getRootPane();
        InputMap im = rp.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap am = rp.getActionMap();
        int mask = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        im.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_EQUALS, mask), "pbZoomIn");
        im.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_PLUS, mask), "pbZoomIn");
        im.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ADD, mask), "pbZoomIn");
        im.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_MINUS, mask), "pbZoomOut");
        im.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_SUBTRACT, mask), "pbZoomOut");
        im.put(KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_0, mask), "pbZoomReset");
        am.put("pbZoomIn", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { BankingTheme.zoomIn(); } });
        am.put("pbZoomOut", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { BankingTheme.zoomOut(); } });
        am.put("pbZoomReset", new AbstractAction() { @Override public void actionPerformed(java.awt.event.ActionEvent e) { BankingTheme.resetZoom(); } });
    }

    private void openPaycheckDialog() {
        new PaycheckDialog(this, ctx).setVisible(true);
    }

    private void openBonusDialog() {
        new BonusDialog(this, ctx).setVisible(true);
    }

    private void openTransferDialog() {
        new TransferDialog(this, ctx).setVisible(true);
    }

    private void refreshSidebarAvatar() {
        if (sidebarAvatarHolder == null) return;
        sidebarAvatarHolder.removeAll();
        Profile p = ctx.ledger.getProfile();
        var img = BankingTheme.loadLocalAvatar(ctx.dataDir);
        sidebarAvatarHolder.add(BankingTheme.avatarComponent(img, p != null ? p.name() : "P", 38), BorderLayout.CENTER);
        sidebarAvatarHolder.revalidate();
        sidebarAvatarHolder.repaint();
    }

    public void refreshAll() {
        Profile p = ctx.ledger.getProfile();
        String curr = p != null ? p.currency() : com.bovedalocal.model.Money.getActiveCurrencyCode();
        lblSidebarUser.setText(p != null ? p.displayName() : I18n.t("app.unconfigured"));
        lblBrandSub.setText(I18n.t("app.finance") + " · " + curr);
        lblSidebarPin.setText("PIN LAN: " + ctx.deviceConfig.pairingToken());
        lblLanBadge.setText("LAN · " + ctx.lanServer.getLanUrl().replace("http://", ""));
        refreshSidebarAvatar();
        dashboardPanel.refresh();
        vaultPanel.refresh();
        ledgerPanel.refresh();
        analyticsPanel.refresh();
        productsPanel.refresh();
        syncProfilePanel.refresh();
        settingsPanel.refresh();
    }
}
