import 'dart:io';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:timezone/data/latest_all.dart' as tz_data;
import 'package:timezone/timezone.dart' as tz;
import '../core/i18n.dart';
import '../core/models.dart';

class ReminderConfig {
  final bool enabled;
  final int intervalHours; // 4, 6, 8 o 24

  const ReminderConfig({this.enabled = false, this.intervalHours = 6});
}

/// Servicio de notificaciones locales periódicas en Android (cada 4h / 6h / 8h / diario)
/// para resumir los gastos registrados hoy y recordar no dejar pasar gastos hormiga.
class ReminderService {
  static final FlutterLocalNotificationsPlugin _plugin = FlutterLocalNotificationsPlugin();
  static bool _initialized = false;

  static const _channelId = 'personalbank_expense_reminders';
  static const _baseNotifId = 4100;

  static Future<void> init() async {
    if (_initialized) return;
    try {
      tz_data.initializeTimeZones();
      const androidSettings = AndroidInitializationSettings('@mipmap/ic_launcher');
      const initSettings = InitializationSettings(android: androidSettings);
      await _plugin.initialize(initSettings);
      _initialized = true;
    } catch (_) {
      // En pruebas unitarias / plataformas sin canal nativo, degradar silenciosamente
    }
  }

  static Future<ReminderConfig> getConfig() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      return ReminderConfig(
        enabled: prefs.getBool('rem_enabled') ?? false,
        intervalHours: prefs.getInt('rem_interval_hours') ?? 6,
      );
    } catch (_) {
      return const ReminderConfig();
    }
  }

  static Future<bool> requestPermission() async {
    await init();
    try {
      if (Platform.isAndroid) {
        final androidImpl = _plugin.resolvePlatformSpecificImplementation<AndroidFlutterLocalNotificationsPlugin>();
        final granted = await androidImpl?.requestNotificationsPermission();
        return granted ?? true;
      }
      return true;
    } catch (_) {
      return true;
    }
  }

  static Future<void> saveAndSchedule({
    required bool enabled,
    required int intervalHours,
    required int todayCount,
    required int todayTotalCents,
  }) async {
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setBool('rem_enabled', enabled);
      await prefs.setInt('rem_interval_hours', intervalHours);
    } catch (_) {}

    await init();
    try {
      await cancelAll();
      if (!enabled) return;
      await requestPermission();

      final details = NotificationDetails(
        android: AndroidNotificationDetails(
          _channelId,
          S.t('notif.channel_name'),
          channelDescription: S.t('notif.channel_desc'),
          importance: Importance.defaultImportance,
          priority: Priority.defaultPriority,
          icon: '@mipmap/ic_launcher',
        ),
      );

      final title = S.t('notif.title');
      final todayBody = todayCount > 0
          ? S.tf('notif.body_today', [todayCount, Money.formatUsd(todayTotalCents)])
          : S.t('notif.body_empty');
      final nextDayBody = S.t('notif.body_followup');

      final now = DateTime.now();
      var scheduled = 0;
      var cursor = now.add(Duration(hours: intervalHours));

      // Programar hasta 12 recordatorios futuros (cubre 2 a 4 días), evitando madrugada (23:00–07:00)
      for (int i = 0; i < 36 && scheduled < 12; i++) {
        if (cursor.hour >= 7 && cursor.hour < 23) {
          final isSameDay = cursor.year == now.year && cursor.month == now.month && cursor.day == now.day;
          final tzTime = tz.TZDateTime.from(cursor, tz.local);
          await _plugin.zonedSchedule(
            _baseNotifId + scheduled,
            title,
            isSameDay ? todayBody : nextDayBody,
            tzTime,
            details,
            androidScheduleMode: AndroidScheduleMode.inexactAllowWhileIdle,
            uiLocalNotificationDateInterpretation: UILocalNotificationDateInterpretation.absoluteTime,
          );
          scheduled++;
        }
        cursor = cursor.add(Duration(hours: intervalHours));
      }
    } catch (_) {}
  }

  static Future<void> refreshIfEnabled({
    required int todayCount,
    required int todayTotalCents,
  }) async {
    final cfg = await getConfig();
    if (!cfg.enabled) return;
    await saveAndSchedule(
      enabled: true,
      intervalHours: cfg.intervalHours,
      todayCount: todayCount,
      todayTotalCents: todayTotalCents,
    );
  }

  static Future<void> sendTestNow({
    required int todayCount,
    required int todayTotalCents,
  }) async {
    await init();
    try {
      await requestPermission();
      final details = NotificationDetails(
        android: AndroidNotificationDetails(
          _channelId,
          S.t('notif.channel_name'),
          channelDescription: S.t('notif.channel_desc'),
          importance: Importance.high,
          priority: Priority.high,
          icon: '@mipmap/ic_launcher',
        ),
      );
      final body = todayCount > 0
          ? S.tf('notif.body_today', [todayCount, Money.formatUsd(todayTotalCents)])
          : S.t('notif.body_empty');
      await _plugin.show(_baseNotifId + 99, S.t('notif.title'), body, details);
    } catch (_) {}
  }

  static Future<void> cancelAll() async {
    try {
      await _plugin.cancelAll();
    } catch (_) {}
  }
}
