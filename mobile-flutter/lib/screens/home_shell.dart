import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart';
import '../core/models.dart';
import '../services/boveda_services.dart';

/// Paleta iOS / Apple Wallet (blancos cálidos, sin deslumbramiento, acentos limpios).
class _Ios {
  static const bg = Color(0xFFF2F2F7);
  static const card = Color(0xFFFFFFFF);
  static const border = Color(0xFFE5E5EA);
  static const ink = Color(0xFF1C1C1E);
  static const muted = Color(0xFF6C6C70);
  static const subtle = Color(0xFF8E8E93);

  static const blue = Color(0xFF007AFF);
  static const blueSoft = Color(0xFFEAF3FF);
  static const green = Color(0xFF248A3D);
  static const greenSoft = Color(0xFFEAF8EE);
  static const amber = Color(0xFFC26200);
  static const amberSoft = Color(0xFFFFF4E5);
  static const red = Color(0xFFE02424);
  static const redSoft = Color(0xFFFDECEC);
  static const indigo = Color(0xFF5856D6);
  static const indigoSoft = Color(0xFFEFEFFE);
}

class HomeShell extends StatefulWidget {
  final BovedaRepository repo;
  const HomeShell({super.key, required this.repo});

  @override
  State<HomeShell> createState() => _HomeShellState();
}

class _HomeShellState extends State<HomeShell> {
  int _tab = 0;
  bool _loading = true;
  bool _needsOnboarding = false;
  String? _bootError;

  Map<String, dynamic> _balances = {};
  Map<String, dynamic> _analytics = {};
  Map<String, dynamic> _vault = {};
  List<Map<String, Object?>> _txs = [];
  List<Map<String, Object?>> _products = [];
  List<Map<String, dynamic>> _comparisons = [];
  int _pendingSync = 0;
  int _ledgerSegment = 0; // 0 = Todos, 1 = Hormiga
  int _prodSegment = 0; // 0 = Mis Productos, 1 = Comparador
  int _analyticsSegment = 0; // 0 = Ciclo, 1 = Mes, 2 = Todo
  String _prodSearch = '';
  String _userName = '';
  Map<String, Object?>? _profile;

  @override
  void initState() {
    super.initState();
    _reload();
  }

  Future<void> _reload() async {
    try {
      await widget.repo.init();
      final prof = await widget.repo.getProfile();
      if (prof != null) {
        Money.setActiveCurrency(prof['currency'] as String?);
      }
      final bal = await widget.repo.getBalancesSummary();
      final an = await widget.repo.getCycleAndMonthlyAnalytics();
      final vlt = await widget.repo.getVaultSummary();
      final txs = await widget.repo.listTransactions(antOnly: _ledgerSegment == 1);
      final prods = await widget.repo.listProducts(_prodSearch);
      final comp = await widget.repo.compareBasket(_prodSearch);
      final pending = await widget.repo.pendingOutboxCount();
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
                  const Icon(CupertinoIcons.exclamationmark_triangle_fill, color: _Ios.red, size: 36),
                  const SizedBox(height: 10),
                  const Text('No se pudo iniciar la base local', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 16)),
                  const SizedBox(height: 6),
                  Text(_bootError!, textAlign: TextAlign.center, style: const TextStyle(color: _Ios.muted, fontSize: 12.5)),
                  const SizedBox(height: 16),
                  FilledButton(
                    onPressed: () {
                      setState(() {
                        _loading = true;
                        _bootError = null;
                      });
                      _reload();
                    },
                    child: const Text('Reintentar'),
                  ),
                ],
              ),
            ),
          ),
        ),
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

    final titles = ['Resumen', 'Metas', 'Libro Mayor', 'Análisis', 'Canasta', 'Sync y Perfil'];
    final activeSlot = widget.repo.activeProfileSlot;
    final displayProfileName = _userName.isNotEmpty ? _userName : activeSlot.label;
    final initial = displayProfileName.trim().isNotEmpty ? displayProfileName.trim().substring(0, 1).toUpperCase() : 'P';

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
                    style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700, letterSpacing: -0.5, color: _Ios.ink),
                  ),
                  if (displayProfileName.isNotEmpty && _tab == 0)
                    Text(
                      'Hola, $displayProfileName · ${Money.activeCode}',
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(fontSize: 11.5, color: _Ios.muted, fontWeight: FontWeight.w500),
                    ),
                ],
              ),
            ),
          ],
        ),
        actions: [
          // Selector rápido de perfil (multi-persona en el mismo celular)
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
                    child: Text(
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
                      style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w600, color: _Ios.ink),
                    ),
                  ),
                  const SizedBox(width: 2),
                  const Icon(CupertinoIcons.chevron_down, size: 11, color: _Ios.subtle),
                ],
              ),
            ),
          ),
          GestureDetector(
            onTap: () => setState(() => _tab = 5),
            child: Container(
              margin: const EdgeInsets.only(right: 14),
              padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
              decoration: BoxDecoration(
                color: _tab == 5 ? _Ios.blueSoft : (_pendingSync > 0 ? _Ios.amberSoft : _Ios.greenSoft),
                borderRadius: BorderRadius.circular(20),
              ),
              child: Row(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    _pendingSync > 0 ? CupertinoIcons.clock_fill : CupertinoIcons.wifi,
                    size: 13,
                    color: _tab == 5 ? _Ios.blue : (_pendingSync > 0 ? _Ios.amber : _Ios.green),
                  ),
                  const SizedBox(width: 5),
                  Text(
                    _pendingSync > 0 ? '$_pendingSync' : 'Sync',
                    style: TextStyle(
                      fontSize: 11.5,
                      fontWeight: FontWeight.w600,
                      color: _tab == 5 ? _Ios.blue : (_pendingSync > 0 ? _Ios.amber : _Ios.green),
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
    const items = [
      (CupertinoIcons.square_grid_2x2, CupertinoIcons.square_grid_2x2_fill, 'Resumen'),
      (CupertinoIcons.flag, CupertinoIcons.flag_fill, 'Metas'),
      (CupertinoIcons.doc_text, CupertinoIcons.doc_text_fill, 'Libro'),
      (CupertinoIcons.chart_bar_alt_fill, CupertinoIcons.chart_bar_alt_fill, 'Análisis'),
      (CupertinoIcons.bag, CupertinoIcons.bag_fill, 'Canasta'),
    ];
    return Container(
      decoration: const BoxDecoration(
        color: Color(0xFFFBFBFD),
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
        ? 'DISPONIBLE DEL MES'
        : (ctype == 'quincenal' ? 'DISPONIBLE DE LA QUINCENA' : 'DISPONIBLE DE LA CATORCENA');
    final incomeLabel = ctype == 'mensual'
        ? 'Ingresos mensuales'
        : (ctype == 'quincenal' ? 'Ingresos quincenales' : 'Ingresos catorcenales');
    final income = (_analytics['cycle_income_cents'] as int?) ?? 0;
    final spent = (_analytics['cycle_expenses_cents'] as int?) ?? 0;
    final avail = (_analytics['cycle_available_cents'] as int?) ?? 0;
    final ant = (_analytics['cycle_ant_cents'] as int?) ?? 0;
    final pct = income > 0 ? (spent / income).clamp(0.0, 1.0) : 0.0;
    final recent = _txs.take(5).toList();

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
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
                    style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: _Ios.subtle),
                  ),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 9, vertical: 4),
                    decoration: BoxDecoration(color: _Ios.bg, borderRadius: BorderRadius.circular(12)),
                    child: Text(cy.label, style: const TextStyle(fontSize: 11, fontWeight: FontWeight.w600, color: _Ios.muted)),
                  ),
                ],
              ),
              const SizedBox(height: 8),
              Text(
                Money.formatUsd(avail),
                style: TextStyle(
                  fontSize: 36,
                  fontWeight: FontWeight.w700,
                  letterSpacing: -1.2,
                  color: avail >= 0 ? _Ios.ink : _Ios.red,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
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
                  Expanded(child: _miniStat('Gastado', Money.formatUsd(spent), _Ios.ink)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat('Hormiga', Money.formatUsd(ant), _Ios.amber)),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),

        // 3 Acciones rápidas estilo iOS (íconos limpios)
        Row(
          children: [
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.minus_circle_fill,
                color: _Ios.blue,
                bg: _Ios.blueSoft,
                label: 'Gasto',
                onTap: _showQuickExpenseSheet,
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.arrow_right_arrow_left,
                color: _Ios.indigo,
                bg: _Ios.indigoSoft,
                label: 'Retirar / Mover',
                onTap: _showTransferSheet,
              ),
            ),
            const SizedBox(width: 10),
            Expanded(
              child: _quickActionTile(
                icon: CupertinoIcons.sparkles,
                color: _Ios.green,
                bg: _Ios.greenSoft,
                label: '+ Bono',
                onTap: _showBonusSheet,
              ),
            ),
          ],
        ),
        const SizedBox(height: 20),

        _sectionHeader('TUS CUENTAS'),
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
              title: 'Efectivo',
              amount: Money.formatUsd(_balances['cash_cents'] ?? 0),
              sub: 'Billetera líquida',
              icon: CupertinoIcons.money_dollar_circle_fill,
              iconColor: _Ios.green,
              iconBg: _Ios.greenSoft,
            ),
            _accountTile(
              title: 'Débito',
              amount: Money.formatUsd(_balances['debit_cents'] ?? 0),
              sub: 'Banco líquido',
              icon: CupertinoIcons.creditcard_fill,
              iconColor: _Ios.blue,
              iconBg: _Ios.blueSoft,
            ),
            _accountTile(
              title: 'Crédito',
              amount: Money.formatUsd(_balances['credit_debt_cents'] ?? 0),
              amountColor: _Ios.red,
              sub: 'Disp. ${Money.formatUsd(_balances['credit_available_cents'] ?? 0)}',
              icon: CupertinoIcons.creditcard,
              iconColor: _Ios.red,
              iconBg: _Ios.redSoft,
            ),
            GestureDetector(
              onTap: () => setState(() => _tab = 1),
              child: _accountTile(
                title: 'Metas',
                amount: Money.formatUsd(((_balances['savings_cents'] as int?) ?? 0) + ((_vault['total_saved_cents'] as int?) ?? 0)),
                sub: 'Ahorrado: ${Money.formatUsd((_vault['total_saved_cents'] as int?) ?? 0)}',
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
            _sectionHeader('MOVIMIENTOS RECIENTES'),
            GestureDetector(
              onTap: () => setState(() => _tab = 2),
              child: const Text('Ver todos', style: TextStyle(color: _Ios.blue, fontSize: 13, fontWeight: FontWeight.w600)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        _iosCard(
          padding: EdgeInsets.zero,
          child: recent.isEmpty
              ? const Padding(
                  padding: EdgeInsets.all(24),
                  child: Center(
                    child: Text('Aún no hay movimientos. Toca "Gasto" arriba para registrar el primero.',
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
              const Text('TOTAL REAL GUARDADO EN TUS METAS',
                  style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: _Ios.subtle)),
              const SizedBox(height: 8),
              Text(
                Money.formatUsd(totalSaved),
                style: const TextStyle(
                  fontSize: 36,
                  fontWeight: FontWeight.w700,
                  letterSpacing: -1.2,
                  color: _Ios.green,
                  fontFeatures: [FontFeature.tabularFigures()],
                ),
              ),
              Text(
                'Ahorrado este mes: ${Money.formatUsd(savedMonth)} · Totalmente aparte de tu Efectivo y Débito',
                style: const TextStyle(color: _Ios.muted, fontSize: 12),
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
                      onPressed: () => _showPotSheet(),
                      icon: const Icon(CupertinoIcons.add, size: 18),
                      label: const Text('Nueva Cuenta'),
                    ),
                  ),
                  if (pots.isNotEmpty) ...[
                    const SizedBox(width: 10),
                    Expanded(
                      child: OutlinedButton.icon(
                        onPressed: () => _showVaultMoveSheet('deposit'),
                        icon: const Icon(CupertinoIcons.arrow_down_to_line, size: 17),
                        label: const Text('Meter Ahorro'),
                      ),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 20),

        _sectionHeader('MIS CUENTAS DE AHORRO Y METAS'),
        const SizedBox(height: 8),
        if (pots.isEmpty)
          _iosCard(
            padding: const EdgeInsets.all(22),
            child: Column(
              children: const [
                Icon(CupertinoIcons.shield_lefthalf_fill, size: 36, color: _Ios.green),
                SizedBox(height: 10),
                Text('Registra tus ahorros aparte', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15)),
                SizedBox(height: 4),
                Text(
                  'Por ejemplo: "Otra cuenta mía" con \$20.00 ya guardados. Así ves tu crecimiento real sin mezclarlo con tus gastos diarios.',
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
                              Text(loc.isEmpty ? 'Cuenta de ahorro aparte' : loc, style: const TextStyle(color: _Ios.muted, fontSize: 12)),
                            ],
                          ),
                        ),
                        Text(
                          Money.formatUsd(bal),
                          style: const TextStyle(fontSize: 19, fontWeight: FontWeight.w700, color: _Ios.green, fontFeatures: [FontFeature.tabularFigures()]),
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
                        '${potGoals.isNotEmpty ? "Metas totales" : "Meta"}: ${Money.formatUsd(target)} · Este mes: +${Money.formatUsd(mDep)}',
                        style: const TextStyle(fontSize: 11.5, color: _Ios.subtle),
                      ),
                    ] else ...[
                      const SizedBox(height: 6),
                      Text('Aportado este mes: +${Money.formatUsd(mDep)}', style: const TextStyle(fontSize: 11.5, color: _Ios.subtle)),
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
                                  'METAS EN ESTA CUENTA (${potGoals.length})',
                                  style: const TextStyle(fontSize: 10.5, fontWeight: FontWeight.w700, letterSpacing: 0.5, color: _Ios.subtle),
                                ),
                                Text(
                                  unassigned >= 0
                                      ? 'Libre: ${Money.formatUsd(unassigned)}'
                                      : 'Faltan: ${Money.formatUsd(unassigned.abs())}',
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
                                    side: const BorderSide(color: _Ios.border, width: 0.7),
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
                                                  style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 13.5, color: _Ios.ink),
                                                ),
                                              ),
                                              const SizedBox(width: 6),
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
                                                  child: const Text(
                                                    '+ Ahorrar',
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
                                                'Asignado: ${Money.formatUsd(gAlloc)} / ${Money.formatUsd(gTarget)}',
                                                style: const TextStyle(fontSize: 11, color: _Ios.muted),
                                              ),
                                              Text(
                                                gDone ? '¡Alcanzada!' : 'Faltan ${Money.formatUsd(gRem)}',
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
                          child: _presetPill('+ Meter', _Ios.greenSoft, _Ios.green, () => _showVaultMoveSheet('deposit', preselectPotId: p['id'] as String)),
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: _presetPill('− Sacar', _Ios.amberSoft, _Ios.amber, () => _showVaultMoveSheet('withdraw', preselectPotId: p['id'] as String)),
                        ),
                        const SizedBox(width: 6),
                        Expanded(
                          child: _presetPill('+ Meta', _Ios.blueSoft, _Ios.blue, () => _showGoalSheet(Map<String, dynamic>.from(p as Map))),
                        ),
                        const SizedBox(width: 4),
                        IconButton(
                          tooltip: 'Editar cuenta',
                          icon: const Icon(CupertinoIcons.pencil, size: 17, color: _Ios.muted),
                          onPressed: () => _showPotSheet(existing: p),
                        ),
                        IconButton(
                          tooltip: 'Borrar cuenta',
                          icon: const Icon(CupertinoIcons.trash, size: 17, color: _Ios.red),
                          onPressed: () async {
                            await widget.repo.deleteSavingsPot(p['id'] as String);
                            _reload();
                            _toast('Cuenta de ahorro eliminada');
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
          _sectionHeader('HISTORIAL DE METAS'),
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
                      subtitle: Text(gName.isEmpty ? shortOcc : 'Meta: $gName · $shortOcc',
                          style: const TextStyle(color: _Ios.subtle, fontSize: 12)),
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
          Text(existing == null ? 'Nueva Meta en ${pot['name']}' : 'Editar Meta',
              style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
          Text(
            'Cuenta: ${Money.formatUsd(potBal)} · Libre para asignar: ${Money.formatUsd(potFree < 0 ? 0 : potFree)}',
            style: const TextStyle(color: _Ios.muted, fontSize: 12.5),
          ),
          const SizedBox(height: 14),
          TextField(controller: name, autofocus: existing == null, decoration: const InputDecoration(labelText: 'Nombre de la meta', hintText: 'Ej. Emergencias, Teléfono, Viaje…')),
          const SizedBox(height: 10),
          TextField(
            controller: target,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: 'Objetivo a juntar (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: alloc,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: 'Ya apartado de esta cuenta (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(controller: note, decoration: const InputDecoration(labelText: 'Nota opcional')),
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
                    _toast('Meta eliminada');
                  },
                  child: const Text('Borrar'),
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
                    _toast(existing == null ? 'Meta agregada' : 'Meta actualizada');
                  },
                  child: Text(existing == null ? 'Agregar Meta' : 'Guardar Meta'),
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
          Text(existing == null ? 'Nueva Cuenta de Ahorro' : 'Editar Cuenta de Ahorro',
              style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
          const Text('Una sola cuenta de ahorro puede tener varias metas adentro (ej. Emergencias, Teléfono, Viaje).',
              style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
          const SizedBox(height: 14),
          TextField(controller: name, decoration: const InputDecoration(labelText: 'Nombre', hintText: 'Ej. Cuenta de ahorros, Otra cuenta…')),
          const SizedBox(height: 10),
          TextField(controller: loc, decoration: const InputDecoration(labelText: '¿Dónde está guardado?', hintText: 'Ej. Cuenta ahorros banco, efectivo…')),
          const SizedBox(height: 10),
          TextField(
            controller: open,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: 'Lo que ya tienes guardado hoy (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(
            controller: target,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            decoration: InputDecoration(labelText: 'Meta general opcional (si no usarás submetas)', hintText: 'Ej. 100.00'),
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
                _toast(existing == null ? 'Cuenta de ahorro creada' : 'Cuenta actualizada');
              },
              child: const Text('Guardar en Metas'),
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _showVaultMoveSheet(String moveType, {String? preselectPotId, String? preselectGoalId}) async {
    final pots = (_vault['pots'] as List?) ?? [];
    if (pots.isEmpty) return;
    final accs = ((_balances['accounts'] as List?) ?? [])
        .where((a) => a['account_type'] == 'cash' || a['account_type'] == 'debit')
        .toList();
    final isDep = moveType == 'deposit';
    var potId = preselectPotId ?? (pots.first['id'] as String);
    var goalId = preselectGoalId ?? '';
    var srcId = ''; // '' = Otra cuenta / Externo
    final amt = TextEditingController();
    final note = TextEditingController(text: isDep ? 'Ahorro del mes' : 'Retiro de ahorro');

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) {
          final activePot = pots.firstWhere((p) => p['id'] == potId, orElse: () => pots.first);
          final potGoals = (activePot['goals'] as List?) ?? [];
          if (goalId.isNotEmpty && !potGoals.any((g) => g['id'] == goalId)) {
            goalId = '';
          }
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(isDep ? 'Meter Ahorro a Metas' : 'Sacar Dinero de Metas',
                  style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
              const SizedBox(height: 14),
              DropdownButtonFormField<String>(
                initialValue: pots.any((p) => p['id'] == potId) ? potId : null,
                items: pots.map((p) => DropdownMenuItem<String>(value: p['id'] as String, child: Text('${p['name']} (${Money.formatUsd(((p['current_balance_cents'] as num?) ?? 0).toInt())})'))).toList(),
                onChanged: (v) => setS(() {
                  potId = v ?? potId;
                  goalId = '';
                }),
                decoration: const InputDecoration(labelText: 'Cuenta de Ahorro'),
              ),
              if (potGoals.isNotEmpty) ...[
                const SizedBox(height: 10),
                DropdownButtonFormField<String>(
                  initialValue: goalId,
                  items: [
                    const DropdownMenuItem<String>(value: '', child: Text('Sin meta específica (saldo libre)')),
                    ...potGoals.map((g) => DropdownMenuItem<String>(
                          value: g['id'] as String,
                          child: Text('${g['name']} (${Money.formatUsd(((g['allocated_cents'] as num?) ?? 0).toInt())} / ${Money.formatUsd(((g['target_cents'] as num?) ?? 0).toInt())})'),
                        )),
                  ],
                  onChanged: (v) => setS(() => goalId = v ?? ''),
                  decoration: InputDecoration(labelText: isDep ? '¿A qué meta va este ahorro?' : '¿De qué meta sale?'),
                ),
              ],
              const SizedBox(height: 10),
              TextField(
                controller: amt,
                autofocus: true,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
                decoration: InputDecoration(labelText: 'Monto (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
              ),
              const SizedBox(height: 10),
              DropdownButtonFormField<String>(
                initialValue: srcId,
                items: [
                  const DropdownMenuItem<String>(value: '', child: Text('Otra cuenta / Externo (no tocar Efectivo/Débito)')),
                  ...accs.map((a) => DropdownMenuItem<String>(
                        value: a['id'] as String,
                        child: Text('${isDep ? "Descontar de" : "Enviar a"} ${a['name']}'),
                      )),
                ],
                onChanged: (v) => setS(() => srcId = v ?? ''),
                decoration: InputDecoration(labelText: isDep ? '¿De dónde viene?' : '¿A dónde va?'),
              ),
              const SizedBox(height: 10),
              TextField(controller: note, decoration: const InputDecoration(labelText: 'Nota')),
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
                    _toast(isDep ? 'Ahorro registrado en Metas' : 'Retiro registrado');
                  },
                  child: Text(isDep ? 'Guardar Ahorro' : 'Confirmar Retiro'),
                ),
              ),
            ],
          );
        },
      ),
    );
  }

  // ======================= 3. LIBRO MAYOR =======================
  Widget _buildLedger() {
    return Column(
      children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(16, 8, 16, 12),
          child: Row(
            children: [
              Expanded(
                child: CupertinoSlidingSegmentedControl<int>(
                  groupValue: _ledgerSegment,
                  backgroundColor: const Color(0xFFE5E5EA),
                  children: const {
                    0: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Todos', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600))),
                    1: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Solo Hormiga', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600))),
                  },
                  onValueChanged: (v) {
                    if (v == null) return;
                    setState(() => _ledgerSegment = v);
                    _reload();
                  },
                ),
              ),
              const SizedBox(width: 10),
              _circleIconBtn(CupertinoIcons.plus, _Ios.blue, Colors.white, _showQuickExpenseSheet),
            ],
          ),
        ),
        Expanded(
          child: _txs.isEmpty
              ? Center(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: const [
                      Icon(CupertinoIcons.doc_text, size: 42, color: _Ios.subtle),
                      SizedBox(height: 10),
                      Text('Sin movimientos en esta vista', style: TextStyle(color: _Ios.muted, fontSize: 14)),
                    ],
                  ),
                )
              : ListView(
                  padding: const EdgeInsets.fromLTRB(16, 0, 16, 28),
                  children: [
                    _iosCard(
                      padding: EdgeInsets.zero,
                      child: Column(
                        children: List.generate(_txs.length, (i) {
                          return Column(
                            children: [
                              _txRow(_txs[i], allowEditDelete: true),
                              if (i < _txs.length - 1) const Divider(indent: 62, height: 1),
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
    final timingAdvice = (_analytics['timing_advice'] as String?) ??
        'Puedes correr este análisis cuando quieras · Recomendado al cierre de quincena o fin de mes.';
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
            backgroundColor: const Color(0xFFE5E5EA),
            children: const {
              0: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Ciclo actual', style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
              1: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Este Mes', style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
              2: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Todo', style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600))),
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
                  const Text('AHORRO REAL · SIN IA',
                      style: TextStyle(fontSize: 11, fontWeight: FontWeight.w700, letterSpacing: 0.6, color: _Ios.subtle)),
                  GestureDetector(
                    onTap: () async {
                      await _reload();
                      _toast('Análisis actualizado con todos tus gastos');
                    },
                    child: Container(
                      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
                      decoration: BoxDecoration(color: _Ios.blueSoft, borderRadius: BorderRadius.circular(10)),
                      child: const Text('Analizar ahora', style: TextStyle(color: _Ios.blue, fontWeight: FontWeight.w700, fontSize: 11.5)),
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
                    ? 'Ahorro real apartado en Metas · Ritmo mensual: ~${Money.formatUsd(dRealisticMonthly)}/mes'
                    : 'Aún sin aportes a Metas en este periodo (solo cuenta ahorro real)',
                style: const TextStyle(color: _Ios.muted, fontSize: 12),
              ),
              if (dExtraPot > 0) ...[
                const SizedBox(height: 10),
                Container(
                  padding: const EdgeInsets.all(11),
                  decoration: BoxDecoration(color: _Ios.greenSoft, borderRadius: BorderRadius.circular(12)),
                  child: Row(
                    children: [
                      const Icon(CupertinoIcons.sparkles, color: _Ios.green, size: 19),
                      const SizedBox(width: 9),
                      Expanded(
                        child: Text(
                          'Recortando los gastos de abajo puedes ahorrar +${Money.formatUsd(dExtraPot)} extra (subirías a ~${Money.formatUsd(dWithCuts)}/mes).',
                          style: const TextStyle(color: _Ios.green, fontWeight: FontWeight.w600, fontSize: 12),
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
                  Expanded(child: _miniStat('Ingresos', Money.formatUsd(dIncome), _Ios.green)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat('Gastado', Money.formatUsd(dSpent), _Ios.ink)),
                  Container(width: 0.7, height: 30, color: _Ios.border),
                  Expanded(child: _miniStat('Hormiga', Money.formatUsd(dAnt), _Ios.amber)),
                ],
              ),
              const SizedBox(height: 10),
              Text(timingAdvice, style: const TextStyle(color: _Ios.subtle, fontSize: 11.5)),
            ],
          ),
        ),
        const SizedBox(height: 18),

        _sectionHeader('EN QUÉ PUEDES DEJAR DE CONSUMIR'),
        const SizedBox(height: 8),
        _iosCard(
          padding: EdgeInsets.zero,
          child: cuts.isEmpty
              ? const Padding(
                  padding: EdgeInsets.all(20),
                  child: Text('Registra tus gastos del periodo para ver recomendaciones concretas de recorte y ahorro.',
                      style: TextStyle(color: _Ios.muted, fontSize: 13)),
                )
              : Column(
                  children: List.generate(cuts.length, (i) {
                    final c = cuts[i];
                    return Column(
                      children: [
                        ListTile(
                          leading: _iconBadge(CupertinoIcons.scissors, _Ios.amber, _Ios.amberSoft),
                          title: Text('${c['name']} (${c['category']})',
                              maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                          subtitle: Text(
                            'Gastaste ${Money.formatUsd(((c['total_cents'] as num?) ?? 0).toInt())} · ${c['reason']}',
                            style: const TextStyle(color: _Ios.muted, fontSize: 12),
                          ),
                          trailing: Text(
                            '+${Money.formatUsd(((c['suggested_saving_cents'] as num?) ?? 0).toInt())}',
                            style: const TextStyle(color: _Ios.green, fontWeight: FontWeight.w700, fontSize: 14),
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
          _sectionHeader('EN QUÉ SE FUE TU DINERO'),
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
                      title: Text(c['category'] as String, style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14)),
                      subtitle: Text('${c['share_pct']}% de tus ingresos', style: const TextStyle(color: _Ios.subtle, fontSize: 12)),
                      trailing: Text(
                        Money.formatUsd(((c['spent_cents'] as num?) ?? 0).toInt()),
                        style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 14, color: _Ios.ink),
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
            _sectionHeader('TOP 3 CATEGORÍAS EXCEDIDAS'),
            GestureDetector(
              onTap: _showBudgetSheet,
              child: const Text('+ Presupuesto', style: TextStyle(color: _Ios.blue, fontSize: 13, fontWeight: FontWeight.w600)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        _iosCard(
          padding: EdgeInsets.zero,
          child: top3.isEmpty
              ? const Padding(
                  padding: EdgeInsets.all(22),
                  child: Row(
                    children: [
                      Icon(CupertinoIcons.checkmark_circle_fill, color: _Ios.green, size: 22),
                      SizedBox(width: 12),
                      Expanded(
                        child: Text('Ninguna categoría excede tu presupuesto. Toca "+ Presupuesto" para definir límites.',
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
                          title: Text(e['category'], style: const TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5)),
                          subtitle: Text(
                            'Gastado ${Money.formatUsd(e['spent_cents'])} · Límite ${Money.formatUsd(e['limit_cents'])}',
                            style: const TextStyle(color: _Ios.muted, fontSize: 12),
                          ),
                          trailing: Text(
                            '+${Money.formatUsd(e['excess_cents'])}',
                            style: const TextStyle(color: _Ios.red, fontWeight: FontWeight.w700, fontSize: 14.5),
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
                      decoration: const InputDecoration(
                        hintText: 'Buscar producto o descripción…',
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
                  backgroundColor: const Color(0xFFE5E5EA),
                  children: const {
                    0: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Mis Productos', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600))),
                    1: Padding(padding: EdgeInsets.symmetric(vertical: 7), child: Text('Comparador Canasta', style: TextStyle(fontSize: 13, fontWeight: FontWeight.w600))),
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
          children: const [
            Icon(CupertinoIcons.bag, size: 42, color: _Ios.subtle),
            SizedBox(height: 10),
            Text('Toca + para agregar tus productos y precios', style: TextStyle(color: _Ios.muted, fontSize: 14)),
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
                      style: const TextStyle(color: _Ios.muted, fontSize: 12),
                    ),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        Text(
                          Money.formatUsd((p['price_cents'] as num).toInt()),
                          style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 15, color: _Ios.green),
                        ),
                        const SizedBox(width: 4),
                        IconButton(
                          icon: const Icon(CupertinoIcons.trash, size: 18, color: _Ios.red),
                          onPressed: () async {
                            await widget.repo.deleteProduct(p['id'] as String);
                            _reload();
                            _toast('Producto eliminado');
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
      return const Center(child: Text('Agrega el mismo producto en 2 cadenas para comparar', style: TextStyle(color: _Ios.muted)));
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
                      'Ahorro ${Money.formatUsd(g['savings_cents'])}',
                      style: const TextStyle(color: _Ios.green, fontWeight: FontWeight.w700, fontSize: 11.5),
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

  // ======================= 5. SINCRONIZACIÓN LAN Y SALARIO =======================
  Widget _buildSync() {
    final urlCtrl = TextEditingController(text: widget.repo.peerUrl);
    final pinCtrl = TextEditingController(text: widget.repo.pairingToken);
    final curCycle = (_profile?['cycle_type'] as String?) ?? 'mensual';
    final curMonthly = ((_profile?['monthly_salary_cents'] as num?) ?? 0).toInt();
    final curQ1 = ((_profile?['first_half_salary_cents'] as num?) ?? 0).toInt();
    final curQ2 = curMonthly > 0 ? (curMonthly - (curQ1 > 0 ? curQ1 : (curMonthly ~/ 2))).clamp(0, curMonthly) : 0;

    return ListView(
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 28),
      children: [
        // Tarjeta Perfiles independientes (varias personas en este mismo celular)
        _iosCard(
          padding: const EdgeInsets.all(18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(CupertinoIcons.person_2_fill, _Ios.indigo, _Ios.indigoSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Perfiles en este Celular', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5)),
                        Text(
                          '${widget.repo.profileSlots.length} ${widget.repo.profileSlots.length == 1 ? "perfil activo" : "perfiles separados"} · Datos 100% independientes',
                          style: const TextStyle(color: _Ios.muted, fontSize: 12),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 12),
              ...widget.repo.profileSlots.map((slot) {
                final active = slot.id == widget.repo.activeProfileSlotId;
                final ini = slot.label.trim().isNotEmpty ? slot.label.trim().substring(0, 1).toUpperCase() : 'P';
                return Padding(
                  padding: const EdgeInsets.only(bottom: 6),
                  child: Material(
                    color: active ? _Ios.blueSoft : _Ios.bg,
                    borderRadius: BorderRadius.circular(13),
                    clipBehavior: Clip.antiAlias,
                    child: ListTile(
                      dense: true,
                      onTap: active
                          ? null
                          : () async {
                              await widget.repo.switchProfile(slot.id);
                              setState(() {
                                _tab = 0;
                                _loading = true;
                              });
                              await _reload();
                              _toast('Perfil cambiado a ${slot.label}');
                            },
                      leading: CircleAvatar(
                        radius: 17,
                        backgroundColor: Color(slot.colorHex),
                        child: Text(ini, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 14)),
                      ),
                      title: Text(slot.label, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 14)),
                      subtitle: Text(
                        active ? 'Perfil activo ahora' : 'Toca para cambiar a este perfil',
                        style: TextStyle(fontSize: 11.5, color: active ? _Ios.blue : _Ios.muted),
                      ),
                      trailing: active
                          ? const Icon(CupertinoIcons.checkmark_circle_fill, color: _Ios.blue, size: 20)
                          : const Icon(CupertinoIcons.chevron_right, color: _Ios.subtle, size: 16),
                    ),
                  ),
                );
              }),
              const SizedBox(height: 8),
              Row(
                children: [
                  Expanded(
                    child: FilledButton.icon(
                      onPressed: _showCreateProfileSheet,
                      icon: const Icon(CupertinoIcons.person_add_solid, size: 17),
                      label: const Text('Agregar otro perfil'),
                    ),
                  ),
                  const SizedBox(width: 8),
                  OutlinedButton(
                    onPressed: _showProfileSwitcherSheet,
                    child: const Text('Gestionar'),
                  ),
                ],
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),

        // Tarjeta Salario Mensual / Quincenas desiguales
        _iosCard(
          padding: const EdgeInsets.all(18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(CupertinoIcons.calendar_today, _Ios.green, _Ios.greenSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Ciclo y Salario Base', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5)),
                        Text(
                          curMonthly > 0
                              ? '${curCycle.toUpperCase()} · Mes: ${Money.formatUsd(curMonthly)}${curCycle == "quincenal" ? " (1.ª Q: ${Money.formatUsd(curQ1 > 0 ? curQ1 : curMonthly ~/ 2)} · 2.ª Q: ${Money.formatUsd(curQ2)})" : ""}'
                              : 'Ciclo actual: ${curCycle.toUpperCase()}',
                          style: const TextStyle(color: _Ios.muted, fontSize: 12),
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
                  onPressed: _showSalaryCycleSheet,
                  icon: const Icon(CupertinoIcons.slider_horizontal_3, size: 18),
                  label: const Text('Configurar Salario Mensual / Quincenas'),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 14),
        _iosCard(
          padding: const EdgeInsets.all(18),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Row(
                children: [
                  _iconBadge(CupertinoIcons.wifi, _Ios.blue, _Ios.blueSoft),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Sincronización en Wi-Fi de Casa', style: TextStyle(fontWeight: FontWeight.w700, fontSize: 15.5)),
                        Text(
                          _pendingSync > 0 ? '$_pendingSync cambios listos para enviar a tu PC' : 'Todo sincronizado con tu PC',
                          style: const TextStyle(color: _Ios.muted, fontSize: 12.5),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: OutlinedButton.icon(
                  onPressed: () async {
                    final found = await widget.repo.discoverPcOnLan();
                    if (found != null) {
                      urlCtrl.text = found['lan_url'] ?? '';
                      await widget.repo.saveLanConfig(urlCtrl.text, pinCtrl.text);
                      _toast('PC encontrada: ${found['device_name']}');
                    } else {
                      _toast('No se detectó por UDP. Escribe la URL LAN de tu PC.', error: true);
                    }
                  },
                  icon: const Icon(CupertinoIcons.radiowaves_right, size: 18),
                  label: const Text('Descubrir PC en mi Wi-Fi'),
                ),
              ),
              const SizedBox(height: 12),
              TextField(controller: urlCtrl, decoration: const InputDecoration(labelText: 'URL LAN de tu PC', hintText: 'http://192.168.1.X:8787')),
              const SizedBox(height: 10),
              TextField(controller: pinCtrl, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'PIN de 6 dígitos (ver PC)')),
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: FilledButton.icon(
                  onPressed: () async {
                    try {
                      await widget.repo.saveLanConfig(urlCtrl.text, pinCtrl.text);
                      final res = await widget.repo.syncWithPcLan();
                      await _reload();
                      _toast('Sincronizado: ${res['pushed']} enviados, ${res['received']} recibidos');
                    } catch (e) {
                      _toast(e.toString(), error: true);
                    }
                  },
                  icon: const Icon(CupertinoIcons.arrow_2_circlepath, size: 18),
                  label: const Text('Sincronizar Ahora'),
                ),
              ),
              const SizedBox(height: 12),
              Text(
                'Última sincronización: ${widget.repo.lastSyncAt.isEmpty ? "Nunca" : widget.repo.lastSyncAt.replaceAll("T", " ").replaceAll("Z", "")}',
                style: const TextStyle(color: _Ios.subtle, fontSize: 11.5),
              ),
            ],
          ),
        ),
      ],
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
              const Text('Cambiar de Perfil', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
              const Text(
                'Cada persona tiene sus propias cuentas, gastos, metas y sincronización totalmente separadas.',
                style: TextStyle(color: _Ios.muted, fontSize: 12.5),
              ),
              const SizedBox(height: 14),
              ...slots.map((slot) {
                final isActive = slot.id == activeId;
                final ini = slot.label.trim().isNotEmpty ? slot.label.trim().substring(0, 1).toUpperCase() : 'P';
                return Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: Material(
                    color: isActive ? _Ios.blueSoft : _Ios.bg,
                    borderRadius: BorderRadius.circular(14),
                    clipBehavior: Clip.antiAlias,
                    child: ListTile(
                      onTap: () async {
                        if (isActive) {
                          Navigator.pop(ctx);
                          return;
                        }
                        Navigator.pop(ctx);
                        setState(() => _loading = true);
                        await widget.repo.switchProfile(slot.id);
                        setState(() => _tab = 0);
                        await _reload();
                        _toast('Cambiaste al perfil de ${slot.label}');
                      },
                      leading: CircleAvatar(
                        radius: 19,
                        backgroundColor: Color(slot.colorHex),
                        child: Text(ini, style: const TextStyle(color: Colors.white, fontWeight: FontWeight.w700, fontSize: 15)),
                      ),
                      title: Text(slot.label, style: const TextStyle(fontWeight: FontWeight.w700, fontSize: 15)),
                      subtitle: Text(
                        isActive ? 'Activo ahora' : 'Toca para entrar',
                        style: TextStyle(fontSize: 12, color: isActive ? _Ios.blue : _Ios.muted),
                      ),
                      trailing: Row(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          if (isActive)
                            const Icon(CupertinoIcons.checkmark_circle_fill, color: _Ios.blue, size: 22),
                          if (slots.length > 1)
                            IconButton(
                              tooltip: 'Eliminar perfil',
                              icon: const Icon(CupertinoIcons.trash, size: 18, color: _Ios.red),
                              onPressed: () async {
                                final ok = await showDialog<bool>(
                                  context: ctx,
                                  builder: (dCtx) => AlertDialog(
                                    title: Text('¿Eliminar perfil "${slot.label}"?'),
                                    content: const Text(
                                      'Se borrarán únicamente los datos guardados en este celular para este perfil. Los demás perfiles quedan intactos.',
                                    ),
                                    actions: [
                                      TextButton(onPressed: () => Navigator.pop(dCtx, false), child: const Text('Cancelar')),
                                      FilledButton(
                                        style: FilledButton.styleFrom(backgroundColor: _Ios.red),
                                        onPressed: () => Navigator.pop(dCtx, true),
                                        child: const Text('Eliminar'),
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
                                _toast('Perfil "${slot.label}" eliminado');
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
                  label: const Text('Agregar otro perfil / persona'),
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
            const Text('Nuevo Perfil', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const Text(
              'Ideal para llevar las finanzas de otra persona (pareja, familiar o negocio) en el mismo celular sin mezclar datos.',
              style: TextStyle(color: _Ios.muted, fontSize: 12.5),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: nameCtrl,
              autofocus: true,
              textCapitalization: TextCapitalization.words,
              decoration: const InputDecoration(
                labelText: 'Nombre del perfil o persona',
                hintText: 'Ej. María, Familia, Negocio…',
              ),
            ),
            const SizedBox(height: 14),
            const Text('Color del avatar', style: TextStyle(fontSize: 12.5, fontWeight: FontWeight.w600, color: _Ios.muted)),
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
                  _toast('Perfil "$label" creado. Configúralo o sincronízalo.');
                },
                child: const Text('Crear y entrar a este perfil'),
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
        side: const BorderSide(color: _Ios.border, width: 0.8),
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
          style: const TextStyle(fontSize: 11.5, fontWeight: FontWeight.w700, letterSpacing: 0.5, color: _Ios.subtle),
        ),
      );

  Widget _miniStat(String label, String val, Color color) => Column(
        children: [
          Text(label, style: const TextStyle(fontSize: 11, color: _Ios.subtle, fontWeight: FontWeight.w500)),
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
            Text(label, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.ink)),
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
    Color amountColor = _Ios.ink,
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
              Text(title, style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w600, color: _Ios.muted)),
            ],
          ),
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                amount,
                style: TextStyle(fontSize: 18.5, fontWeight: FontWeight.w700, color: amountColor, fontFeatures: const [FontFeature.tabularFigures()]),
              ),
              Text(sub, maxLines: 1, overflow: TextOverflow.ellipsis, style: const TextStyle(fontSize: 11, color: _Ios.subtle)),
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
    final desc = ((t['description'] as String?) ?? '').isNotEmpty ? t['description'] as String : (t['category'] as String? ?? 'Movimiento');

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
              child: const Text('Hormiga', style: TextStyle(color: _Ios.amber, fontSize: 10, fontWeight: FontWeight.w700)),
            ),
        ],
      ),
      subtitle: Text(
        '${t['category'] ?? 'Otros'} · $shortOcc',
        style: const TextStyle(color: _Ios.subtle, fontSize: 12),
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
              icon: const Icon(CupertinoIcons.trash, size: 17, color: _Ios.subtle),
              onPressed: () async {
                await widget.repo.deleteTransaction(t['id'] as String);
                _reload();
                _toast('Movimiento eliminado');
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
            const Text('Salario Base y Ciclo', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const Text('Configura tu salario mensual y, si cobras por quincena o catorcena, cuánto te depositan en cada pago.',
                style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            DropdownButtonFormField<String>(
              initialValue: cycle,
              items: const [
                DropdownMenuItem(value: 'mensual', child: Text('Mensual (sueldo total del mes)')),
                DropdownMenuItem(value: 'quincenal', child: Text('Quincenal (1-15 y 16-fin)')),
                DropdownMenuItem(value: 'catorcenal', child: Text('Catorcenal (cada 14 días)')),
              ],
              onChanged: (v) => setS(() => cycle = v ?? 'mensual'),
              decoration: const InputDecoration(labelText: 'Tipo de ciclo'),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: mCtrl,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: 'Salario base mensual (${Money.activeCode})', hintText: 'Ej. 1000.00'),
            ),
            if (cycle == 'quincenal' || cycle == 'catorcenal') ...[
              const SizedBox(height: 10),
              TextField(
                controller: q1Ctrl,
                keyboardType: const TextInputType.numberWithOptions(decimal: true),
                decoration: InputDecoration(
                  labelText: cycle == 'catorcenal'
                      ? 'Pago por catorcena (${Money.activeCode})'
                      : '1.ª Quincena opcional (${Money.activeCode})',
                  hintText: cycle == 'catorcenal'
                      ? 'Ej. monto exacto que recibes cada 14 días'
                      : 'Ej. 400.00 (la 2.ª se calcula sola)',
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
                  _toast('Salario y ciclo actualizados');
                },
                child: const Text('Guardar'),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _showQuickExpenseSheet() async {
    final amt = TextEditingController();
    final desc = TextEditingController();
    final accs = (_balances['accounts'] as List?) ?? [];
    var accId = accs.isNotEmpty ? accs.first['id'] as String : BovedaConst.accCashId;
    var cat = BovedaConst.categories.first;
    var isAnt = false;

    await _showIosSheet(
      StatefulBuilder(
        builder: (ctx, setS) => Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text('Nuevo Gasto', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const SizedBox(height: 14),
            TextField(
              controller: amt,
              autofocus: true,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 28, fontWeight: FontWeight.w700),
              decoration: InputDecoration(labelText: 'Monto (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: const InputDecoration(labelText: 'Producto o concepto', hintText: 'Ej. Café, almuerzo, transporte…')),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              initialValue: accs.any((a) => a['id'] == accId) ? accId : null,
              items: accs.map((a) => DropdownMenuItem<String>(value: a['id'] as String, child: Text('${a['name']} (${a['account_type']})'))).toList(),
              onChanged: (v) => setS(() => accId = v ?? accId),
              decoration: const InputDecoration(labelText: 'Cuenta'),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              initialValue: cat,
              items: BovedaConst.categories.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
              onChanged: (v) => setS(() => cat = v ?? cat),
              decoration: const InputDecoration(labelText: 'Categoría'),
            ),
            const SizedBox(height: 10),
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                const Row(
                  children: [
                    Icon(CupertinoIcons.flame_fill, color: _Ios.amber, size: 19),
                    SizedBox(width: 8),
                    Text('Marcar como Gasto Hormiga', style: TextStyle(fontWeight: FontWeight.w600)),
                  ],
                ),
                CupertinoSwitch(
                  activeTrackColor: _Ios.amber,
                  value: isAnt,
                  onChanged: (v) => setS(() => isAnt = v),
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
                  _toast('Gasto guardado offline');
                },
                child: const Text('Guardar Gasto'),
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
            const Text('Editar Movimiento Completo', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const Text('Corrige categoría, monto, tipo, cuenta, fecha o nota.', style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 14),
            DropdownButtonFormField<String>(
              initialValue: ['expense', 'income', 'bonus', 'transfer'].contains(txType) ? txType : 'expense',
              items: const [
                DropdownMenuItem(value: 'expense', child: Text('Gasto')),
                DropdownMenuItem(value: 'income', child: Text('Ingreso')),
                DropdownMenuItem(value: 'bonus', child: Text('Bono / Extra')),
                DropdownMenuItem(value: 'transfer', child: Text('Transferencia / Retiro')),
              ],
              onChanged: (v) => setS(() => txType = v ?? txType),
              decoration: const InputDecoration(labelText: 'Tipo de movimiento'),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: amt,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
              decoration: InputDecoration(labelText: 'Monto (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: const InputDecoration(labelText: 'Concepto / Descripción')),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              initialValue: catOptions.contains(cat) ? cat : catOptions.first,
              items: catOptions.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
              onChanged: (v) => setS(() => cat = v ?? cat),
              decoration: const InputDecoration(labelText: 'Categoría'),
            ),
            const SizedBox(height: 10),
            TextField(controller: subcat, decoration: const InputDecoration(labelText: 'Subcategoría (opcional)')),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              initialValue: accs.any((a) => a['id'] == accId) ? accId : null,
              items: accs.map((a) => DropdownMenuItem<String>(value: a['id'] as String, child: Text('${a['name']} (${a['account_type']})'))).toList(),
              onChanged: (v) => setS(() => accId = v ?? accId),
              decoration: const InputDecoration(labelText: 'Cuenta Origen'),
            ),
            if (txType == 'transfer') ...[
              const SizedBox(height: 10),
              DropdownButtonFormField<String>(
                initialValue: accs.any((a) => a['id'] == tgtId) ? tgtId : null,
                items: accs.map((a) => DropdownMenuItem<String>(value: a['id'] as String, child: Text('${a['name']} (${a['account_type']})'))).toList(),
                onChanged: (v) => setS(() => tgtId = v ?? tgtId),
                decoration: const InputDecoration(labelText: 'Cuenta Destino'),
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
              label: Text('Fecha: $dateStr'),
            ),
            const SizedBox(height: 10),
            TextField(controller: note, decoration: const InputDecoration(labelText: 'Nota opcional')),
            const SizedBox(height: 10),
            if (txType == 'expense')
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  const Text('Gasto Hormiga', style: TextStyle(fontWeight: FontWeight.w600)),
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
                    _toast('Movimiento eliminado');
                  },
                  child: const Text('Borrar'),
                ),
                const SizedBox(width: 10),
                Expanded(
                  child: FilledButton(
                    onPressed: () async {
                      final c = Money.parseUsdToCents(amt.text);
                      if (c <= 0) return;
                      if (txType == 'transfer' && accId == tgtId) {
                        _toast('La cuenta destino debe ser distinta a la origen', error: true);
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
                      _toast('Movimiento actualizado');
                    },
                    child: const Text('Guardar Cambios'),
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
    final desc = TextEditingController(text: 'Retiro de efectivo');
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
            const Text('Retirar o Mover Dinero', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const Text('No cuenta como gasto: mantiene intacto tu saldo líquido.', style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: _presetPill('Sacar Efectivo', _Ios.greenSoft, _Ios.green, () {
                    setS(() {
                      fromId = findByType('debit', fromId);
                      toId = findByType('cash', toId);
                      desc.text = 'Retiro de efectivo';
                    });
                  }),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _presetPill('Pagar Tarjeta', _Ios.amberSoft, _Ios.amber, () {
                    setS(() {
                      fromId = findByType('debit', fromId);
                      toId = findByType('credit', toId);
                      desc.text = 'Pago de tarjeta';
                    });
                  }),
                ),
                const SizedBox(width: 8),
                Expanded(
                  child: _presetPill('A Ahorros', _Ios.indigoSoft, _Ios.indigo, () {
                    setS(() {
                      fromId = findByType('debit', fromId);
                      toId = findByType('savings', toId);
                      desc.text = 'Aporte a ahorros';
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
              decoration: InputDecoration(labelText: 'Monto (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              key: ValueKey('from_$fromId'),
              initialValue: accs.any((a) => a['id'] == fromId) ? fromId : null,
              items: accs.map((a) => DropdownMenuItem<String>(value: a['id'] as String, child: Text('${a['name']} (${a['account_type']})'))).toList(),
              onChanged: (v) => setS(() => fromId = v ?? fromId),
              decoration: const InputDecoration(labelText: 'Sale de'),
            ),
            const SizedBox(height: 10),
            DropdownButtonFormField<String>(
              key: ValueKey('to_$toId'),
              initialValue: accs.any((a) => a['id'] == toId) ? toId : null,
              items: accs.map((a) => DropdownMenuItem<String>(value: a['id'] as String, child: Text('${a['name']} (${a['account_type']})'))).toList(),
              onChanged: (v) => setS(() => toId = v ?? toId),
              decoration: const InputDecoration(labelText: 'Entra a'),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: const InputDecoration(labelText: 'Concepto')),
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
                  _toast('Movimiento registrado');
                },
                child: const Text('Confirmar Movimiento'),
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

  Future<void> _showBonusSheet() async {
    final amt = TextEditingController();
    final desc = TextEditingController();
    await _showIosSheet(
      Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Text('Bono / Ingreso Extra', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
          const Text('Se suma al ahorro del ciclo actual sin alterar tu salario base.', style: TextStyle(color: _Ios.muted, fontSize: 12.5)),
          const SizedBox(height: 14),
          TextField(
            controller: amt,
            autofocus: true,
            keyboardType: const TextInputType.numberWithOptions(decimal: true),
            style: const TextStyle(fontSize: 24, fontWeight: FontWeight.w700),
            decoration: InputDecoration(labelText: 'Monto (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
          ),
          const SizedBox(height: 10),
          TextField(controller: desc, decoration: const InputDecoration(labelText: 'Concepto', hintText: 'Ej. Bono, freelance, extra…')),
          const SizedBox(height: 16),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: () async {
                final c = Money.parseUsdToCents(amt.text);
                if (c <= 0) return;
                await widget.repo.recordBonus(amountCents: c, description: desc.text.trim().isEmpty ? 'Bono extraordinario' : desc.text.trim());
                if (mounted) Navigator.pop(context);
                _reload();
                _toast('Bono auditado agregado');
              },
              child: const Text('Registrar Bono'),
            ),
          ),
        ],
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
            const Text('Límite Mensual por Categoría', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const SizedBox(height: 14),
            DropdownButtonFormField<String>(
              initialValue: cat,
              items: BovedaConst.categories.map((c) => DropdownMenuItem(value: c, child: Text(c))).toList(),
              onChanged: (v) => setS(() => cat = v ?? cat),
              decoration: const InputDecoration(labelText: 'Categoría'),
            ),
            const SizedBox(height: 10),
            TextField(
              controller: lim,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: 'Límite mensual (${Money.activeCode})'),
            ),
            const SizedBox(height: 16),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () async {
                  await widget.repo.setBudget(cat, Money.parseUsdToCents(lim.text), 'monthly');
                  if (ctx.mounted) Navigator.pop(ctx);
                  _reload();
                  _toast('Presupuesto guardado');
                },
                child: const Text('Guardar Umbral'),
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
            Text(existing == null ? 'Nuevo Producto' : 'Editar Producto', style: const TextStyle(fontSize: 20, fontWeight: FontWeight.w700)),
            const SizedBox(height: 14),
            TextField(controller: name, decoration: const InputDecoration(labelText: 'Nombre del producto', hintText: 'Ej. Arroz 5 lb')),
            const SizedBox(height: 10),
            TextField(
              controller: price,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: 'Precio (${Money.activeCode})', prefixText: '${Money.activeSymbol} '),
            ),
            const SizedBox(height: 10),
            TextField(controller: desc, decoration: const InputDecoration(labelText: 'Descripción', hintText: 'Marca, presentación o nota')),
            const SizedBox(height: 12),
            const Text('Supermercado', style: TextStyle(fontSize: 12, fontWeight: FontWeight.w600, color: _Ios.muted)),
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
                  _toast(existing == null ? 'Producto guardado' : 'Producto actualizado');
                },
                child: const Text('Guardar Producto'),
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
  final _salary = TextEditingController(text: '600.00');
  final _cash = TextEditingController(text: '0.00');
  final _debit = TextEditingController(text: '0.00');
  final _creditLim = TextEditingController(text: '500.00');
  final _savings = TextEditingController(text: '0.00');
  late final TextEditingController _lanUrl;
  late final TextEditingController _lanPin;
  String _cycle = 'quincenal';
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
      _msg('PC encontrada: ${found['device_name']}');
    } else {
      _msg('No se detectó por UDP. Escribe la URL LAN de tu PC (ej. http://192.168.1.X:8787).', error: true);
    }
  }

  Future<void> _syncInitialFromPc() async {
    final url = _lanUrl.text.trim();
    final pin = _lanPin.text.trim();
    if (url.isEmpty || pin.isEmpty) {
      _msg('Ingresa la URL LAN y el PIN de 6 dígitos de tu PC.', error: true);
      return;
    }
    setState(() => _syncing = true);
    try {
      await widget.repo.saveLanConfig(url, pin);
      final res = await widget.repo.syncWithPcLan();
      final prof = await widget.repo.getProfile();
      if (prof == null) {
        _msg('Conectado, pero aún no has configurado tu perfil en la PC.', error: true);
      } else {
        _msg('¡Listo! Se trajeron ${res['received']} datos de tu PC sin conflictos.');
        widget.onDone();
      }
    } catch (e) {
      _msg('No se pudo conectar: $e', error: true);
    } finally {
      if (mounted) setState(() => _syncing = false);
    }
  }

  @override
  Widget build(BuildContext context) {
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
                  label: Text('Perfil: ${widget.repo.activeProfileSlot.label} · Cambiar'),
                ),
              ),
              const SizedBox(height: 12),
            ],
            Center(
              child: ClipRRect(
                borderRadius: BorderRadius.circular(20),
                child: Image.asset('assets/icons/app_icon.png', width: 72, height: 72),
              ),
            ),
            const SizedBox(height: 14),
            const Text('PersonalBank', textAlign: TextAlign.center, style: TextStyle(fontSize: 28, fontWeight: FontWeight.w700, letterSpacing: -0.8)),
            const SizedBox(height: 4),
            const Text('Control financiero personal · 100% offline',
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
                        child: const Icon(CupertinoIcons.wifi, color: _Ios.blue, size: 20),
                      ),
                      const SizedBox(width: 12),
                      const Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text('Sincronizar desde tu PC', style: TextStyle(fontSize: 16, fontWeight: FontWeight.w700)),
                            Text('Evita conflictos trayendo tus datos primero', style: TextStyle(fontSize: 12, color: _Ios.muted)),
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
                      label: const Text('Descubrir PC en mi Wi-Fi'),
                    ),
                  ),
                  const SizedBox(height: 10),
                  TextField(controller: _lanUrl, decoration: const InputDecoration(labelText: 'URL LAN de tu PC', hintText: 'http://192.168.1.X:8787')),
                  const SizedBox(height: 10),
                  TextField(controller: _lanPin, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'PIN de 6 dígitos (ver PC)')),
                  const SizedBox(height: 14),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.icon(
                      onPressed: _syncing ? null : _syncInitialFromPc,
                      icon: _syncing
                          ? const CupertinoActivityIndicator(color: Colors.white)
                          : const Icon(CupertinoIcons.arrow_down_circle_fill, size: 19),
                      label: Text(_syncing ? 'Conectando…' : 'Traer mis datos de la PC'),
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
                side: const BorderSide(color: _Ios.border, width: 0.8),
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
                        const Text('Empezar desde cero en el celular', style: TextStyle(fontWeight: FontWeight.w600, fontSize: 14.5)),
                        Icon(_showManualForm ? CupertinoIcons.chevron_up : CupertinoIcons.chevron_down, size: 18, color: _Ios.subtle),
                      ],
                    ),
                  ),
                  if (_showManualForm) ...[
                    const SizedBox(height: 14),
                    TextField(controller: _name, decoration: const InputDecoration(labelText: 'Tu Nombre')),
                    const SizedBox(height: 10),
                    DropdownButtonFormField<String>(
                      initialValue: _cycle,
                      items: const [
                        DropdownMenuItem(value: 'quincenal', child: Text('Quincenal')),
                        DropdownMenuItem(value: 'catorcenal', child: Text('Catorcenal (14 días)')),
                        DropdownMenuItem(value: 'mensual', child: Text('Mensual')),
                      ],
                      onChanged: (v) => setState(() => _cycle = v ?? 'quincenal'),
                      decoration: const InputDecoration(labelText: 'Ciclo de pago'),
                    ),
                    const SizedBox(height: 10),
                    TextField(controller: _salary, keyboardType: const TextInputType.numberWithOptions(decimal: true), decoration: const InputDecoration(labelText: 'Salario base por ciclo')),
                    const SizedBox(height: 10),
                    TextField(controller: _cash, keyboardType: const TextInputType.numberWithOptions(decimal: true), decoration: const InputDecoration(labelText: 'Efectivo inicial')),
                    const SizedBox(height: 10),
                    TextField(controller: _debit, keyboardType: const TextInputType.numberWithOptions(decimal: true), decoration: const InputDecoration(labelText: 'Débito inicial')),
                    const SizedBox(height: 10),
                    TextField(controller: _creditLim, keyboardType: const TextInputType.numberWithOptions(decimal: true), decoration: const InputDecoration(labelText: 'Límite Tarjeta Crédito')),
                    const SizedBox(height: 10),
                    TextField(controller: _savings, keyboardType: const TextInputType.numberWithOptions(decimal: true), decoration: const InputDecoration(labelText: 'Ahorros iniciales')),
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
                          );
                          widget.onDone();
                        },
                        child: const Text('Crear perfil nuevo'),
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
