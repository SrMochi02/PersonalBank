import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Paleta semántica fiel a Apple iOS 18 (Light & OLED True-Black Dark Mode).
class IosPalette {
  final bool isDark;
  final Color bg;
  final Color card;
  final Color elevated;
  final Color navBar;
  final Color ink;
  final Color muted;
  final Color subtle;
  final Color border;
  final Color segBg;
  final Color blue;
  final Color blueSoft;
  final Color green;
  final Color greenSoft;
  final Color amber;
  final Color amberSoft;
  final Color red;
  final Color redSoft;
  final Color indigo;
  final Color indigoSoft;

  const IosPalette({
    required this.isDark,
    required this.bg,
    required this.card,
    required this.elevated,
    required this.navBar,
    required this.ink,
    required this.muted,
    required this.subtle,
    required this.border,
    required this.segBg,
    required this.blue,
    required this.blueSoft,
    required this.green,
    required this.greenSoft,
    required this.amber,
    required this.amberSoft,
    required this.red,
    required this.redSoft,
    required this.indigo,
    required this.indigoSoft,
  });

  static const light = IosPalette(
    isDark: false,
    bg: Color(0xFFF2F2F7),
    card: Color(0xFFFFFFFF),
    elevated: Color(0xFFEFEFF4),
    navBar: Color(0xFFFBFBFD),
    ink: Color(0xFF1C1C1E),
    muted: Color(0xFF6E6E73),
    subtle: Color(0xFF8E8E93),
    border: Color(0xFFE5E5EA),
    segBg: Color(0xFFE5E5EA),
    blue: Color(0xFF007AFF),
    blueSoft: Color(0xFFE8F2FF),
    green: Color(0xFF248A3D),
    greenSoft: Color(0xFFE9F7EE),
    amber: Color(0xFFC96A00),
    amberSoft: Color(0xFFFFF4E5),
    red: Color(0xFFD70015),
    redSoft: Color(0xFFFDECEC),
    indigo: Color(0xFF5856D6),
    indigoSoft: Color(0xFFEFEFFE),
  );

  static const dark = IosPalette(
    isDark: true,
    bg: Color(0xFF000000),        // Apple OLED True Black
    card: Color(0xFF1C1C1E),      // secondarySystemGroupedBackground
    elevated: Color(0xFF2C2C2E),  // tertiarySystemGroupedBackground
    navBar: Color(0xFF111113),    // translucent-feel iOS dark tab bar
    ink: Color(0xFFF5F5F7),       // Apple primary label dark
    muted: Color(0xFFAEAEB2),     // Apple secondary label dark
    subtle: Color(0xFF8E8E93),    // Apple tertiary label dark
    border: Color(0xFF2C2C2E),    // iOS dark hairline separator
    segBg: Color(0xFF2C2C2E),
    blue: Color(0xFF0A84FF),      // Apple System Blue Dark
    blueSoft: Color(0xFF122844),
    green: Color(0xFF30D158),     // Apple System Green Dark
    greenSoft: Color(0xFF102E1C),
    amber: Color(0xFFFF9F0A),     // Apple System Orange Dark
    amberSoft: Color(0xFF36240D),
    red: Color(0xFFFF453A),       // Apple System Red Dark
    redSoft: Color(0xFF3B1718),
    indigo: Color(0xFF5E5CE6),    // Apple System Indigo Dark
    indigoSoft: Color(0xFF22214A),
  );

  static IosPalette of(BuildContext context) {
    return Theme.of(context).brightness == Brightness.dark ? dark : light;
  }
}

/// Controlador reactivo de tema (Claro / Oscuro / Automático) estilo Apple iOS.
class AppTheme {
  static final ValueNotifier<ThemeMode> modeNotifier = ValueNotifier<ThemeMode>(ThemeMode.system);

  static ThemeMode get mode => modeNotifier.value;

  static String get modeKey {
    switch (modeNotifier.value) {
      case ThemeMode.light:
        return 'light';
      case ThemeMode.dark:
        return 'dark';
      case ThemeMode.system:
        return 'system';
    }
  }

  static Future<void> init() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final saved = prefs.getString('app_theme_mode') ?? 'system';
      modeNotifier.value = _parse(saved);
    } catch (_) {}
  }

  static Future<void> setMode(String key) async {
    modeNotifier.value = _parse(key);
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString('app_theme_mode', modeKey);
    } catch (_) {}
  }

  static ThemeMode _parse(String key) {
    switch (key.toLowerCase()) {
      case 'light':
        return ThemeMode.light;
      case 'dark':
        return ThemeMode.dark;
      default:
        return ThemeMode.system;
    }
  }

  static ThemeData buildTheme(IosPalette p) {
    final brightness = p.isDark ? Brightness.dark : Brightness.light;
    final cs = ColorScheme.fromSeed(
      seedColor: p.blue,
      brightness: brightness,
      primary: p.blue,
      surface: p.card,
      onSurface: p.ink,
    );

    return ThemeData(
      useMaterial3: true,
      brightness: brightness,
      colorScheme: cs,
      scaffoldBackgroundColor: p.bg,
      canvasColor: p.card,
      appBarTheme: AppBarTheme(
        backgroundColor: p.bg,
        foregroundColor: p.ink,
        elevation: 0,
        scrolledUnderElevation: 0,
        centerTitle: false,
        systemOverlayStyle: p.isDark ? SystemUiOverlayStyle.light : SystemUiOverlayStyle.dark,
        titleTextStyle: TextStyle(
          color: p.ink,
          fontSize: 22,
          fontWeight: FontWeight.w700,
          letterSpacing: -0.5,
        ),
      ),
      cardTheme: CardThemeData(
        color: p.card,
        elevation: 0,
        shape: RoundedRectangleBorder(
          borderRadius: BorderRadius.circular(18),
          side: BorderSide(color: p.border, width: 0.7),
        ),
      ),
      dialogTheme: DialogThemeData(
        backgroundColor: p.card,
        surfaceTintColor: Colors.transparent,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(20)),
      ),
      bottomSheetTheme: BottomSheetThemeData(
        backgroundColor: p.card,
        surfaceTintColor: Colors.transparent,
      ),
      dropdownMenuTheme: DropdownMenuThemeData(
        menuStyle: MenuStyle(
          backgroundColor: WidgetStatePropertyAll(p.elevated),
        ),
      ),
      dividerTheme: DividerThemeData(color: p.border, thickness: 0.7, space: 1),
      inputDecorationTheme: InputDecorationTheme(
        filled: true,
        fillColor: p.elevated,
        contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
        border: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide.none),
        enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(12), borderSide: BorderSide.none),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(12),
          borderSide: BorderSide(color: p.blue, width: 1.4),
        ),
        labelStyle: TextStyle(color: p.muted, fontSize: 13.5),
        hintStyle: TextStyle(color: p.subtle, fontSize: 13.5),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: p.blue,
          foregroundColor: Colors.white,
          elevation: 0,
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(13)),
          textStyle: const TextStyle(fontWeight: FontWeight.w600, fontSize: 15),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: p.blue,
          side: BorderSide(color: p.border),
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 13),
          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(13)),
          textStyle: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(foregroundColor: p.blue),
      ),
    );
  }
}
