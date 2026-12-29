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

/// Pantalla dedicada y organizada de Ajustes estilo Apple iOS Settings:
/// 1. Mi Perfil (foto local, nombre completo, edad, fecha de nacimiento)
/// 2. Apariencia (Modo Claro / Oscuro OLED / Auto) e Idioma (ES / EN)
/// 3. Seguridad y Privacidad por perfil (Biometría / PIN del celular + PIN propio)
/// 4. Recordatorios de gastos en Android (cada 4h / 6h / 8h / diario + prueba)
/// 5. Perfiles en este celular
/// 6. Ciclo y Salario Base
/// 7. Sincronización en Wi-Fi (LAN)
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
  late final TextEditingController _urlCtrl;
  late final TextEditingController _pinCtrl;
  ProfileLockConfig _lockCfg = const ProfileLockConfig();
  bool _deviceAuthAvailable = false;
  ReminderConfig _remCfg = const ReminderConfig();
  final Map<String, bool> _slotLocked = {};

  @override
  void initState() {
    super.initState();
    _urlCtrl = TextEditingController(text: widget.repo.peerUrl);
    _pinCtrl = TextEditingController(text: widget.repo.pairingToken);
    _loadPrefsState();
  }

  @override
  void didUpdateWidget(covariant SettingsView oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.repo.activeProfileSlotId != widget.repo.activeProfileSlotId) {
      _urlCtrl.text = widget.repo.peerUrl;
      _pinCtrl.text = widget.repo.pairingToken;
      _loadPrefsState();
    }
  }

  @override
  void dispose() {
    _urlCtrl.dispose();
    _pinCtrl.dispose();
    super.dispose();
  }

  Future<void> _loadPrefsState() async {
    final activeId = widget.repo.activeProfileSlotId;
    final lock = await SecurityService.getConfig(activeId);
    final devAvail = await SecurityService.isDeviceAuthAvailable();
    final rem = await ReminderService.getConfig();
    final locks = <String, bool>{};
    for (final s in widget.repo.profileSlots) {
      locks[s.id] = (await SecurityService.getConfig(s.id)).isProtected;
    }
    if (!mounted) return;
    setState(() {
      _lockCfg = lock;
      _deviceAuthAvailable = devAvail;
      _remCfg = rem;
      _slotLocked
        ..clear()
        ..addAll(locks);
    });
  }

  Widget _card(IosPalette pal, {required Widget child, EdgeInsetsGeometry padding = const EdgeInsets.all(16)}) {
    return Material(
      color: pal.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(color: pal.border, width: 0.7),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(padding: padding, child: child),
    );
  }

  Widget _iconBadge(IconData icon, Color fg, Color bg, {double size = 36}) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(10)),
      child: Icon(icon, color: fg, size: size * 0.54),
    );
  }

  Widget _secHeader(IosPalette pal, String text) => Padding(
        padding: const EdgeInsets.only(left: 6, bottom: 8),
        child: Text(
          text,
          style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, letterSpacing: 0.55, color: pal.subtle),
        ),
      );

  Future<void> _showSheet(Widget child) async {
    final pal = IosPalette.of(context);
    await showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: pal.card,
      shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(24))),
      builder: (ctx) => Padding(
        padding: EdgeInsets.only(
          left: 20,
          right: 20,
          top: 12,
          bottom: MediaQuery.of(ctx).viewInsets.bottom + 24,
        ),
        child: SingleChildScrollView(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Container(
                width: 38,
                height: 4.5,
                margin: const EdgeInsets.only(bottom: 16),
                decoration: BoxDecoration(color: pal.subtle.withValues(alpha: 0.4), borderRadius: BorderRadius.circular(4)),
              ),
              child,
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _pickPhoto(ImageSource source) async {
    try {
      widget.onIgnoreNextResume();
      final picker = ImagePicker();
      final picked = await picker.pickImage(source: source, maxWidth: 512, maxHeight: 512, imageQuality: 85);
      if (picked == null) return;
      final docsDir = await getApplicationDocumentsDirectory();
      final avatarDir = Directory(p.join(docsDir.path, 'avatars'));
      if (!avatarDir.existsSync()) avatarDir.createSync(recursive: true);
      final destPath = p.join(
        avatarDir.path,
        'avatar_${widget.repo.activeProfileSlotId}_${DateTime.now().millisecondsSinceEpoch}.jpg',
      );
      await File(picked.path).copy(destPath);

      final prev = widget.repo.activeProfileSlot.avatarPath;
      if (prev.isNotEmpty && prev != destPath) {
        try {
          final f = File(prev);
          if (f.existsSync()) f.deleteSync();
        } catch (_) {}
      }
      await widget.repo.setActiveProfileAvatarPath(destPath);
      await widget.onReload();
      widget.onToast(S.t('set.photo_saved'));
    } catch (e) {
      widget.onToast(e.toString(), error: true);
    }
  }

  Future<void> _showPhotoOptionsSheet() async {
    final pal = IosPalette.of(context);
    final hasAvatar = widget.repo.activeProfileSlot.avatarPath.isNotEmpty;
    await _showSheet(
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(S.t('set.photo_change'), style: TextStyle(fontSize: 19, fontWeight: FontWeight.w700, color: pal.ink)),
          const SizedBox(height: 12),
          ListTile(
            leading: _iconBadge(CupertinoIcons.photo_fill, pal.blue, pal.blueSoft),
            title: Text(S.t('set.photo_gallery'), style: TextStyle(fontWeight: FontWeight.w600, color: pal.ink)),
            onTap: () {
              Navigator.pop(context);
              _pickPhoto(ImageSource.gallery);
            },
          ),
          ListTile(
            leading: _iconBadge(CupertinoIcons.camera_fill, pal.indigo, pal.indigoSoft),
            title: Text(S.t('set.photo_camera'), style: TextStyle(fontWeight: FontWeight.w600, color: pal.ink)),
            onTap: () {
              Navigator.pop(context);
              _pickPhoto(ImageSource.camera);
            },
          ),
          if (hasAvatar)
            ListTile(
              leading: _iconBadge(CupertinoIcons.trash, pal.red, pal.redSoft),
              title: Text(S.t('set.photo_remove'), style: TextStyle(fontWeight: FontWeight.w600, color: pal.red)),
              onTap: () async {
                Navigator.pop(context);
                await widget.repo.setActiveProfileAvatarPath('');
                await widget.onReload();
              },
            ),
        ],
      ),
    );
  }

  Future<void> _showEditProfileSheet() async {
    final prof = widget.profile;
    final aliasCtrl = TextEditingController(text: (prof?['name'] as String?) ?? widget.repo.activeProfileSlot.label);
    final fullCtrl = TextEditingController(text: (prof?['full_name'] as String?) ?? '');
    final ageCtrl = TextEditingController(
      text: (((prof?['age'] as num?) ?? 0).toInt() > 0) ? '${((prof?['age'] as num?) ?? 0).toInt()}' : '',
    );
    var birthDate = (prof?['birth_date'] as String?) ?? '';

    await _showSheet(
      StatefulBuilder(
        builder: (ctx, setS) {
          final pal = IosPalette.of(ctx);
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(S.t('set.edit_profile'), style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: pal.ink)),
              Text(S.t('set.edit_profile_sub'), style: TextStyle(fontSize: 12.5, color: pal.muted)),
              const SizedBox(height: 14),
              TextField(controller: aliasCtrl, decoration: InputDecoration(labelText: S.t('set.alias'))),
              const SizedBox(height: 10),
              TextField(
                controller: fullCtrl,
                textCapitalization: TextCapitalization.words,
                decoration: InputDecoration(labelText: S.t('set.full_name')),
              ),
              const SizedBox(height: 10),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: () async {
                    final initD = DateTime.tryParse(birthDate) ?? DateTime(1998, 1, 1);
                    final picked = await showDatePicker(
                      context: ctx,
                      initialDate: initD,
                      firstDate: DateTime(1920),
                      lastDate: DateTime.now(),
                    );
                    if (picked != null) {
                      final now = DateTime.now();
                      var calc = now.year - picked.year;
                      if (now.month < picked.month || (now.month == picked.month && now.day < picked.day)) calc--;
                      setS(() {
                        birthDate = '${picked.year}-${picked.month.toString().padLeft(2, "0")}-${picked.day.toString().padLeft(2, "0")}';
                        if (calc >= 0 && calc < 130) ageCtrl.text = '$calc';
                      });
                    }
                  },
                  icon: const Icon(CupertinoIcons.calendar, size: 17),
                  label: Text(birthDate.isEmpty ? S.t('set.birth_pick') : '${S.t('set.birth_date')}: $birthDate'),
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: ageCtrl,
                keyboardType: TextInputType.number,
                decoration: InputDecoration(labelText: S.t('set.age')),
              ),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: FilledButton(
                  onPressed: () async {
                    final parsedAge = int.tryParse(ageCtrl.text.trim()) ?? 0;
                    await widget.repo.updateProfileIdentity(
                      name: aliasCtrl.text,
                      fullName: fullCtrl.text,
                      birthDate: birthDate,
                      age: parsedAge,
                    );
                    if (ctx.mounted) Navigator.pop(ctx);
                    await widget.onReload();
                    widget.onToast(S.t('set.profile_saved'));
                  },
                  child: Text(S.t('sheet.save_changes')),
                ),
              ),
            ],
          );
        },
      ),
    );
  }

  Future<void> _showSetPinSheet() async {
    final pin1 = TextEditingController();
    final pin2 = TextEditingController();
    final slot = widget.repo.activeProfileSlot;

    await _showSheet(
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(S.t('sec.new_pin_title'), style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: IosPalette.of(context).ink)),
          Text(S.tf('sec.new_pin_sub', [slot.label]), style: TextStyle(fontSize: 12.5, color: IosPalette.of(context).muted)),
          const SizedBox(height: 14),
          TextField(
            controller: pin1,
            autofocus: true,
            obscureText: true,
            maxLength: 6,
            keyboardType: TextInputType.number,
            decoration: InputDecoration(labelText: S.t('sec.pin_field')),
          ),
          const SizedBox(height: 8),
          TextField(
            controller: pin2,
            obscureText: true,
            maxLength: 6,
            keyboardType: TextInputType.number,
            decoration: InputDecoration(labelText: S.t('sec.pin_confirm')),
          ),
          const SizedBox(height: 14),
          Row(
            children: [
              if (_lockCfg.hasCustomPin) ...[
                OutlinedButton(
                  style: OutlinedButton.styleFrom(foregroundColor: IosPalette.of(context).red),
                  onPressed: () async {
                    await SecurityService.removeCustomPin(slot.id);
                    if (mounted) Navigator.pop(context);
                    await _loadPrefsState();
                    widget.onToast(S.t('sec.pin_removed'));
                  },
                  child: Text(S.t('goals.sheet.btn_del')),
                ),
                const SizedBox(width: 10),
              ],
              Expanded(
                child: FilledButton(
                  onPressed: () async {
                    final a = pin1.text.trim();
                    final b = pin2.text.trim();
                    if (!RegExp(r'^\d{4,6}$').hasMatch(a)) {
                      widget.onToast(S.t('sec.pin_len'), error: true);
                      return;
                    }
                    if (a != b) {
                      widget.onToast(S.t('sec.pin_mismatch'), error: true);
                      return;
                    }
                    await SecurityService.setCustomPin(slot.id, a);
                    if (mounted) Navigator.pop(context);
                    await _loadPrefsState();
                    widget.onToast(S.t('sec.pin_saved'));
                  },
                  child: Text(S.t('salary.save')),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Future<void> _toggleDeviceAuth(bool enabled) async {
    final slot = widget.repo.activeProfileSlot;
    if (enabled) {
      if (!_deviceAuthAvailable) {
        widget.onToast(S.t('sec.device_unavail'), error: true);
        return;
      }
      widget.onIgnoreNextResume();
      final verified = await SecurityService.authenticateWithDevice(S.tf('sec.unlock_reason', [slot.label]));
      if (!verified) return;
    }
    await SecurityService.setUseDeviceAuth(slot.id, enabled);
    await _loadPrefsState();
  }

  Future<void> _updateReminders({required bool enabled, required int hours}) async {
    final summary = await widget.repo.getTodayExpensesSummary();
    await ReminderService.saveAndSchedule(
      enabled: enabled,
      intervalHours: hours,
      todayCount: summary['count'] ?? 0,
      todayTotalCents: summary['total_cents'] ?? 0,
    );
    await _loadPrefsState();
    widget.onToast(enabled ? S.tf('notif.saved', [hours]) : S.t('notif.off_toast'));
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

    final curCycle = (prof?['cycle_type'] as String?) ?? 'mensual';
    final curMonthly = ((prof?['monthly_salary_cents'] as num?) ?? 0).toInt();
    final curQ1 = ((prof?['first_half_salary_cents'] as num?) ?? 0).toInt();
    final curQ2 = curMonthly > 0 ? (curMonthly - (curQ1 > 0 ? curQ1 : (curMonthly ~/ 2))).clamp(0, curMonthly) : 0;

    final metaParts = <String>[];
    if (age > 0) metaParts.add(S.tf('set.age_years', [age]));
    if (birthDate.isNotEmpty) metaParts.add(birthDate);

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 10, 16, 32),
      children: [
        // 1. TARJETA APPLE ID / MI PERFIL (FOTO LOCAL + NOMBRE COMPLETO + EDAD + NACIMIENTO)
        _secHeader(pal, S.t('set.sec_profile')),
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            children: [
              Row(
                children: [
                  GestureDetector(
                    onTap: _showPhotoOptionsSheet,
                    child: Stack(
                      children: [
                        CircleAvatar(
                          radius: 32,
                          backgroundColor: Color(slot.colorHex),
                          backgroundImage: hasAvatar ? FileImage(File(slot.avatarPath)) : null,
                          child: hasAvatar
                              ? null
                              : Text(ini, style: const TextStyle(color: Colors.white, fontSize: 25, fontWeight: FontWeight.w700)),
                        ),
                        Positioned(
                          right: 0,
                          bottom: 0,
                          child: Container(
                            width: 24,
                            height: 24,
                            decoration: BoxDecoration(
                              color: pal.blue,
                              shape: BoxShape.circle,
                              border: Border.all(color: pal.card, width: 2),
                            ),
                            child: const Icon(CupertinoIcons.camera_fill, size: 12, color: Colors.white),
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          fullName.isNotEmpty ? fullName : alias,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: pal.ink, letterSpacing: -0.3),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          metaParts.isNotEmpty ? metaParts.join(' · ') : S.t('set.edit_profile_sub'),
                          maxLines: 2,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(fontSize: 12.5, color: pal.muted),
                        ),
                      ],
                    ),
                  ),
                  IconButton(
                    icon: Icon(CupertinoIcons.pencil_circle_fill, color: pal.blue, size: 28),
                    onPressed: _showEditProfileSheet,
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: OutlinedButton.icon(
                      onPressed: _showPhotoOptionsSheet,
                      icon: const Icon(CupertinoIcons.photo, size: 16),
                      label: Text(S.t('set.photo_change'), maxLines: 1, overflow: TextOverflow.ellipsis),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: _showEditProfileSheet,
                      icon: const Icon(CupertinoIcons.person_crop_circle, size: 16),
                      label: Text(S.t('set.edit_profile'), maxLines: 1, overflow: TextOverflow.ellipsis),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // 2. APARIENCIA (MODO OSCURO iOS) E IDIOMA
        _secHeader(pal, S.t('set.sec_appearance')),
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(pal.isDark ? CupertinoIcons.moon_stars_fill : CupertinoIcons.sun_max_fill, pal.indigo, pal.indigoSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(S.t('set.theme_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                        Text(S.t('set.theme_sub'), style: TextStyle(color: pal.muted, fontSize: 12)),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              SizedBox(
                width: double.infinity,
                child: CupertinoSlidingSegmentedControl<String>(
                  key: const Key('theme_switcher'),
                  groupValue: AppTheme.modeKey,
                  backgroundColor: pal.segBg,
                  thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                  children: {
                    'light': Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Text(S.t('set.theme_light'), style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink)),
                    ),
                    'dark': Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Text(S.t('set.theme_dark'), style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink)),
                    ),
                    'system': Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Text(S.t('set.theme_system'), style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink)),
                    ),
                  },
                  onValueChanged: (v) async {
                    if (v != null) await AppTheme.setMode(v);
                  },
                ),
              ),
              const Padding(padding: EdgeInsets.symmetric(vertical: 14), child: Divider()),
              Row(
                children: [
                  _iconBadge(CupertinoIcons.globe, pal.blue, pal.blueSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(S.t('sync.lang_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                        Text(S.t('sync.lang_sub'), style: TextStyle(color: pal.muted, fontSize: 12)),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              SizedBox(
                width: double.infinity,
                child: CupertinoSlidingSegmentedControl<String>(
                  key: const Key('lang_switcher'),
                  groupValue: S.lang,
                  backgroundColor: pal.segBg,
                  thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                  children: {
                    'es': Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Text('Español', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink)),
                    ),
                    'en': Padding(
                      padding: const EdgeInsets.symmetric(vertical: 8),
                      child: Text('English', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: pal.ink)),
                    ),
                  },
                  onValueChanged: (v) async {
                    if (v == null) return;
                    await S.setLang(v);
                    await widget.onReload();
                  },
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // 3. SEGURIDAD Y PRIVACIDAD POR PERFIL (HUELLA / PIN DEL CELULAR + PIN PROPIO)
        _secHeader(pal, S.t('set.sec_security')),
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(
                    _lockCfg.isProtected ? CupertinoIcons.lock_shield_fill : CupertinoIcons.lock_open_fill,
                    _lockCfg.isProtected ? pal.green : pal.muted,
                    _lockCfg.isProtected ? pal.greenSoft : pal.elevated,
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(S.t('sec.title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                        Text(
                          _lockCfg.isProtected ? S.t('sec.sub_on') : S.t('sec.sub_off'),
                          style: TextStyle(color: _lockCfg.isProtected ? pal.green : pal.muted, fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              const Divider(),
              ListTile(
                contentPadding: EdgeInsets.zero,
                leading: _iconBadge(CupertinoIcons.viewfinder, pal.blue, pal.blueSoft, size: 32),
                title: Text(S.t('sec.device_auth'), style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14, color: pal.ink)),
                subtitle: Text(S.t('sec.device_auth_sub'), style: TextStyle(fontSize: 11.5, color: pal.muted)),
                trailing: CupertinoSwitch(
                  activeTrackColor: pal.green,
                  value: _lockCfg.useDeviceAuth,
                  onChanged: _toggleDeviceAuth,
                ),
              ),
              const Divider(),
              ListTile(
                contentPadding: EdgeInsets.zero,
                onTap: _showSetPinSheet,
                leading: _iconBadge(CupertinoIcons.number_square_fill, pal.indigo, pal.indigoSoft, size: 32),
                title: Text(S.t('sec.custom_pin'), style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14, color: pal.ink)),
                subtitle: Text(
                  _lockCfg.hasCustomPin ? S.t('sec.custom_pin_set') : S.t('sec.custom_pin_off'),
                  style: TextStyle(fontSize: 11.5, color: _lockCfg.hasCustomPin ? pal.green : pal.muted),
                ),
                trailing: Icon(CupertinoIcons.chevron_right, size: 16, color: pal.subtle),
              ),
              if (_lockCfg.isProtected) ...[
                const SizedBox(height: 8),
                SizedBox(
                  width: double.infinity,
                  child: OutlinedButton(
                    style: OutlinedButton.styleFrom(foregroundColor: pal.red),
                    onPressed: () async {
                      await SecurityService.disableAllLock(slot.id);
                      await _loadPrefsState();
                      widget.onToast(S.t('sec.disabled_toast'));
                    },
                    child: Text(S.t('sec.disable_all')),
                  ),
                ),
              ],
            ],
          ),
        ),
        const SizedBox(height: 20),

        // 4. RECORDATORIOS PERIÓDICOS DE GASTOS (ANDROID)
        _secHeader(pal, S.t('set.sec_reminders')),
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(CupertinoIcons.bell_fill, pal.amber, pal.amberSoft),
                  const SizedBox(width: 12),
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
                    value: _remCfg.enabled,
                    onChanged: (v) => _updateReminders(enabled: v, hours: _remCfg.intervalHours),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              Text(S.t('notif.freq_label'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.muted)),
              const SizedBox(height: 8),
              SizedBox(
                width: double.infinity,
                child: CupertinoSlidingSegmentedControl<int>(
                  groupValue: _remCfg.intervalHours,
                  backgroundColor: pal.segBg,
                  thumbColor: pal.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                  children: {
                    4: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.every_4h'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                    6: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.every_6h'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                    8: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.every_8h'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                    24: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('notif.daily'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: pal.ink))),
                  },
                  onValueChanged: (v) {
                    if (v != null) _updateReminders(enabled: true, hours: v);
                  },
                ),
              ),
              const SizedBox(height: 12),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: () async {
                    final s = await widget.repo.getTodayExpensesSummary();
                    await ReminderService.sendTestNow(
                      todayCount: s['count'] ?? 0,
                      todayTotalCents: s['total_cents'] ?? 0,
                    );
                    widget.onToast(S.t('notif.test_sent'));
                  },
                  icon: const Icon(CupertinoIcons.bell_circle, size: 17),
                  label: Text(S.t('notif.test_btn')),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // 5. PERFILES EN ESTE CELULAR
        _secHeader(pal, S.t('set.sec_profiles')),
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              ...widget.repo.profileSlots.map((s) {
                final active = s.id == widget.repo.activeProfileSlotId;
                final sIni = s.label.trim().isNotEmpty ? s.label.trim().substring(0, 1).toUpperCase() : 'P';
                final sHasImg = s.avatarPath.isNotEmpty && File(s.avatarPath).existsSync();
                final isLocked = _slotLocked[s.id] == true;
                return Padding(
                  padding: const EdgeInsets.only(bottom: 6),
                  child: Material(
                    color: active ? pal.blueSoft : pal.elevated,
                    borderRadius: BorderRadius.circular(13),
                    clipBehavior: Clip.antiAlias,
                    child: ListTile(
                      dense: true,
                      onTap: active ? null : () => widget.onRequestSwitchProfile(s),
                      leading: CircleAvatar(
                        radius: 17,
                        backgroundColor: Color(s.colorHex),
                        backgroundImage: sHasImg ? FileImage(File(s.avatarPath)) : null,
                        child: sHasImg ? null : Text(sIni, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 14)),
                      ),
                      title: Row(
                        children: [
                          Flexible(child: Text(s.label, overflow: TextOverflow.ellipsis, style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14, color: pal.ink))),
                          if (isLocked) ...[
                            const SizedBox(width: 6),
                            Icon(CupertinoIcons.lock_fill, size: 13, color: pal.green),
                          ],
                        ],
                      ),
                      subtitle: Text(
                        active ? S.t('sync.active_now') : S.t('sync.tap_switch'),
                        style: TextStyle(fontSize: 11.5, color: active ? pal.blue : pal.muted),
                      ),
                      trailing: active
                          ? Icon(CupertinoIcons.checkmark_circle_fill, color: pal.blue, size: 20)
                          : Icon(CupertinoIcons.chevron_right, color: pal.subtle, size: 16),
                    ),
                  ),
                );
              }),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: widget.onOpenCreateProfile,
                      icon: const Icon(CupertinoIcons.person_add_solid, size: 17),
                      label: Text(S.t('sync.add_profile')),
                    ),
                  ),
                  const SizedBox(width: 8),
                  OutlinedButton(
                    onPressed: widget.onOpenProfileManager,
                    child: Text(S.t('sync.manage')),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // 6. CICLO Y SALARIO BASE
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(CupertinoIcons.calendar_today, pal.green, pal.greenSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(S.t('sync.salary_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                        Text(
                          curMonthly > 0
                              ? (curCycle == 'quincenal'
                                  ? S.tf('sync.salary_summary_semi', [
                                      S.cycleLabel(curCycle).toUpperCase(),
                                      Money.formatUsd(curMonthly),
                                      Money.formatUsd(curQ1 > 0 ? curQ1 : curMonthly ~/ 2),
                                      Money.formatUsd(curQ2),
                                    ])
                                  : S.tf('sync.salary_summary_monthly', [
                                      S.cycleLabel(curCycle).toUpperCase(),
                                      Money.formatUsd(curMonthly),
                                    ]))
                              : S.tf('sync.salary_summary_cycle', [S.cycleLabel(curCycle).toUpperCase()]),
                          style: TextStyle(color: pal.muted, fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: widget.onOpenSalarySheet,
                  icon: const Icon(CupertinoIcons.slider_horizontal_3, size: 18),
                  label: Text(S.t('sync.salary_btn')),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        // 7. SINCRONIZACIÓN EN WI-FI (LAN)
        _secHeader(pal, S.t('set.sec_lan')),
        _card(
          pal,
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(CupertinoIcons.wifi, pal.blue, pal.blueSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(S.t('sync.lan_title'), style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: pal.ink)),
                        Text(
                          widget.pendingSync > 0 ? S.tf('sync.lan_pending', [widget.pendingSync]) : S.t('sync.lan_synced'),
                          style: TextStyle(color: pal.muted, fontSize: 12.5),
                        ),
                      ],
                    ),
                  ),
                ],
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
              const SizedBox(height: 14),
              SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  onPressed: () async {
                    try {
                      await widget.repo.saveLanConfig(_urlCtrl.text, _pinCtrl.text);
                      final res = await widget.repo.syncWithPcLan();
                      await widget.onReload();
                      widget.onToast(S.tf('sync.done', [res['pushed'] ?? 0, res['received'] ?? 0]));
                    } catch (e) {
                      widget.onToast(e.toString(), error: true);
                    }
                  },
                  icon: const Icon(CupertinoIcons.arrow_2_circlepath, size: 18),
                  label: Text(S.t('sync.sync_now')),
                ),
              ),
              const SizedBox(height: 10),
              Text(
                S.tf('sync.last_sync', [widget.repo.lastSyncAt.isEmpty ? S.t('sync.never') : widget.repo.lastSyncAt.replaceAll('T', ' ').replaceAll('Z', '')]),
                style: TextStyle(color: pal.subtle, fontSize: 11.5),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
