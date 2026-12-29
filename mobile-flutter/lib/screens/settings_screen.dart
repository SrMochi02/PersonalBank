import 'dart:io';
import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';
import '../core/app_theme.dart';
import '../core/i18n.dart';
import '../core/models.dart';
import '../services/boveda_services.dart';
import '../services/reminder_service.dart';
import '../services/security_service.dart';
import 'trash_backup_screens.dart';

/// Menú principal de Ajustes limpio y organizado en sub-pantallas dedicadas:
/// - Mi Perfil (foto local, nombre completo, edad, nacimiento)
/// - Apariencia e Idioma
/// - Seguridad y Privacidad (Biometría/PIN del celular, PIN propio, sesión de 15 min)
/// - Recordatorios de Gastos
/// - Perfiles en este Celular
/// - Ciclo y Salario Base
/// - Copia de Seguridad y Papelera
/// - Sincronización en Wi-Fi (LAN)
class SettingsView extends StatefulWidget {
  final BovedaRepository repo;
  final Map<String, Object?>? profile;
  final int pendingSync;
  final Future<void> Function() onReload;
  final Future<void> Function(UserProfileSlot target) onRequestSwitchProfile;
  final VoidCallback onOpenProfileManager;
  final VoidCallback onOpenCreateProfile;
  final VoidCallback onOpenSalarySheet;
  final VoidCallback onIgnoreNextResume;
  final void Function(String msg, {bool error}) onToast;

  const SettingsView({
    super.key,
    required this.repo,
    required this.profile,
    required this.pendingSync,
    required this.onReload,
    required this.onRequestSwitchProfile,
    required this.onOpenProfileManager,
    required this.onOpenCreateProfile,
    required this.onOpenSalarySheet,
    required this.onIgnoreNextResume,
    required this.onToast,
  });

  @override
  State<SettingsView> createState() => _SettingsViewState();
}

class _SettingsViewState extends State<SettingsView> {
  ProfileLockConfig _lockCfg = const ProfileLockConfig();
  ReminderConfig _remCfg = const ReminderConfig();

  @override
  void initState() {
    super.initState();
    _loadBadges();
  }

  Future<void> _loadBadges() async {
    final lock = await SecurityService.getConfig(widget.repo.activeProfileSlotId);
    final rem = await ReminderService.getConfig();
    if (!mounted) return;
    setState(() {
      _lockCfg = lock;
      _remCfg = rem;
    });
  }

  Widget _groupCard(IosPalette pal, List<Widget> children) {
    return Material(
      color: pal.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(color: pal.border, width: 0.7),
      ),
      clipBehavior: Clip.antiAlias,
      child: Column(children: children),
    );
  }

  Widget _badge(IconData icon, Color fg, Color bg) => Container(
        width: 34,
        height: 34,
        decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(9)),
        child: Icon(icon, color: fg, size: 18),
      );

  Widget _navRow(
    IosPalette pal, {
    required IconData icon,
    required Color fg,
    required Color bg,
    required String title,
    required String subtitle,
    String? trailingText,
    Color? trailingColor,
    required VoidCallback onTap,
    Key? tileKey,
  }) {
    return ListTile(
      key: tileKey,
      onTap: onTap,
      leading: _badge(icon, fg, bg),
      title: Text(title, style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5, color: pal.ink)),
      subtitle: Text(subtitle, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(fontSize: 12, color: pal.muted)),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (trailingText != null && trailingText.isNotEmpty) ...[
            Text(trailingText, style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: trailingColor ?? pal.muted)),
            const SizedBox(width: 6),
          ],
          Icon(CupertinoIcons.chevron_right, size: 16, color: pal.subtle),
        ],
      ),
    );
  }

  Future<void> _push(Widget page) async {
    await Navigator.push(context, CupertinoPageRoute(builder: (_) => page));
    await _loadBadges();
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    final slot = widget.repo.activeProfileSlot;
    final prof = widget.profile;
    final alias = ((prof?['name'] as String?) ?? '').isNotEmpty ? (prof!['name'] as String) : slot.label;
    final fullName = (prof?['full_name'] as String?) ?? '';
    final birthDate = (prof?['birth_date'] as String?) ?? '';
    final age = ((prof?['age'] as num?) ?? 0).toInt();
    final hasAvatar = slot.avatarPath.isNotEmpty && File(slot.avatarPath).existsSync();
    final ini = alias.trim().isNotEmpty ? alias.trim().substring(0, 1).toUpperCase() : 'P';

    final metaParts = <String>[];
    if (age > 0) metaParts.add(S.tf('set.age_years', [age]));
    if (birthDate.isNotEmpty) metaParts.add(birthDate);

    final themeText = AppTheme.modeKey == 'dark'
        ? S.t('set.theme_dark')
        : (AppTheme.modeKey == 'light' ? S.t('set.theme_light') : S.t('set.theme_system'));

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 12, 16, 32),
      children: [
        // Tarjeta superior de Perfil (toca para entrar a Mi Perfil)
        _groupCard(pal, [
          ListTile(
            key: const Key('settings_profile_row'),
            contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
            onTap: () => _push(_ProfileSubScreen(
              repo: widget.repo,
              profile: widget.profile,
              onReload: widget.onReload,
              onIgnoreNextResume: widget.onIgnoreNextResume,
              onToast: widget.onToast,
            )),
            leading: CircleAvatar(
              radius: 28,
              backgroundColor: Color(slot.colorHex),
              backgroundImage: hasAvatar ? FileImage(File(slot.avatarPath)) : null,
              child: hasAvatar ? null : Text(ini, style: const TextStyle(color: Colors.white, fontSize: 22, fontWeight: FontWeight.w700)),
            ),
            title: Text(
              fullName.isNotEmpty ? fullName : alias,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(fontSize: 17.5, fontWeight: FontWeight.w700, color: pal.ink, letterSpacing: -0.3),
            ),
            subtitle: Text(
              metaParts.isNotEmpty ? metaParts.join(' · ') : S.t('set.edit_profile_sub'),
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(fontSize: 12.5, color: pal.muted),
            ),
            trailing: Icon(CupertinoIcons.chevron_right, size: 18, color: pal.subtle),
          ),
        ]),
        const SizedBox(height: 16),

        // Grupo 1: Apariencia, Seguridad y Recordatorios
        _groupCard(pal, [
          _navRow(
            pal,
            tileKey: const Key('settings_appearance_row'),
            icon: pal.isDark ? CupertinoIcons.moon_stars_fill : CupertinoIcons.sun_max_fill,
            fg: pal.indigo,
            bg: pal.indigoSoft,
            title: S.t('set.sec_appearance'),
            subtitle: S.t('set.row_appearance_sub'),
            trailingText: '$themeText · ${S.lang.toUpperCase()}',
            onTap: () => _push(_AppearanceSubScreen(onReload: widget.onReload)),
          ),
          const Divider(indent: 62, height: 1),
          _navRow(
            pal,
            tileKey: const Key('settings_security_row'),
            icon: _lockCfg.isProtected ? CupertinoIcons.lock_shield_fill : CupertinoIcons.lock_open_fill,
            fg: _lockCfg.isProtected ? pal.green : pal.blue,
            bg: _lockCfg.isProtected ? pal.greenSoft : pal.blueSoft,
            title: S.t('set.sec_security'),
            subtitle: S.t('set.row_security_sub'),
            trailingText: _lockCfg.isProtected ? S.t('sec.protected_badge') : null,
            trailingColor: pal.green,
            onTap: () => _push(_SecuritySubScreen(
              repo: widget.repo,
              onIgnoreNextResume: widget.onIgnoreNextResume,
              onToast: widget.onToast,
            )),
          ),
          const Divider(indent: 62, height: 1),
          _navRow(
            pal,
            tileKey: const Key('settings_reminders_row'),
            icon: CupertinoIcons.bell_fill,
            fg: pal.amber,
            bg: pal.amberSoft,
            title: S.t('set.sec_reminders'),
            subtitle: S.t('set.row_reminders_sub'),
            trailingText: _remCfg.enabled ? '${_remCfg.intervalHours}h' : null,
            trailingColor: pal.amber,
            onTap: () => _push(_RemindersSubScreen(repo: widget.repo, onToast: widget.onToast)),
          ),
        ]),
        const SizedBox(height: 16),

        // Grupo 2: Perfiles y Salario
        _groupCard(pal, [
          _navRow(
            pal,
            icon: CupertinoIcons.person_2_fill,
            fg: pal.indigo,
            bg: pal.indigoSoft,
            title: S.t('sync.profiles_title'),
            subtitle: S.t('set.row_profiles_sub'),
            trailingText: '${widget.repo.profileSlots.length}',
            onTap: () => _push(_ProfilesSubScreen(
              repo: widget.repo,
              onRequestSwitchProfile: (target) async {
                Navigator.pop(context);
                await widget.onRequestSwitchProfile(target);
              },
              onOpenCreateProfile: widget.onOpenCreateProfile,
              onOpenProfileManager: widget.onOpenProfileManager,
            )),
          ),
          const Divider(indent: 62, height: 1),
          _navRow(
            pal,
            icon: CupertinoIcons.calendar_today,
            fg: pal.green,
            bg: pal.greenSoft,
            title: S.t('sync.salary_title'),
            subtitle: S.cycleLabel((prof?['cycle_type'] as String?) ?? 'mensual'),
            onTap: widget.onOpenSalarySheet,
          ),
        ]),
        const SizedBox(height: 16),

        // Grupo 3: Backup, Papelera y Sync LAN
        _groupCard(pal, [
          _navRow(
            pal,
            tileKey: const Key('settings_backup_row'),
            icon: CupertinoIcons.tray_full_fill,
            fg: pal.amber,
            bg: pal.amberSoft,
            title: S.t('backup.title'),
            subtitle: S.t('backup.sub'),
            onTap: () => _push(BackupAndTrashScreen(
              repo: widget.repo,
              onReload: widget.onReload,
              onIgnoreNextResume: widget.onIgnoreNextResume,
              onToast: widget.onToast,
            )),
          ),
          const Divider(indent: 62, height: 1),
          _navRow(
            pal,
            tileKey: const Key('settings_lan_row'),
            icon: CupertinoIcons.wifi,
            fg: pal.blue,
            bg: pal.blueSoft,
            title: S.t('sync.lan_title'),
            subtitle: S.t('set.row_lan_sub'),
            trailingText: widget.pendingSync > 0 ? '${widget.pendingSync}' : null,
            trailingColor: pal.amber,
            onTap: () => _push(_LanSyncSubScreen(
              repo: widget.repo,
              pendingSync: widget.pendingSync,
              onReload: widget.onReload,
              onToast: widget.onToast,
            )),
          ),
        ]),
      ],
    );
  }
}

// ======================= SUB-PANTALLA 1: MI PERFIL =======================
class _ProfileSubScreen extends StatefulWidget {
  final BovedaRepository repo;
  final Map<String, Object?>? profile;
  final Future<void> Function() onReload;
  final VoidCallback onIgnoreNextResume;
  final void Function(String msg, {bool error}) onToast;

  const _ProfileSubScreen({
    required this.repo,
    required this.profile,
    required this.onReload,
    required this.onIgnoreNextResume,
    required this.onToast,
  });

  @override
  State<_ProfileSubScreen> createState() => _ProfileSubScreenState();
}

class _ProfileSubScreenState extends State<_ProfileSubScreen> {
  late final TextEditingController _alias;
  late final TextEditingController _full;
  late final TextEditingController _age;
  late String _birthDate;

  @override
  void initState() {
    super.initState();
    final prof = widget.profile;
    _alias = TextEditingController(text: (prof?['name'] as String?) ?? widget.repo.activeProfileSlot.label);
    _full = TextEditingController(text: (prof?['full_name'] as String?) ?? '');
    final a = ((prof?['age'] as num?) ?? 0).toInt();
    _age = TextEditingController(text: a > 0 ? '$a' : '');
    _birthDate = (prof?['birth_date'] as String?) ?? '';
  }

  @override
  void dispose() {
    _alias.dispose();
    _full.dispose();
    _age.dispose();
    super.dispose();
  }

  Future<void> _pickPhoto(ImageSource src) async {
    try {
      widget.onIgnoreNextResume();
      final picked = await ImagePicker().pickImage(source: src, maxWidth: 512, maxHeight: 512, imageQuality: 85);
      if (picked == null) return;
      final docs = await getApplicationDocumentsDirectory();
      final dir = Directory(p.join(docs.path, 'avatars'));
      if (!dir.existsSync()) dir.createSync(recursive: true);
      final dest = p.join(dir.path, 'avatar_${widget.repo.activeProfileSlotId}_${DateTime.now().millisecondsSinceEpoch}.jpg');
      await File(picked.path).copy(dest);
      await widget.repo.setActiveProfileAvatarPath(dest);
      await widget.onReload();
      if (mounted) setState(() {});
      widget.onToast(S.t('set.photo_saved'));
    } catch (e) {
      widget.onToast(e.toString(), error: true);
    }
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    final slot = widget.repo.activeProfileSlot;
    final hasAvatar = slot.avatarPath.isNotEmpty && File(slot.avatarPath).existsSync();
    final ini = _alias.text.trim().isNotEmpty ? _alias.text.trim().substring(0, 1).toUpperCase() : 'P';

    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('set.edit_profile'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 16, 16, 32),
        children: [
          Center(
            child: Column(
              children: [
                CircleAvatar(
                  radius: 46,
                  backgroundColor: Color(slot.colorHex),
                  backgroundImage: hasAvatar ? FileImage(File(slot.avatarPath)) : null,
                  child: hasAvatar ? null : Text(ini, style: const TextStyle(color: Colors.white, fontSize: 34, fontWeight: FontWeight.w700)),
                ),
                const SizedBox(height: 12),
                Wrap(
                  spacing: 8,
                  children: [
                    OutlinedButton.icon(
                      onPressed: () => _pickPhoto(ImageSource.gallery),
                      icon: const Icon(CupertinoIcons.photo, size: 16),
                      label: Text(S.t('set.photo_gallery')),
                    ),
                    OutlinedButton.icon(
                      onPressed: () => _pickPhoto(ImageSource.camera),
                      icon: const Icon(CupertinoIcons.camera, size: 16),
                      label: Text(S.t('set.photo_camera')),
                    ),
                    if (hasAvatar)
                      TextButton(
                        onPressed: () async {
                          await widget.repo.setActiveProfileAvatarPath('');
                          await widget.onReload();
                          if (mounted) setState(() {});
                        },
                        child: Text(S.t('set.photo_remove'), style: TextStyle(color: pal.red)),
                      ),
                  ],
                ),
              ],
            ),
          ),
          const SizedBox(height: 20),
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                children: [
                  TextField(controller: _alias, decoration: InputDecoration(labelText: S.t('set.alias'))),
                  const SizedBox(height: 12),
                  TextField(controller: _full, textCapitalization: TextCapitalization.words, decoration: InputDecoration(labelText: S.t('set.full_name'))),
                  const SizedBox(height: 12),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: () async {
                        final initD = DateTime.tryParse(_birthDate) ?? DateTime(1998, 1, 1);
                        final picked = await showDatePicker(context: context, initialDate: initD, firstDate: DateTime(1920), lastDate: DateTime.now());
                        if (picked != null) {
                          final now = DateTime.now();
                          var calc = now.year - picked.year;
                          if (now.month < picked.month || (now.month == picked.month && now.day < picked.day)) calc--;
                          setState(() {
                            _birthDate = '${picked.year}-${picked.month.toString().padLeft(2, "0")}-${picked.day.toString().padLeft(2, "0")}';
                            if (calc >= 0 && calc < 130) _age.text = '$calc';
                          });
                        }
                      },
                      icon: const Icon(CupertinoIcons.calendar, size: 17),
                      label: Text(_birthDate.isEmpty ? S.t('set.birth_pick') : '${S.t('set.birth_date')}: $_birthDate'),
                    ),
                  ),
                  const SizedBox(height: 12),
                  TextField(controller: _age, keyboardType: TextInputType.number, decoration: InputDecoration(labelText: S.t('set.age'))),
                  const SizedBox(height: 18),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton(
                      onPressed: () async {
                        await widget.repo.updateProfileIdentity(
                          name: _alias.text,
                          fullName: _full.text,
                          birthDate: _birthDate,
                          age: int.tryParse(_age.text.trim()) ?? 0,
                        );
                        await widget.onReload();
                        widget.onToast(S.t('set.profile_saved'));
                        if (mounted) Navigator.pop(context);
                      },
                      child: Text(S.t('sheet.save_changes')),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ======================= SUB-PANTALLA 2: APARIENCIA E IDIOMA =======================
class _AppearanceSubScreen extends StatelessWidget {
  final Future<void> Function() onReload;
  const _AppearanceSubScreen({required this.onReload});

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('set.sec_appearance'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
        children: [
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(S.t('set.theme_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5, color: pal.ink)),
                  const SizedBox(height: 2),
                  Text(S.t('set.theme_sub'), style: TextStyle(color: pal.muted, fontSize: 12.5)),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: CupertinoSlidingSegmentedControl<String>(
                      key: const Key('theme_switcher'),
                      groupValue: AppTheme.modeKey,
                      backgroundColor: pal.segBg,
                      thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                      children: {
                        'light': Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(S.t('set.theme_light'), style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink))),
                        'dark': Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(S.t('set.theme_dark'), style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink))),
                        'system': Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text(S.t('set.theme_system'), style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink))),
                      },
                      onValueChanged: (v) async {
                        if (v != null) await AppTheme.setMode(v);
                      },
                    ),
                  ),
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(S.t('sync.lang_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5, color: pal.ink)),
                  const SizedBox(height: 2),
                  Text(S.t('sync.lang_sub'), style: TextStyle(color: pal.muted, fontSize: 12.5)),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: CupertinoSlidingSegmentedControl<String>(
                      key: const Key('lang_switcher'),
                      groupValue: S.lang,
                      backgroundColor: pal.segBg,
                      thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                      children: {
                        'es': Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text('Español', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink))),
                        'en': Padding(padding: const EdgeInsets.symmetric(vertical: 8), child: Text('English', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink))),
                      },
                      onValueChanged: (v) async {
                        if (v == null) return;
                        await S.setLang(v);
                        await onReload();
                      },
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ======================= SUB-PANTALLA 3: SEGURIDAD Y SESIÓN 15 MIN =======================
class _SecuritySubScreen extends StatefulWidget {
  final BovedaRepository repo;
  final VoidCallback onIgnoreNextResume;
  final void Function(String msg, {bool error}) onToast;

  const _SecuritySubScreen({
    required this.repo,
    required this.onIgnoreNextResume,
    required this.onToast,
  });

  @override
  State<_SecuritySubScreen> createState() => _SecuritySubScreenState();
}

class _SecuritySubScreenState extends State<_SecuritySubScreen> {
  ProfileLockConfig _cfg = const ProfileLockConfig();
  bool _devAvail = false;
  int _timeoutMin = 15;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final c = await SecurityService.getConfig(widget.repo.activeProfileSlotId);
    final d = await SecurityService.isDeviceAuthAvailable();
    final t = await SecurityService.getSessionTimeoutMinutes();
    if (!mounted) return;
    setState(() {
      _cfg = c;
      _devAvail = d;
      _timeoutMin = t;
    });
  }

  Future<void> _showPinSheet() async {
    final p1 = TextEditingController();
    final p2 = TextEditingController();
    final slot = widget.repo.activeProfileSlot;
    final pal = IosPalette.of(context);
    await showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: pal.card,
      shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(24))),
      builder: (ctx) => Padding(
        padding: EdgeInsets.only(left: 20, right: 20, top: 20, bottom: MediaQuery.of(ctx).viewInsets.bottom + 24),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('sec.new_pin_title'), style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: pal.ink)),
            Text(S.tf('sec.new_pin_sub', [slot.label]), style: TextStyle(fontSize: 12.5, color: pal.muted)),
            const SizedBox(height: 14),
            TextField(controller: p1, autofocus: true, obscureText: true, maxLength: 6, keyboardType: TextInputType.number, decoration: InputDecoration(labelText: S.t('sec.pin_field'))),
            const SizedBox(height: 8),
            TextField(controller: p2, obscureText: true, maxLength: 6, keyboardType: TextInputType.number, decoration: InputDecoration(labelText: S.t('sec.pin_confirm'))),
            const SizedBox(height: 14),
            Row(
              children: [
                if (_cfg.hasCustomPin) ...[
                  OutlinedButton(
                    style: OutlinedButton.styleFrom(foregroundColor: pal.red),
                    onPressed: () async {
                      await SecurityService.removeCustomPin(slot.id);
                      if (ctx.mounted) Navigator.pop(ctx);
                      await _load();
                      widget.onToast(S.t('sec.pin_removed'));
                    },
                    child: Text(S.t('goals.sheet.btn_del')),
                  ),
                  const SizedBox(width: 10),
                ],
                Expanded(
                  child: FilledButton(
                    onPressed: () async {
                      final a = p1.text.trim(), b = p2.text.trim();
                      if (!RegExp(r'^\d{4,6}$').hasMatch(a)) { widget.onToast(S.t('sec.pin_len'), error: true); return; }
                      if (a != b) { widget.onToast(S.t('sec.pin_mismatch'), error: true); return; }
                      await SecurityService.setCustomPin(slot.id, a);
                      if (ctx.mounted) Navigator.pop(ctx);
                      await _load();
                      widget.onToast(S.t('sec.pin_saved'));
                    },
                    child: Text(S.t('salary.save')),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    final slot = widget.repo.activeProfileSlot;
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('set.sec_security'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
        children: [
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                children: [
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    title: Text(S.t('sec.device_auth'), style: TextStyle(fontWeight: FontWeight.w600, color: pal.ink)),
                    subtitle: Text(S.t('sec.device_auth_sub'), style: TextStyle(fontSize: 12, color: pal.muted)),
                    trailing: CupertinoSwitch(
                      activeTrackColor: pal.green,
                      value: _cfg.useDeviceAuth,
                      onChanged: (v) async {
                        if (v) {
                          if (!_devAvail) { widget.onToast(S.t('sec.device_unavail'), error: true); return; }
                          widget.onIgnoreNextResume();
                          final ok = await SecurityService.authenticateWithDevice(S.tf('sec.unlock_reason', [slot.label]));
                          if (!ok) return;
                        }
                        await SecurityService.setUseDeviceAuth(slot.id, v);
                        await _load();
                      },
                    ),
                  ),
                  const Divider(),
                  ListTile(
                    contentPadding: EdgeInsets.zero,
                    onTap: _showPinSheet,
                    title: Text(S.t('sec.custom_pin'), style: TextStyle(fontWeight: FontWeight.w600, color: pal.ink)),
                    subtitle: Text(_cfg.hasCustomPin ? S.t('sec.custom_pin_set') : S.t('sec.custom_pin_off'),
                        style: TextStyle(fontSize: 12, color: _cfg.hasCustomPin ? pal.green : pal.muted)),
                    trailing: Icon(CupertinoIcons.chevron_right, size: 16, color: pal.subtle),
                  ),
                  if (_cfg.isProtected) ...[
                    const SizedBox(height: 10),
                    SizedBox(
                      width: double.infinity,
                      child: OutlinedButton(
                        style: OutlinedButton.styleFrom(foregroundColor: pal.red),
                        onPressed: () async {
                          await SecurityService.disableAllLock(slot.id);
                          await _load();
                          widget.onToast(S.t('sec.disabled_toast'));
                        },
                        child: Text(S.t('sec.disable_all')),
                      ),
                    ),
                  ],
                ],
              ),
            ),
          ),
          const SizedBox(height: 16),
          // Tiempo de gracia de sesión abierta (15 min por defecto)
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(S.t('sec.timeout_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                  const SizedBox(height: 2),
                  Text(S.t('sec.timeout_sub'), style: TextStyle(fontSize: 12, color: pal.muted)),
                  const SizedBox(height: 12),
                  SizedBox(
                    width: double.infinity,
                    child: CupertinoSlidingSegmentedControl<int>(
                      groupValue: _timeoutMin,
                      backgroundColor: pal.segBg,
                      thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                      children: {
                        0: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('sec.timeout_0'), style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: pal.ink))),
                        5: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('sec.timeout_5'), style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: pal.ink))),
                        15: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('sec.timeout_15'), style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: pal.ink))),
                        30: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('sec.timeout_30'), style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: pal.ink))),
                      },
                      onValueChanged: (v) async {
                        if (v == null) return;
                        await SecurityService.setSessionTimeoutMinutes(v);
                        setState(() => _timeoutMin = v);
                      },
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ======================= SUB-PANTALLA 4: RECORDATORIOS =======================
class _RemindersSubScreen extends StatefulWidget {
  final BovedaRepository repo;
  final void Function(String msg, {bool error}) onToast;
  const _RemindersSubScreen({required this.repo, required this.onToast});

  @override
  State<_RemindersSubScreen> createState() => _RemindersSubScreenState();
}

class _RemindersSubScreenState extends State<_RemindersSubScreen> {
  ReminderConfig _cfg = const ReminderConfig();

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final c = await ReminderService.getConfig();
    if (mounted) setState(() => _cfg = c);
  }

  Future<void> _update(bool enabled, int hours) async {
    final sum = await widget.repo.getTodayExpensesSummary();
    await ReminderService.saveAndSchedule(
      enabled: enabled,
      intervalHours: hours,
      todayCount: sum['count'] ?? 0,
      todayTotalCents: sum['total_cents'] ?? 0,
    );
    await _load();
    widget.onToast(enabled ? S.tf('notif.saved', [hours]) : S.t('notif.off_toast'));
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('set.sec_reminders'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
        children: [
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(S.t('notif.enable'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                            Text(S.t('notif.enable_sub'), style: TextStyle(color: pal.muted, fontSize: 12)),
                          ],
                        ),
                      ),
                      CupertinoSwitch(
                        activeTrackColor: pal.green,
                        value: _cfg.enabled,
                        onChanged: (v) => _update(v, _cfg.intervalHours),
                      ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  Text(S.t('notif.freq_label'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.muted)),
                  const SizedBox(height: 8),
                  SizedBox(
                    width: double.infinity,
                    child: CupertinoSlidingSegmentedControl<int>(
                      groupValue: _cfg.intervalHours,
                      backgroundColor: pal.segBg,
                      thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                      children: {
                        4: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.every_4h'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                        6: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.every_6h'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                        8: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.every_8h'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                        24: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.daily'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                      },
                      onValueChanged: (v) { if (v != null) _update(true, v); },
                    ),
                  ),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: () async {
                        final s = await widget.repo.getTodayExpensesSummary();
                        await ReminderService.sendTestNow(todayCount: s['count'] ?? 0, todayTotalCents: s['total_cents'] ?? 0);
                        widget.onToast(S.t('notif.test_sent'));
                      },
                      icon: const Icon(CupertinoIcons.bell_circle, size: 17),
                      label: Text(S.t('notif.test_btn')),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}

// ======================= SUB-PANTALLA 5: PERFILES =======================
class _ProfilesSubScreen extends StatelessWidget {
  final BovedaRepository repo;
  final Future<void> Function(UserProfileSlot target) onRequestSwitchProfile;
  final VoidCallback onOpenCreateProfile;
  final VoidCallback onOpenProfileManager;

  const _ProfilesSubScreen({
    required this.repo,
    required this.onRequestSwitchProfile,
    required this.onOpenCreateProfile,
    required this.onOpenProfileManager,
  });

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('sync.profiles_title'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
        children: [
          ...repo.profileSlots.map((s) {
            final active = s.id == repo.activeProfileSlotId;
            final sIni = s.label.trim().isNotEmpty ? s.label.trim().substring(0, 1).toUpperCase() : 'P';
            final sHasImg = s.avatarPath.isNotEmpty && File(s.avatarPath).existsSync();
            return Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: Material(
                color: active ? pal.blueSoft : pal.card,
                shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(16), side: BorderSide(color: pal.border, width: 0.7)),
                clipBehavior: Clip.antiAlias,
                child: ListTile(
                  onTap: active ? null : () => onRequestSwitchProfile(s),
                  leading: CircleAvatar(
                    radius: 19,
                    backgroundColor: Color(s.colorHex),
                    backgroundImage: sHasImg ? FileImage(File(s.avatarPath)) : null,
                    child: sHasImg ? null : Text(sIni, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700)),
                  ),
                  title: Text(s.label, style: TextStyle(fontWeight: FontWeight.w700, color: pal.ink)),
                  subtitle: Text(active ? S.t('sync.active_now') : S.t('sync.tap_switch'), style: TextStyle(fontSize: 12, color: active ? pal.blue : pal.muted)),
                  trailing: active ? Icon(CupertinoIcons.checkmark_circle_fill, color: pal.blue) : Icon(CupertinoIcons.chevron_right, size: 16, color: pal.subtle),
                ),
              ),
            );
          }),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: FilledButton.icon(
                  onPressed: () {
                    Navigator.pop(context);
                    onOpenCreateProfile();
                  },
                  icon: const Icon(CupertinoIcons.person_add_solid, size: 17),
                  label: Text(S.t('sync.add_profile')),
                ),
              ),
              const SizedBox(width: 8),
              OutlinedButton(
                onPressed: () {
                  Navigator.pop(context);
                  onOpenProfileManager();
                },
                child: Text(S.t('sync.manage')),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

// ======================= SUB-PANTALLA 6: SYNC LAN =======================
class _LanSyncSubScreen extends StatefulWidget {
  final BovedaRepository repo;
  final int pendingSync;
  final Future<void> Function() onReload;
  final void Function(String msg, {bool error}) onToast;

  const _LanSyncSubScreen({
    required this.repo,
    required this.pendingSync,
    required this.onReload,
    required this.onToast,
  });

  @override
  State<_LanSyncSubScreen> createState() => _LanSyncSubScreenState();
}

class _LanSyncSubScreenState extends State<_LanSyncSubScreen> {
  late final TextEditingController _urlCtrl;
  late final TextEditingController _pinCtrl;

  @override
  void initState() {
    super.initState();
    _urlCtrl = TextEditingController(text: widget.repo.peerUrl);
    _pinCtrl = TextEditingController(text: widget.repo.pairingToken);
  }

  @override
  void dispose() {
    _urlCtrl.dispose();
    _pinCtrl.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final pal = IosPalette.of(context);
    return Scaffold(
      backgroundColor: pal.bg,
      appBar: AppBar(title: Text(S.t('sync.lan_title'))),
      body: ListView(
        padding: const EdgeInsets.fromLTRB(16, 14, 16, 32),
        children: [
          Material(
            color: pal.card,
            shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(18), side: BorderSide(color: pal.border, width: 0.7)),
            child: Padding(
              padding: const EdgeInsets.all(16),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    widget.pendingSync > 0 ? S.tf('sync.lan_pending', [widget.pendingSync]) : S.t('sync.lan_synced'),
                    style: TextStyle(color: pal.muted, fontSize: 13),
                  ),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: () async {
                        final found = await widget.repo.discoverPcOnLan();
                        if (found != null) {
                          _urlCtrl.text = found['lan_url'] ?? '';
                          await widget.repo.saveLanConfig(_urlCtrl.text, _pinCtrl.text);
                          widget.onToast(S.tf('sync.found_pc', [found['device_name'] ?? '']));
                        } else {
                          widget.onToast(S.t('sync.not_found'), error: true);
                        }
                      },
                      icon: const Icon(CupertinoIcons.radiowaves_right, size: 18),
                      label: Text(S.t('sync.discover')),
                    ),
                  ),
                  const SizedBox(height: 12),
                  TextField(controller: _urlCtrl, decoration: InputDecoration(labelText: S.t('sync.url_label'), hintText: 'http://192.168.1.X:8787')),
                  const SizedBox(height: 10),
                  TextField(controller: _pinCtrl, keyboardType: TextInputType.number, decoration: InputDecoration(labelText: S.t('sync.pin_label'))),
                  const SizedBox(height: 16),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      onPressed: () async {
                        try {
                          await widget.repo.saveLanConfig(_urlCtrl.text, _pinCtrl.text);
                          final res = await widget.repo.syncWithPcLan();
                          await widget.onReload();
                          if (mounted) setState(() {});
                          widget.onToast(S.tf('sync.done', [res['pushed'] ?? 0, res['received'] ?? 0]));
                        } catch (e) {
                          widget.onToast(e.toString(), error: true);
                        }
                      },
                      icon: const Icon(CupertinoIcons.arrow_2_circlepath, size: 18),
                      label: Text(S.t('sync.sync_now')),
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    S.tf('sync.last_sync', [widget.repo.lastSyncAt.isEmpty ? S.t('sync.never') : widget.repo.lastSyncAt.replaceAll('T', ' ').replaceAll('Z', '')]),
                    style: TextStyle(color: pal.subtle, fontSize: 11.5),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
