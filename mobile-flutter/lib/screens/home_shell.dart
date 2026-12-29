import 'dart:io';
import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import '../core/app_theme.dart';
import '../core/i18n.dart';
import '../core/models.dart';
import '../services/boveda_services.dart';
import '../services/reminder_service.dart';
import '../services/security_service.dart';
import '../widgets/charts_widgets.dart';
import 'settings_screen.dart';
import 'trash_backup_screens.dart';

/// Paleta dinámica estilo Apple iOS (Light & OLED True-Black Dark Mode).
class _Ios {
  static IosPalette _p = IosPalette.light;
  static void sync(BuildContext context) => _p = IosPalette.of(context);

  static bool get isDark => _p.isDark;
  static Color get bg => _p.bg;
  static Color get card => _p.card;
  static Color get elevated => _p.elevated;
  static Color get navBar => _p.navBar;
  static Color get segBg => _p.segBg;
  static Color get border => _p.border;
  static Color get ink => _p.ink;
  static Color get muted => _p.muted;
  static Color get subtle => _p.subtle;

  static Color get blue => _p.blue;
  static Color get blueSoft => _p.blueSoft;
  static Color get green => _p.green;
  static Color get greenSoft => _p.greenSoft;
  static Color get amber => _p.amber;
  static Color get amberSoft => _p.amberSoft;
  static Color get red => _p.red;
  static Color get redSoft => _p.redSoft;
  static Color get indigo => _p.indigo;
  static Color get indigoSoft => _p.indigoSoft;
}

class HomeShell extends StatefulWidget {
  final BovedaRepository repo;
  const HomeShell({super.key, required this.repo});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> with WidgetsBindingObserver {
  int _tab = 0;
  bool _loading = true;
  bool _needsOnboarding = false;
  String? _bootError;

  // Seguridad / Bloqueo por perfil (PIN propio + Biometría / PIN del celular)
  bool _initialLockChecked = false;
  bool _locked = false;
  ProfileLockConfig _lockConfig = const ProfileLockConfig();
  UserProfileSlot? _pendingSwitchTarget;
  ProfileLockConfig? _pendingSwitchLockCfg;
  bool _ignoreNextResume = false;
  DateTime? _pausedAt;

  Map<String, dynamic> _balances = {};
  Map<String, dynamic> _analytics = {};
  Map<String, dynamic> _vault = {};
  List<Map<String, Object?>> _txs = [];
  List<Map<String, Object?>> _products = [];
  List<Map<String, dynamic>> _comparisons = [];
  List<Map<String, Object?>> _quickExpenses = [];
  List<Map<String, dynamic>> _last7Days = [];
  int _pendingSync = 0;
  String _ledgerSearch = '';
  String _ledgerTypeFilter = 'all'; // all, expense, income, ant, transfer
  String _ledgerCatFilter = '';
  String _ledgerAccFilter = '';
  int _prodSegment = 0; // 0 = Mis Productos, 1 = Comparador
  int _analyticsSegment = 0; // 0 = Ciclo, 1 = Mes, 2 = Todo
  String _prodSearch = '';
  String _userName = '';
  Map<String, Object?>? _profile;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _reload();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused || state == AppLifecycleState.hidden) {
      _pausedAt ??= DateTime.now();
    } else if (state == AppLifecycleState.resumed && _pausedAt != null) {
      final elapsed = DateTime.now().difference(_pausedAt!);
      _pausedAt = null;
      if (_ignoreNextResume) {
        _ignoreNextResume = false;
        return;
      }
      _checkReLockOnResume(elapsed);
    }
  }

  Future<void> _checkReLockOnResume(Duration elapsed) async {
    if (_loading || _needsOnboarding || _locked || _pendingSwitchTarget != null) return;
    final timeoutMin = await SecurityService.getSessionTimeoutMinutes();
    if (timeoutMin > 0 && elapsed.inMinutes < timeoutMin) return;
    final cfg = await SecurityService.getConfig(widget.repo.activeProfileSlotId);
    if (!mounted) return;
    if (cfg.isProtected) {
      setState(() {
        _lockConfig = cfg;
        _locked = true;
      });
    }
  }

  Future<void> _requestSwitchProfile(UserProfileSlot target) async {
    if (target.id == widget.repo.activeProfileSlotId) return;
    final cfg = await SecurityService.getConfig(target.id);
    if (!mounted) return;
    if (cfg.isProtected) {
      setState(() {
        _pendingSwitchTarget = target;
        _pendingSwitchLockCfg = cfg;
      });
      return;
    }
    await _commitSwitchProfile(target);
  }

  Future<void> _commitSwitchProfile(UserProfileSlot target) async {
    setState(() {
      _loading = true;
      _locked = false;
      _pendingSwitchTarget = null;
      _pendingSwitchLockCfg = null;
      _tab = 0;
    });
    await widget.repo.switchProfile(target.id);
    await _reload(skipLockCheck: true);
    _toast(S.tf('sync.profile_switched', [target.label]));
  }

  Future<void> _reload({bool skipLockCheck = false}) async {
    try {
      await S.init();
      await AppTheme.init();
      await widget.repo.init();
      final prof = await widget.repo.getProfile();
      if (prof != null) {
        Money.setActiveCurrency(prof['currency'] as String?);
      }
      final bal = await widget.repo.getBalancesSummary();
      final an = await widget.repo.getCycleAndMonthlyAnalytics();
      final vlt = await widget.repo.getVaultSummary();
      final txs = await widget.repo.listTransactions(antOnly: false);
      final prods = await widget.repo.listProducts(_prodSearch);
      final comp = await widget.repo.compareBasket(_prodSearch);
      final qes = await widget.repo.listQuickExpenses();
      final days7 = await widget.repo.getLast7DaysSpend();
      final pending = await widget.repo.pendingOutboxCount();

      if (!_initialLockChecked && !skipLockCheck && prof != null) {
        _initialLockChecked = true;
        final cfg = await SecurityService.getConfig(widget.repo.activeProfileSlotId);
        if (cfg.isProtected) {
          _lockConfig = cfg;
          _locked = true;
        }
      }

      if (prof != null) {
        try {
          final todaySum = await widget.repo.getTodayExpensesSummary();
          await ReminderService.refreshIfEnabled(
            todayCount: todaySum['count'] ?? 0,
            todayTotalCents: todaySum['total_cents'] ?? 0,
          );
        } catch (_) {}
      }

      if (!mounted) return;
      setState(() {
        _bootError = null;
        _profile = prof;
        _needsOnboarding = prof == null;
        _userName = (prof?['name'] as String?) ?? '';
        _balances = bal;
        _analytics = an;
        _vault = vlt;
        _txs = txs;
        _products = prods;
        _comparisons = comp;
        _quickExpenses = qes;
        _last7Days = days7;
        _pendingSync = pending;
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _bootError = e.toString();
        _loading = false;
      });
    }
  }

  void _toast(String msg, {bool error = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(msg, style: const TextStyle(fontWeight: FontWeight.w500)),
        behavior: SnackBarBehavior.floating,
        margin: const EdgeInsets.fromLTRB(16, 0, 16, 14),
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        backgroundColor: error ? _Ios.red : _Ios.ink,
      ),
    );
  }

  Future<void> _showIosSheet(Widget child) async {
    await showModalBottomSheet(
      context: context,
      isScrollControlled: true,
      backgroundColor: _Ios.card,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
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
                decoration: BoxDecoration(
                  color: const Color(0xFFD1D1D6),
                  borderRadius: BorderRadius.circular(4),
                ),
              ),
              child,
            ],
          ),
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    _Ios.sync(context);
    if (_loading) {
      return Scaffold(
        backgroundColor: _Ios.bg,
        body: Center(
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              ClipRRect(
                borderRadius: BorderRadius.circular(18),
                child: Image.asset('assets/icons/app_icon.png', width: 64, height: 64),
              ),
              const SizedBox(height: 16),
              const CupertinoActivityIndicator(radius: 13),
            ],
          ),
        ),
      );
    }
    if (_bootError != null) {
      return Scaffold(
        backgroundColor: _Ios.bg,
        body: Center(
          child: Padding(
            padding: const EdgeInsets.all(24),
            child: _iosCard(
              padding: const EdgeInsets.all(20),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(CupertinoIcons.exclamationmark_triangle_fill, color: _Ios.red, size: 36),
                  const SizedBox(height: 10),
                  Text(S.t('app.boot_err'), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                  const SizedBox(height: 6),
                  Text(_bootError!, textAlign: TextAlign.center, style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
                  const SizedBox(height: 16),
                  FilledButton(
                    onPressed: () {
                      setState(() {
                        _loading = true;
                        _bootError = null;
                      });
                      _reload();
                    },
                    child: Text(S.t('app.retry')),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    }
    if (_pendingSwitchTarget != null && _pendingSwitchLockCfg != null) {
      return ProfileLockScreen(
        slot: _pendingSwitchTarget!,
        config: _pendingSwitchLockCfg!,
        isSwitchFlow: true,
        onUnlocked: () => _commitSwitchProfile(_pendingSwitchTarget!),
        onCancelOrSwitch: () => setState(() {
          _pendingSwitchTarget = null;
          _pendingSwitchLockCfg = null;
        }),
      );
    }
    if (_locked) {
      return ProfileLockScreen(
        slot: widget.repo.activeProfileSlot,
        config: _lockConfig,
        onUnlocked: () => setState(() => _locked = false),
        onCancelOrSwitch: widget.repo.profileSlots.length > 1 ? _showProfileSwitcherSheet : null,
      );
    }
    if (_needsOnboarding) {
      return _OnboardingView(
        repo: widget.repo,
        onDone: _reload,
        onSwitchProfile: widget.repo.profileSlots.length > 1 ? _showProfileSwitcherSheet : null,
      );
    }

    final pages = [
      _buildDashboard(),
      _buildVault(),
      _buildLedger(),
      _buildAnalytics(),
      _buildProducts(),
      _buildSync(),
    ];

    final titles = [
      S.t('tab.dashboard'),
      S.t('tab.goals'),
      S.t('tab.ledger_full'),
      S.t('tab.analytics'),
      S.t('tab.products'),
      S.t('tab.settings'),
    ];
    final activeSlot = widget.repo.activeProfileSlot;
    final displayProfileName = _userName.isNotEmpty ? _userName : activeSlot.label;
    final initial = displayProfileName.trim().isNotEmpty ? displayProfileName.trim().substring(0, 1).toUpperCase() : 'P';
    final hasAvatar = activeSlot.avatarPath.isNotEmpty && File(activeSlot.avatarPath).existsSync();

    return Scaffold(
      appBar: AppBar(
        toolbarHeight: 60,
        title: Row(
          children: [
            ClipRRect(
              borderRadius: BorderRadius.circular(9),
              child: Image.asset('assets/icons/app_icon.png', width: 30, height: 30),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    titles[_tab],
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, letterSpacing: -0.5, color: _Ios.ink),
                  ),
                  if (displayProfileName.isNotEmpty && _tab == 0)
                    Text(
                      S.tf('app.hello', [displayProfileName, Money.activeCode]),
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(fontSize: 11.5, color: _Ios.muted, fontWeight: FontWeight.w500),
                    ),
                ],
              ),
            ),
          ],
        ),
        actions: [
          // Selector rápido de perfil (multi-persona con foto local)
          GestureDetector(
            key: const Key('profile_switcher_btn'),
            onTap: _showProfileSwitcherSheet,
            child: Container(
              margin: const EdgeInsets.only(right: 8),
              padding: const EdgeInsets.fromLTRB(5, 4, 8, 4),
              decoration: BoxDecoration(
                color: _Ios.card,
                borderRadius: BorderRadius.circular(20),
                border: Border.all(color: _Ios.border, width: 0.8),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  CircleAvatar(
                    radius: 11,
                    backgroundColor: Color(activeSlot.colorHex),
                    backgroundImage: hasAvatar ? FileImage(File(activeSlot.avatarPath)) : null,
                    child: hasAvatar
                        ? null
                        : Text(
                            initial,
                            style: const TextStyle(color: Colors.white, fontSize: 11, fontWeight: FontWeight.w700),
                          ),
                  ),
                  const SizedBox(width: 5),
                  ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 74),
                    child: Text(
                      displayProfileName,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: _Ios.ink),
                    ),
                  ),
                  const SizedBox(width: 2),
                  Icon(CupertinoIcons.chevron_down, size: 11, color: _Ios.subtle),
                ],
              ),
            ),
          ),
          // Botón dedicado de Ajustes (incluye Modo Oscuro, Perfil, Seguridad, Notificaciones y Sync)
          GestureDetector(
            key: const Key('settings_btn'),
            onTap: () => setState(() => _tab = 5),
            child: Container(
              margin: const EdgeInsets.only(right: 14),
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: _tab == 5 ? _Ios.blueSoft : (_pendingSync > 0 ? _Ios.amberSoft : _Ios.card),
                borderRadius: BorderRadius.circular(20),
                border: Border.all(color: _tab == 5 ? _Ios.blue.withValues(alpha: 0.3) : _Ios.border, width: 0.8),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    CupertinoIcons.gear_alt_fill,
                    size: 14,
                    color: _tab == 5 ? _Ios.blue : (_pendingSync > 0 ? _Ios.amber : _Ios.ink),
                  ),
                  const SizedBox(width: 5),
                  Text(
                    _pendingSync > 0 ? '$_pendingSync' : S.t('tab.settings'),
                    style: TextStyle(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w600,
                      color: _tab == 5 ? _Ios.blue : (_pendingSync > 0 ? _Ios.amber : _Ios.ink),
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ),
      body: RefreshIndicator(
        color: _Ios.blue,
        onRefresh: _reload,
        child: pages[_tab],
      ),
      bottomNavigationBar: _buildIosTabBar(),
    );
  }

  Widget _buildIosTabBar() {
    final items = [
      (CupertinoIcons.square_grid_2x2, CupertinoIcons.square_grid_2x2_fill, S.t('tab.dashboard')),
      (CupertinoIcons.flag, CupertinoIcons.flag_fill, S.t('tab.goals')),
      (CupertinoIcons.doc_text, CupertinoIcons.doc_text_fill, S.t('tab.ledger')),
      (CupertinoIcons.chart_bar_alt_fill, CupertinoIcons.chart_bar_alt_fill, S.t('tab.analytics')),
      (CupertinoIcons.bag, CupertinoIcons.bag_fill, S.t('tab.products')),
    ];
    return Container(
      decoration: BoxDecoration(
        color: _Ios.navBar,
        border: Border(top: BorderSide(color: _Ios.border, width: 0.7)),
      ),
      child: SafeArea(
        top: false,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 6),
          child: Row(
            children: List.generate(items.length, (i) {
              final active = _tab == i;
              final item = items[i];
              return Expanded(
                child: InkWell(
                  borderRadius: BorderRadius.circular(12),
                  onTap: () => setState(() => _tab = i),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(vertical: 4),
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Icon(
                          active ? item.$2 : item.$1,
                          size: 23,
                          color: active ? _Ios.blue : _Ios.subtle,
                        ),
                        const SizedBox(height: 3),
                        Text(
                          item.$3,
                          style: TextStyle(
                            fontSize: 10.5,
                            fontWeight: active ? FontWeight.w600 : FontWeight.w500,
                            color: active ? _Ios.blue : _Ios.subtle,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              );
            }),
          ),
        ),
      ),
    );
  }

  // ======================= 1. DASHBOARD (APPLE WALLET) =======================
  Widget _buildDashboard() {
    final cy = _analytics['cycle'] as PayCycle;
    final ctype = cy.cycleType.toLowerCase();
    final availLabel = ctype == 'mensual'
        ? S.t('dash.avail.monthly')
        : (ctype == 'quincenal' ? S.t('dash.avail.semi') : S.t('dash.avail.biweekly'));
    final incomeLabel = ctype == 'mensual'
        ? S.t('dash.income.monthly')
        : (ctype == 'quincenal' ? S.t('dash.income.semi') : S.t('dash.income.biweekly'));
    final income = (_analytics['cycle_income_cents'] as int?) ?? 0;
    final expectedSal = (_analytics['expected_salary_cents'] as int?) ?? 0;
    final hasPaycheck = (_analytics['has_paycheck_in_cycle'] as bool?) ?? (income > 0);
    final spent = (_analytics['cycle_expenses_cents'] as int?) ?? 0;
    final avail = (_analytics['cycle_available_cents'] as int?) ?? 0;
    final liquidAvail = ((_balances['liquid_available_cents'] as num?) ?? 0).toInt();
    final pendingPayWithFunds = !hasPaycheck && avail < 0 && liquidAvail >= 0;
    final displayAvail = pendingPayWithFunds ? liquidAvail : avail;
    final ant = (_analytics['cycle_ant_cents'] as int?) ?? 0;
    final pct = pendingPayWithFunds ? 0.0 : (income > 0 ? (spent / income).clamp(0.0, 1.0) : 0.0);
    final recent = _txs.take(5).toList();

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
        // Banner Opción A: si aún no se registra un pago real en este ciclo
        if (!hasPaycheck) ...[
          Container(
            key: const Key('no_paycheck_banner'),
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: _Ios.greenSoft,
              borderRadius: BorderRadius.circular(18),
              border: Border.all(color: _Ios.green.withValues(alpha: 0.35), width: 0.9),
            ),
            child: Row(
              children: [
                _iconBadge(CupertinoIcons.money_dollar_circle_fill, _Ios.green, _Ios.card, size: 38),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        S.t('dash.no_paycheck_title'),
                        style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5, color: _Ios.ink),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        expectedSal > 0
                            ? S.tf('dash.no_paycheck_sub_ref', [Money.formatUsd(expectedSal)])
                            : S.t('dash.no_paycheck_sub'),
                        style: TextStyle(fontSize: 11.5, color: _Ios.muted),
                      ),
                      const SizedBox(height: 8),
                      SizedBox(
                        height: 34,
                        child: FilledButton.icon(
                          key: const Key('log_paycheck_banner_btn'),
                          style: FilledButton.styleFrom(
                            backgroundColor: _Ios.green,
                            padding: const EdgeInsets.symmetric(horizontal: 12),
                            textStyle: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w700),
                          ),
                          onPressed: _showPaycheckSheet,
                          icon: const Icon(CupertinoIcons.check_mark_circled_solid, size: 15),
                          label: Text(S.t('dash.no_paycheck_btn')),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: 12),
        ],
        // Hero Card Apple Wallet
        _iosCard(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text(
                    availLabel,
                    style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: _Ios.subtle),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                    decoration: BoxDecoration(color: _Ios.bg, borderRadius: BorderRadius.circular(12)),
                    child: Text(cy.label, style: TextStyle(fontSize: 11, fontWeight: FontWeight.w600, color: _Ios.muted)),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Text(
                Money.formatUsd(displayAvail),
                style: TextStyle(
                  fontSize: 36,
                  fontWeight: FontWeight.w700,
                  letterSpacing: -1.2,
                  color: displayAvail >= 0 ? _Ios.ink : _Ios.red,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
              if (pendingPayWithFunds) ...[
                const SizedBox(height: 3),
                Text(
                  S.tf('dash.pending_pay_caption', [Money.formatUsd(liquidAvail)]),
                  style: TextStyle(fontSize: 11.5, color: _Ios.muted, fontWeight: FontWeight.w500),
                ),
              ],
              const SizedBox(height: 14),
              ClipRRect(
                borderRadius: BorderRadius.circular(6),
                child: LinearProgressIndicator(
                  value: pct,
                  minHeight: 7,
                  backgroundColor: _Ios.bg,
                  color: pct > 0.9 ? _Ios.red : (pct > 0.72 ? _Ios.amber : _Ios.blue),
                ),
              ),
              const SizedBox(height: 16),
              Row(
                children: [
                  Expanded(child: _miniStat(incomeLabel, Money.formatUsd(income), _Ios.green)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat(S.t('dash.spent'), Money.formatUsd(spent), _Ios.ink)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat(S.t('dash.ant'), Money.formatUsd(ant), _Ios.amber)),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),

        // 4 Acciones rápidas (íconos limpios)
        Row(
          children: [
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.minus_circle_fill,
                color: _Ios.blue,
                bg: _Ios.blueSoft,
                label: S.t('dash.act.expense'),
                onTap: _showQuickExpenseSheet,
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.money_dollar_circle_fill,
                color: _Ios.green,
                bg: _Ios.greenSoft,
                label: S.t('dash.act.paycheck'),
                onTap: _showPaycheckSheet,
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.arrow_right_arrow_left,
                color: _Ios.indigo,
                bg: _Ios.indigoSoft,
                label: S.t('dash.act.transfer'),
                onTap: _showTransferSheet,
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.sparkles,
                color: _Ios.amber,
                bg: _Ios.amberSoft,
                label: S.t('dash.act.bonus'),
                onTap: _showBonusSheet,
              ),
            ),
          ],
        ),
        const SizedBox(height: 18),

        // GASTOS RÁPIDOS / RECURRENTES (1 TOQUE CON +)
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            _sectionHeader(S.t('qe.header')),
            GestureDetector(
              onTap: () => _showQuickTemplateSheet(),
              child: Text(S.t('qe.add_btn'), style: TextStyle(color: _Ios.blue, fontSize: 13, fontWeight: FontWeight.w600)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        if (_quickExpenses.isEmpty)
          _iosCard(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
            child: InkWell(
              onTap: () => _showQuickTemplateSheet(),
              child: Row(
                children: [
                  _iconBadge(CupertinoIcons.bolt_fill, _Ios.amber, _Ios.amberSoft, size: 34),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Text(S.t('qe.empty'), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
                  ),
                  Icon(CupertinoIcons.plus_circle_fill, color: _Ios.blue, size: 22),
                ],
              ),
            ),
          )
        else
          SizedBox(
            height: 76,
            child: ListView.separated(
              scrollDirection: Axis.horizontal,
              itemCount: _quickExpenses.length,
              separatorBuilder: (_, __) => const SizedBox(width: 10),
              itemBuilder: (_, i) {
                final q = _quickExpenses[i];
                final qAmt = ((q['amount_cents'] as num?) ?? 0).toInt();
                final qName = (q['name'] as String?) ?? '';
                final qCat = (q['category'] as String?) ?? 'Otros';
                return _iosCard(
                  padding: const EdgeInsets.fromLTRB(12, 10, 8, 10),
                  child: Row(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      GestureDetector(
                        onTap: () => _showQuickTemplateSheet(existing: q),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: [
                            Text(qName, style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5, color: _Ios.ink)),
                            const SizedBox(height: 2),
                            Text(
                              '${Money.formatUsd(qAmt)} · ${S.categoryLabel(qCat)}',
                              style: TextStyle(fontSize: 11, color: _Ios.muted),
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(width: 10),
                      GestureDetector(
                        onTap: () async {
                          final txId = await widget.repo.triggerQuickExpense(q);
                          await _reload();
                          if (!mounted) return;
                          ScaffoldMessenger.of(context).showSnackBar(
                            SnackBar(
                              content: Text(S.tf('qe.logged_toast', [qName, Money.formatUsd(qAmt)])),
                              behavior: SnackBarBehavior.floating,
                              backgroundColor: _Ios.ink,
                              action: txId != null
                                  ? SnackBarAction(
                                      label: S.t('qe.undo'),
                                      textColor: _Ios.amber,
                                      onPressed: () async {
                                        await widget.repo.deleteTransaction(txId);
                                        await _reload();
                                      },
                                    )
                                  : null,
                            ),
                          );
                        },
                        child: Container(
                          width: 34,
                          height: 34,
                          decoration: BoxDecoration(color: _Ios.blue, borderRadius: BorderRadius.circular(11)),
                          child: const Icon(CupertinoIcons.plus, color: Colors.white, size: 19),
                        ),
                      ),
                    ],
                  ),
                );
              },
            ),
          ),
        const SizedBox(height: 18),

        _sectionHeader(S.t('dash.your_accounts')),
        const SizedBox(height: 8),
        GridView.count(
          crossAxisCount: 2,
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          childAspectRatio: 1.55,
          crossAxisSpacing: 10,
          mainAxisSpacing: 10,
          children: [
            _accountTile(
              title: S.t('acc.cash'),
              amount: Money.formatUsd(_balances['cash_cents'] ?? 0),
              sub: S.t('dash.cash_sub'),
              icon: CupertinoIcons.money_dollar_circle_fill,
              iconColor: _Ios.green,
              iconBg: _Ios.greenSoft,
            ),
            _accountTile(
              title: S.t('acc.debit'),
              amount: Money.formatUsd(_balances['debit_cents'] ?? 0),
              sub: S.t('dash.debit_sub'),
              icon: CupertinoIcons.creditcard_fill,
              iconColor: _Ios.blue,
              iconBg: _Ios.blueSoft,
            ),
            _accountTile(
              title: S.t('acc.credit'),
              amount: Money.formatUsd(_balances['credit_debt_cents'] ?? 0),
              amountColor: _Ios.red,
              sub: S.tf('dash.credit_sub', [Money.formatUsd(_balances['credit_available_cents'] ?? 0)]),
              icon: CupertinoIcons.creditcard,
              iconColor: _Ios.red,
              iconBg: _Ios.redSoft,
            ),
            GestureDetector(
              onTap: () => setState(() => _tab = 1),
              child: _accountTile(
                title: S.t('tab.goals'),
                amount: Money.formatUsd(((_balances['savings_cents'] as int?) ?? 0) + ((_vault['total_saved_cents'] as int?) ?? 0)),
                sub: S.tf('dash.goals_sub', [Money.formatUsd((_vault['total_saved_cents'] as int?) ?? 0)]),
                icon: CupertinoIcons.flag_fill,
                iconColor: _Ios.indigo,
                iconBg: _Ios.indigoSoft,
              ),
            ),
          ],
        ),
        const SizedBox(height: 20),

        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            _sectionHeader(S.t('dash.recent')),
            GestureDetector(
              onTap: () => setState(() => _tab = 2),
              child: Text(S.t('dash.see_all'), style: TextStyle(color: _Ios.blue, fontSize: 13, fontWeight: FontWeight.w600)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        _iosCard(
          padding: EdgeInsets.zero,
          child: recent.isEmpty
              ? Padding(
                  padding: const EdgeInsets.all(24),
                  child: Center(
                    child: Text(S.t('dash.no_txs'),
                        textAlign: TextAlign.center, style: TextStyle(color: _Ios.muted, fontSize: 13)),
                  ),
                )
              : Column(
                  children: List.generate(recent.length, (i) {
                    return Column(
                      children: [
                        _txRow(recent[i], allowEditDelete: true),
                        if (i < recent.length - 1)
                          const Divider(indent: 62, height: 1),
                      ],
                    );
                  }),
                ),
        ),
      ],
    );
  }

  // ======================= 2. METAS (CUENTAS DE AHORRO Y OBJETIVOS) =======================
  Widget _buildVault() {
    final totalSaved = (_vault['total_saved_cents'] as int?) ?? 0;
    final savedMonth = (_vault['saved_this_month_cents'] as int?) ?? 0;
    final totalTarget = (_vault['total_target_cents'] as int?) ?? 0;
    final pots = (_vault['pots'] as List?) ?? [];
    final moves = (_vault['movements'] as List?) ?? [];
    final pct = totalTarget > 0 ? (totalSaved / totalTarget).clamp(0.0, 1.0) : (totalSaved > 0 ? 1.0 : 0.0);

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
        _iosCard(
          padding: const EdgeInsets.all(20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(S.t('goals.hero_kicker'),
                  style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: _Ios.subtle)),
              const SizedBox(height: 8),
              Text(
                Money.formatUsd(totalSaved),
                style: TextStyle(fontSize: 36, fontWeight: FontWeight.w700, letterSpacing: -1.2, color: _Ios.green, fontFeatures: const [FontFeature.tabularFigures()]),
              ),
              Text(
                S.tf('goals.hero_sub', [Money.formatUsd(savedMonth)]),
                style: TextStyle(color: _Ios.muted, fontSize: 12),
              ),
              const SizedBox(height: 14),
              ClipRRect(
                borderRadius: BorderRadius.circular(6),
                child: LinearProgressIndicator(
                  value: pct,
                  minHeight: 7,
                  backgroundColor: _Ios.bg,
                  color: _Ios.green,
                ),
              ),
              const SizedBox(height: 16),
              Row(
                children: [
                  Expanded(
                    child: FilledButton.icon(
                      style: FilledButton.styleFrom(padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 13)),
                      onPressed: () => _showPotSheet(),
                      icon: const Icon(CupertinoIcons.add, size: 17),
                      label: Text(S.t('goals.new_acc'), maxLines: 1, overflow: TextOverflow.ellipsis),
                    ),
                  ),
                  if (pots.isNotEmpty) ...[
                    const SizedBox(width: 10),
                    Expanded(
                      child: OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 13)),
                        onPressed: () => _showVaultMoveSheet('deposit'),
                        icon: const Icon(CupertinoIcons.arrow_down_to_line, size: 16),
                        label: Text(S.t('goals.add_savings'), maxLines: 1, overflow: TextOverflow.ellipsis),
                      ),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        _sectionHeader(S.t('goals.section_accs')),
        const SizedBox(height: 8),
        if (pots.isEmpty)
          _iosCard(
            padding: const EdgeInsets.all(22),
            child: Column(
              children: [
                Icon(CupertinoIcons.shield_lefthalf_fill, size: 36, color: _Ios.green),
                const SizedBox(height: 10),
                Text(S.t('goals.empty_title'), style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 15)),
                const SizedBox(height: 4),
                Text(
                  S.t('goals.empty_sub'),
                  textAlign: TextAlign.center,
                  style: TextStyle(color: _Ios.muted, fontSize: 12.5),
                ),
              ],
            ),
          )
        else
          ...pots.map((p) {
            final bal = ((p['current_balance_cents'] as num?) ?? 0).toInt();
            final target = ((p['target_cents'] as num?) ?? 0).toInt();
            final mDep = ((p['deposited_this_month_cents'] as num?) ?? 0).toInt();
            final unassigned = ((p['unassigned_cents'] as num?) ?? bal).toInt();
            final loc = (p['location_note'] as String?) ?? '';
            final potGoals = (p['goals'] as List?) ?? [];
            final pPct = target > 0 ? (bal / target).clamp(0.0, 1.0) : 1.0;

            return Padding(
              padding: const EdgeInsets.only(bottom: 12),
              child: _iosCard(
                padding: const EdgeInsets.all(16),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        _iconBadge(CupertinoIcons.shield_lefthalf_fill, _Ios.green, _Ios.greenSoft),
                        const SizedBox(width: 12),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(p['name'] as String, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5)),
                              Text(loc.isEmpty ? S.t('goals.separate_acc') : loc, style: TextStyle(color: _Ios.muted, fontSize: 12)),
                            ],
                          ),
                        ),
                        Text(
                          Money.formatUsd(bal),
                          style: TextStyle(fontSize: 19, fontWeight: FontWeight.w700, color: _Ios.green, fontFeatures: [FontFeature.tabularFigures()]),
                        ),
                      ],
                    ),
                    if (target > 0) ...[
                      const SizedBox(height: 10),
                      ClipRRect(
                        borderRadius: BorderRadius.circular(5),
                        child: LinearProgressIndicator(value: pPct, minHeight: 6, backgroundColor: _Ios.bg, color: _Ios.green),
                      ),
                      const SizedBox(height: 4),
                      Text(
                        '${potGoals.isNotEmpty ? S.t('goals.total_goals') : S.t('goals.meta_single')}: ${Money.formatUsd(target)} · ${S.tf('goals.this_month', [Money.formatUsd(mDep)])}',
                        style: TextStyle(fontSize: 11.5, color: _Ios.subtle),
                      ),
                    ] else ...[
                      const SizedBox(height: 6),
                      Text(S.tf('goals.month_added', [Money.formatUsd(mDep)]), style: TextStyle(fontSize: 11.5, color: _Ios.subtle)),
                    ],

                    // Sub-metas dentro de este mismo chanchito
                    if (potGoals.isNotEmpty) ...[
                      const SizedBox(height: 12),
                      Container(
                        padding: const EdgeInsets.all(12),
                        decoration: BoxDecoration(
                          color: _Ios.bg,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Text(
                                  S.tf('goals.in_account', [potGoals.length]),
                                  style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, letterSpacing: 0.5, color: _Ios.subtle),
                                ),
                                Text(
                                  unassigned >= 0
                                      ? S.tf('goals.free', [Money.formatUsd(unassigned)])
                                      : S.tf('goals.short', [Money.formatUsd(unassigned.abs())]),
                                  style: TextStyle(
                                    fontSize: 11,
                                    fontWeight: FontWeight.w600,
                                    color: unassigned >= 0 ? _Ios.muted : _Ios.amber,
                                  ),
                                ),
                              ],
                            ),
                            const SizedBox(height: 8),
                            ...potGoals.asMap().entries.map((entry) {
                              final g = Map<String, dynamic>.from(entry.value as Map);
                              final gAlloc = ((g['allocated_cents'] as num?) ?? 0).toInt();
                              final gTarget = ((g['target_cents'] as num?) ?? 0).toInt();
                              final gRem = ((g['remaining_cents'] as num?) ?? (gTarget > gAlloc ? gTarget - gAlloc : 0)).toInt();
                              final gPctDouble = ((g['progress_pct'] as num?) ?? (gTarget > 0 ? (gAlloc * 100.0) / gTarget : 0.0)).toDouble().clamp(0.0, 100.0);
                              final gPct = (gPctDouble / 100.0).clamp(0.0, 1.0);
                              final gDone = gPctDouble >= 100.0;
                              final gPctLabel = gDone
                                  ? '100% ✓'
                                  : (gPctDouble == gPctDouble.roundToDouble()
                                      ? '${gPctDouble.round()}%'
                                      : '${gPctDouble.toStringAsFixed(1)}%');
                              return Padding(
                                padding: EdgeInsets.only(bottom: entry.key < potGoals.length - 1 ? 8 : 0),
                                child: Material(
                                  color: _Ios.card,
                                  shape: RoundedRectangleBorder(
                                    borderRadius: BorderRadius.circular(11),
                                    side: BorderSide(color: _Ios.border, width: 0.7),
                                  ),
                                  clipBehavior: Clip.antiAlias,
                                  child: InkWell(
                                    onTap: () => _showGoalSheet(Map<String, dynamic>.from(p as Map), existing: g),
                                    child: Padding(
                                      padding: const EdgeInsets.all(10),
                                      child: Column(
                                        crossAxisAlignment: CrossAxisAlignment.start,
                                        children: [
                                          Row(
                                            children: [
                                              Expanded(
                                                child: Text(
                                                  g['name'] as String,
                                                  maxLines: 1,
                                                  overflow: TextOverflow.ellipsis,
                                                  style: TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5, color: _Ios.ink),
                                                ),
                                              ),
                                              const SizedBox(width: 6),
                                              if (unassigned > 0) ...[
                                                GestureDetector(
                                                  onTap: () => _showAssignFreeSheet(Map<String, dynamic>.from(p as Map), g, unassigned),
                                                  child: Container(
                                                    padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                                                    decoration: BoxDecoration(
                                                      color: _Ios.indigoSoft,
                                                      borderRadius: BorderRadius.circular(9),
                                                    ),
                                                    child: Text(
                                                      S.t('goals.btn_assign_free'),
                                                      style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, color: _Ios.indigo),
                                                    ),
                                                  ),
                                                ),
                                                const SizedBox(width: 5),
                                              ],
                                              GestureDetector(
                                                onTap: () => _showVaultMoveSheet(
                                                  'deposit',
                                                  preselectPotId: p['id'] as String,
                                                  preselectGoalId: g['id'] as String,
                                                ),
                                                child: Container(
                                                  padding: const EdgeInsets.symmetric(horizontal: 7, vertical: 3),
                                                  decoration: BoxDecoration(
                                                    color: _Ios.greenSoft,
                                                    borderRadius: BorderRadius.circular(9),
                                                  ),
                                                  child: Text(
                                                    S.t('goals.btn_save_small'),
                                                    style: TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, color: _Ios.green),
                                                  ),
                                                ),
                                              ),
                                              const SizedBox(width: 6),
                                              Container(
                                                padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
                                                decoration: BoxDecoration(
                                                  color: gDone ? _Ios.greenSoft : _Ios.blueSoft,
                                                  borderRadius: BorderRadius.circular(10),
                                                ),
                                                child: Text(
                                                  gPctLabel,
                                                  style: TextStyle(
                                                    fontSize: 11.5,
                                                    fontWeight: FontWeight.w700,
                                                    color: gDone ? _Ios.green : _Ios.blue,
                                                    fontFeatures: const [FontFeature.tabularFigures()],
                                                  ),
                                                ),
                                              ),
                                            ],
                                          ),
                                          const SizedBox(height: 6),
                                          ClipRRect(
                                            borderRadius: BorderRadius.circular(4),
                                            child: LinearProgressIndicator(
                                              value: gPct,
                                              minHeight: 6,
                                              backgroundColor: _Ios.bg,
                                              color: gDone ? _Ios.green : _Ios.blue,
                                            ),
                                          ),
                                          const SizedBox(height: 5),
                                          Row(
                                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                                            children: [
                                              Text(
                                                S.tf('goals.assigned_of', [Money.formatUsd(gAlloc), Money.formatUsd(gTarget)]),
                                                style: TextStyle(fontSize: 11, color: _Ios.muted),
                                              ),
                                              Text(
                                                gDone ? S.t('goals.reached') : S.tf('goals.remaining', [Money.formatUsd(gRem)]),
                                                style: TextStyle(
                                                  fontSize: 11,
                                                  fontWeight: FontWeight.w600,
                                                  color: gDone ? _Ios.green : _Ios.subtle,
                                                ),
                                              ),
                                            ],
                                          ),
                                        ],
                                      ),
                                    ),
                                  ),
                                ),
                              );
                            }),
                          ],
                        ),
                      ),
                    ],

                    const SizedBox(height: 12),
                    Row(
                      children: [
                        Expanded(
                          child: _presetPill(S.t('goals.pill_deposit'), _Ios.greenSoft, _Ios.green, () => _showVaultMoveSheet('deposit', preselectPotId: p['id'] as String)),
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: _presetPill(S.t('goals.pill_withdraw'), _Ios.amberSoft, _Ios.amber, () => _showVaultMoveSheet('withdraw', preselectPotId: p['id'] as String)),
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: _presetPill(S.t('goals.pill_goal'), _Ios.blueSoft, _Ios.blue, () => _showGoalSheet(Map<String, dynamic>.from(p as Map))),
                        ),
                        const SizedBox(width: 4),
                        IconButton(
                          tooltip: S.t('goals.edit_acc_tip'),
                          icon: Icon(CupertinoIcons.pencil, size: 17, color: _Ios.muted),
                          onPressed: () => _showPotSheet(existing: p),
                        ),
                        IconButton(
                          tooltip: S.t('goals.del_acc_tip'),
                          icon: Icon(CupertinoIcons.trash, size: 17, color: _Ios.red),
                          onPressed: () async {
                            await widget.repo.deleteSavingsPot(p['id'] as String);
                            _reload();
                            _toast(S.t('goals.toast_acc_del'));
                          },
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            );
          }),

        if (moves.isNotEmpty) ...[
          const SizedBox(height: 14),
          _sectionHeader(S.t('goals.history')),
          const SizedBox(height: 8),
          _iosCard(
            padding: EdgeInsets.zero,
            child: Column(
              children: List.generate(moves.take(15).length, (i) {
                final m = moves[i];
                final dep = m['move_type'] == 'deposit';
                final rawOcc = (m['occurred_at'] as String?) ?? '';
                final shortOcc = (rawOcc.length >= 16 ? rawOcc.substring(0, 16) : rawOcc).replaceAll('T', ' ');
                final gName = (m['goal_name'] as String?) ?? '';
                return Column(
                  children: [
                    ListTile(
                      leading: _iconBadge(
                        dep ? CupertinoIcons.arrow_down_circle_fill : CupertinoIcons.arrow_up_circle_fill,
                        dep ? _Ios.green : _Ios.amber,
                        dep ? _Ios.greenSoft : _Ios.amberSoft,
                      ),
                      title: Text('${m['pot_name']} · ${m['note']}', maxLines: 1, overflow: TextOverflow.ellipsis,
                          style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                      subtitle: Text(gName.isEmpty ? shortOcc : S.tf('goals.meta_prefix', [gName, shortOcc]),
                          style: TextStyle(color: _Ios.subtle, fontSize: 12)),
                      trailing: Text(
                        '${dep ? "+" : "-"}${Money.formatUsd(((m['amount_cents'] as num?) ?? 0).toInt())}',
                        style: TextStyle(fontWeight: FontWeight.w700, color: dep ? _Ios.green : _Ios.amber),
                      ),
                    ),
                    if (i < moves.take(15).length - 1) const Divider(indent: 62, height: 1),
                  ],
                );
              }),
            ),
          ),
        ],
      ],
    );
  }

  Future<void> _showGoalSheet(Map<String, dynamic> pot, {Map<String, dynamic>? existing}) async {
    final name = TextEditingController(text: existing?['name'] as String? ?? '');
    final target = TextEditingController(
      text: existing != null ? Money.formatPlain(((existing['target_cents'] as num?) ?? 0).toInt()) : '',
    );
    final alloc = TextEditingController(
      text: existing != null ? Money.formatPlain(((existing['allocated_cents'] as num?) ?? 0).toInt()) : '0.00',
    );
    final note = TextEditingController(text: existing?['note'] as String? ?? '');
    final potBal = ((pot['current_balance_cents'] as num?) ?? 0).toInt();
    final potFree = ((pot['unassigned_cents'] as num?) ?? potBal).toInt() +
        (existing != null ? ((existing['allocated_cents'] as num?) ?? 0).toInt() : 0);

    await _showIosSheet(
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(existing == null ? S.tf('goals.sheet.new_goal', [pot['name']]) : S.t('goals.sheet.edit_goal'),
              style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
          Text(
            S.tf('goals.sheet.acc_free', [Money.formatUsd(potBal), Money.formatUsd(potFree < 0 ? 0 : potFree)]),
            style: TextStyle(color: _Ios.muted, fontSize: 12.5),
          ),
          const SizedBox(height: 14),
          TextField(controller: name, autofocus: existing == null, decoration: InputDecoration(labelText: S.t('goals.sheet.goal_name'), hintText: S.t('goals.sheet.goal_hint'))),
          const SizedBox(height: 10),
          TextField(
            controller: target,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: S.tf('goals.sheet.target', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: alloc,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: S.tf('goals.sheet.alloc', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(controller: note, decoration: InputDecoration(labelText: S.t('goals.sheet.note'))),
          const SizedBox(height: 16),
          Row(
            children: [
              if (existing != null) ...[
                OutlinedButton(
                  style: OutlinedButton.styleFrom(foregroundColor: _Ios.red),
                  onPressed: () async {
                    await widget.repo.deleteSavingsGoal(existing['id'] as String);
                    if (mounted) Navigator.pop(context);
                    _reload();
                    _toast(S.t('goals.toast_goal_del'));
                  },
                  child: Text(S.t('goals.sheet.btn_del')),
                ),
                const SizedBox(width: 10),
              ],
              Expanded(
                child: FilledButton(
                  onPressed: () async {
                    if (name.text.trim().isEmpty) return;
                    await widget.repo.upsertSavingsGoal(
                      id: existing?['id'] as String?,
                      potId: pot['id'] as String,
                      name: name.text,
                      targetCents: Money.parseUsdToCents(target.text),
                      allocatedCents: Money.parseUsdToCents(alloc.text),
                      note: note.text,
                    );
                    if (mounted) Navigator.pop(context);
                    _reload();
                    _toast(existing == null ? S.t('goals.toast_goal_add') : S.t('goals.toast_goal_upd'));
                  },
                  child: Text(existing == null ? S.t('goals.sheet.btn_add_goal') : S.t('goals.sheet.btn_save_goal')),
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }

  Future<void> _showPotSheet({Map<String, dynamic>? existing}) async {
    final name = TextEditingController(text: existing?['name'] as String? ?? '');
    final loc = TextEditingController(text: existing?['location_note'] as String? ?? '');
    final open = TextEditingController(
      text: existing != null ? Money.formatPlain(((existing['opening_balance_cents'] as num?) ?? 0).toInt()) : '0.00',
    );
    final existingGoals = (existing?['goals'] as List?) ?? [];
    final target = TextEditingController(
      text: existing != null && existingGoals.isEmpty && (((existing['target_cents'] as num?) ?? 0).toInt() > 0)
          ? Money.formatPlain(((existing['target_cents'] as num?) ?? 0).toInt())
          : '',
    );

    await _showIosSheet(
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(existing == null ? S.t('goals.sheet.new_acc') : S.t('goals.sheet.edit_acc'),
              style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
          Text(S.t('goals.sheet.acc_desc'),
              style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
          const SizedBox(height: 14),
          TextField(controller: name, decoration: InputDecoration(labelText: S.t('goals.sheet.acc_name'), hintText: S.t('goals.sheet.acc_name_hint'))),
          const SizedBox(height: 10),
          TextField(controller: loc, decoration: InputDecoration(labelText: S.t('goals.sheet.acc_loc'), hintText: S.t('goals.sheet.acc_loc_hint'))),
          const SizedBox(height: 10),
          TextField(
            controller: open,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: S.tf('goals.sheet.acc_open', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: target,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: S.t('goals.sheet.acc_target_opt'), hintText: '100.00'),
          ),
          const SizedBox(height: 16),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: () async {
                if (name.text.trim().isEmpty) return;
                await widget.repo.upsertSavingsPot(
                  id: existing?['id'] as String?,
                  name: name.text,
                  locationNote: loc.text,
                  openingBalanceCents: Money.parseUsdToCents(open.text),
                  targetCents: Money.parseUsdToCents(target.text),
                );
                if (mounted) Navigator.pop(context);
                _reload();
                _toast(existing == null ? S.t('goals.toast_acc_add') : S.t('goals.toast_acc_upd'));
              },
              child: Text(S.t('goals.sheet.btn_save_acc')),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _showAssignFreeSheet(Map<String, dynamic> pot, Map<String, dynamic> goal, int freeCents) async {
    final amt = TextEditingController(text: Money.formatPlain(freeCents));
    await _showIosSheet(
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(S.tf('goals.assign_free_title', [goal['name']]), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
          Text(S.tf('goals.assign_free_sub', [Money.formatUsd(freeCents)]), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
          const SizedBox(height: 14),
          TextField(
            controller: amt,
            autofocus: true,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
            decoration: InputDecoration(labelText: S.tf('goals.sheet.amount', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 16),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: () async {
                final addCents = Money.parseUsdToCents(amt.text);
                if (addCents <= 0) return;
                if (addCents > freeCents) {
                  _toast(S.tf('goals.assign_free_over', [Money.formatUsd(freeCents)]), error: true);
                  return;
                }
                final curAlloc = ((goal['allocated_cents'] as num?) ?? 0).toInt();
                await widget.repo.upsertSavingsGoal(
                  id: goal['id'] as String,
                  potId: pot['id'] as String,
                  name: goal['name'] as String,
                  targetCents: ((goal['target_cents'] as num?) ?? 0).toInt(),
                  allocatedCents: curAlloc + addCents,
                  note: (goal['note'] as String?) ?? '',
                );
                if (mounted) Navigator.pop(context);
                _reload();
                _toast(S.tf('goals.assign_free_ok', [goal['name']]));
              },
              child: Text(S.t('goals.assign_free_btn')),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _showVaultMoveSheet(String moveType, {String? preselectPotId, String? preselectGoalId}) async {
    final pots = ((_vault['pots'] as List?) ?? [])
        .map((e) => Map<String, dynamic>.from(e as Map))
        .toList();
    if (pots.isEmpty) return;
    final accs = ((_balances['accounts'] as List?) ?? [])
        .map((e) => Map<String, dynamic>.from(e as Map))
        .where((a) => a['account_type'] == 'cash' || a['account_type'] == 'debit')
        .toList();
    final isDep = moveType == 'deposit';
    var potId = (preselectPotId != null && pots.any((p) => p['id'] == preselectPotId))
        ? preselectPotId
        : (pots.first['id'] as String);
    var goalId = preselectGoalId ?? '';
    var srcId = ''; // '' = Otra cuenta / Externo
    final amt = TextEditingController();
    final note = TextEditingController(text: isDep ? S.t('goals.sheet.dep_note_def') : S.t('goals.sheet.wdr_note_def'));

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) {
          Map<String, dynamic> activePot = pots.first;
          for (final p in pots) {
            if (p['id'] == potId) {
              activePot = p;
              break;
            }
          }
          final potGoals = ((activePot['goals'] as List?) ?? [])
              .map((e) => Map<String, dynamic>.from(e as Map))
              .toList();
          if (goalId.isNotEmpty && !potGoals.any((g) => g['id'] == goalId)) {
            goalId = '';
          }
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(isDep ? S.t('goals.sheet.dep_title') : S.t('goals.sheet.wdr_title'),
                  style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
              const SizedBox(height: 14),
              DropdownButtonFormField<String>(
                key: ValueKey('pot_$potId'),
                isExpanded: true,
                initialValue: pots.any((p) => p['id'] == potId) ? potId : null,
                items: pots.map((p) => DropdownMenuItem<String>(
                  value: p['id'] as String,
                  child: Text(
                    '${p['name']} (${Money.formatUsd(((p['current_balance_cents'] as num?) ?? 0).toInt())})',
                    overflow: TextOverflow.ellipsis,
                  ),
                )).toList(),
                onChanged: (v) => setS(() {
                  potId = v ?? potId;
                  goalId = '';
                }),
                decoration: InputDecoration(labelText: S.t('goals.sheet.acc_label')),
              ),
              if (potGoals.isNotEmpty) ...[
                const SizedBox(height: 10),
                DropdownButtonFormField<String>(
                  key: ValueKey('goal_${potId}_$goalId'),
                  isExpanded: true,
                  initialValue: goalId,
                  items: [
                    DropdownMenuItem<String>(
                      value: '',
                      child: Text(S.t('goals.sheet.no_goal'), overflow: TextOverflow.ellipsis),
                    ),
                    ...potGoals.map((g) => DropdownMenuItem<String>(
                          value: g['id'] as String,
                          child: Text(
                            '${g['name']} (${Money.formatUsd(((g['allocated_cents'] as num?) ?? 0).toInt())} / ${Money.formatUsd(((g['target_cents'] as num?) ?? 0).toInt())})',
                            overflow: TextOverflow.ellipsis,
                          ),
                        )),
                  ],
                  onChanged: (v) => setS(() => goalId = v ?? ''),
                  decoration: InputDecoration(labelText: isDep ? S.t('goals.sheet.q_goal_dep') : S.t('goals.sheet.q_goal_wdr')),
                ),
              ],
              const SizedBox(height: 10),
              TextField(
                controller: amt,
                autofocus: true,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
                decoration: InputDecoration(labelText: S.tf('goals.sheet.amount', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
              ),
              const SizedBox(height: 10),
              DropdownButtonFormField<String>(
                key: ValueKey('src_$srcId'),
                isExpanded: true,
                initialValue: srcId,
                items: [
                  DropdownMenuItem<String>(
                    value: '',
                    child: Text(S.t('goals.sheet.ext_src'), overflow: TextOverflow.ellipsis),
                  ),
                  ...accs.map((a) => DropdownMenuItem<String>(
                        value: a['id'] as String,
                        child: Text(
                          S.tf(isDep ? 'goals.sheet.from_acc' : 'goals.sheet.to_acc', [S.accountNameLabel(a['name'] as String?)]),
                          overflow: TextOverflow.ellipsis,
                        ),
                      )),
                ],
                onChanged: (v) => setS(() => srcId = v ?? ''),
                decoration: InputDecoration(labelText: isDep ? S.t('goals.sheet.q_from') : S.t('goals.sheet.q_to')),
              ),
              const SizedBox(height: 10),
              TextField(controller: note, decoration: InputDecoration(labelText: S.t('goals.sheet.note_lbl'))),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: FilledButton(
                  onPressed: () async {
                    final c = Money.parseUsdToCents(amt.text);
                    if (c <= 0) return;
                    await widget.repo.recordVaultMovement(
                      potId: potId,
                      goalId: goalId.isEmpty ? null : goalId,
                      moveType: moveType,
                      amountCents: c,
                      note: note.text,
                      sourceAccountId: srcId.isEmpty ? null : srcId,
                    );
                    if (ctx.mounted) Navigator.pop(ctx);
                    _reload();
                    _toast(isDep ? S.t('goals.toast_dep') : S.t('goals.toast_wdr'));
                  },
                  child: Text(isDep ? S.t('goals.sheet.btn_dep') : S.t('goals.sheet.btn_wdr')),
                ),
              ),
            ],
          );
        },
      ),
    );
  }

  // ======================= 3. LIBRO MAYOR (BUSCADOR + FILTROS + PAPELERA) =======================
  Widget _buildLedger() {
    final accs = ((_balances['accounts'] as List?) ?? []).map((e) => Map<String, dynamic>.from(e as Map)).toList();
    final q = _ledgerSearch.trim().toLowerCase();
    final filtered = _txs.where((t) {
      final type = (t['tx_type'] as String?) ?? 'expense';
      final isAnt = ((t['is_ant_expense'] as num?) ?? 0).toInt() == 1;
      final cat = (t['category'] as String?) ?? '';
      final accId = (t['account_id'] as String?) ?? '';
      if (_ledgerTypeFilter == 'expense' && type != 'expense') return false;
      if (_ledgerTypeFilter == 'income' && type != 'income' && type != 'bonus') return false;
      if (_ledgerTypeFilter == 'ant' && !isAnt) return false;
      if (_ledgerTypeFilter == 'transfer' && type != 'transfer') return false;
      if (_ledgerCatFilter.isNotEmpty && cat != _ledgerCatFilter) return false;
      if (_ledgerAccFilter.isNotEmpty && accId != _ledgerAccFilter) return false;
      if (q.isNotEmpty) {
        final desc = ((t['description'] as String?) ?? '').toLowerCase();
        final note = ((t['audit_note'] as String?) ?? '').toLowerCase();
        final catLoc = S.categoryLabel(cat).toLowerCase();
        if (!desc.contains(q) && !note.contains(q) && !cat.toLowerCase().contains(q) && !catLoc.contains(q)) {
          return false;
        }
      }
      return true;
    }).toList();

    final filterChips = [
      ('all', S.t('ledger.filter_all')),
      ('expense', S.t('ledger.filter_exp')),
      ('ant', S.t('ledger.filter_ant')),
      ('income', S.t('ledger.filter_inc')),
      ('transfer', S.t('ledger.filter_tr')),
    ];

    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 8),
          child: Column(
            children: [
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      decoration: InputDecoration(
                        hintText: S.t('ledger.search_hint'),
                        prefixIcon: Icon(CupertinoIcons.search, size: 18, color: _Ios.subtle),
                        fillColor: _Ios.card,
                      ),
                      onChanged: (v) => setState(() => _ledgerSearch = v),
                    ),
                  ),
                  const SizedBox(width: 8),
                  _circleIconBtn(CupertinoIcons.trash, _Ios.amberSoft, _Ios.amber, () {
                    Navigator.push(
                      context,
                      CupertinoPageRoute(
                        builder: (_) => TrashScreen(repo: widget.repo, onChanged: _reload, onToast: _toast),
                      ),
                    );
                  }),
                  const SizedBox(width: 8),
                  _circleIconBtn(CupertinoIcons.plus, _Ios.blue, Colors.white, _showQuickExpenseSheet),
                ],
              ),
              const SizedBox(height: 8),
              SizedBox(
                height: 34,
                child: ListView.separated(
                  scrollDirection: Axis.horizontal,
                  itemCount: filterChips.length,
                  separatorBuilder: (_, __) => const SizedBox(width: 6),
                  itemBuilder: (_, i) {
                    final f = filterChips[i];
                    final sel = _ledgerTypeFilter == f.$1;
                    return GestureDetector(
                      onTap: () => setState(() => _ledgerTypeFilter = f.$1),
                      child: Container(
                        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
                        decoration: BoxDecoration(
                          color: sel ? _Ios.blue : _Ios.card,
                          borderRadius: BorderRadius.circular(18),
                          border: Border.all(color: sel ? _Ios.blue : _Ios.border, width: 0.7),
                        ),
                        child: Text(
                          f.$2,
                          style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: sel ? Colors.white : _Ios.ink),
                        ),
                      ),
                    );
                  },
                ),
              ),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      isExpanded: true,
                      isDense: true,
                      initialValue: _ledgerCatFilter,
                      items: [
                        DropdownMenuItem(value: '', child: Text(S.t('ledger.all_cats'), overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 12.5))),
                        ...BovedaConst.categories.map((c) => DropdownMenuItem(value: c, child: Text(S.categoryLabel(c), overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 12.5)))),
                      ],
                      onChanged: (v) => setState(() => _ledgerCatFilter = v ?? ''),
                    ),
                  ),
                  const SizedBox(width: 8),
                  Expanded(
                    child: DropdownButtonFormField<String>(
                      isExpanded: true,
                      isDense: true,
                      initialValue: _ledgerAccFilter,
                      items: [
                        DropdownMenuItem(value: '', child: Text(S.t('ledger.all_accs'), overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 12.5))),
                        ...accs.map((a) => DropdownMenuItem(value: a['id'] as String, child: Text(S.accountNameLabel(a['name'] as String?), overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 12.5)))),
                      ],
                      onChanged: (v) => setState(() => _ledgerAccFilter = v ?? ''),
                    ),
                  ),
                ],
              ),
            ],
          ),
        ),
        Expanded(
          child: filtered.isEmpty
              ? Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      Icon(CupertinoIcons.doc_text, size: 42, color: _Ios.subtle),
                      const SizedBox(height: 10),
                      Text(S.t('ledger.empty'), style: TextStyle(color: _Ios.muted, fontSize: 14)),
                    ],
                  ),
                )
              : ListView(
                  padding: const EdgeInsets.fromLTRB(16, 4, 16, 28),
                  children: [
                    _iosCard(
                      padding: EdgeInsets.zero,
                      child: Column(
                        children: List.generate(filtered.length, (i) {
                          return Column(
                            children: [
                              _txRow(filtered[i], allowEditDelete: true),
                              if (i < filtered.length - 1) const Divider(indent: 62, height: 1),
                            ],
                          );
                        }),
                      ),
                    ),
                  ],
                ),
        ),
      ],
    );
  }

  // ======================= 3. ANÁLISIS DETERMINISTA (RECORTES Y AHORRO REAL) =======================
  Widget _buildAnalytics() {
    final top3 = (_analytics['top3_over_budget'] as List?) ?? [];
    final timingAdvice = (_analytics['timing_advice'] as String?) ?? S.t('an.timing_default');
    final diagKey = _analyticsSegment == 0
        ? 'diagnosis_cycle'
        : (_analyticsSegment == 1 ? 'diagnosis_monthly' : 'diagnosis_all');
    final diag = (_analytics[diagKey] as Map<String, dynamic>?) ?? {};

    final dIncome = ((diag['income_cents'] as num?) ?? ((_analytics['month_income_cents'] as num?) ?? 0)).toInt();
    final dSpent = ((diag['spent_cents'] as num?) ?? ((_analytics['month_expenses_cents'] as num?) ?? 0)).toInt();
    final dAnt = ((diag['ant_cents'] as num?) ?? ((_analytics['month_ant_cents'] as num?) ?? 0)).toInt();
    final dRealSaved = ((diag['real_saved_cents'] as num?) ?? ((_analytics['real_saved_month_cents'] as num?) ?? 0)).toInt();
    final dRealisticMonthly = ((diag['realistic_monthly_savings_cents'] as num?) ?? ((_analytics['month_projected_savings_cents'] as num?) ?? 0)).toInt();
    final dExtraPot = ((diag['extra_savings_potential_cents'] as num?) ?? 0).toInt();
    final dWithCuts = ((diag['projected_monthly_with_cuts_cents'] as num?) ?? (dRealisticMonthly + dExtraPot)).toInt();
    final cuts = (diag['cuts'] as List?) ?? [];
    final cats = (diag['categories'] as List?) ?? [];

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
        // Selector de periodo + botón ejecutar análisis en cualquier momento
        SizedBox(
          width: double.infinity,
          child: CupertinoSlidingSegmentedControl<int>(
            groupValue: _analyticsSegment,
            backgroundColor: _Ios.segBg, thumbColor: _Ios.isDark ? const Color(0xFF3A3A3C) : Colors.white,
            children: {
              0: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('an.seg_cycle'), style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
              1: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('an.seg_month'), style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
              2: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('an.seg_all'), style: const TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
            },
            onValueChanged: (v) {
              if (v != null) setState(() => _analyticsSegment = v);
            },
          ),
        ),
        const SizedBox(height: 12),
        _iosCard(
          padding: const EdgeInsets.all(18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text(S.t('an.kicker'),
                      style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: _Ios.subtle)),
                  GestureDetector(
                    onTap: () async {
                      await _reload();
                      _toast(S.t('an.toast_done'));
                    },
                    child: Container(
                      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                      decoration: BoxDecoration(color: _Ios.blueSoft, borderRadius: BorderRadius.circular(10)),
                      child: Text(S.t('an.run_now'), style: TextStyle(color: _Ios.blue, fontWeight: FontWeight.w700, fontSize: 11.5)),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Text(
                Money.formatUsd(dRealSaved),
                style: TextStyle(
                  fontSize: 32,
                  fontWeight: FontWeight.w700,
                  letterSpacing: -1,
                  color: dRealSaved > 0 ? _Ios.green : _Ios.ink,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
              Text(
                dRealisticMonthly > 0
                    ? S.tf('an.real_pace', [Money.formatUsd(dRealisticMonthly)])
                    : S.t('an.real_none'),
                style: TextStyle(color: _Ios.muted, fontSize: 12),
              ),
              if (dExtraPot > 0) ...[
                const SizedBox(height: 10),
                Container(
                  padding: const EdgeInsets.all(11),
                  decoration: BoxDecoration(color: _Ios.greenSoft, borderRadius: BorderRadius.circular(12)),
                  child: Row(
                    children: [
                      Icon(CupertinoIcons.sparkles, color: _Ios.green, size: 19),
                      const SizedBox(width: 9),
                      Expanded(
                        child: Text(
                          S.tf('an.extra_banner', [Money.formatUsd(dExtraPot), Money.formatUsd(dWithCuts)]),
                          style: TextStyle(color: _Ios.green, fontWeight: FontWeight.w600, fontSize: 12),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
              const SizedBox(height: 14),
              const Divider(),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(child: _miniStat(S.t('an.income'), Money.formatUsd(dIncome), _Ios.green)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat(S.t('dash.spent'), Money.formatUsd(dSpent), _Ios.ink)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat(S.t('dash.ant'), Money.formatUsd(dAnt), _Ios.amber)),
                ],
              ),
              const SizedBox(height: 10),
              Text(timingAdvice, style: TextStyle(color: _Ios.subtle, fontSize: 11.5)),
            ],
          ),
        ),
        const SizedBox(height: 16),

        // GRÁFICA DE DONA POR CATEGORÍA
        _sectionHeader(S.t('chart.donut_title')),
        const SizedBox(height: 8),
        _iosCard(
          padding: const EdgeInsets.all(16),
          child: CategoryDonutChart(
            categories: cats.map((e) => Map<String, dynamic>.from(e as Map)).toList(),
          ),
        ),
        const SizedBox(height: 16),

        // GRÁFICA DE BARRAS (ÚLTIMOS 7 DÍAS)
        _sectionHeader(S.t('chart.bars_title')),
        const SizedBox(height: 8),
        _iosCard(
          padding: const EdgeInsets.fromLTRB(12, 16, 12, 12),
          child: WeeklySpendBarsChart(days: _last7Days),
        ),
        const SizedBox(height: 18),

        _sectionHeader(S.t('an.cuts_header')),
        const SizedBox(height: 8),
        _iosCard(
          padding: EdgeInsets.zero,
          child: cuts.isEmpty
              ? Padding(
                  padding: const EdgeInsets.all(20),
                  child: Text(S.t('an.cuts_empty'),
                      style: TextStyle(color: _Ios.muted, fontSize: 13)),
                )
              : Column(
                  children: List.generate(cuts.length, (i) {
                    final c = cuts[i];
                    return Column(
                      children: [
                        ListTile(
                          leading: _iconBadge(CupertinoIcons.scissors, _Ios.amber, _Ios.amberSoft),
                          title: Text('${c['name']} (${S.categoryLabel(c['category'] as String?)})',
                              maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                          subtitle: Text(
                            S.tf('an.spent_x', [Money.formatUsd(((c['total_cents'] as num?) ?? 0).toInt()), c['reason'] ?? '']),
                            style: TextStyle(color: _Ios.muted, fontSize: 12),
                          ),
                          trailing: Text(
                            '+${Money.formatUsd(((c['suggested_saving_cents'] as num?) ?? 0).toInt())}',
                            style: TextStyle(color: _Ios.green, fontWeight: FontWeight.w700, fontSize: 14),
                          ),
                        ),
                        if (i < cuts.length - 1) const Divider(indent: 62, height: 1),
                      ],
                    );
                  }),
                ),
        ),

        if (cats.isNotEmpty) ...[
          const SizedBox(height: 18),
          _sectionHeader(S.t('an.cats_header')),
          const SizedBox(height: 8),
          _iosCard(
            padding: EdgeInsets.zero,
            child: Column(
              children: List.generate(cats.length, (i) {
                final c = cats[i];
                return Column(
                  children: [
                    ListTile(
                      dense: true,
                      title: Text(S.categoryLabel(c['category'] as String?), style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                      subtitle: Text(S.tf('an.share_pct', [c['share_pct'] ?? 0]), style: TextStyle(color: _Ios.subtle, fontSize: 12)),
                      trailing: Text(
                        Money.formatUsd(((c['spent_cents'] as num?) ?? 0).toInt()),
                        style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14, color: _Ios.ink),
                      ),
                    ),
                    if (i < cats.length - 1) const Divider(indent: 16, height: 1),
                  ],
                );
              }),
            ),
          ),
        ],

        const SizedBox(height: 18),
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            _sectionHeader(S.t('an.top3_header')),
            GestureDetector(
              onTap: _showBudgetSheet,
              child: Text(S.t('an.add_budget'), style: TextStyle(color: _Ios.blue, fontSize: 13, fontWeight: FontWeight.w600)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        _iosCard(
          padding: EdgeInsets.zero,
          child: top3.isEmpty
              ? Padding(
                  padding: const EdgeInsets.all(22),
                  child: Row(
                    children: [
                      Icon(CupertinoIcons.checkmark_circle_fill, color: _Ios.green, size: 22),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Text(S.t('an.top3_ok'),
                            style: TextStyle(color: _Ios.muted, fontSize: 13)),
                      ),
                    ],
                  ),
                )
              : Column(
                  children: List.generate(top3.length, (i) {
                    final e = top3[i];
                    return Column(
                      children: [
                        ListTile(
                          leading: _iconBadge(CupertinoIcons.exclamationmark_triangle_fill, _Ios.red, _Ios.redSoft),
                          title: Text(S.categoryLabel(e['category'] as String?), style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5)),
                          subtitle: Text(
                            S.tf('an.spent_limit', [Money.formatUsd(e['spent_cents']), Money.formatUsd(e['limit_cents'])]),
                            style: TextStyle(color: _Ios.muted, fontSize: 12),
                          ),
                          trailing: Text(
                            '+${Money.formatUsd(e['excess_cents'])}',
                            style: TextStyle(color: _Ios.red, fontWeight: FontWeight.w700, fontSize: 14.5),
                          ),
                        ),
                        if (i < top3.length - 1) const Divider(indent: 62, height: 1),
                      ],
                    );
                  }),
                ),
        ),
      ],
    );
  }

  // ======================= 4. PRODUCTOS Y CANASTA =======================
  Widget _buildProducts() {
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 10),
          child: Column(
            children: [
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      decoration: InputDecoration(
                        hintText: S.t('prod.search_hint'),
                        prefixIcon: Icon(CupertinoIcons.search, size: 19, color: _Ios.subtle),
                        fillColor: _Ios.card,
                      ),
                      onChanged: (v) {
                        _prodSearch = v;
                        _reload();
                      },
                    ),
                  ),
                  const SizedBox(width: 10),
                  _circleIconBtn(CupertinoIcons.plus, _Ios.blue, Colors.white, () => _showProductSheet()),
                ],
              ),
              const SizedBox(height: 10),
              SizedBox(
                width: double.infinity,
                child: CupertinoSlidingSegmentedControl<int>(
                  groupValue: _prodSegment,
                  backgroundColor: _Ios.segBg, thumbColor: _Ios.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                  children: {
                    0: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('prod.seg_mine'), style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600))),
                    1: Padding(padding: const EdgeInsets.symmetric(vertical: 7), child: Text(S.t('prod.seg_compare'), style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600))),
                  },
                  onValueChanged: (v) {
                    if (v != null) setState(() => _prodSegment = v);
                  },
                ),
              ),
            ],
          ),
        ),
        Expanded(
          child: _prodSegment == 0 ? _buildProductsList() : _buildBasketCompare(),
        ),
      ],
    );
  }

  Widget _buildProductsList() {
    if (_products.isEmpty) {
      return Center(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(CupertinoIcons.bag, size: 42, color: _Ios.subtle),
            const SizedBox(height: 10),
            Text(S.t('prod.empty'), style: TextStyle(color: _Ios.muted, fontSize: 14)),
          ],
        ),
      );
    }
    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 28),
      children: [
        _iosCard(
          padding: EdgeInsets.zero,
          child: Column(
            children: List.generate(_products.length, (i) {
              final p = _products[i];
              return Column(
                children: [
                  ListTile(
                    onTap: () => _showProductSheet(existing: p),
                    leading: _iconBadge(CupertinoIcons.tag_fill, _Ios.blue, _Ios.blueSoft),
                    title: Text(p['name'] as String, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5)),
                    subtitle: Text(
                      '${p['store_name']} · ${(p['description'] as String? ?? '').isEmpty ? p['captured_at'] : p['description']}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(color: _Ios.muted, fontSize: 12),
                    ),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          Money.formatUsd((p['price_cents'] as num).toInt()),
                          style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: _Ios.green),
                        ),
                        const SizedBox(width: 4),
                        IconButton(
                          icon: Icon(CupertinoIcons.trash, size: 18, color: _Ios.red),
                          onPressed: () async {
                            await widget.repo.deleteProduct(p['id'] as String);
                            _reload();
                            _toast(S.t('prod.deleted'));
                          },
                        ),
                      ],
                    ),
                  ),
                  if (i < _products.length - 1) const Divider(indent: 62, height: 1),
                ],
              );
            }),
          ),
        ),
      ],
    );
  }

  Widget _buildBasketCompare() {
    if (_comparisons.isEmpty) {
      return Center(child: Text(S.t('prod.compare_empty'), style: TextStyle(color: _Ios.muted)));
    }
    return ListView.separated(
      padding: const EdgeInsets.fromLTRB(16, 0, 16, 28),
      itemCount: _comparisons.length,
      separatorBuilder: (_, __) => const SizedBox(height: 10),
      itemBuilder: (_, i) {
        final g = _comparisons[i];
        final offers = (g['offers'] as List?) ?? [];
        return _iosCard(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Expanded(
                    child: Text(g['product_name'], style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5)),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                    decoration: BoxDecoration(color: _Ios.greenSoft, borderRadius: BorderRadius.circular(10)),
                    child: Text(
                      S.tf('prod.savings_badge', [Money.formatUsd(g['savings_cents'])]),
                      style: TextStyle(color: _Ios.green, fontWeight: FontWeight.w700, fontSize: 11.5),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 10),
              ...offers.asMap().entries.map((entry) {
                final best = entry.key == 0;
                final o = entry.value;
                return Padding(
                  padding: const EdgeInsets.only(bottom: 6),
                  child: Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Row(
                        children: [
                          Icon(
                            best ? CupertinoIcons.checkmark_seal_fill : CupertinoIcons.circle,
                            size: 15,
                            color: best ? _Ios.green : _Ios.subtle,
                          ),
                          const SizedBox(width: 8),
                          Text(
                            o['store_name'],
                            style: TextStyle(
                              fontWeight: best ? FontWeight.w700 : FontWeight.w400,
                              color: best ? _Ios.ink : _Ios.muted,
                            ),
                          ),
                        ],
                      ),
                      Text(
                        Money.formatUsd((o['price_cents'] as num).toInt()),
                        style: TextStyle(
                          fontWeight: FontWeight.w700,
                          color: best ? _Ios.green : _Ios.ink,
                        ),
                      ),
                    ],
                  ),
                );
              }),
            ],
          ),
        );
      },
    );
  }

  // ======================= 5. AJUSTES ORGANIZADOS (PERFIL, MODO OSCURO, SEGURIDAD, AVISOS, SYNC) =======================
  Widget _buildSync() {
    return SettingsView(
      repo: widget.repo,
      profile: _profile,
      pendingSync: _pendingSync,
      onReload: _reload,
      onRequestSwitchProfile: _requestSwitchProfile,
      onOpenProfileManager: _showProfileSwitcherSheet,
      onOpenCreateProfile: _showCreateProfileSheet,
      onOpenSalarySheet: _showSalaryCycleSheet,
      onIgnoreNextResume: () => _ignoreNextResume = true,
      onToast: _toast,
    );
  }

  Future<void> _showProfileSwitcherSheet() async {
    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) {
          final slots = widget.repo.profileSlots;
          final activeId = widget.repo.activeProfileSlotId;
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(S.t('sheet.switch_profile'), style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: _Ios.ink)),
              Text(
                S.t('sheet.switch_sub'),
                style: TextStyle(color: _Ios.muted, fontSize: 12.5),
              ),
              const SizedBox(height: 14),
              ...slots.map((slot) {
                final isActive = slot.id == activeId;
                final ini = slot.label.trim().isNotEmpty ? slot.label.trim().substring(0, 1).toUpperCase() : 'P';
                final sHasAvatar = slot.avatarPath.isNotEmpty && File(slot.avatarPath).existsSync();
                return Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Material(
                    color: isActive ? _Ios.blueSoft : _Ios.elevated,
                    borderRadius: BorderRadius.circular(14),
                    clipBehavior: Clip.antiAlias,
                    child: ListTile(
                      onTap: () async {
                        Navigator.pop(ctx);
                        if (isActive) return;
                        await _requestSwitchProfile(slot);
                      },
                      leading: CircleAvatar(
                        radius: 19,
                        backgroundColor: Color(slot.colorHex),
                        backgroundImage: sHasAvatar ? FileImage(File(slot.avatarPath)) : null,
                        child: sHasAvatar
                            ? null
                            : Text(ini, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 15)),
                      ),
                      title: Text(slot.label, style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: _Ios.ink)),
                      subtitle: Text(
                        isActive ? S.t('sheet.profile_active') : S.t('sheet.profile_tap'),
                        style: TextStyle(fontSize: 12, color: isActive ? _Ios.blue : _Ios.muted),
                      ),
                      trailing: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          if (isActive)
                            Icon(CupertinoIcons.checkmark_circle_fill, color: _Ios.blue, size: 22),
                          if (slots.length > 1)
                            IconButton(
                              tooltip: S.t('sheet.profile_del_tip'),
                              icon: Icon(CupertinoIcons.trash, size: 18, color: _Ios.red),
                              onPressed: () async {
                                final ok = await showDialog<bool>(
                                  context: ctx,
                                  builder: (dCtx) => AlertDialog(
                                    title: Text(S.tf('sheet.profile_del_q', [slot.label])),
                                    content: Text(S.t('sheet.profile_del_body')),
                                    actions: [
                                      TextButton(onPressed: () => Navigator.pop(dCtx, false), child: Text(S.t('sheet.cancel'))),
                                      FilledButton(
                                        style: FilledButton.styleFrom(backgroundColor: _Ios.red),
                                        onPressed: () => Navigator.pop(dCtx, true),
                                        child: Text(S.t('sheet.delete')),
                                      ),
                                    ],
                                  ),
                                );
                                if (ok != true) return;
                                await widget.repo.deleteProfileSlot(slot.id);
                                if (ctx.mounted) Navigator.pop(ctx);
                                setState(() {
                                  _tab = 0;
                                  _loading = true;
                                });
                                await _reload();
                                _toast(S.tf('sheet.profile_del_toast', [slot.label]));
                              },
                            ),
                        ],
                      ),
                    ),
                  ),
                );
              }),
              const SizedBox(height: 10),
              SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  onPressed: () {
                    Navigator.pop(ctx);
                    _showCreateProfileSheet();
                  },
                  icon: const Icon(CupertinoIcons.person_add_solid, size: 18),
                  label: Text(S.t('sheet.add_other_profile')),
                ),
              ),
            ],
          );
        },
      ),
    );
  }

  Future<void> _showCreateProfileSheet() async {
    final nameCtrl = TextEditingController();
    var selectedColor = BovedaRepository.profileColors[widget.repo.profileSlots.length % BovedaRepository.profileColors.length];

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('sheet.new_profile'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            Text(
              S.t('sheet.new_profile_sub'),
              style: TextStyle(color: _Ios.muted, fontSize: 12.5),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: nameCtrl,
              autofocus: true,
              textCapitalization: TextCapitalization.words,
              decoration: InputDecoration(
                labelText: S.t('sheet.profile_name'),
                hintText: S.t('sheet.profile_name_hint'),
              ),
            ),
            const SizedBox(height: 14),
            Text(S.t('sheet.avatar_color'), style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: _Ios.muted)),
            const SizedBox(height: 8),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: BovedaRepository.profileColors.map((hex) {
                final chosen = hex == selectedColor;
                return GestureDetector(
                  onTap: () => setS(() => selectedColor = hex),
                  child: Container(
                    width: 38,
                    height: 38,
                    decoration: BoxDecoration(
                      color: Color(hex),
                      shape: BoxShape.circle,
                      border: chosen ? Border.all(color: _Ios.ink, width: 3) : null,
                    ),
                    child: chosen ? const Icon(CupertinoIcons.checkmark, color: Colors.white, size: 18) : null,
                  ),
                );
              }).toList(),
            ),
            const SizedBox(height: 18),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  final label = nameCtrl.text.trim();
                  if (label.isEmpty) return;
                  Navigator.pop(ctx);
                  setState(() => _loading = true);
                  await widget.repo.createProfileSlot(label, colorHex: selectedColor);
                  setState(() => _tab = 0);
                  await _reload();
                  _toast(S.tf('sheet.profile_created_toast', [label]));
                },
                child: Text(S.t('sheet.create_enter')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  // ======================= COMPONENTES REUTILIZABLES iOS =======================
  Widget _iosCard({required Widget child, EdgeInsetsGeometry padding = const EdgeInsets.all(16)}) {
    return Material(
      color: _Ios.card,
      shape: RoundedRectangleBorder(
        borderRadius: BorderRadius.circular(18),
        side: BorderSide(color: _Ios.border, width: 0.8),
      ),
      clipBehavior: Clip.antiAlias,
      child: Padding(padding: padding, child: child),
    );
  }

  Widget _iconBadge(IconData icon, Color fg, Color bg, {double size = 38}) {
    return Container(
      width: size,
      height: size,
      decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(11)),
      child: Icon(icon, color: fg, size: size * 0.52),
    );
  }

  Widget _circleIconBtn(IconData icon, Color bg, Color fg, VoidCallback onTap) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        width: 42,
        height: 42,
        decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(13)),
        child: Icon(icon, color: fg, size: 22),
      ),
    );
  }

  Widget _sectionHeader(String text) => Padding(
        padding: const EdgeInsets.only(left: 4),
        child: Text(
          text,
          style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, letterSpacing: 0.5, color: _Ios.subtle),
        ),
      );

  Widget _miniStat(String label, String val, Color color) => Column(
        children: [
          Text(label, style: TextStyle(fontSize: 11, color: _Ios.subtle, fontWeight: FontWeight.w500)),
          const SizedBox(height: 3),
          Text(
            val,
            style: TextStyle(fontSize: 14.5, fontWeight: FontWeight.w700, color: color, fontFeatures: const [FontFeature.tabularFigures()]),
          ),
        ],
      );

  Widget _quickActionTile({
    required IconData icon,
    required Color color,
    required Color bg,
    required String label,
    required VoidCallback onTap,
  }) {
    return GestureDetector(
      onTap: onTap,
      child: _iosCard(
        padding: const EdgeInsets.symmetric(vertical: 13, horizontal: 8),
        child: Column(
          children: [
            _iconBadge(icon, color, bg, size: 36),
            const SizedBox(height: 7),
            Text(label, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.ink)),
          ],
        ),
      ),
    );
  }

  Widget _accountTile({
    required String title,
    required String amount,
    required String sub,
    required IconData icon,
    required Color iconColor,
    required Color iconBg,
    Color? amountColor,
  }) {
    return _iosCard(
      padding: const EdgeInsets.all(14),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Row(
            children: [
              _iconBadge(icon, iconColor, iconBg, size: 30),
              const SizedBox(width: 8),
              Text(title, style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: _Ios.muted)),
            ],
          ),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                amount,
                style: TextStyle(fontSize: 18.5, fontWeight: FontWeight.w700, color: amountColor ?? _Ios.ink, fontFeatures: const [FontFeature.tabularFigures()]),
              ),
              Text(sub, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(fontSize: 11, color: _Ios.subtle)),
            ],
          ),
        ],
      ),
    );
  }

  Widget _txRow(Map<String, Object?> t, {bool allowEditDelete = false}) {
    final type = (t['tx_type'] as String?) ?? 'expense';
    final isExp = type == 'expense';
    final isTransfer = type == 'transfer';
    final isAnt = ((t['is_ant_expense'] as num?) ?? 0).toInt() == 1;
    final rawOcc = (t['occurred_at'] as String?) ?? '';
    final shortOcc = (rawOcc.length >= 16 ? rawOcc.substring(0, 16) : rawOcc).replaceAll('T', ' ');

    final IconData ic = isTransfer
        ? CupertinoIcons.arrow_right_arrow_left
        : (isAnt
            ? CupertinoIcons.flame_fill
            : (isExp ? CupertinoIcons.arrow_down_right : CupertinoIcons.arrow_up_right));
    final Color fg = isTransfer ? _Ios.indigo : (isAnt ? _Ios.amber : (isExp ? _Ios.red : _Ios.green));
    final Color bg = isTransfer ? _Ios.indigoSoft : (isAnt ? _Ios.amberSoft : (isExp ? _Ios.redSoft : _Ios.greenSoft));
    final sign = isExp ? '-' : (isTransfer ? '⇄ ' : '+');
    final desc = ((t['description'] as String?) ?? '').isNotEmpty
        ? t['description'] as String
        : (t['category'] != null ? S.categoryLabel(t['category'] as String?) : S.t('tx.default_name'));

    return ListTile(
      onTap: allowEditDelete ? () => _showEditTxSheet(t) : null,
      contentPadding: const EdgeInsets.symmetric(horizontal: 14, vertical: 2),
      leading: _iconBadge(ic, fg, bg),
      title: Row(
        children: [
          Expanded(child: Text(desc, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5))),
          if (isAnt)
            Container(
              margin: const EdgeInsets.only(left: 6),
              padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
              decoration: BoxDecoration(color: _Ios.amberSoft, borderRadius: BorderRadius.circular(6)),
              child: Text(S.t('dash.ant'), style: TextStyle(color: _Ios.amber, fontSize: 10, fontWeight: FontWeight.w700)),
            ),
        ],
      ),
      subtitle: Text(
        '${S.categoryLabel(t['category'] as String?)} · $shortOcc',
        style: TextStyle(color: _Ios.subtle, fontSize: 12),
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            '$sign${Money.formatUsd((t['total_cents'] as num).toInt())}',
            style: TextStyle(fontWeight: FontWeight.w700, fontSize: 14.5, color: isExp ? _Ios.ink : fg, fontFeatures: const [FontFeature.tabularFigures()]),
          ),
          if (allowEditDelete)
            IconButton(
              icon: Icon(CupertinoIcons.trash, size: 17, color: _Ios.subtle),
              onPressed: () async {
                final deletedId = t['id'] as String;
                await widget.repo.deleteTransaction(deletedId);
                await _reload();
                if (!mounted) return;
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(
                    content: Text(S.t('sheet.tx_deleted')),
                    behavior: SnackBarBehavior.floating,
                    backgroundColor: _Ios.ink,
                    action: SnackBarAction(
                      label: S.t('qe.undo'),
                      textColor: _Ios.amber,
                      onPressed: () async {
                        await widget.repo.restoreFromTrash('transactions', deletedId);
                        await _reload();
                      },
                    ),
                  ),
                );
              },
            ),
        ],
      ),
    );
  }

  // ======================= BOTTOM SHEETS iOS =======================
  Future<void> _showSalaryCycleSheet() async {
    var cycle = (_profile?['cycle_type'] as String?) ?? 'mensual';
    final curMonthly = ((_profile?['monthly_salary_cents'] as num?) ?? 0).toInt();
    final curQ1 = ((_profile?['first_half_salary_cents'] as num?) ?? 0).toInt();
    final mCtrl = TextEditingController(text: curMonthly > 0 ? Money.formatPlain(curMonthly) : '');
    final q1Ctrl = TextEditingController(text: curQ1 > 0 ? Money.formatPlain(curQ1) : '');

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('salary.title'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            Text(S.t('salary.sub'),
                style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            DropdownButtonFormField<String>(
              initialValue: cycle,
              items: [
                DropdownMenuItem(value: 'mensual', child: Text(S.t('salary.opt_monthly'))),
                DropdownMenuItem(value: 'quincenal', child: Text(S.t('salary.opt_semi'))),
                DropdownMenuItem(value: 'catorcenal', child: Text(S.t('salary.opt_biweekly'))),
              ],
              onChanged: (v) => setS(() => cycle = v ?? 'mensual'),
              decoration: InputDecoration(labelText: S.t('salary.cycle_type')),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: mCtrl,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: S.tf('salary.monthly_lbl', [Money.activeCode]), hintText: '1000.00'),
            ),
            if (cycle == 'quincenal' || cycle == 'catorcenal') ...[
              const SizedBox(height: 10),
              TextField(
                controller: q1Ctrl,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                decoration: InputDecoration(
                  labelText: cycle == 'catorcenal'
                      ? S.tf('salary.biweekly_lbl', [Money.activeCode])
                      : S.tf('salary.semi_lbl', [Money.activeCode]),
                  hintText: cycle == 'catorcenal'
                      ? S.t('salary.biweekly_hint')
                      : S.t('salary.semi_hint'),
                ),
              ),
            ],
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  await widget.repo.updateProfileSalary(
                    cycleType: cycle,
                    monthlySalaryCents: Money.parseUsdToCents(mCtrl.text),
                    firstHalfSalaryCents: (cycle == 'quincenal' || cycle == 'catorcenal') ? Money.parseUsdToCents(q1Ctrl.text) : 0,
                  );
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(S.t('salary.saved_toast'));
                },
                child: Text(S.t('salary.save')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  IconData _catIcon(String cat) {
    switch (cat) {
      case 'Alimentación': return CupertinoIcons.cart_fill;
      case 'Supermercado': return CupertinoIcons.bag_fill;
      case 'Transporte': return CupertinoIcons.car_fill;
      case 'Vivienda': return CupertinoIcons.house_fill;
      case 'Servicios': return CupertinoIcons.bolt_fill;
      case 'Salud': return CupertinoIcons.heart_fill;
      case 'Café y Snacks': return CupertinoIcons.flame_fill;
      case 'Entretenimiento': return CupertinoIcons.film_fill;
      case 'Educación': return CupertinoIcons.book_fill;
      case 'Ropa': return CupertinoIcons.tag_fill;
      case 'Deudas': return CupertinoIcons.creditcard_fill;
      case 'Ahorro': return CupertinoIcons.flag_fill;
      default: return CupertinoIcons.square_grid_2x2_fill;
    }
  }

  Future<void> _showQuickTemplateSheet({Map<String, Object?>? existing}) async {
    final nameCtrl = TextEditingController(text: (existing?['name'] as String?) ?? '');
    final amtCtrl = TextEditingController(
      text: existing != null ? Money.formatPlain(((existing['amount_cents'] as num?) ?? 0).toInt()) : '',
    );
    final accs = ((_balances['accounts'] as List?) ?? []).map((e) => Map<String, dynamic>.from(e as Map)).toList();
    var accId = (existing?['account_id'] as String?) ?? (accs.isNotEmpty ? accs.first['id'] as String : BovedaConst.accCashId);
    var cat = (existing?['category'] as String?) ?? BovedaConst.categories.first;
    var freq = (existing?['frequency'] as String?) ?? 'monthly';
    var isAnt = ((existing?['is_ant_expense'] as num?) ?? 0).toInt() == 1;

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(existing == null ? S.t('qe.sheet_new') : S.t('qe.sheet_edit'),
                style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: _Ios.ink)),
            Text(S.t('qe.sheet_sub'), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            TextField(controller: nameCtrl, autofocus: existing == null, decoration: InputDecoration(labelText: S.t('qe.name_lbl'))),
            const SizedBox(height: 10),
            TextField(
              controller: amtCtrl,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
              decoration: InputDecoration(labelText: S.tf('goals.sheet.amount', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 7,
              runSpacing: 7,
              children: accs.map((a) {
                final sel = accId == a['id'];
                return ChoiceChip(
                  label: Text(S.accountNameLabel(a['name'] as String?), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: sel ? Colors.white : _Ios.ink)),
                  selected: sel,
                  selectedColor: _Ios.blue,
                  backgroundColor: _Ios.elevated,
                  side: BorderSide.none,
                  onSelected: (_) => setS(() => accId = a['id'] as String),
                );
              }).toList(),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              isExpanded: true,
              initialValue: BovedaConst.categories.contains(cat) ? cat : BovedaConst.categories.first,
              items: BovedaConst.categories.map((c) => DropdownMenuItem(value: c, child: Text(S.categoryLabel(c)))).toList(),
              onChanged: (v) => setS(() => cat = v ?? cat),
              decoration: InputDecoration(labelText: S.t('sheet.category')),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              isExpanded: true,
              initialValue: freq,
              items: [
                DropdownMenuItem(value: 'monthly', child: Text(S.t('qe.freq_monthly'))),
                DropdownMenuItem(value: 'biweekly', child: Text(S.t('qe.freq_biweekly'))),
                DropdownMenuItem(value: 'weekly', child: Text(S.t('qe.freq_weekly'))),
                DropdownMenuItem(value: 'frequent', child: Text(S.t('qe.freq_frequent'))),
              ],
              onChanged: (v) => setS(() => freq = v ?? 'monthly'),
              decoration: InputDecoration(labelText: S.t('qe.freq_lbl')),
            ),
            const SizedBox(height: 10),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Text(S.t('sheet.mark_ant'), style: const TextStyle(fontWeight: FontWeight.w600)),
                CupertinoSwitch(activeTrackColor: _Ios.amber, value: isAnt, onChanged: (v) => setS(() => isAnt = v)),
              ],
            ),
            const SizedBox(height: 14),
            Row(
              children: [
                if (existing != null) ...[
                  OutlinedButton(
                    style: OutlinedButton.styleFrom(foregroundColor: _Ios.red),
                    onPressed: () async {
                      await widget.repo.deleteQuickExpense(existing['id'] as String);
                      if (ctx.mounted) Navigator.pop(ctx);
                      await _reload();
                      _toast(S.t('qe.deleted_toast'));
                    },
                    child: Text(S.t('goals.sheet.btn_del')),
                  ),
                  const SizedBox(width: 10),
                ],
                Expanded(
                  child: FilledButton(
                    onPressed: () async {
                      final c = Money.parseUsdToCents(amtCtrl.text);
                      if (nameCtrl.text.trim().isEmpty || c <= 0) return;
                      await widget.repo.upsertQuickExpense(
                        id: existing?['id'] as String?,
                        name: nameCtrl.text,
                        amountCents: c,
                        category: cat,
                        accountId: accId,
                        isAntExpense: isAnt,
                        frequency: freq,
                      );
                      if (ctx.mounted) Navigator.pop(ctx);
                      await _reload();
                      _toast(S.t('qe.saved_toast'));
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

  Future<void> _showQuickExpenseSheet() async {
    final amt = TextEditingController();
    final desc = TextEditingController();
    final accs = ((_balances['accounts'] as List?) ?? []).map((e) => Map<String, dynamic>.from(e as Map)).toList();
    var accId = accs.isNotEmpty ? accs.first['id'] as String : BovedaConst.accCashId;
    var cat = BovedaConst.categories.first;
    var isAnt = false;

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('sheet.new_expense'), style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700, color: _Ios.ink)),
            const SizedBox(height: 12),
            TextField(
              controller: amt,
              autofocus: true,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 30, fontWeight: FontWeight.w700),
              decoration: InputDecoration(labelText: S.tf('goals.sheet.amount', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: InputDecoration(labelText: S.t('sheet.concept'), hintText: S.t('sheet.concept_hint'))),
            const SizedBox(height: 12),
            Text(S.t('sheet.account'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.muted)),
            const SizedBox(height: 6),
            Wrap(
              spacing: 7,
              runSpacing: 7,
              children: accs.map((a) {
                final sel = accId == a['id'];
                return ChoiceChip(
                  label: Text(
                    S.accountNameLabel(a['name'] as String?),
                    style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: sel ? Colors.white : _Ios.ink),
                  ),
                  selected: sel,
                  selectedColor: _Ios.blue,
                  backgroundColor: _Ios.elevated,
                  side: BorderSide.none,
                  onSelected: (_) => setS(() => accId = a['id'] as String),
                );
              }).toList(),
            ),
            const SizedBox(height: 12),
            Text(S.t('sheet.category'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.muted)),
            const SizedBox(height: 6),
            Wrap(
              spacing: 7,
              runSpacing: 7,
              children: BovedaConst.categories.map((c) {
                final sel = cat == c;
                return ChoiceChip(
                  avatar: Icon(_catIcon(c), size: 14, color: sel ? Colors.white : _Ios.blue),
                  label: Text(
                    S.categoryLabel(c),
                    style: TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: sel ? Colors.white : _Ios.ink),
                  ),
                  selected: sel,
                  selectedColor: _Ios.blue,
                  backgroundColor: _Ios.elevated,
                  side: BorderSide.none,
                  onSelected: (_) => setS(() => cat = c),
                );
              }).toList(),
            ),
            const SizedBox(height: 10),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                Row(
                  children: [
                    Icon(CupertinoIcons.flame_fill, color: _Ios.amber, size: 19),
                    const SizedBox(width: 8),
                    Text(S.t('sheet.mark_ant'), style: const TextStyle(fontWeight: FontWeight.w600)),
                  ],
                ),
                CupertinoSwitch(
                  activeTrackColor: _Ios.amber,
                  value: isAnt,
                  onChanged: (v) => setS(() => isAnt = v),
                ),
              ],
            ),
            const SizedBox(height: 14),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  final c = Money.parseUsdToCents(amt.text);
                  if (c <= 0) return;
                  await widget.repo.recordTransaction(
                    txType: 'expense',
                    accountId: accId,
                    totalCents: c,
                    category: cat,
                    description: desc.text.trim(),
                    isAntExpense: isAnt,
                  );
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(S.t('sheet.saved_offline'));
                },
                child: Text(S.t('sheet.save_expense')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showEditTxSheet(Map<String, Object?> tx) async {
    final amt = TextEditingController(text: Money.formatPlain((tx['total_cents'] as num).toInt()));
    final desc = TextEditingController(text: (tx['description'] as String?) ?? '');
    final subcat = TextEditingController(text: (tx['subcategory'] as String?) ?? '');
    final note = TextEditingController(text: (tx['audit_note'] as String?) ?? '');
    final rawOcc = (tx['occurred_at'] as String?) ?? Ids.todayIso();
    var dateStr = rawOcc.length >= 10 ? rawOcc.substring(0, 10) : Ids.todayIso();
    final accs = (_balances['accounts'] as List?) ?? [];
    var txType = (tx['tx_type'] as String?) ?? 'expense';
    var accId = tx['account_id'] as String;
    var tgtId = (tx['target_account_id'] as String?) ?? (accs.length > 1 ? accs[1]['id'] as String : accId);
    final rawCat = ((tx['category'] as String?) ?? BovedaConst.categories.first).trim();
    final catOptions = BovedaConst.categories.contains(rawCat) ? BovedaConst.categories : [rawCat, ...BovedaConst.categories];
    var cat = rawCat.isEmpty ? BovedaConst.categories.first : rawCat;
    var isAnt = ((tx['is_ant_expense'] as num?) ?? 0).toInt() == 1;

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('sheet.edit_tx'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            Text(S.t('sheet.edit_tx_sub'), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            DropdownButtonFormField<String>(
              initialValue: ['expense', 'income', 'bonus', 'transfer'].contains(txType) ? txType : 'expense',
              items: [
                DropdownMenuItem(value: 'expense', child: Text(S.t('tx.expense'))),
                DropdownMenuItem(value: 'income', child: Text(S.t('tx.income'))),
                DropdownMenuItem(value: 'bonus', child: Text(S.t('tx.bonus'))),
                DropdownMenuItem(value: 'transfer', child: Text(S.t('tx.transfer'))),
              ],
              onChanged: (v) => setS(() => txType = v ?? txType),
              decoration: InputDecoration(labelText: S.t('sheet.tx_type')),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: amt,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
              decoration: InputDecoration(labelText: S.tf('goals.sheet.amount', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: InputDecoration(labelText: S.t('sheet.desc_lbl'))),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              initialValue: catOptions.contains(cat) ? cat : catOptions.first,
              items: catOptions.map((c) => DropdownMenuItem(value: c, child: Text(S.categoryLabel(c)))).toList(),
              onChanged: (v) => setS(() => cat = v ?? cat),
              decoration: InputDecoration(labelText: S.t('sheet.category')),
            ),
            const SizedBox(height: 10),
            TextField(controller: subcat, decoration: InputDecoration(labelText: S.t('sheet.subcat'))),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              initialValue: accs.any((a) => a['id'] == accId) ? accId : null,
              items: accs.map((a) => DropdownMenuItem<String>(
                value: a['id'] as String,
                child: Text('${S.accountNameLabel(a['name'] as String?)} (${S.accountTypeLabel(a['account_type'] as String?)})'),
              )).toList(),
              onChanged: (v) => setS(() => accId = v ?? accId),
              decoration: InputDecoration(labelText: S.t('sheet.acc_from')),
            ),
            if (txType == 'transfer') ...[
              const SizedBox(height: 10),
              DropdownButtonFormField<String>(
                initialValue: accs.any((a) => a['id'] == tgtId) ? tgtId : null,
                items: accs.map((a) => DropdownMenuItem<String>(
                  value: a['id'] as String,
                  child: Text('${S.accountNameLabel(a['name'] as String?)} (${S.accountTypeLabel(a['account_type'] as String?)})'),
                )).toList(),
                onChanged: (v) => setS(() => tgtId = v ?? tgtId),
                decoration: InputDecoration(labelText: S.t('sheet.acc_to')),
              ),
            ],
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: () async {
                final initD = DateTime.tryParse(dateStr) ?? DateTime.now();
                final picked = await showDatePicker(
                  context: ctx,
                  initialDate: initD,
                  firstDate: DateTime(2020),
                  lastDate: DateTime(2035),
                );
                if (picked != null) {
                  setS(() {
                    dateStr = '${picked.year}-${picked.month.toString().padLeft(2, "0")}-${picked.day.toString().padLeft(2, "0")}';
                  });
                }
              },
              icon: const Icon(CupertinoIcons.calendar, size: 17),
              label: Text(S.tf('sheet.date_lbl', [dateStr])),
            ),
            const SizedBox(height: 10),
            TextField(controller: note, decoration: InputDecoration(labelText: S.t('goals.sheet.note'))),
            const SizedBox(height: 10),
            if (txType == 'expense')
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  Text(S.t('sheet.ant_lbl'), style: const TextStyle(fontWeight: FontWeight.w600)),
                  CupertinoSwitch(activeTrackColor: _Ios.amber, value: isAnt, onChanged: (v) => setS(() => isAnt = v)),
                ],
              ),
            const SizedBox(height: 16),
            Row(
              children: [
                OutlinedButton(
                  style: OutlinedButton.styleFrom(foregroundColor: _Ios.red),
                  onPressed: () async {
                    await widget.repo.deleteTransaction(tx['id'] as String);
                    if (ctx.mounted) Navigator.pop(ctx);
                    _reload();
                    _toast(S.t('sheet.tx_deleted'));
                  },
                  child: Text(S.t('goals.sheet.btn_del')),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: FilledButton(
                    onPressed: () async {
                      final c = Money.parseUsdToCents(amt.text);
                      if (c <= 0) return;
                      if (txType == 'transfer' && accId == tgtId) {
                        _toast(S.t('sheet.diff_accounts'), error: true);
                        return;
                      }
                      await widget.repo.updateTransaction(
                        txId: tx['id'] as String,
                        txType: txType,
                        accountId: accId,
                        targetAccountId: txType == 'transfer' ? tgtId : null,
                        totalCents: c,
                        category: cat,
                        subcategory: subcat.text,
                        description: desc.text,
                        occurredAt: dateStr,
                        isAntExpense: isAnt,
                        auditNote: note.text,
                      );
                      if (ctx.mounted) Navigator.pop(ctx);
                      _reload();
                      _toast(S.t('sheet.tx_updated'));
                    },
                    child: Text(S.t('sheet.save_changes')),
                  ),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showTransferSheet() async {
    final amt = TextEditingController();
    final desc = TextEditingController(text: S.t('tr.desc_cash'));
    final accs = (_balances['accounts'] as List?) ?? [];
    String findByType(String type, String fb) {
      final hit = accs.where((a) => a['account_type'] == type).toList();
      return hit.isNotEmpty ? hit.first['id'] as String : fb;
    }

    var fromId = findByType('debit', BovedaConst.accDebitId);
    var toId = findByType('cash', BovedaConst.accCashId);

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('tr.title'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            Text(S.t('tr.sub'), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: _presetPill(S.t('tr.preset_cash'), _Ios.greenSoft, _Ios.green, () {
                    setS(() {
                      fromId = findByType('debit', fromId);
                      toId = findByType('cash', toId);
                      desc.text = S.t('tr.desc_cash');
                    });
                  }),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _presetPill(S.t('tr.preset_card'), _Ios.amberSoft, _Ios.amber, () {
                    setS(() {
                      fromId = findByType('debit', fromId);
                      toId = findByType('credit', toId);
                      desc.text = S.t('tr.desc_card');
                    });
                  }),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _presetPill(S.t('tr.preset_save'), _Ios.indigoSoft, _Ios.indigo, () {
                    setS(() {
                      fromId = findByType('debit', fromId);
                      toId = findByType('savings', toId);
                      desc.text = S.t('tr.desc_save');
                    });
                  }),
                ),
              ],
            ),
            const SizedBox(height: 14),
            TextField(
              controller: amt,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
              decoration: InputDecoration(labelText: S.tf('goals.sheet.amount', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              key: ValueKey('from_$fromId'),
              initialValue: accs.any((a) => a['id'] == fromId) ? fromId : null,
              items: accs.map((a) => DropdownMenuItem<String>(
                value: a['id'] as String,
                child: Text('${S.accountNameLabel(a['name'] as String?)} (${S.accountTypeLabel(a['account_type'] as String?)})'),
              )).toList(),
              onChanged: (v) => setS(() => fromId = v ?? fromId),
              decoration: InputDecoration(labelText: S.t('tr.from')),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              key: ValueKey('to_$toId'),
              initialValue: accs.any((a) => a['id'] == toId) ? toId : null,
              items: accs.map((a) => DropdownMenuItem<String>(
                value: a['id'] as String,
                child: Text('${S.accountNameLabel(a['name'] as String?)} (${S.accountTypeLabel(a['account_type'] as String?)})'),
              )).toList(),
              onChanged: (v) => setS(() => toId = v ?? toId),
              decoration: InputDecoration(labelText: S.t('tr.to')),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: InputDecoration(labelText: S.t('tr.concept'))),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  final c = Money.parseUsdToCents(amt.text);
                  if (c <= 0 || fromId == toId) return;
                  await widget.repo.recordTransaction(
                    txType: 'transfer',
                    accountId: fromId,
                    targetAccountId: toId,
                    totalCents: c,
                    category: 'Transferencia',
                    description: desc.text.trim(),
                  );
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(S.t('tr.saved_toast'));
                },
                child: Text(S.t('tr.confirm')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _presetPill(String text, Color bg, Color fg, VoidCallback onTap) => GestureDetector(
        onTap: onTap,
        child: Container(
          padding: const EdgeInsets.symmetric(vertical: 9, horizontal: 6),
          decoration: BoxDecoration(color: bg, borderRadius: BorderRadius.circular(11)),
          alignment: Alignment.center,
          child: Text(text, maxLines: 1, overflow: TextOverflow.ellipsis, style: TextStyle(color: fg, fontSize: 11.5, fontWeight: FontWeight.w700)),
        ),
      );

  Future<void> _showPaycheckSheet() async {
    final expectedSal = (_analytics['expected_salary_cents'] as int?) ?? 0;
    final hasEarlyBonus = (_analytics['has_bonus_without_paycheck'] as bool?) ?? false;
    final amt = TextEditingController(text: expectedSal > 0 ? Money.formatPlain(expectedSal) : '');
    final desc = TextEditingController(text: S.t('pay.def_desc'));
    final accs = ((_balances['accounts'] as List?) ?? [])
        .map((e) => Map<String, dynamic>.from(e as Map))
        .where((a) => a['account_type'] == 'debit' || a['account_type'] == 'cash')
        .toList();
    var accId = accs.any((a) => a['account_type'] == 'debit')
        ? (accs.firstWhere((a) => a['account_type'] == 'debit')['id'] as String)
        : (accs.isNotEmpty ? accs.first['id'] as String : BovedaConst.accDebitId);
    var dateStr = Ids.todayIso();
    final cySpent = (_analytics['cycle_expenses_cents'] as int?) ?? 0;
    var startNewCycle = !hasEarlyBonus && cySpent == 0;
    var alreadyInBalance = false;

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('pay.title'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            Text(S.t('pay.sub'), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            TextField(
              controller: amt,
              autofocus: true,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 26, fontWeight: FontWeight.w700),
              decoration: InputDecoration(
                labelText: S.tf('goals.sheet.amount', [Money.activeCode]),
                hintText: '0.00',
                prefixText: '${Money.activeSymbol} ',
              ),
            ),
            const SizedBox(height: 12),
            Text(S.t('pay.dest'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.muted)),
            const SizedBox(height: 6),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: accs.map((a) {
                final id = a['id'] as String;
                final sel = accId == id;
                final isCash = a['account_type'] == 'cash';
                return ChoiceChip(
                  avatar: Icon(
                    isCash ? CupertinoIcons.money_dollar_circle_fill : CupertinoIcons.creditcard_fill,
                    size: 16,
                    color: sel ? Colors.white : _Ios.green,
                  ),
                  label: Text(
                    S.accountNameLabel(a['name'] as String?),
                    style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: sel ? Colors.white : _Ios.ink),
                  ),
                  selected: sel,
                  selectedColor: _Ios.green,
                  backgroundColor: _Ios.elevated,
                  side: BorderSide.none,
                  onSelected: (_) => setS(() => accId = id),
                );
              }).toList(),
            ),
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: () async {
                final initD = DateTime.tryParse(dateStr) ?? DateTime.now();
                final picked = await showDatePicker(
                  context: ctx,
                  initialDate: initD,
                  firstDate: DateTime(2020),
                  lastDate: DateTime(2035),
                );
                if (picked != null) {
                  setS(() {
                    dateStr = '${picked.year}-${picked.month.toString().padLeft(2, "0")}-${picked.day.toString().padLeft(2, "0")}';
                  });
                }
              },
              icon: const Icon(CupertinoIcons.calendar, size: 17),
              label: Text(S.tf('sheet.date_lbl', [dateStr])),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: InputDecoration(labelText: S.t('pay.concept'))),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(S.t('pay.start_new'), style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13.5)),
                      const SizedBox(height: 2),
                      Text(
                        hasEarlyBonus ? S.t('pay.early_bonus_sub') : S.t('pay.start_new_sub'),
                        style: TextStyle(fontSize: 11.5, color: hasEarlyBonus ? _Ios.green : _Ios.muted),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                CupertinoSwitch(
                  activeTrackColor: _Ios.green,
                  value: startNewCycle,
                  onChanged: (v) => setS(() => startNewCycle = v),
                ),
              ],
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(S.t('pay.already_in_bal'), style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13.5)),
                      const SizedBox(height: 2),
                      Text(S.t('pay.already_in_bal_sub'), style: TextStyle(fontSize: 11.5, color: _Ios.muted)),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                CupertinoSwitch(
                  activeTrackColor: _Ios.blue,
                  value: alreadyInBalance,
                  onChanged: (v) => setS(() => alreadyInBalance = v),
                ),
              ],
            ),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                style: FilledButton.styleFrom(backgroundColor: _Ios.green),
                onPressed: () async {
                  final c = Money.parseUsdToCents(amt.text);
                  if (c <= 0) return;
                  await widget.repo.recordPaycheck(
                    amountCents: c,
                    accountId: accId,
                    occurredDate: dateStr,
                    description: desc.text.trim(),
                    startNewCycle: startNewCycle,
                    alreadyInBalance: alreadyInBalance,
                  );
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(S.t('pay.saved_toast'));
                },
                child: Text(S.t('pay.save_btn')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showBonusSheet() async {
    final amt = TextEditingController();
    final desc = TextEditingController();
    var dateStr = Ids.todayIso();
    var startNewCycle = false;
    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('bonus.title'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            Text(S.t('bonus.sub'), style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            TextField(
              controller: amt,
              autofocus: true,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
              decoration: InputDecoration(
                labelText: S.tf('goals.sheet.amount', [Money.activeCode]),
                hintText: '0.00',
                prefixText: '${Money.activeSymbol} ',
              ),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: InputDecoration(labelText: S.t('tr.concept'), hintText: S.t('bonus.hint'))),
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: () async {
                final initD = DateTime.tryParse(dateStr) ?? DateTime.now();
                final picked = await showDatePicker(
                  context: ctx,
                  initialDate: initD,
                  firstDate: DateTime(2020),
                  lastDate: DateTime(2035),
                );
                if (picked != null) {
                  setS(() {
                    dateStr = '${picked.year}-${picked.month.toString().padLeft(2, "0")}-${picked.day.toString().padLeft(2, "0")}';
                  });
                }
              },
              icon: const Icon(CupertinoIcons.calendar, size: 17),
              label: Text(S.tf('sheet.date_lbl', [dateStr])),
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(S.t('bonus.next_cycle'), style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 13.5)),
                      const SizedBox(height: 2),
                      Text(S.t('bonus.next_cycle_sub'), style: TextStyle(fontSize: 11.5, color: _Ios.muted)),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                CupertinoSwitch(
                  activeTrackColor: _Ios.amber,
                  value: startNewCycle,
                  onChanged: (v) => setS(() => startNewCycle = v),
                ),
              ],
            ),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  final c = Money.parseUsdToCents(amt.text);
                  if (c <= 0) return;
                  await widget.repo.recordBonus(
                    amountCents: c,
                    description: desc.text.trim().isEmpty ? S.t('bonus.def_desc') : desc.text.trim(),
                    occurredDate: dateStr,
                    startNewCycle: startNewCycle,
                  );
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(S.t('bonus.saved_toast'));
                },
                child: Text(S.t('bonus.btn')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showBudgetSheet() async {
    var cat = BovedaConst.categories.first;
    final lim = TextEditingController();
    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(S.t('bud.title'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const SizedBox(height: 14),
            DropdownButtonFormField<String>(
              initialValue: cat,
              items: BovedaConst.categories.map((c) => DropdownMenuItem(value: c, child: Text(S.categoryLabel(c)))).toList(),
              onChanged: (v) => setS(() => cat = v ?? cat),
              decoration: InputDecoration(labelText: S.t('sheet.category')),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: lim,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: S.tf('bud.limit_lbl', [Money.activeCode])),
            ),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  await widget.repo.setBudget(cat, Money.parseUsdToCents(lim.text), 'monthly');
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(S.t('bud.saved_toast'));
                },
                child: Text(S.t('bud.btn')),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showProductSheet({Map<String, Object?>? existing}) async {
    final name = TextEditingController(text: existing?['name'] as String? ?? '');
    final price = TextEditingController(text: existing != null ? Money.formatPlain((existing['price_cents'] as num).toInt()) : '');
    final desc = TextEditingController(text: existing?['description'] as String? ?? '');
    var store = (existing?['store_name'] as String?) ?? BovedaConst.stores.first;

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(existing == null ? S.t('prod.new') : S.t('prod.edit'), style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const SizedBox(height: 14),
            TextField(controller: name, decoration: InputDecoration(labelText: S.t('prod.name_lbl'), hintText: S.t('prod.name_hint'))),
            const SizedBox(height: 10),
            TextField(
              controller: price,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: S.tf('prod.price_lbl', [Money.activeCode]), prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: InputDecoration(labelText: S.t('prod.desc_lbl'), hintText: S.t('prod.desc_hint'))),
            const SizedBox(height: 12),
            Text(S.t('prod.store_lbl'), style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.muted)),
            const SizedBox(height: 6),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: BovedaConst.stores.map((s) {
                final sel = store == s;
                return ChoiceChip(
                  label: Text(s, style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: sel ? Colors.white : _Ios.ink)),
                  selected: sel,
                  selectedColor: _Ios.blue,
                  backgroundColor: _Ios.bg,
                  side: BorderSide.none,
                  onSelected: (_) => setS(() => store = s),
                );
              }).toList(),
            ),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  if (name.text.trim().isEmpty) return;
                  await widget.repo.upsertProduct(
                    id: existing?['id'] as String?,
                    name: name.text,
                    priceCents: Money.parseUsdToCents(price.text),
                    description: desc.text,
                    storeName: store,
                  );
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast(existing == null ? S.t('prod.saved_toast') : S.t('prod.updated_toast'));
                },
                child: Text(S.t('prod.save_btn')),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

// ======================= ONBOARDING iOS (SYNC PRIMERO, CERO CONFLICTOS) =======================
class _OnboardingView extends StatefulWidget {
  final BovedaRepository repo;
  final VoidCallback onDone;
  final VoidCallback? onSwitchProfile;
  const _OnboardingView({required this.repo, required this.onDone, this.onSwitchProfile});

  @override
  State<_OnboardingView> createState() => _OnboardingViewState();
}

class _OnboardingViewState extends State<_OnboardingView> {
  final _name = TextEditingController();
  final _salary = TextEditingController();
  final _cash = TextEditingController();
  final _debit = TextEditingController();
  final _creditLim = TextEditingController();
  final _savings = TextEditingController();
  late final TextEditingController _lanUrl;
  late final TextEditingController _lanPin;
  String _cycle = 'quincenal';
  bool _alreadyPaid = false;
  bool _syncing = false;
  bool _showManualForm = false;

  @override
  void initState() {
    super.initState();
    _lanUrl = TextEditingController(text: widget.repo.peerUrl);
    _lanPin = TextEditingController(text: widget.repo.pairingToken);
    final slotLabel = widget.repo.activeProfileSlot.label;
    if (slotLabel.isNotEmpty && slotLabel != 'Principal' && slotLabel != 'Nuevo perfil') {
      _name.text = slotLabel;
      _showManualForm = true;
    }
  }

  void _msg(String text, {bool error = false}) {
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(
        content: Text(text),
        behavior: SnackBarBehavior.floating,
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(14)),
        backgroundColor: error ? _Ios.red : _Ios.ink,
      ),
    );
  }

  Future<void> _discoverPc() async {
    setState(() => _syncing = true);
    final found = await widget.repo.discoverPcOnLan();
    if (!mounted) return;
    setState(() => _syncing = false);
    if (found != null) {
      _lanUrl.text = (found['lan_url'] as String?) ?? '';
      _msg(S.tf('sync.found_pc', [found['device_name'] ?? '']));
    } else {
      _msg(S.t('sync.not_found'), error: true);
    }
  }

  Future<void> _syncInitialFromPc() async {
    final url = _lanUrl.text.trim();
    final pin = _lanPin.text.trim();
    if (url.isEmpty || pin.isEmpty) {
      _msg(S.t('onb.err_empty'), error: true);
      return;
    }
    setState(() => _syncing = true);
    try {
      await widget.repo.saveLanConfig(url, pin);
      final res = await widget.repo.syncWithPcLan();
      final prof = await widget.repo.getProfile();
      if (prof == null) {
        _msg(S.t('onb.err_no_pc_prof'), error: true);
      } else {
        _msg(S.tf('onb.ok_pulled', [res['received'] ?? 0]));
        widget.onDone();
      }
    } catch (e) {
      _msg(S.tf('onb.err_conn', [e]), error: true);
    } finally {
      if (mounted) setState(() => _syncing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    _Ios.sync(context);
    return Scaffold(
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 28),
          children: [
            if (widget.onSwitchProfile != null) ...[
              Align(
                alignment: Alignment.centerLeft,
                child: OutlinedButton.icon(
                  onPressed: widget.onSwitchProfile,
                  icon: const Icon(CupertinoIcons.person_2_fill, size: 16),
                  label: Text(S.tf('onb.profile_switch', [widget.repo.activeProfileSlot.label])),
                ),
              ),
              const SizedBox(height: 12),
            ],
            // Selector rápido de idioma en Onboarding
            Align(
              alignment: Alignment.centerRight,
              child: SizedBox(
                width: 170,
                child: CupertinoSlidingSegmentedControl<String>(
                  groupValue: S.lang,
                  backgroundColor: _Ios.segBg, thumbColor: _Ios.isDark ? const Color(0xFF3A3A3C) : Colors.white,
                  children: const {
                    'es': Padding(padding: EdgeInsets.symmetric(vertical: 5), child: Text('ES', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700))),
                    'en': Padding(padding: EdgeInsets.symmetric(vertical: 5), child: Text('EN', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700))),
                  },
                  onValueChanged: (v) {
                    if (v != null) S.setLang(v);
                  },
                ),
              ),
            ),
            const SizedBox(height: 10),
            Center(
              child: ClipRRect(
                borderRadius: BorderRadius.circular(20),
                child: Image.asset('assets/icons/app_icon.png', width: 72, height: 72),
              ),
            ),
            const SizedBox(height: 14),
            const Text('PersonalBank', textAlign: TextAlign.center, style: TextStyle(fontSize: 28, fontWeight: FontWeight.w700, letterSpacing: -0.8)),
            const SizedBox(height: 4),
            Text(S.t('onb.tagline'),
                textAlign: TextAlign.center, style: TextStyle(color: _Ios.muted, fontSize: 14)),
            const SizedBox(height: 24),

            // Tarjeta principal: Traer datos de la PC
            Container(
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                color: _Ios.card,
                borderRadius: BorderRadius.circular(20),
                border: Border.all(color: _Ios.border, width: 0.8),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    children: [
                      Container(
                        width: 38,
                        height: 38,
                        decoration: BoxDecoration(color: _Ios.blueSoft, borderRadius: BorderRadius.circular(11)),
                        child: Icon(CupertinoIcons.wifi, color: _Ios.blue, size: 20),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(S.t('onb.sync_title'), style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
                            Text(S.t('onb.sync_sub'), style: TextStyle(fontSize: 12, color: _Ios.muted)),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  SizedBox(
                    width: double.infinity,
                    child: OutlinedButton.icon(
                      onPressed: _syncing ? null : _discoverPc,
                      icon: const Icon(CupertinoIcons.radiowaves_right, size: 18),
                      label: Text(S.t('sync.discover')),
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextField(controller: _lanUrl, decoration: InputDecoration(labelText: S.t('sync.url_label'), hintText: 'http://192.168.1.X:8787')),
                  const SizedBox(height: 10),
                  TextField(controller: _lanPin, keyboardType: TextInputType.number, decoration: InputDecoration(labelText: S.t('sync.pin_label'))),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      onPressed: _syncing ? null : _syncInitialFromPc,
                      icon: _syncing
                          ? const CupertinoActivityIndicator(color: Colors.white)
                          : const Icon(CupertinoIcons.arrow_down_circle_fill, size: 19),
                      label: Text(_syncing ? S.t('onb.connecting') : S.t('onb.pull_pc')),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),

            // Tarjeta secundaria: Configurar desde cero
            Material(
              color: _Ios.card,
              shape: RoundedRectangleBorder(
                borderRadius: BorderRadius.circular(20),
                side: BorderSide(color: _Ios.border, width: 0.8),
              ),
              clipBehavior: Clip.antiAlias,
              child: Padding(
                padding: const EdgeInsets.all(18),
                child: Column(
                children: [
                  InkWell(
                    onTap: () => setState(() => _showManualForm = !_showManualForm),
                    child: Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Text(S.t('onb.manual_title'), style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5)),
                        Icon(_showManualForm ? CupertinoIcons.chevron_up : CupertinoIcons.chevron_down, size: 18, color: _Ios.subtle),
                      ],
                    ),
                  ),
                  if (_showManualForm) ...[
                    const SizedBox(height: 14),
                    TextField(controller: _name, decoration: InputDecoration(labelText: S.t('onb.your_name'))),
                    const SizedBox(height: 10),
                    DropdownButtonFormField<String>(
                      initialValue: _cycle,
                      items: [
                        DropdownMenuItem(value: 'quincenal', child: Text(S.t('cycle.semi'))),
                        DropdownMenuItem(value: 'catorcenal', child: Text(S.t('cycle.biweekly'))),
                        DropdownMenuItem(value: 'mensual', child: Text(S.t('cycle.monthly'))),
                      ],
                      onChanged: (v) => setState(() => _cycle = v ?? 'quincenal'),
                      decoration: InputDecoration(labelText: S.t('onb.cycle')),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      controller: _salary,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: InputDecoration(
                        labelText: S.t('onb.salary'),
                        hintText: S.t('onb.salary_hint'),
                      ),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      controller: _cash,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: InputDecoration(labelText: S.t('onb.cash'), hintText: '0.00'),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      controller: _debit,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: InputDecoration(labelText: S.t('onb.debit'), hintText: '0.00'),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      controller: _creditLim,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: InputDecoration(labelText: S.t('onb.credit_lim'), hintText: '0.00'),
                    ),
                    const SizedBox(height: 10),
                    TextField(
                      controller: _savings,
                      keyboardType: const TextInputType.numberWithOptions(decimal: true),
                      decoration: InputDecoration(labelText: S.t('onb.savings'), hintText: '0.00'),
                    ),
                    const SizedBox(height: 12),
                    Container(
                      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
                      decoration: BoxDecoration(
                        color: _Ios.bg,
                        borderRadius: BorderRadius.circular(14),
                        border: Border.all(color: _Ios.border, width: 0.7),
                      ),
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  S.t('onb.already_paid'),
                                  style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: _Ios.ink),
                                ),
                                const SizedBox(height: 2),
                                Text(
                                  _alreadyPaid ? S.t('onb.already_paid_on') : S.t('onb.already_paid_off'),
                                  style: TextStyle(fontSize: 11.5, color: _Ios.muted),
                                ),
                              ],
                            ),
                          ),
                          const SizedBox(width: 8),
                          CupertinoSwitch(
                            activeTrackColor: _Ios.green,
                            value: _alreadyPaid,
                            onChanged: (v) => setState(() => _alreadyPaid = v),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(height: 14),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton(
                        onPressed: () async {
                          if (_name.text.trim().isEmpty) return;
                          await widget.repo.saveOnboarding(
                            name: _name.text,
                            cycleType: _cycle,
                            cutoffDay: 15,
                            anchorDate: Ids.todayIso(),
                            baseSalaryCents: Money.parseUsdToCents(_salary.text),
                            cashCents: Money.parseUsdToCents(_cash.text),
                            debitCents: Money.parseUsdToCents(_debit.text),
                            creditLimitCents: Money.parseUsdToCents(_creditLim.text),
                            creditDebtCents: 0,
                            savingsCents: Money.parseUsdToCents(_savings.text),
                            salaryAlreadyReceived: _alreadyPaid,
                          );
                          widget.onDone();
                        },
                        child: Text(S.t('onb.create_profile')),
                      ),
                    ),
                  ],
                ],
              ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
