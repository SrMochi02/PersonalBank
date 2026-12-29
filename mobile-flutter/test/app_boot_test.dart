import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'package:bovedalocal_mobile/core/app_theme.dart';
import 'package:bovedalocal_mobile/core/i18n.dart';
import 'package:bovedalocal_mobile/core/models.dart';
import 'package:bovedalocal_mobile/main.dart';
import 'package:bovedalocal_mobile/services/boveda_services.dart';
import 'package:bovedalocal_mobile/services/security_service.dart';

class _FakeRepo extends BovedaRepository {
  final bool hasProfile;
  final bool hasPaycheckInCycle;
  _FakeRepo({this.hasProfile = false, this.hasPaycheckInCycle = true}) {
    profileSlots = const [
      UserProfileSlot(id: 'default', label: 'Carlos', dbFile: 'bovedalocal_android.db', colorHex: 0xFF007AFF),
      UserProfileSlot(id: 'p_other', label: 'María', dbFile: 'personalbank_profile_p_other.db', colorHex: 0xFF248A3D),
    ];
    activeProfileSlotId = 'default';
  }

  @override
  Future<void> init() async {
    deviceId = 'android-test';
  }

  @override
  Future<void> switchProfile(String slotId) async {
    activeProfileSlotId = slotId;
  }

  @override
  Future<Map<String, Object?>?> getProfile() async => hasProfile
      ? {
          'id': BovedaConst.defaultProfileId,
          'name': activeProfileSlotId == 'p_other' ? 'María' : 'Carlos',
          'currency': 'USD',
          'cycle_type': 'catorcenal',
          'cutoff_day': 15,
          'anchor_date': '2026-12-18',
          'onboarding_completed': 1,
        }
      : null;

  @override
  Future<Map<String, dynamic>> getBalancesSummary() async => {
        'cash_cents': 1500,
        'debit_cents': 50000,
        'liquid_available_cents': 51500,
        'savings_cents': 0,
        'credit_debt_cents': 0,
        'credit_limit_cents': 50000,
        'credit_available_cents': 50000,
        'net_worth_cents': 51500,
        'accounts': [
          {'id': BovedaConst.accCashId, 'name': 'Efectivo', 'account_type': 'cash', 'balance_cents': 1500},
          {'id': BovedaConst.accDebitId, 'name': 'Débito Principal', 'account_type': 'debit', 'balance_cents': 50000},
        ],
      };

  @override
  Future<Map<String, dynamic>> getCycleAndMonthlyAnalytics() async => {
        'cycle': PayCycle.compute('catorcenal', DateTime(2026, 12, 23), 15, DateTime(2026, 12, 18)),
        'expected_salary_cents': 52000,
        'cycle_paycheck_cents': hasPaycheckInCycle ? 52000 : 0,
        'has_paycheck_in_cycle': hasPaycheckInCycle,
        'has_bonus_without_paycheck': false,
        'cycle_income_cents': hasPaycheckInCycle ? 52000 : 0,
        'cycle_bonuses_cents': 0,
        'cycle_expenses_cents': 500,
        'cycle_ant_cents': 350,
        'cycle_available_cents': (hasPaycheckInCycle ? 52000 : 0) - 500,
        'month_income_cents': 104000,
        'month_expenses_cents': 500,
        'month_ant_cents': 350,
        'real_saved_cycle_cents': 3000,
        'real_saved_month_cents': 3000,
        'month_projected_savings_cents': 6000,
        'timing_advice': 'Puedes correr este análisis cuando quieras.',
        'diagnosis_cycle': {
          'income_cents': 52000,
          'spent_cents': 500,
          'ant_cents': 350,
          'real_saved_cents': 3000,
          'realistic_monthly_savings_cents': 6000,
          'extra_savings_potential_cents': 175,
          'projected_monthly_with_cuts_cents': 6350,
          'cuts': [
            {
              'name': 'Café',
              'category': 'Café y Snacks',
              'occ': 1,
              'total_cents': 350,
              'reason': 'Gasto hormiga (1x)',
              'suggested_saving_cents': 175,
            }
          ],
          'categories': [
            {'category': 'Café y Snacks', 'spent_cents': 350, 'share_pct': 0.7}
          ],
        },
        'top3_over_budget': [],
      };

  @override
  Future<List<Map<String, Object?>>> listTransactions({bool antOnly = false}) async => [
        {
          'id': 'tx1',
          'tx_type': 'expense',
          'account_id': BovedaConst.accCashId,
          'total_cents': 350,
          'category': 'Café y Snacks',
          'description': 'Café',
          'occurred_at': '2026-12-23T11:00:00Z',
          'is_ant_expense': 1,
        }
      ];

  @override
  Future<List<Map<String, Object?>>> listProducts([String search = '']) async => [];

  @override
  Future<List<Map<String, dynamic>>> compareBasket([String search = '']) async => [];

  @override
  Future<Map<String, dynamic>> getVaultSummary() async => {
        'total_saved_cents': 10000,
        'saved_this_month_cents': 5000,
        'total_target_cents': 70000,
        'pots': <Map<String, dynamic>>[
          <String, dynamic>{
            'id': 'pot1',
            'name': 'Cuenta de ahorros',
            'location_note': 'Banco aparte',
            'opening_balance_cents': 10000,
            'target_cents': 70000,
            'current_balance_cents': 10000,
            'deposited_this_month_cents': 0,
            'allocated_to_goals_cents': 7500,
            'unassigned_cents': 2500,
            'goals': <Map<String, dynamic>>[
              {
                'id': 'g1',
                'pot_id': 'pot1',
                'name': 'Fondo de emergencia',
                'target_cents': 50000,
                'allocated_cents': 5000,
                'remaining_cents': 45000,
                'progress_pct': 10,
                'note': '',
              },
              {
                'id': 'g2',
                'pot_id': 'pot1',
                'name': 'Laptop',
                'target_cents': 20000,
                'allocated_cents': 2500,
                'remaining_cents': 17500,
                'progress_pct': 13,
                'note': '',
              },
            ],
          }
        ],
        'movements': [],
      };

  @override
  Future<int> pendingOutboxCount() async => 0;

  @override
  Future<Map<String, int>> getTodayExpensesSummary() async => {'count': 2, 'total_cents': 750, 'ant_cents': 350};

  @override
  Future<List<Map<String, Object?>>> listQuickExpenses() async => [
        {
          'id': 'qe1',
          'name': 'Energía Eléctrica',
          'amount_cents': 3250,
          'category': 'Servicios',
          'account_id': BovedaConst.accDebitId,
          'is_ant_expense': 0,
          'frequency': 'monthly',
        },
      ];

  @override
  Future<List<Map<String, dynamic>>> getLast7DaysSpend() async => [
        {'date': '2026-12-22', 'label': '22/12', 'spent_cents': 500},
        {'date': '2026-12-23', 'label': '23/12', 'spent_cents': 1200},
        {'date': '2026-12-24', 'label': '24/12', 'spent_cents': 0},
        {'date': '2026-12-25', 'label': '25/12', 'spent_cents': 900},
        {'date': '2026-12-26', 'label': '26/12', 'spent_cents': 450},
        {'date': '2026-12-27', 'label': '27/12', 'spent_cents': 1500},
        {'date': '2026-12-28', 'label': '28/12', 'spent_cents': 750},
      ];

  @override
  Future<List<Map<String, dynamic>>> listTrash() async => [
        {
          'table': 'transactions',
          'id': 'del1',
          'title': 'Gasto borrado',
          'subtitle': 'expense · Otros',
          'amount_cents': 450,
          'deleted_at': '2026-12-28T10:00:00Z',
        },
      ];
}

void main() {
  testWidgets('Boots cleanly to Onboarding view', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es'});
    await S.setLang('es');
    final repo = _FakeRepo(hasProfile: false);
    await repo.init();
    await tester.pumpWidget(BovedaLocalApp(repo: repo));
    await tester.pumpAndSettle();
    expect(find.text('PersonalBank'), findsOneWidget);
    expect(find.text('Sincronizar desde tu PC'), findsOneWidget);
  });

  testWidgets('Boots cleanly to Dashboard and switches all 5 tabs', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es'});
    await S.setLang('es');
    final repo = _FakeRepo(hasProfile: true);
    await repo.init();
    await tester.pumpWidget(BovedaLocalApp(repo: repo));
    await tester.pumpAndSettle();
    expect(find.text('Resumen'), findsWidgets);

    for (final label in ['Metas', 'Libro', 'Análisis', 'Canasta', 'Ajustes', 'Resumen']) {
      await tester.tap(find.text(label).last);
      await tester.pumpAndSettle();
    }
  });

  testWidgets('Switches between multiple isolated user profiles cleanly', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es'});
    await S.setLang('es');
    final repo = _FakeRepo(hasProfile: true);
    await repo.init();
    await tester.pumpWidget(BovedaLocalApp(repo: repo));
    await tester.pumpAndSettle();

    expect(find.textContaining('Hola, Carlos'), findsOneWidget);

    await tester.tap(find.byKey(const Key('profile_switcher_btn')));
    await tester.pumpAndSettle();
    expect(find.text('Cambiar de Perfil'), findsOneWidget);
    expect(find.text('María'), findsOneWidget);

    await tester.tap(find.text('María'));
    await tester.pumpAndSettle();
    expect(repo.activeProfileSlotId, 'p_other');
    expect(find.textContaining('Hola, María'), findsOneWidget);
  });

  testWidgets('Live bilingual switch ES -> EN updates UI instantly', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es'});
    await S.setLang('es');
    final repo = _FakeRepo(hasProfile: true);
    await repo.init();
    await tester.pumpWidget(BovedaLocalApp(repo: repo));
    await tester.pumpAndSettle();

    expect(find.text('Resumen'), findsWidgets);
    await S.setLang('en');
    await tester.pumpAndSettle();
    expect(find.text('Overview'), findsWidgets);
    expect(find.text('Goals'), findsWidgets);
    expect(S.categoryLabel('Café y Snacks'), 'Coffee & Snacks');
    await S.setLang('es');
  });

  testWidgets('Vault deposit and assign-free sheets open cleanly with typed pots', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es'});
    await S.setLang('es');
    final repo = _FakeRepo(hasProfile: true);
    await repo.init();
    await tester.pumpWidget(BovedaLocalApp(repo: repo));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Metas').last);
    await tester.pumpAndSettle();

    // Tocar "Meter Ahorro" -> debe abrir sin TypeError de covarianza orElse
    await tester.tap(find.text('Meter Ahorro'));
    await tester.pumpAndSettle();
    expect(find.text('Meter Ahorro a Metas'), findsOneWidget);
    expect(find.text('Guardar Ahorro'), findsOneWidget);
    expect(find.textContaining('Error visual'), findsNothing);

    // Cerrar hoja y probar "+ Ahorrar" en una meta específica
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    await tester.tap(find.text('+ Ahorrar').first);
    await tester.pumpAndSettle();
    expect(find.text('Meter Ahorro a Metas'), findsOneWidget);
    expect(find.textContaining('Error visual'), findsNothing);

    // Cerrar hoja y probar "Asignar libre"
    await tester.tapAt(const Offset(10, 10));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Asignar libre').first);
    await tester.pumpAndSettle();
    expect(find.text('Asignar a esta Meta'), findsOneWidget);
    expect(find.textContaining('Error visual'), findsNothing);
  });

  testWidgets('Settings dark mode OLED switch and per-profile PIN lock work cleanly', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es', 'app_theme_mode': 'light'});
    await S.setLang('es');
    await AppTheme.setMode('light');
    final repo = _FakeRepo(hasProfile: true);
    await repo.init();

    // 1. Probar pantalla de Ajustes organizada en sub-pantallas y cambio a Modo Oscuro
    await tester.pumpWidget(BovedaLocalApp(repo: repo));
    await tester.pumpAndSettle();
    expect(find.text('GASTOS RÁPIDOS'), findsOneWidget);
    expect(find.text('Energía Eléctrica'), findsOneWidget);

    await tester.tap(find.byKey(const Key('settings_btn')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('settings_appearance_row')), findsOneWidget);
    expect(find.byKey(const Key('settings_security_row')), findsOneWidget);

    await tester.tap(find.byKey(const Key('settings_appearance_row')));
    await tester.pumpAndSettle();
    expect(find.byKey(const Key('theme_switcher')), findsOneWidget);

    await AppTheme.setMode('dark');
    await tester.pumpAndSettle();
    expect(AppTheme.mode, ThemeMode.dark);
    expect(IosPalette.dark.bg, const Color(0xFF000000));

    // Verificar duración de sesión por defecto de 15 minutos
    expect(await SecurityService.getSessionTimeoutMinutes(), 15);

    // 2. Activar PIN en el perfil y verificar que la app bloquea al abrir hasta ingresar el PIN correcto
    await SecurityService.setCustomPin('default', '4829');
    final repo2 = _FakeRepo(hasProfile: true);
    await repo2.init();
    await tester.pumpWidget(BovedaLocalApp(key: UniqueKey(), repo: repo2));
    await tester.pumpAndSettle();

    expect(find.text('Ingresa tu PIN para desbloquear este perfil'), findsOneWidget);
    for (final d in ['4', '8', '2', '9']) {
      await tester.tap(find.text(d));
      await tester.pump();
    }
    await tester.pumpAndSettle();
    expect(find.text('Resumen'), findsWidgets);

    await SecurityService.disableAllLock('default');
    await AppTheme.setMode('light');
  });

  testWidgets('Onboarding has no prefilled fake numbers & Option A banner opens Paycheck sheet', (tester) async {
    SharedPreferences.setMockInitialValues({'app_lang': 'es'});
    await S.setLang('es');

    // 1. Onboarding manual form must NOT pre-fill 600.00 or 500.00
    final repoOnb = _FakeRepo(hasProfile: false);
    await repoOnb.init();
    await tester.pumpWidget(BovedaLocalApp(repo: repoOnb));
    await tester.pumpAndSettle();
    final switchFinder = find.text('¿Tu saldo de arriba ya incluye el pago de este ciclo?');
    await tester.scrollUntilVisible(switchFinder, 250, scrollable: find.byType(Scrollable).first);
    await tester.pumpAndSettle();

    expect(find.text('600.00'), findsNothing);
    expect(find.text('500.00'), findsNothing);
    expect(switchFinder, findsOneWidget);

    // 2. Dashboard with hasPaycheckInCycle == false shows Option A banner and opens Log Paycheck sheet
    final repoNoPay = _FakeRepo(hasProfile: true, hasPaycheckInCycle: false);
    await repoNoPay.init();
    await tester.pumpWidget(BovedaLocalApp(key: UniqueKey(), repo: repoNoPay));
    await tester.pumpAndSettle();

    expect(find.byKey(const Key('no_paycheck_banner')), findsOneWidget);
    expect(find.text('¿Ya recibiste tu pago de este ciclo?'), findsOneWidget);
    // Con saldo líquido positivo ($515.00), NO debe mostrar disponible negativo falso (-$5.00)
    expect(find.text('-\$5.00'), findsNothing);
    expect(find.text('\$515.00'), findsOneWidget);

    await tester.tap(find.byKey(const Key('log_paycheck_banner_btn')));
    await tester.pumpAndSettle();
    expect(find.text('Recibí mi Pago'), findsOneWidget);
    expect(find.text('Iniciar nuevo ciclo desde esta fecha'), findsOneWidget);
    expect(find.text('Ya estaba en mi saldo actual'), findsOneWidget);
    expect(find.text('Registrar Pago Real'), findsOneWidget);
  });
}
