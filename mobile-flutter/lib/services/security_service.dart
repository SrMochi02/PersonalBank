import 'dart:convert';
import 'dart:io';
import 'package:crypto/crypto.dart';
import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:local_auth/local_auth.dart';
import 'package:shared_preferences/shared_preferences.dart';
import '../core/app_theme.dart';
import '../core/i18n.dart';
import '../core/models.dart';

class ProfileLockConfig {
  final bool enabled;
  final bool useDeviceAuth;
  final bool hasCustomPin;

  const ProfileLockConfig({
    this.enabled = false,
    this.useDeviceAuth = false,
    this.hasCustomPin = false,
  });

  bool get isProtected => enabled && (useDeviceAuth || hasCustomPin);
}

/// Servicio de seguridad por perfil:
/// - Biometría (huella/rostro) y/o PIN/Patrón/Contraseña del propio celular (vía local_auth)
/// - PIN propio de PersonalBank (4 a 6 dígitos, guardado con SHA-256 + salt por perfil)
class SecurityService {
  static final LocalAuthentication _auth = LocalAuthentication();

  static String _k(String profileId, String name) => 'sec_${profileId}_$name';

  static String _hashPin(String profileId, String pin) {
    final bytes = utf8.encode('pb_mob_v2:$profileId:${pin.trim()}');
    return sha256.convert(bytes).toString();
  }

  static Future<ProfileLockConfig> getConfig(String profileId) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final enabled = prefs.getBool(_k(profileId, 'enabled')) ?? false;
      final useDevice = prefs.getBool(_k(profileId, 'device_auth')) ?? false;
      final pinHash = prefs.getString(_k(profileId, 'pin_hash')) ?? '';
      return ProfileLockConfig(
        enabled: enabled,
        useDeviceAuth: useDevice,
        hasCustomPin: pinHash.isNotEmpty,
      );
    } catch (_) {
      return const ProfileLockConfig();
    }
  }

  static Future<bool> isDeviceAuthAvailable() async {
    try {
      final supported = await _auth.isDeviceSupported();
      final canBio = await _auth.canCheckBiometrics;
      return supported || canBio;
    } catch (_) {
      return false;
    }
  }

  /// Autentica con huella, rostro o el mismo PIN/patrón/contraseña del teléfono.
  static Future<bool> authenticateWithDevice(String reason) async {
    try {
      return await _auth.authenticate(
        localizedReason: reason,
        options: const AuthenticationOptions(
          biometricOnly: false,
          stickyAuth: true,
          useErrorDialogs: true,
        ),
      );
    } on PlatformException {
      return false;
    } catch (_) {
      return false;
    }
  }

  static Future<int> getSessionTimeoutMinutes() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      return prefs.getInt('sec_session_timeout_min') ?? 15;
    } catch (_) {
      return 15;
    }
  }

  static Future<void> setSessionTimeoutMinutes(int minutes) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setInt('sec_session_timeout_min', minutes);
    } catch (_) {}
  }

  static Future<void> setCustomPin(String profileId, String pin) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_k(profileId, 'pin_hash'), _hashPin(profileId, pin));
    await prefs.setBool(_k(profileId, 'enabled'), true);
  }

  static Future<void> removeCustomPin(String profileId) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_k(profileId, 'pin_hash'));
    final useDev = prefs.getBool(_k(profileId, 'device_auth')) ?? false;
    if (!useDev) {
      await prefs.setBool(_k(profileId, 'enabled'), false);
    }
  }

  static Future<void> setUseDeviceAuth(String profileId, bool value) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_k(profileId, 'device_auth'), value);
    final hasPin = (prefs.getString(_k(profileId, 'pin_hash')) ?? '').isNotEmpty;
    await prefs.setBool(_k(profileId, 'enabled'), value || hasPin);
  }

  static Future<void> disableAllLock(String profileId) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setBool(_k(profileId, 'enabled'), false);
    await prefs.setBool(_k(profileId, 'device_auth'), false);
    await prefs.remove(_k(profileId, 'pin_hash'));
  }

  static Future<bool> verifyCustomPin(String profileId, String pin) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final stored = prefs.getString(_k(profileId, 'pin_hash')) ?? '';
      if (stored.isEmpty) return false;
      return stored == _hashPin(profileId, pin);
    } catch (_) {
      return false;
    }
  }
}

/// Pantalla de bloqueo estilo iOS Passcode + Face ID / Huella + PIN del celular.
class ProfileLockScreen extends StatefulWidget {
  final UserProfileSlot slot;
  final ProfileLockConfig config;
  final VoidCallback onUnlocked;
  final VoidCallback? onCancelOrSwitch;
  final bool isSwitchFlow;

  const ProfileLockScreen({
    super.key,
    required this.slot,
    required this.config,
    required this.onUnlocked,
    this.onCancelOrSwitch,
    this.isSwitchFlow = false,
  });

  @override
  State<ProfileLockScreen> createState() => _ProfileLockScreenState();
}

class _ProfileLockScreenState extends State<ProfileLockScreen> {
  String _pin = '';
  String _error = '';
  bool _checkingDevice = false;

  @override
  void initState() {
    super.initState();
    if (widget.config.useDeviceAuth) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _triggerDeviceAuth());
    }
  }

  Future<void> _triggerDeviceAuth() async {
    if (_checkingDevice) return;
    setState(() {
      _checkingDevice = true;
      _error = '';
    });
    final ok = await SecurityService.authenticateWithDevice(
      S.tf('sec.unlock_reason', [widget.slot.label]),
    );
    if (!mounted) return;
    setState(() => _checkingDevice = false);
    if (ok) {
      widget.onUnlocked();
    }
  }

  Future<void> _onDigit(String d) async {
    if (_pin.length >= 6) return;
    setState(() {
      _pin += d;
      _error = '';
    });
    if (_pin.length >= 4) {
      final ok = await SecurityService.verifyCustomPin(widget.slot.id, _pin);
      if (!mounted) return;
      if (ok) {
        widget.onUnlocked();
      } else if (_pin.length == 6) {
        setState(() {
          _pin = '';
          _error = S.t('sec.pin_wrong');
        });
      }
    }
  }

  Future<void> _submitPin() async {
    if (_pin.length < 4) return;
    final ok = await SecurityService.verifyCustomPin(widget.slot.id, _pin);
    if (!mounted) return;
    if (ok) {
      widget.onUnlocked();
    } else {
      setState(() {
        _pin = '';
        _error = S.t('sec.pin_wrong');
      });
    }
  }

  void _onBackspace() {
    if (_pin.isEmpty) return;
    setState(() {
      _pin = _pin.substring(0, _pin.length - 1);
      _error = '';
    });
  }

  @override
  Widget build(BuildContext context) {
    final p = IosPalette.of(context);
    final hasAvatar = widget.slot.avatarPath.isNotEmpty && File(widget.slot.avatarPath).existsSync();
    final ini = widget.slot.label.trim().isNotEmpty ? widget.slot.label.trim().substring(0, 1).toUpperCase() : 'P';

    return Scaffold(
      backgroundColor: p.bg,
      body: SafeArea(
        child: LayoutBuilder(
          builder: (context, constraints) => SingleChildScrollView(
            padding: const EdgeInsets.symmetric(horizontal: 28, vertical: 16),
            child: ConstrainedBox(
              constraints: BoxConstraints(minHeight: (constraints.maxHeight - 32).clamp(0.0, double.infinity)),
              child: Column(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      if (widget.onCancelOrSwitch != null)
                        TextButton.icon(
                          onPressed: widget.onCancelOrSwitch,
                          icon: Icon(widget.isSwitchFlow ? CupertinoIcons.xmark : CupertinoIcons.person_2_fill, size: 17),
                          label: Text(widget.isSwitchFlow ? S.t('sheet.cancel') : S.t('sec.other_profile')),
                        )
                      else
                        const SizedBox(width: 48),
                      Icon(CupertinoIcons.lock_fill, color: p.subtle, size: 18),
                    ],
                  ),
                  Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      const SizedBox(height: 10),
                      CircleAvatar(
                        radius: 34,
                        backgroundColor: Color(widget.slot.colorHex),
                        backgroundImage: hasAvatar ? FileImage(File(widget.slot.avatarPath)) : null,
                        child: hasAvatar
                            ? null
                            : Text(ini, style: const TextStyle(color: Colors.white, fontSize: 26, fontWeight: FontWeight.w700)),
                      ),
                      const SizedBox(height: 12),
                      Text(
                        widget.slot.label,
                        style: TextStyle(fontSize: 21, fontWeight: FontWeight.w700, color: p.ink, letterSpacing: -0.4),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        widget.config.hasCustomPin ? S.t('sec.enter_pin') : S.t('sec.use_device_prompt'),
                        style: TextStyle(fontSize: 13.5, color: p.muted),
                        textAlign: TextAlign.center,
                      ),
                      if (_error.isNotEmpty) ...[
                        const SizedBox(height: 8),
                        Text(_error, style: TextStyle(color: p.red, fontSize: 13, fontWeight: FontWeight.w600)),
                      ],
                      if (widget.config.hasCustomPin) ...[
                        const SizedBox(height: 18),
                        Row(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: List.generate(6, (i) {
                            final filled = i < _pin.length;
                            return AnimatedContainer(
                              duration: const Duration(milliseconds: 140),
                              margin: const EdgeInsets.symmetric(horizontal: 7),
                              width: 13,
                              height: 13,
                              decoration: BoxDecoration(
                                shape: BoxShape.circle,
                                color: filled ? p.blue : Colors.transparent,
                                border: Border.all(color: filled ? p.blue : p.subtle, width: 1.5),
                              ),
                            );
                          }),
                        ),
                        const SizedBox(height: 22),
                        _buildKeypad(p),
                        if (_pin.length >= 4) ...[
                          const SizedBox(height: 10),
                          TextButton(
                            onPressed: _submitPin,
                            child: Text(S.t('sec.unlock_btn'), style: TextStyle(color: p.blue, fontWeight: FontWeight.w700, fontSize: 15)),
                          ),
                        ],
                      ] else ...[
                        const SizedBox(height: 26),
                        SizedBox(
                          width: double.infinity,
                          child: FilledButton.icon(
                            onPressed: _checkingDevice ? null : _triggerDeviceAuth,
                            icon: const Icon(CupertinoIcons.viewfinder, size: 20),
                            label: Text(S.t('sec.unlock_device_btn')),
                          ),
                        ),
                      ],
                      if (widget.config.hasCustomPin && widget.config.useDeviceAuth) ...[
                        const SizedBox(height: 8),
                        TextButton.icon(
                          onPressed: _checkingDevice ? null : _triggerDeviceAuth,
                          icon: Icon(CupertinoIcons.viewfinder, size: 19, color: p.blue),
                          label: Text(S.t('sec.unlock_device_btn'), style: TextStyle(color: p.blue, fontWeight: FontWeight.w600)),
                        ),
                      ],
                    ],
                  ),
                  const SizedBox(height: 12),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }

  Widget _buildKeypad(IosPalette p) {
    Widget keyBtn(String digit) => GestureDetector(
          onTap: () => _onDigit(digit),
          child: Container(
            width: 66,
            height: 66,
            decoration: BoxDecoration(
              shape: BoxShape.circle,
              color: p.card,
              border: Border.all(color: p.border, width: 0.8),
            ),
            alignment: Alignment.center,
            child: Text(
              digit,
              style: TextStyle(fontSize: 25, fontWeight: FontWeight.w500, color: p.ink),
            ),
          ),
        );

    return Column(
      children: [
        for (final row in [
          ['1', '2', '3'],
          ['4', '5', '6'],
          ['7', '8', '9'],
        ]) ...[
          Row(
            mainAxisAlignment: MainAxisAlignment.spaceEvenly,
            children: row.map(keyBtn).toList(),
          ),
          const SizedBox(height: 12),
        ],
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceEvenly,
          children: [
            const SizedBox(width: 66, height: 66),
            keyBtn('0'),
            SizedBox(
              width: 66,
              height: 66,
              child: IconButton(
                onPressed: _onBackspace,
                icon: Icon(CupertinoIcons.delete_left, color: p.ink, size: 23),
              ),
            ),
          ],
        ),
      ],
    );
  }
}
