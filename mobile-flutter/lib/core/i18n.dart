import 'dart:ui';
import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Internacionalización (i18n) ligera y reactiva para PersonalBank Android (ES / EN).
/// Mantiene las claves canónicas de SQLite intactas para cero conflictos en Sync LAN.
class S {
  static final ValueNotifier<String> langNotifier = ValueNotifier<String>(_detectSystemLang());

  static String get lang => langNotifier.value;
  static bool get isEn => lang == 'en';

  static String _detectSystemLang() {
    try {
      final code = PlatformDispatcher.instance.locale.languageCode.toLowerCase();
      return code == 'es' ? 'es' : 'en';
    } catch (_) {
      return 'es';
    }
  }

  static Future<void> init() async {
    try {
      final prefs = await SharedPreferences.getInstance();
      final saved = prefs.getString('app_lang');
      if (saved == 'es' || saved == 'en') {
        langNotifier.value = saved!;
      } else {
        langNotifier.value = _detectSystemLang();
      }
    } catch (_) {}
  }

  static Future<void> setLang(String code) async {
    final clean = code.toLowerCase() == 'en' ? 'en' : 'es';
    langNotifier.value = clean;
    try {
      final prefs = await SharedPreferences.getInstance();
      await prefs.setString('app_lang', clean);
    } catch (_) {}
  }

  static String t(String key) {
    final table = isEn ? _en : _es;
    return table[key] ?? _es[key] ?? key;
  }

  static String tf(String key, List<Object> args) {
    var s = t(key);
    for (int i = 0; i < args.length; i++) {
      s = s.replaceAll('{$i}', '${args[i]}');
    }
    return s;
  }

  static const Map<String, String> _catEn = {
    'Alimentación': 'Food & Dining',
    'Supermercado': 'Groceries',
    'Transporte': 'Transport',
    'Vivienda': 'Housing',
    'Servicios': 'Utilities',
    'Salud': 'Health',
    'Café y Snacks': 'Coffee & Snacks',
    'Entretenimiento': 'Entertainment',
    'Educación': 'Education',
    'Ropa': 'Clothing',
    'Deudas': 'Debt',
    'Ahorro': 'Savings',
    'Otros': 'Other',
    'Transferencia': 'Transfer',
    'Ingresos': 'Income',
    'Bono / Ingreso Extra': 'Bonus / Extra Income',
  };

  static String categoryLabel(String? canonical) {
    final c = (canonical ?? '').trim();
    if (c.isEmpty) return isEn ? 'Other' : 'Otros';
    if (!isEn) return c;
    return _catEn[c] ?? c;
  }

  static String accountNameLabel(String? raw) {
    final n = (raw ?? '').trim();
    if (!isEn) return n;
    switch (n) {
      case 'Efectivo':
        return 'Cash';
      case 'Débito Principal':
        return 'Main Debit';
      case 'Tarjeta de Crédito':
        return 'Credit Card';
      case 'Ahorros':
        return 'Savings';
      default:
        return n;
    }
  }

  static String accountTypeLabel(String? type) {
    switch ((type ?? '').toLowerCase()) {
      case 'cash':
        return t('acc.cash');
      case 'debit':
        return t('acc.debit');
      case 'credit':
        return t('acc.credit');
      case 'savings':
        return t('acc.savings');
      default:
        return type ?? '';
    }
  }

  static String cycleLabel(String? type) {
    switch ((type ?? '').toLowerCase()) {
      case 'mensual':
        return t('cycle.monthly');
      case 'quincenal':
        return t('cycle.semi');
      case 'catorcenal':
        return t('cycle.biweekly');
      default:
        return type ?? '';
    }
  }

  static const Map<String, String> _es = {
    // Tabs & Nav
    'tab.dashboard': 'Resumen',
    'tab.goals': 'Metas',
    'tab.ledger': 'Libro',
    'tab.ledger_full': 'Libro Mayor',
    'tab.analytics': 'Análisis',
    'tab.products': 'Canasta',
    'tab.sync': 'Sync y Perfil',
    'app.hello': 'Hola, {0} · {1}',
    'app.sync': 'Sync',
    'app.boot_err': 'No se pudo iniciar la base local',
    'app.retry': 'Reintentar',

    // Accounts & Types
    'acc.cash': 'Efectivo',
    'acc.debit': 'Débito',
    'acc.credit': 'Crédito',
    'acc.savings': 'Ahorros',
    'tx.expense': 'Gasto',
    'tx.income': 'Ingreso',
    'tx.bonus': 'Bono / Extra',
    'tx.transfer': 'Transferencia / Retiro',
    'cycle.monthly': 'Mensual',
    'cycle.semi': 'Quincenal',
    'cycle.biweekly': 'Catorcenal (14 días)',

    // Dashboard
    'dash.avail.monthly': 'DISPONIBLE DEL MES',
    'dash.avail.semi': 'DISPONIBLE DE LA QUINCENA',
    'dash.avail.biweekly': 'DISPONIBLE DE LA CATORCENA',
    'dash.income.monthly': 'Ingresos mensuales',
    'dash.income.semi': 'Ingresos quincenales',
    'dash.income.biweekly': 'Ingresos catorcenales',
    'dash.spent': 'Gastado',
    'dash.ant': 'Hormiga',
    'dash.act.expense': 'Gasto',
    'dash.act.transfer': 'Retirar / Mover',
    'dash.act.bonus': '+ Bono',
    'dash.your_accounts': 'TUS CUENTAS',
    'dash.cash_sub': 'Billetera líquida',
    'dash.debit_sub': 'Banco líquido',
    'dash.credit_sub': 'Disp. {0}',
    'dash.goals_sub': 'Ahorrado: {0}',
    'dash.recent': 'MOVIMIENTOS RECIENTES',
    'dash.see_all': 'Ver todos',
    'dash.no_txs': 'Aún no hay movimientos. Toca "Gasto" arriba para registrar el primero.',

    // Goals
    'goals.hero_kicker': 'TOTAL REAL GUARDADO EN TUS METAS',
    'goals.hero_sub': 'Ahorrado este mes: {0} · Totalmente aparte de tu Efectivo y Débito',
    'goals.new_acc': 'Nueva Cuenta',
    'goals.add_savings': 'Meter Ahorro',
    'goals.section_accs': 'MIS CUENTAS DE AHORRO Y METAS',
    'goals.empty_title': 'Registra tus ahorros aparte',
    'goals.empty_sub': 'Por ejemplo: tu cuenta de ahorros aparte. Así ves tu crecimiento real sin mezclarlo con tus gastos diarios.',
    'goals.separate_acc': 'Cuenta de ahorro aparte',
    'goals.total_goals': 'Metas totales',
    'goals.meta_single': 'Meta',
    'goals.this_month': 'Este mes: +{0}',
    'goals.month_added': 'Aportado este mes: +{0}',
    'goals.in_account': 'METAS EN ESTA CUENTA ({0})',
    'goals.free': 'Libre: {0}',
    'goals.short': 'Faltan: {0}',
    'goals.btn_save_small': '+ Ahorrar',
    'goals.btn_assign_free': 'Asignar libre',
    'goals.assign_free_title': 'Asignar saldo libre a {0}',
    'goals.assign_free_sub': 'Tienes {0} libres en esta cuenta. Elige cuánto quieres apartar para esta meta (no suma dinero nuevo).',
    'goals.assign_free_btn': 'Asignar a esta Meta',
    'goals.assign_free_over': 'Solo tienes {0} libres en esta cuenta.',
    'goals.assign_free_ok': 'Saldo libre asignado a {0}',
    'goals.assigned_of': 'Asignado: {0} / {1}',
    'goals.reached': '¡Alcanzada!',
    'goals.remaining': 'Faltan {0}',
    'goals.pill_deposit': '+ Meter',
    'goals.pill_withdraw': '− Sacar',
    'goals.pill_goal': '+ Meta',
    'goals.history': 'HISTORIAL DE METAS',
    'goals.toast_acc_del': 'Cuenta de ahorro eliminada',
    'goals.toast_goal_del': 'Meta eliminada',
    'goals.toast_goal_add': 'Meta agregada',
    'goals.toast_goal_upd': 'Meta actualizada',
    'goals.toast_acc_add': 'Cuenta de ahorro creada',
    'goals.toast_acc_upd': 'Cuenta actualizada',
    'goals.toast_dep': 'Ahorro registrado en Metas',
    'goals.toast_wdr': 'Retiro registrado',
    'goals.sheet.new_goal': 'Nueva Meta en {0}',
    'goals.sheet.edit_goal': 'Editar Meta',
    'goals.sheet.acc_free': 'Cuenta: {0} · Libre para asignar: {1}',
    'goals.sheet.goal_name': 'Nombre de la meta',
    'goals.sheet.goal_hint': 'Ej. Emergencias, Teléfono, Viaje…',
    'goals.sheet.target': 'Objetivo a juntar ({0})',
    'goals.sheet.alloc': 'Ya apartado de esta cuenta ({0})',
    'goals.sheet.note': 'Nota opcional',
    'goals.sheet.btn_del': 'Borrar',
    'goals.sheet.btn_add_goal': 'Agregar Meta',
    'goals.sheet.btn_save_goal': 'Guardar Meta',
    'goals.sheet.new_acc': 'Nueva Cuenta de Ahorro',
    'goals.sheet.edit_acc': 'Editar Cuenta de Ahorro',
    'goals.sheet.acc_desc': 'Una sola cuenta de ahorro puede tener varias metas adentro (ej. Emergencias, Teléfono, Viaje).',
    'goals.sheet.acc_name': 'Nombre',
    'goals.sheet.acc_loc': '¿Dónde está guardado?',
    'goals.sheet.acc_open': 'Lo que ya tienes guardado hoy ({0})',
    'goals.sheet.acc_target': 'Primera meta opcional ({0})',
    'goals.sheet.btn_save_acc': 'Guardar en Metas',
    'goals.sheet.dep_title': 'Meter Ahorro a Metas',
    'goals.sheet.wdr_title': 'Sacar Dinero de Metas',
    'goals.sheet.acc_label': 'Cuenta de Ahorro',
    'goals.sheet.no_goal': 'Sin meta específica (saldo libre)',
    'goals.sheet.q_goal_dep': '¿A qué meta va este ahorro?',
    'goals.sheet.q_goal_wdr': '¿De qué meta sale?',
    'goals.sheet.amount': 'Monto ({0})',
    'goals.sheet.ext_src': 'Otra cuenta / Externo (no tocar Efectivo/Débito)',
    'goals.sheet.from_acc': 'Descontar de {0}',
    'goals.sheet.to_acc': 'Enviar a {0}',
    'goals.sheet.q_from': '¿De dónde viene?',
    'goals.sheet.q_to': '¿A dónde va?',
    'goals.sheet.note_lbl': 'Nota',
    'goals.sheet.btn_dep': 'Guardar Ahorro',
    'goals.sheet.btn_wdr': 'Confirmar Retiro',

    // Ledger
    'ledger.all': 'Todos',
    'ledger.ant_only': 'Solo Hormiga',
    'ledger.empty': 'Sin movimientos en esta vista',

    // Analytics
    'an.seg_cycle': 'Ciclo actual',
    'an.seg_month': 'Este Mes',
    'an.seg_all': 'Todo',
    'an.kicker': 'AHORRO REAL · SIN IA',
    'an.run_now': 'Analizar ahora',
    'an.toast_done': 'Análisis actualizado con todos tus gastos',
    'an.real_pace': 'Ahorro real apartado en Metas · Ritmo mensual: ~{0}/mes',
    'an.real_none': 'Aún sin aportes a Metas en este periodo (solo cuenta ahorro real)',
    'an.extra_banner': 'Recortando los gastos de abajo puedes ahorrar +{0} extra (subirías a ~{1}/mes).',
    'an.income': 'Ingresos',
    'an.cuts_header': 'EN QUÉ PUEDES DEJAR DE CONSUMIR',
    'an.cuts_empty': 'Registra tus gastos del periodo para ver recomendaciones concretas de recorte y ahorro.',
    'an.spent_x': 'Gastaste {0} · {1}',
    'an.cats_header': 'EN QUÉ SE FUE TU DINERO',
    'an.share_pct': '{0}% de tus ingresos',
    'an.top3_header': 'TOP 3 CATEGORÍAS EXCEDIDAS',
    'an.add_budget': '+ Presupuesto',
    'an.top3_ok': 'Ninguna categoría excede tu presupuesto. Toca "+ Presupuesto" para definir límites.',
    'an.spent_limit': 'Gastado {0} · Límite {1}',

    // Products
    'prod.search_hint': 'Buscar producto o descripción…',
    'prod.seg_mine': 'Mis Productos',
    'prod.seg_compare': 'Comparador Canasta',
    'prod.empty': 'Toca + para agregar tus productos y precios',
    'prod.compare_empty': 'Agrega el mismo producto en 2 cadenas para comparar',
    'prod.savings_badge': 'Ahorro {0}',
    'prod.deleted': 'Producto eliminado',

    // Sync & Profile
    'sync.profiles_title': 'Perfiles en este Celular',
    'sync.profiles_sub': '{0} {1} · Datos 100% independientes',
    'sync.profile_1': 'perfil activo',
    'sync.profile_n': 'perfiles separados',
    'sync.active_now': 'Perfil activo ahora',
    'sync.tap_switch': 'Toca para cambiar a este perfil',
    'sync.add_profile': 'Agregar otro perfil',
    'sync.manage': 'Gestionar',
    'sync.lang_title': 'Idioma de la App',
    'sync.lang_sub': 'Cambia entre Español e Inglés al instante sin afectar tus datos',
    'sync.salary_title': 'Ciclo y Salario Base',
    'sync.salary_btn': 'Configurar Salario Mensual / Quincenas',
    'sync.lan_title': 'Sincronización en Wi-Fi de Casa',
    'sync.lan_pending': '{0} cambios listos para enviar a tu PC',
    'sync.lan_synced': 'Todo sincronizado con tu PC',
    'sync.discover': 'Descubrir PC en mi Wi-Fi',
    'sync.url_label': 'URL LAN de tu PC',
    'sync.pin_label': 'PIN de 6 dígitos (ver PC)',
    'sync.sync_now': 'Sincronizar Ahora',
    'sync.last_sync': 'Última sincronización: {0}',
    'sync.never': 'Nunca',
    'sync.found_pc': 'PC encontrada: {0}',
    'sync.not_found': 'No se detectó por UDP. Escribe la URL LAN de tu PC.',
    'sync.done': 'Sincronizado: {0} enviados, {1} recibidos',

    // Sheets (Edit / Quick Expense / Transfer / Bonus / Salary / Profiles)
    'sheet.new_expense': 'Nuevo Gasto',
    'sheet.concept': 'Producto o concepto',
    'sheet.concept_hint': 'Ej. Café, almuerzo, transporte…',
    'sheet.account': 'Cuenta',
    'sheet.category': 'Categoría',
    'sheet.mark_ant': 'Marcar como Gasto Hormiga',
    'sheet.save_expense': 'Guardar Gasto',
    'sheet.saved_offline': 'Gasto guardado offline',
    'sheet.edit_tx': 'Editar Movimiento Completo',
    'sheet.edit_tx_sub': 'Corrige categoría, monto, tipo, cuenta, fecha o nota.',
    'sheet.tx_type': 'Tipo de movimiento',
    'sheet.subcat': 'Subcategoría (opcional)',
    'sheet.acc_from': 'Cuenta Origen',
    'sheet.acc_to': 'Cuenta Destino',
    'sheet.date_lbl': 'Fecha: {0}',
    'sheet.ant_lbl': 'Gasto Hormiga',
    'sheet.save_changes': 'Guardar Cambios',
    'sheet.tx_deleted': 'Movimiento eliminado',
    'sheet.tx_updated': 'Movimiento actualizado',
    'sheet.switch_profile': 'Cambiar de Perfil',
    'sheet.switch_sub': 'Cada persona tiene sus propias cuentas, gastos, metas y sincronización totalmente separadas.',
    'sheet.new_profile': 'Nuevo Perfil',
    'sheet.new_profile_sub': 'Ideal para llevar las finanzas de otra persona (pareja, familiar o negocio) en el mismo celular sin mezclar datos.',
    'sheet.profile_name': 'Nombre del perfil o persona',
    'sheet.avatar_color': 'Color del avatar',
    'sheet.create_enter': 'Crear y entrar a este perfil',
    'sheet.add_other_profile': 'Agregar otro perfil / persona',
    'sheet.cancel': 'Cancelar',
    'sheet.delete': 'Eliminar',

    // Onboarding
    'onb.tagline': 'Control financiero personal · 100% offline',
    'onb.sync_title': 'Sincronizar desde tu PC',
    'onb.sync_sub': 'Evita conflictos trayendo tus datos primero',
    'onb.pull_pc': 'Traer mis datos de la PC',
    'onb.connecting': 'Conectando…',
    'onb.manual_title': 'Empezar desde cero en el celular',
    'onb.your_name': 'Tu Nombre',
    'onb.cycle': 'Ciclo de pago',
    'onb.salary': 'Salario base por ciclo',
    'onb.cash': 'Efectivo inicial',
    'onb.debit': 'Débito inicial',
    'onb.credit_lim': 'Límite Tarjeta Crédito',
    'onb.savings': 'Ahorros iniciales',
    'onb.create_profile': 'Crear perfil nuevo',
    'onb.profile_switch': 'Perfil: {0} · Cambiar',
    'onb.err_empty': 'Ingresa la URL LAN y el PIN de 6 dígitos de tu PC.',
    'onb.err_no_pc_prof': 'Conectado, pero aún no has configurado tu perfil en la PC.',
    'onb.ok_pulled': '¡Listo! Se trajeron {0} datos de tu PC sin conflictos.',
    'onb.err_conn': 'No se pudo conectar: {0}',

    // Extra Goals / Sync / Sheets
    'goals.edit_acc_tip': 'Editar cuenta',
    'goals.del_acc_tip': 'Borrar cuenta',
    'goals.meta_prefix': 'Meta: {0} · {1}',
    'goals.sheet.acc_name_hint': 'Ej. Cuenta de ahorros, Otra cuenta…',
    'goals.sheet.acc_loc_hint': 'Ej. Cuenta ahorros banco, efectivo…',
    'goals.sheet.acc_target_opt': 'Meta general opcional (si no usarás submetas)',
    'goals.sheet.dep_note_def': 'Ahorro del mes',
    'goals.sheet.wdr_note_def': 'Retiro de ahorro',
    'an.timing_default': 'Puedes correr este análisis cuando quieras · Recomendado al cierre de quincena o fin de mes.',
    'sync.profile_switched': 'Perfil cambiado a {0}',
    'sync.salary_summary_monthly': '{0} · Mes: {1}',
    'sync.salary_summary_semi': '{0} · Mes: {1} (1.ª Q: {2} · 2.ª Q: {3})',
    'sync.salary_summary_cycle': 'Ciclo actual: {0}',
    'sheet.profile_active': 'Activo ahora',
    'sheet.profile_tap': 'Toca para entrar',
    'sheet.profile_del_tip': 'Eliminar perfil',
    'sheet.profile_del_q': '¿Eliminar perfil "{0}"?',
    'sheet.profile_del_body': 'Se borrarán únicamente los datos guardados en este celular para este perfil. Los demás perfiles quedan intactos.',
    'sheet.profile_del_toast': 'Perfil "{0}" eliminado',
    'sheet.profile_name_hint': 'Ej. María, Familia, Negocio…',
    'sheet.profile_created_toast': 'Perfil "{0}" creado. Configúralo o sincronízalo.',
    'tx.default_name': 'Movimiento',
    'salary.title': 'Salario Base y Ciclo',
    'salary.sub': 'Configura tu salario mensual y, si cobras por quincena o catorcena, cuánto te depositan en cada pago.',
    'salary.opt_monthly': 'Mensual (sueldo total del mes)',
    'salary.opt_semi': 'Quincenal (1-15 y 16-fin)',
    'salary.opt_biweekly': 'Catorcenal (cada 14 días)',
    'salary.cycle_type': 'Tipo de ciclo',
    'salary.monthly_lbl': 'Salario base mensual ({0})',
    'salary.biweekly_lbl': 'Pago por catorcena ({0})',
    'salary.semi_lbl': '1.ª Quincena opcional ({0})',
    'salary.biweekly_hint': 'Ej. monto exacto que recibes cada 14 días',
    'salary.semi_hint': 'Ej. 400.00 (la 2.ª se calcula sola)',
    'salary.save': 'Guardar',
    'salary.saved_toast': 'Salario y ciclo actualizados',
    'sheet.desc_lbl': 'Concepto / Descripción',
    'sheet.diff_accounts': 'La cuenta destino debe ser distinta a la origen',
    'tr.title': 'Retirar o Mover Dinero',
    'tr.sub': 'No cuenta como gasto: mantiene intacto tu saldo líquido.',
    'tr.preset_cash': 'Sacar Efectivo',
    'tr.preset_card': 'Pagar Tarjeta',
    'tr.preset_save': 'A Ahorros',
    'tr.desc_cash': 'Retiro de efectivo',
    'tr.desc_card': 'Pago de tarjeta',
    'tr.desc_save': 'Aporte a ahorros',
    'tr.from': 'Sale de',
    'tr.to': 'Entra a',
    'tr.concept': 'Concepto',
    'tr.confirm': 'Confirmar Movimiento',
    'tr.saved_toast': 'Movimiento registrado',
    'bonus.title': 'Bono / Ingreso Extra',
    'bonus.sub': 'Se suma al ahorro del ciclo actual sin alterar tu salario base.',
    'bonus.hint': 'Ej. Bono, freelance, extra…',
    'bonus.def_desc': 'Bono extraordinario',
    'bonus.btn': 'Registrar Bono',
    'bonus.saved_toast': 'Bono auditado agregado',
    'bud.title': 'Límite Mensual por Categoría',
    'bud.limit_lbl': 'Límite mensual ({0})',
    'bud.btn': 'Guardar Umbral',
    'bud.saved_toast': 'Presupuesto guardado',
    'prod.new': 'Nuevo Producto',
    'prod.edit': 'Editar Producto',
    'prod.name_lbl': 'Nombre del producto',
    'prod.name_hint': 'Ej. Arroz 5 lb',
    'prod.price_lbl': 'Precio ({0})',
    'prod.desc_lbl': 'Descripción',
    'prod.desc_hint': 'Marca, presentación o nota',
    'prod.store_lbl': 'Supermercado',
    'prod.save_btn': 'Guardar Producto',
    'prod.saved_toast': 'Producto guardado',
    'prod.updated_toast': 'Producto actualizado',
  };

  static const Map<String, String> _en = {
    // Tabs & Nav
    'tab.dashboard': 'Overview',
    'tab.goals': 'Goals',
    'tab.ledger': 'Ledger',
    'tab.ledger_full': 'Ledger',
    'tab.analytics': 'Analytics',
    'tab.products': 'Basket',
    'tab.sync': 'Sync & Profile',
    'app.hello': 'Hi, {0} · {1}',
    'app.sync': 'Sync',
    'app.boot_err': 'Could not start local database',
    'app.retry': 'Retry',

    // Accounts & Types
    'acc.cash': 'Cash',
    'acc.debit': 'Debit',
    'acc.credit': 'Credit',
    'acc.savings': 'Savings',
    'tx.expense': 'Expense',
    'tx.income': 'Income',
    'tx.bonus': 'Bonus / Extra',
    'tx.transfer': 'Transfer / Withdrawal',
    'cycle.monthly': 'Monthly',
    'cycle.semi': 'Semi-monthly',
    'cycle.biweekly': 'Bi-weekly (14 days)',

    // Dashboard
    'dash.avail.monthly': 'AVAILABLE THIS MONTH',
    'dash.avail.semi': 'AVAILABLE THIS HALF-MONTH',
    'dash.avail.biweekly': 'AVAILABLE THIS PAY CYCLE',
    'dash.income.monthly': 'Monthly income',
    'dash.income.semi': 'Semi-monthly income',
    'dash.income.biweekly': 'Bi-weekly income',
    'dash.spent': 'Spent',
    'dash.ant': 'Small Leaks',
    'dash.act.expense': 'Expense',
    'dash.act.transfer': 'Transfer',
    'dash.act.bonus': '+ Bonus',
    'dash.your_accounts': 'YOUR ACCOUNTS',
    'dash.cash_sub': 'Physical wallet',
    'dash.debit_sub': 'Liquid bank',
    'dash.credit_sub': 'Avail. {0}',
    'dash.goals_sub': 'Saved: {0}',
    'dash.recent': 'RECENT TRANSACTIONS',
    'dash.see_all': 'See all',
    'dash.no_txs': 'No transactions yet. Tap "Expense" above to record your first one.',

    // Goals
    'goals.hero_kicker': 'TOTAL ACTUALLY SAVED IN GOALS',
    'goals.hero_sub': 'Saved this month: {0} · Completely separate from Cash & Debit',
    'goals.new_acc': 'New Account',
    'goals.add_savings': 'Add Savings',
    'goals.section_accs': 'MY SAVINGS ACCOUNTS & GOALS',
    'goals.empty_title': 'Track your separate savings',
    'goals.empty_sub': 'Add your separate savings account to watch your real savings grow without mixing it with daily spending.',
    'goals.separate_acc': 'Separate savings account',
    'goals.total_goals': 'Total goals',
    'goals.meta_single': 'Target',
    'goals.this_month': 'This month: +{0}',
    'goals.month_added': 'Added this month: +{0}',
    'goals.in_account': 'GOALS IN THIS ACCOUNT ({0})',
    'goals.free': 'Free: {0}',
    'goals.short': 'Short: {0}',
    'goals.btn_save_small': '+ Save',
    'goals.btn_assign_free': 'Assign free',
    'goals.assign_free_title': 'Assign free balance to {0}',
    'goals.assign_free_sub': 'You have {0} unassigned in this account. Choose how much to dedicate to this goal (does not add new money).',
    'goals.assign_free_btn': 'Assign to Goal',
    'goals.assign_free_over': 'You only have {0} free in this account.',
    'goals.assign_free_ok': 'Free balance assigned to {0}',
    'goals.assigned_of': 'Assigned: {0} / {1}',
    'goals.reached': 'Reached!',
    'goals.remaining': '{0} left',
    'goals.pill_deposit': '+ Deposit',
    'goals.pill_withdraw': '− Withdraw',
    'goals.pill_goal': '+ Goal',
    'goals.history': 'GOALS HISTORY',
    'goals.toast_acc_del': 'Savings account deleted',
    'goals.toast_goal_del': 'Goal deleted',
    'goals.toast_goal_add': 'Goal added',
    'goals.toast_goal_upd': 'Goal updated',
    'goals.toast_acc_add': 'Savings account created',
    'goals.toast_acc_upd': 'Account updated',
    'goals.toast_dep': 'Savings recorded in Goals',
    'goals.toast_wdr': 'Withdrawal recorded',
    'goals.sheet.new_goal': 'New Goal in {0}',
    'goals.sheet.edit_goal': 'Edit Goal',
    'goals.sheet.acc_free': 'Account: {0} · Free to assign: {1}',
    'goals.sheet.goal_name': 'Goal name',
    'goals.sheet.goal_hint': 'e.g. Emergency Fund, Phone, Travel…',
    'goals.sheet.target': 'Target amount ({0})',
    'goals.sheet.alloc': 'Already assigned from this account ({0})',
    'goals.sheet.note': 'Optional note',
    'goals.sheet.btn_del': 'Delete',
    'goals.sheet.btn_add_goal': 'Add Goal',
    'goals.sheet.btn_save_goal': 'Save Goal',
    'goals.sheet.new_acc': 'New Savings Account',
    'goals.sheet.edit_acc': 'Edit Savings Account',
    'goals.sheet.acc_desc': 'One savings account can hold multiple goals inside (e.g., Emergency Fund, Phone, Travel).',
    'goals.sheet.acc_name': 'Name',
    'goals.sheet.acc_loc': 'Where is it kept?',
    'goals.sheet.acc_open': 'Balance already saved today ({0})',
    'goals.sheet.acc_target': 'Optional first goal ({0})',
    'goals.sheet.btn_save_acc': 'Save to Goals',
    'goals.sheet.dep_title': 'Add Savings to Goals',
    'goals.sheet.wdr_title': 'Withdraw from Goals',
    'goals.sheet.acc_label': 'Savings Account',
    'goals.sheet.no_goal': 'No specific goal (free balance)',
    'goals.sheet.q_goal_dep': 'Which goal is this savings for?',
    'goals.sheet.q_goal_wdr': 'Which goal does it come from?',
    'goals.sheet.amount': 'Amount ({0})',
    'goals.sheet.ext_src': 'External account (do not touch Cash/Debit)',
    'goals.sheet.from_acc': 'Deduct from {0}',
    'goals.sheet.to_acc': 'Send to {0}',
    'goals.sheet.q_from': 'Where does it come from?',
    'goals.sheet.q_to': 'Where does it go?',
    'goals.sheet.note_lbl': 'Note',
    'goals.sheet.btn_dep': 'Save Deposit',
    'goals.sheet.btn_wdr': 'Confirm Withdrawal',

    // Ledger
    'ledger.all': 'All',
    'ledger.ant_only': 'Small Leaks',
    'ledger.empty': 'No transactions in this view',

    // Analytics
    'an.seg_cycle': 'Pay Cycle',
    'an.seg_month': 'This Month',
    'an.seg_all': 'All Time',
    'an.kicker': 'REAL SAVINGS · NO AI',
    'an.run_now': 'Analyze now',
    'an.toast_done': 'Analysis updated with all your expenses',
    'an.real_pace': 'Real savings set aside in Goals · Monthly pace: ~{0}/mo',
    'an.real_none': 'No deposits to Goals yet this period (real savings only)',
    'an.extra_banner': 'Cutting the items below saves +{0} extra (lifting you to ~{1}/mo).',
    'an.income': 'Income',
    'an.cuts_header': 'WHERE YOU CAN CUT BACK',
    'an.cuts_empty': 'Log your expenses for this period to see concrete spending-cut recommendations.',
    'an.spent_x': 'Spent {0} · {1}',
    'an.cats_header': 'WHERE YOUR MONEY WENT',
    'an.share_pct': '{0}% of your income',
    'an.top3_header': 'TOP 3 OVER-BUDGET CATEGORIES',
    'an.add_budget': '+ Budget',
    'an.top3_ok': 'No category exceeds your budget. Tap "+ Budget" to set limits.',
    'an.spent_limit': 'Spent {0} · Limit {1}',

    // Products
    'prod.search_hint': 'Search product or description…',
    'prod.seg_mine': 'My Products',
    'prod.seg_compare': 'Basket Comparator',
    'prod.empty': 'Tap + to add your products and prices',
    'prod.compare_empty': 'Add the same product in 2 stores to compare prices',
    'prod.savings_badge': 'Save {0}',
    'prod.deleted': 'Product deleted',

    // Sync & Profile
    'sync.profiles_title': 'Profiles on This Phone',
    'sync.profiles_sub': '{0} {1} · 100% isolated data',
    'sync.profile_1': 'active profile',
    'sync.profile_n': 'separate profiles',
    'sync.active_now': 'Active now',
    'sync.tap_switch': 'Tap to switch to this profile',
    'sync.add_profile': 'Add another profile',
    'sync.manage': 'Manage',
    'sync.lang_title': 'App Language',
    'sync.lang_sub': 'Switch between Spanish & English instantly without affecting your data',
    'sync.salary_title': 'Pay Cycle & Base Salary',
    'sync.salary_btn': 'Configure Monthly / Pay-Cycle Salary',
    'sync.lan_title': 'Home Wi-Fi Sync (LAN)',
    'sync.lan_pending': '{0} changes ready to send to your PC',
    'sync.lan_synced': 'Everything synced with your PC',
    'sync.discover': 'Discover PC on my Wi-Fi',
    'sync.url_label': 'Your PC LAN URL',
    'sync.pin_label': '6-digit PIN (see PC)',
    'sync.sync_now': 'Sync Now',
    'sync.last_sync': 'Last sync: {0}',
    'sync.never': 'Never',
    'sync.found_pc': 'PC found: {0}',
    'sync.not_found': 'Not detected via UDP. Type your PC LAN URL.',
    'sync.done': 'Synced: {0} sent, {1} received',

    // Sheets
    'sheet.new_expense': 'New Expense',
    'sheet.concept': 'Product or description',
    'sheet.concept_hint': 'e.g. Coffee, lunch, transport…',
    'sheet.account': 'Account',
    'sheet.category': 'Category',
    'sheet.mark_ant': 'Mark as Small Recurring Expense',
    'sheet.save_expense': 'Save Expense',
    'sheet.saved_offline': 'Expense saved offline',
    'sheet.edit_tx': 'Edit Full Transaction',
    'sheet.edit_tx_sub': 'Fix category, amount, type, account, date, or note.',
    'sheet.tx_type': 'Transaction type',
    'sheet.subcat': 'Subcategory (optional)',
    'sheet.acc_from': 'Source Account',
    'sheet.acc_to': 'Destination Account',
    'sheet.date_lbl': 'Date: {0}',
    'sheet.ant_lbl': 'Small Leak Expense',
    'sheet.save_changes': 'Save Changes',
    'sheet.tx_deleted': 'Transaction deleted',
    'sheet.tx_updated': 'Transaction updated',
    'sheet.switch_profile': 'Switch Profile',
    'sheet.switch_sub': 'Each person gets completely separate accounts, expenses, goals, and LAN sync.',
    'sheet.new_profile': 'New Profile',
    'sheet.new_profile_sub': 'Track another person’s finances (partner, family, or side business) on the same phone without mixing data.',
    'sheet.profile_name': 'Profile or person name',
    'sheet.avatar_color': 'Avatar color',
    'sheet.create_enter': 'Create & enter profile',
    'sheet.add_other_profile': 'Add another profile / person',
    'sheet.cancel': 'Cancel',
    'sheet.delete': 'Delete',

    // Onboarding
    'onb.tagline': 'Personal financial control · 100% offline',
    'onb.sync_title': 'Sync from your PC',
    'onb.sync_sub': 'Avoid conflicts by pulling your data first',
    'onb.pull_pc': 'Pull my data from PC',
    'onb.connecting': 'Connecting…',
    'onb.manual_title': 'Start fresh on this phone',
    'onb.your_name': 'Your Name',
    'onb.cycle': 'Pay cycle',
    'onb.salary': 'Base salary per cycle',
    'onb.cash': 'Opening cash',
    'onb.debit': 'Opening debit',
    'onb.credit_lim': 'Credit Card Limit',
    'onb.savings': 'Opening savings',
    'onb.create_profile': 'Create new profile',
    'onb.profile_switch': 'Profile: {0} · Switch',
    'onb.err_empty': 'Enter your PC LAN URL and 6-digit PIN.',
    'onb.err_no_pc_prof': 'Connected, but you have not set up a profile on your PC yet.',
    'onb.ok_pulled': 'Done! Pulled {0} records from your PC with zero conflicts.',
    'onb.err_conn': 'Could not connect: {0}',

    // Extra Goals / Sync / Sheets
    'goals.edit_acc_tip': 'Edit account',
    'goals.del_acc_tip': 'Delete account',
    'goals.meta_prefix': 'Goal: {0} · {1}',
    'goals.sheet.acc_name_hint': 'e.g. Savings account, Secondary bank…',
    'goals.sheet.acc_loc_hint': 'e.g. Bank savings, cash envelope…',
    'goals.sheet.acc_target_opt': 'Optional general target (if not using sub-goals)',
    'goals.sheet.dep_note_def': 'Monthly savings',
    'goals.sheet.wdr_note_def': 'Savings withdrawal',
    'an.timing_default': 'Run this analysis anytime · Recommended at pay-cycle close or month end.',
    'sync.profile_switched': 'Switched to profile {0}',
    'sync.salary_summary_monthly': '{0} · Month: {1}',
    'sync.salary_summary_semi': '{0} · Month: {1} (1st half: {2} · 2nd half: {3})',
    'sync.salary_summary_cycle': 'Current cycle: {0}',
    'sheet.profile_active': 'Active now',
    'sheet.profile_tap': 'Tap to open',
    'sheet.profile_del_tip': 'Delete profile',
    'sheet.profile_del_q': 'Delete profile "{0}"?',
    'sheet.profile_del_body': 'Only the data stored on this phone for this profile will be deleted. All other profiles stay untouched.',
    'sheet.profile_del_toast': 'Profile "{0}" deleted',
    'sheet.profile_name_hint': 'e.g. Partner, Family, Side Business…',
    'sheet.profile_created_toast': 'Profile "{0}" created. Set it up or sync it.',
    'tx.default_name': 'Transaction',
    'salary.title': 'Base Salary & Pay Cycle',
    'salary.sub': 'Set your monthly salary and, if paid semi-monthly or bi-weekly, how much each paycheck is.',
    'salary.opt_monthly': 'Monthly (full monthly pay)',
    'salary.opt_semi': 'Semi-monthly (1-15 & 16-end)',
    'salary.opt_biweekly': 'Bi-weekly (every 14 days)',
    'salary.cycle_type': 'Pay cycle type',
    'salary.monthly_lbl': 'Monthly base salary ({0})',
    'salary.biweekly_lbl': 'Bi-weekly paycheck ({0})',
    'salary.semi_lbl': 'Optional 1st half-month ({0})',
    'salary.biweekly_hint': 'e.g. exact amount received every 14 days',
    'salary.semi_hint': 'e.g. 400.00 (2nd half auto-calculates)',
    'salary.save': 'Save',
    'salary.saved_toast': 'Salary and pay cycle updated',
    'sheet.desc_lbl': 'Description / Concept',
    'sheet.diff_accounts': 'Destination account must differ from source',
    'tr.title': 'Withdraw or Transfer Money',
    'tr.sub': 'Does not count as spending: keeps your total liquid balance intact.',
    'tr.preset_cash': 'Withdraw Cash',
    'tr.preset_card': 'Pay Credit Card',
    'tr.preset_save': 'To Savings',
    'tr.desc_cash': 'Cash withdrawal',
    'tr.desc_card': 'Credit card payment',
    'tr.desc_save': 'Savings transfer',
    'tr.from': 'From',
    'tr.to': 'To',
    'tr.concept': 'Description',
    'tr.confirm': 'Confirm Transfer',
    'tr.saved_toast': 'Transfer recorded',
    'bonus.title': 'Bonus / Extra Income',
    'bonus.sub': 'Adds to the current cycle without altering your base salary.',
    'bonus.hint': 'e.g. Bonus, freelance, extra…',
    'bonus.def_desc': 'Extraordinary bonus',
    'bonus.btn': 'Record Bonus',
    'bonus.saved_toast': 'Audited bonus added',
    'bud.title': 'Monthly Category Limit',
    'bud.limit_lbl': 'Monthly limit ({0})',
    'bud.btn': 'Save Limit',
    'bud.saved_toast': 'Budget limit saved',
    'prod.new': 'New Product',
    'prod.edit': 'Edit Product',
    'prod.name_lbl': 'Product name',
    'prod.name_hint': 'e.g. Rice 5 lb',
    'prod.price_lbl': 'Price ({0})',
    'prod.desc_lbl': 'Description',
    'prod.desc_hint': 'Brand, size, or note',
    'prod.store_lbl': 'Store / Supermarket',
    'prod.save_btn': 'Save Product',
    'prod.saved_toast': 'Product saved',
    'prod.updated_toast': 'Product updated',
  };
}
