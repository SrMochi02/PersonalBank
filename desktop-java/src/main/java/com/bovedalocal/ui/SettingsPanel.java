package com.bovedalocal.ui;

import com.bovedalocal.i18n.I18n;
import com.bovedalocal.model.Models.Profile;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.time.Period;

/**
 * Pantalla dedicada de Ajustes (estilo Preferencias de macOS / iOS):
 * Perfil extendido (foto local, nombre completo, edad, fecha de nacimiento), Modo Oscuro/Claro,
 * Idioma (ES/EN) y Seguridad con PIN local en PC.
 */
public final class SettingsPanel extends JPanel {
    private final AppContext ctx;
    private final Runnable onAvatarChanged;

    private final JPanel avatarHolder = new JPanel(new BorderLayout());
    private final JLabel lblProfileHeader = BankingTheme.sectionTitle("—");
    private final JLabel lblProfileMeta = BankingTheme.mutedLabel("");

    private final JTextField tfAlias = BankingTheme.textField(18);
    private final JTextField tfFullName = BankingTheme.textField(24);
    private final JTextField tfBirthDate = BankingTheme.textField(14);
    private final JTextField tfAge = BankingTheme.textField(6);

    private final JLabel lblPinStatus = BankingTheme.statusPill("", BankingTheme.CARD_ALT, BankingTheme.MUTED);

    public SettingsPanel(AppContext ctx, Runnable onAvatarChanged) {
        this.ctx = ctx;
        this.onAvatarChanged = onAvatarChanged;
        setLayout(new BorderLayout());
        setBackground(BankingTheme.BG);

        JPanel stack = BankingTheme.responsiveScrollStack(20, 26, 26, 26);

        // 1. TARJETA DE PERFIL PERSONAL Y FOTO LOCAL
        JPanel profileCard = BankingTheme.card(new BorderLayout(0, 14));
        profileCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 370));
        profileCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel profTop = new JPanel(new BorderLayout(16, 0));
        profTop.setOpaque(false);
        avatarHolder.setOpaque(false);
        avatarHolder.setPreferredSize(new Dimension(72, 72));
        profTop.add(avatarHolder, BorderLayout.WEST);

        JPanel profInfo = new JPanel(new GridLayout(3, 1, 0, 2));
        profInfo.setOpaque(false);
        profInfo.add(BankingTheme.kicker(I18n.t("set.profile_kicker")));
        profInfo.add(lblProfileHeader);
        profInfo.add(lblProfileMeta);
        profTop.add(profInfo, BorderLayout.CENTER);

        JPanel avatarBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 14));
        avatarBtns.setOpaque(false);
        JButton btnPickPhoto = BankingTheme.primaryButton(I18n.t("set.pick_photo"));
        btnPickPhoto.addActionListener(e -> chooseAvatarPhoto());
        JButton btnClearPhoto = BankingTheme.secondaryButton(I18n.t("set.clear_photo"));
        btnClearPhoto.addActionListener(e -> {
            BankingTheme.clearLocalAvatar(ctx.dataDir);
            refreshAvatar();
            if (onAvatarChanged != null) onAvatarChanged.run();
        });
        avatarBtns.add(btnPickPhoto);
        avatarBtns.add(btnClearPhoto);
        profTop.add(avatarBtns, BorderLayout.EAST);
        profileCard.add(profTop, BorderLayout.NORTH);

        JPanel profForm = new JPanel(new GridBagLayout());
        profForm.setOpaque(false);
        tfBirthDate.setToolTipText("YYYY-MM-DD");
        BankingTheme.addFormRow(profForm, 0, I18n.t("set.alias"), tfAlias);
        BankingTheme.addFormRow(profForm, 1, I18n.t("set.full_name"), tfFullName);
        BankingTheme.addFormRow(profForm, 2, I18n.t("set.birth_date"), tfBirthDate);
        BankingTheme.addFormRow(profForm, 3, I18n.t("set.age"), tfAge);
        profileCard.add(profForm, BorderLayout.CENTER);

        JPanel profFoot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        profFoot.setOpaque(false);
        JButton btnCalcAge = BankingTheme.secondaryButton(I18n.t("set.calc_age"));
        btnCalcAge.addActionListener(e -> {
            try {
                LocalDate bd = LocalDate.parse(tfBirthDate.getText().trim());
                int years = Period.between(bd, LocalDate.now()).getYears();
                if (years >= 0 && years < 130) tfAge.setText(String.valueOf(years));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, I18n.t("set.birth_invalid"), I18n.t("app.error"), JOptionPane.WARNING_MESSAGE);
            }
        });
        JButton btnSaveProfile = BankingTheme.primaryButton(I18n.t("set.save_profile"));
        btnSaveProfile.addActionListener(e -> saveProfileIdentity());
        profFoot.add(btnCalcAge);
        profFoot.add(btnSaveProfile);
        profileCard.add(profFoot, BorderLayout.SOUTH);

        stack.add(profileCard);
        stack.add(Box.createVerticalStrut(16));

        // 2. APARIENCIA (MODO OSCURO / CLARO + ZOOM) + IDIOMA
        JPanel midGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        midGrid.setOpaque(false);
        midGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 240));
        midGrid.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel themeCard = BankingTheme.card(new BorderLayout(0, 10));
        JPanel tHead = new JPanel(new GridLayout(2, 1, 0, 3));
        tHead.setOpaque(false);
        tHead.add(BankingTheme.sectionTitle(I18n.t("set.appearance_title")));
        tHead.add(BankingTheme.mutedLabel(I18n.t("set.appearance_sub")));
        themeCard.add(tHead, BorderLayout.NORTH);

        JPanel themeControls = new JPanel(new GridLayout(2, 1, 0, 10));
        themeControls.setOpaque(false);

        JPanel themeBtns = new JPanel(new GridLayout(1, 2, 10, 0));
        themeBtns.setOpaque(false);
        BankingTheme.AppleButton btnLight = BankingTheme.isDarkMode()
                ? BankingTheme.secondaryButton(I18n.t("set.theme_light"))
                : BankingTheme.primaryButton(I18n.t("set.theme_light"));
        BankingTheme.AppleButton btnDark = BankingTheme.isDarkMode()
                ? BankingTheme.primaryButton(I18n.t("set.theme_dark"))
                : BankingTheme.secondaryButton(I18n.t("set.theme_dark"));
        btnLight.addActionListener(e -> BankingTheme.setDarkMode(false));
        btnDark.addActionListener(e -> BankingTheme.setDarkMode(true));
        themeBtns.add(btnLight);
        themeBtns.add(btnDark);

        JPanel zoomRow = new JPanel(new BorderLayout(8, 0));
        zoomRow.setOpaque(false);
        zoomRow.add(BankingTheme.mutedLabel(I18n.t("set.zoom_label")), BorderLayout.WEST);
        JPanel zoomBtns = new JPanel(new GridLayout(1, 4, 6, 0));
        zoomBtns.setOpaque(false);
        double curScale = BankingTheme.getUiScale();
        for (double z : new double[]{0.90, 1.00, 1.10, 1.25}) {
            String lbl = ((int) Math.round(z * 100)) + "%";
            boolean activeZ = Math.abs(curScale - z) < 0.03;
            BankingTheme.AppleButton bz = activeZ ? BankingTheme.primaryButton(lbl) : BankingTheme.secondaryButton(lbl);
            bz.addActionListener(e -> BankingTheme.setUiScale(z));
            zoomBtns.add(bz);
        }
        zoomRow.add(zoomBtns, BorderLayout.CENTER);

        themeControls.add(themeBtns);
        themeControls.add(zoomRow);
        themeCard.add(themeControls, BorderLayout.SOUTH);
        midGrid.add(themeCard);

        JPanel langCard = BankingTheme.card(new BorderLayout(0, 12));
        JPanel lHead = new JPanel(new GridLayout(2, 1, 0, 3));
        lHead.setOpaque(false);
        lHead.add(BankingTheme.sectionTitle(I18n.t("set.lang_title")));
        lHead.add(BankingTheme.mutedLabel(I18n.t("set.lang_sub")));
        langCard.add(lHead, BorderLayout.NORTH);

        JPanel langBtns = new JPanel(new GridLayout(1, 2, 10, 0));
        langBtns.setOpaque(false);
        BankingTheme.AppleButton btnEs = I18n.isEnglish()
                ? BankingTheme.secondaryButton("Español")
                : BankingTheme.primaryButton("Español");
        BankingTheme.AppleButton btnEn = I18n.isEnglish()
                ? BankingTheme.primaryButton("English")
                : BankingTheme.secondaryButton("English");
        btnEs.addActionListener(e -> I18n.setLang("es"));
        btnEn.addActionListener(e -> I18n.setLang("en"));
        langBtns.add(btnEs);
        langBtns.add(btnEn);
        langCard.add(langBtns, BorderLayout.SOUTH);
        midGrid.add(langCard);

        stack.add(midGrid);
        stack.add(Box.createVerticalStrut(16));

        // 3. SEGURIDAD (PIN DE ACCESO EN PC)
        JPanel secCard = BankingTheme.card(new BorderLayout(0, 12));
        secCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 175));
        secCard.setAlignmentX(Component.LEFT_ALIGNMENT);

        JPanel secHead = new JPanel(new BorderLayout(10, 0));
        secHead.setOpaque(false);
        JPanel secTitles = new JPanel(new GridLayout(2, 1, 0, 3));
        secTitles.setOpaque(false);
        secTitles.add(BankingTheme.sectionTitle(I18n.t("sec.title")));
        secTitles.add(BankingTheme.mutedLabel(I18n.t("sec.pc_sub")));
        secHead.add(secTitles, BorderLayout.CENTER);
        secHead.add(lblPinStatus, BorderLayout.EAST);
        secCard.add(secHead, BorderLayout.NORTH);

        JPanel secBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        secBtns.setOpaque(false);
        JButton btnSetPin = BankingTheme.primaryButton(I18n.t("sec.set_pin"));
        btnSetPin.addActionListener(e -> configureDesktopPin());
        JButton btnRemovePin = BankingTheme.dangerButton(I18n.t("sec.remove_pin"));
        btnRemovePin.addActionListener(e -> removeDesktopPin());
        secBtns.add(btnSetPin);
        secBtns.add(btnRemovePin);
        secCard.add(secBtns, BorderLayout.SOUTH);

        stack.add(secCard);
        stack.add(Box.createVerticalStrut(16));

        // 4. COPIA DE SEGURIDAD (BACKUP JSON) Y PAPELERA DE ELIMINADOS
        JPanel bkCard = BankingTheme.card(new BorderLayout(0, 12));
        bkCard.setMaximumSize(new Dimension(Integer.MAX_VALUE, 175));
        bkCard.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel bkHead = new JPanel(new GridLayout(2, 1, 0, 3));
        bkHead.setOpaque(false);
        bkHead.add(BankingTheme.sectionTitle(I18n.t("backup.title")));
        bkHead.add(BankingTheme.mutedLabel(I18n.t("backup.sub")));
        bkCard.add(bkHead, BorderLayout.NORTH);

        JPanel bkBtns = new JPanel(new BankingTheme.WrapLayout(FlowLayout.LEFT, 10, 4));
        bkBtns.setOpaque(false);
        JButton btnExportBk = BankingTheme.primaryButton(I18n.t("backup.export"));
        btnExportBk.addActionListener(e -> exportBackup());
        JButton btnImportBk = BankingTheme.secondaryButton(I18n.t("backup.import"));
        btnImportBk.addActionListener(e -> importBackup());
        JButton btnTrash = BankingTheme.amberButton(I18n.t("trash.btn"));
        btnTrash.addActionListener(e -> new TrashDialog((Frame) SwingUtilities.getWindowAncestor(this), ctx).setVisible(true));
        bkBtns.add(btnExportBk);
        bkBtns.add(btnImportBk);
        bkBtns.add(btnTrash);
        bkCard.add(bkBtns, BorderLayout.SOUTH);
        stack.add(bkCard);

        add(BankingTheme.wrapResponsiveScroll(stack), BorderLayout.CENTER);
    }

    private void exportBackup() {
        JFileChooser fc = new JFileChooser();
        fc.setSelectedFile(new java.io.File("PersonalBank-backup-" + com.bovedalocal.model.Ids.todayIso() + ".json"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ctx.extras.exportBackupToFile(fc.getSelectedFile().toPath());
                JOptionPane.showMessageDialog(this, I18n.t("backup.exported_msg"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void importBackup() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("PersonalBank Backup (*.json)", "json"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                int count = ctx.extras.importBackupFromFile(fc.getSelectedFile().toPath());
                ctx.notifyDataChanged();
                JOptionPane.showMessageDialog(this, I18n.tf("backup.imported_msg", count));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void chooseAvatarPhoto() {
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG)", "png", "jpg", "jpeg"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                BankingTheme.saveLocalAvatar(ctx.dataDir, fc.getSelectedFile());
                refreshAvatar();
                if (onAvatarChanged != null) onAvatarChanged.run();
                JOptionPane.showMessageDialog(this, I18n.t("set.photo_saved"));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void saveProfileIdentity() {
        try {
            String rawBirth = tfBirthDate.getText().trim();
            if (!rawBirth.isEmpty()) LocalDate.parse(rawBirth);
            int parsedAge = 0;
            if (!tfAge.getText().trim().isEmpty()) {
                parsedAge = Integer.parseInt(tfAge.getText().trim());
            }
            ctx.ledger.updateProfileIdentity(tfAlias.getText(), tfFullName.getText(), rawBirth, parsedAge);
            ctx.notifyDataChanged();
            JOptionPane.showMessageDialog(this, I18n.t("set.profile_saved"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, I18n.t("set.birth_invalid"), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void configureDesktopPin() {
        JPasswordField p1 = new JPasswordField(10);
        JPasswordField p2 = new JPasswordField(10);
        int res = JOptionPane.showConfirmDialog(
                this,
                new Object[]{I18n.t("sec.new_pin"), p1, I18n.t("sec.confirm_pin"), p2},
                I18n.t("sec.set_pin"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (res != JOptionPane.OK_OPTION) return;
        String s1 = new String(p1.getPassword()).trim();
        String s2 = new String(p2.getPassword()).trim();
        if (s1.length() < 4 || s1.length() > 8) {
            JOptionPane.showMessageDialog(this, I18n.t("sec.pin_len"), I18n.t("app.error"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!s1.equals(s2)) {
            JOptionPane.showMessageDialog(this, I18n.t("sec.pin_mismatch"), I18n.t("app.error"), JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            ctx.setDesktopPin(s1);
            refresh();
            JOptionPane.showMessageDialog(this, I18n.t("sec.pin_enabled_msg"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void removeDesktopPin() {
        if (!ctx.hasDesktopPin()) return;
        JPasswordField pf = new JPasswordField(10);
        int res = JOptionPane.showConfirmDialog(
                this,
                new Object[]{I18n.t("sec.pc_prompt"), pf},
                I18n.t("sec.remove_pin"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE
        );
        if (res != JOptionPane.OK_OPTION) return;
        if (!ctx.verifyDesktopPin(new String(pf.getPassword()))) {
            JOptionPane.showMessageDialog(this, I18n.t("sec.pin_wrong"), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
            return;
        }
        try {
            ctx.setDesktopPin("");
            refresh();
            JOptionPane.showMessageDialog(this, I18n.t("sec.pin_disabled_msg"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), I18n.t("app.error"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshAvatar() {
        avatarHolder.removeAll();
        Profile p = ctx.ledger.getProfile();
        BufferedImage img = BankingTheme.loadLocalAvatar(ctx.dataDir);
        avatarHolder.add(BankingTheme.avatarComponent(img, p != null ? p.name() : "P", 72), BorderLayout.CENTER);
        avatarHolder.revalidate();
        avatarHolder.repaint();
    }

    public void refresh() {
        Profile p = ctx.ledger.getProfile();
        if (p != null) {
            lblProfileHeader.setText(p.displayName());
            StringBuilder meta = new StringBuilder();
            if (p.age() > 0) meta.append(I18n.tf("set.age_years", p.age()));
            if (p.birthDate() != null && !p.birthDate().isBlank()) {
                if (!meta.isEmpty()) meta.append(" · ");
                meta.append(p.birthDate());
            }
            if (meta.isEmpty()) meta.append(I18n.t("set.profile_meta_empty"));
            lblProfileMeta.setText(meta.toString());

            tfAlias.setText(p.name());
            tfFullName.setText(p.fullName() != null ? p.fullName() : "");
            tfBirthDate.setText(p.birthDate() != null ? p.birthDate() : "");
            tfAge.setText(p.age() > 0 ? String.valueOf(p.age()) : "");
        }
        refreshAvatar();

        boolean hasPin = ctx.hasDesktopPin();
        lblPinStatus.setText(hasPin ? I18n.t("sec.status_on") : I18n.t("sec.status_off"));
        lblPinStatus.setBackground(hasPin ? BankingTheme.EMERALD_SOFT : BankingTheme.CARD_ALT);
        lblPinStatus.setForeground(hasPin ? BankingTheme.EMERALD : BankingTheme.MUTED);
    }
}
