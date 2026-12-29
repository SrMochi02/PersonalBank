import 'package:flutter/material.dart';
import 'core/app_theme.dart';
import 'core/i18n.dart';
import 'screens/home_shell.dart';
import 'services/boveda_services.dart';
import 'services/reminder_service.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  AppTheme.init();
  ReminderService.init();

  // Nunca mostrar pantalla blanca muda si ocurre un error inesperado en release
  ErrorWidget.builder = (FlutterErrorDetails details) {
    final isDark = AppTheme.mode == ThemeMode.dark;
    return Material(
      color: isDark ? const Color(0xFF000000) : const Color(0xFFF2F2F7),
      child: Center(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Text(
            'Error visual:\n${details.exceptionAsString()}',
            textAlign: TextAlign.center,
            style: const TextStyle(color: Color(0xFFFF453A), fontSize: 13),
          ),
        ),
      ),
    );
  };

  final repo = BovedaRepository();
  runApp(BovedaLocalApp(repo: repo));
}

class BovedaLocalApp extends StatelessWidget {
  final BovedaRepository repo;
  const BovedaLocalApp({super.key, required this.repo});

  @override
  Widget build(BuildContext context) {
    return ValueListenableBuilder<String>(
      valueListenable: S.langNotifier,
      builder: (context, lang, _) => ValueListenableBuilder<ThemeMode>(
        valueListenable: AppTheme.modeNotifier,
        builder: (context, themeMode, _) => MaterialApp(
          title: 'PersonalBank',
          debugShowCheckedModeBanner: false,
          theme: AppTheme.buildTheme(IosPalette.light),
          darkTheme: AppTheme.buildTheme(IosPalette.dark),
          themeMode: themeMode,
          home: HomeShell(repo: repo),
        ),
      ),
    );
  }
}
