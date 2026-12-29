import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:math';

import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';
import 'package:sqflite/sqflite.dart';

import '../core/i18n.dart';
import '../core/models.dart';
import '../data/local_db.dart';

/// Servicios 100% offline-first (SQLite en Android) + Sincronización LAN con Java 21 Desktop.
class BovedaRepository {
  String deviceId = 'android-init';
  bool _initialized = false;
  String deviceName = 'Android PersonalBank';
  String peerUrl = '';
  String pairingToken = '';
  String lastSyncHlc = '';
  String lastSyncAt = '';

  List<UserProfileSlot> profileSlots = const [
    UserProfileSlot(
      id: 'default',
      label: 'Principal',
      dbFile: 'bovedalocal_android.db',
      colorHex: 0xFF007AFF,
    ),
  ];
  String activeProfileSlotId = 'default';

  static const List<int> profileColors = [
    0xFF007AFF, // Apple Blue
    0xFF248A3D, // Apple Green
    0xFF5856D6, // Apple Indigo
    0xFFC26200, // Apple Amber
    0xFF00838F, // Deep Teal
    0xFFD81B60, // Rose
  ];

  UserProfileSlot get activeProfileSlot => profileSlots.firstWhere(
        (s) => s.id == activeProfileSlotId,
        orElse: () => profileSlots.first,
      );

  String _prefKey(String base) => activeProfileSlotId == 'default' ? base : 'profile_${activeProfileSlotId}_$base';

  Future<void> _saveSlots(SharedPreferences prefs) async {
    await prefs.setString(
      'profile_slots_json',
      jsonEncode(profileSlots.map((s) => s.toJson()).toList()),
    );
  }

  Future<void> init() async {
    if (_initialized) return;
    final prefs = await SharedPreferences.getInstance();

    final rawSlots = prefs.getString('profile_slots_json');
    if (rawSlots != null && rawSlots.isNotEmpty) {
      try {
        final decoded = (jsonDecode(rawSlots) as List)
            .map((e) => UserProfileSlot.fromJson(Map<String, dynamic>.from(e as Map)))
            .toList();
        if (decoded.isNotEmpty) profileSlots = decoded;
      } catch (_) {}
    } else {
      profileSlots = [
        const UserProfileSlot(
          id: 'default',
          label: 'Principal',
          dbFile: 'bovedalocal_android.db',
          colorHex: 0xFF007AFF,
        ),
      ];
      await _saveSlots(prefs);
    }

    final savedActive = prefs.getString('active_profile_slot_id') ?? 'default';
    activeProfileSlotId = profileSlots.any((s) => s.id == savedActive) ? savedActive : profileSlots.first.id;
    final slot = activeProfileSlot;

    await LocalDatabase.useDatabaseFile(slot.dbFile);

    var id = prefs.getString(_prefKey('device_id'));
    if (id == null || id.isEmpty) {
      final rnd = Random.secure().nextInt(0x7FFFFFFF).toRadixString(16).padLeft(8, '0');
      id = 'android-$rnd';
      await prefs.setString(_prefKey('device_id'), id);
    }
    deviceId = id;
    peerUrl = prefs.getString(_prefKey('peer_url')) ?? '';
    pairingToken = prefs.getString(_prefKey('pairing_token')) ?? '';
    lastSyncHlc = prefs.getString(_prefKey('last_sync_hlc')) ?? '';
    lastSyncAt = prefs.getString(_prefKey('last_sync_at')) ?? '';
    await LocalDatabase.instance;

    // Sincronizar etiqueta del perfil con el nombre real guardado en SQLite si aún es genérico
    final prof = await getProfile();
    final profName = (prof?['name'] as String?)?.trim() ?? '';
    if (profName.isNotEmpty && (slot.label == 'Principal' || slot.label == 'Nuevo perfil')) {
      profileSlots = profileSlots
          .map((s) => s.id == slot.id ? s.copyWith(label: profName) : s)
          .toList();
      await _saveSlots(prefs);
    }
    _initialized = true;
  }

  /// Cambia inmediatamente a otro perfil aislado (otra persona en el mismo celular).
  Future<void> switchProfile(String slotId) async {
    if (!profileSlots.any((s) => s.id == slotId)) return;
    final prefs = await SharedPreferences.getInstance();
    activeProfileSlotId = slotId;
    await prefs.setString('active_profile_slot_id', slotId);
    _initialized = false;
    Money.setActiveCurrency('USD');
    await init();
  }

  /// Crea un perfil nuevo completamente aislado para otra persona y cambia a él.
  Future<UserProfileSlot> createProfileSlot(String label, {int? colorHex}) async {
    final cleanLabel = label.trim().isEmpty ? 'Nuevo perfil' : label.trim();
    final rnd = Random.secure().nextInt(0x7FFFFFFF).toRadixString(16).padLeft(8, '0');
    final id = 'p_$rnd';
    final chosenColor = colorHex ?? profileColors[profileSlots.length % profileColors.length];
    final slot = UserProfileSlot(
      id: id,
      label: cleanLabel,
      dbFile: 'personalbank_profile_$id.db',
      colorHex: chosenColor,
    );
    final prefs = await SharedPreferences.getInstance();
    profileSlots = [...profileSlots, slot];
    await _saveSlots(prefs);
    await switchProfile(id);
    return slot;
  }

  /// Renombra un perfil existente.
  Future<void> renameProfileSlot(String slotId, String newLabel) async {
    final clean = newLabel.trim();
    if (clean.isEmpty) return;
    final prefs = await SharedPreferences.getInstance();
    profileSlots = profileSlots.map((s) => s.id == slotId ? s.copyWith(label: clean) : s).toList();
    await _saveSlots(prefs);
    if (slotId == activeProfileSlotId) {
      final db = await LocalDatabase.instance;
      final cur = await getProfile();
      if (cur != null) {
        final copy = Map<String, Object?>.from(cur);
        copy['name'] = clean;
        copy['updated_hlc'] = Ids.nextHlc(deviceId);
        copy['device_id'] = deviceId;
        await _putAndTrack(db, 'profile', copy);
      }
    }
  }

  /// Elimina un perfil secundario y borra su base SQLite aislada (nunca permite borrar el último perfil).
  Future<void> deleteProfileSlot(String slotId) async {
    if (profileSlots.length <= 1) return;
    final target = profileSlots.firstWhere((s) => s.id == slotId, orElse: () => profileSlots.first);
    final prefs = await SharedPreferences.getInstance();
    final remaining = profileSlots.where((s) => s.id != slotId).toList();
    profileSlots = remaining;
    await _saveSlots(prefs);

    if (activeProfileSlotId == slotId) {
      await switchProfile(remaining.first.id);
    }

    await LocalDatabase.deleteDatabaseFile(target.dbFile);
    if (slotId != 'default') {
      for (final k in ['device_id', 'peer_url', 'pairing_token', 'last_sync_hlc', 'last_sync_at']) {
        await prefs.remove('profile_${slotId}_$k');
      }
    }
  }

  Future<void> saveLanConfig(String url, String pin) async {
    final prefs = await SharedPreferences.getInstance();
    peerUrl = url.trim().replaceAll(RegExp(r'/+$'), '');
    pairingToken = pin.trim();
    await prefs.setString(_prefKey('peer_url'), peerUrl);
    await prefs.setString(_prefKey('pairing_token'), pairingToken);
  }

  Future<void> _putAndTrack(Database db, String table, Map<String, Object?> row) async {
    await db.insert(table, row, conflictAlgorithm: ConflictAlgorithm.replace);
    await db.insert(
      'outbox',
      {
        'key': '$table:${row['id']}',
        'table_name': table,
        'record_id': row['id'],
        'updated_hlc': row['updated_hlc'],
      },
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
  }

  // ---------------- ONBOARDING Y PERFIL ----------------
  Future<Map<String, Object?>?> getProfile() async {
    final db = await LocalDatabase.instance;
    final rows = await db.query('profile', where: 'deleted_at IS NULL', orderBy: 'updated_hlc DESC', limit: 1);
    return rows.isEmpty ? null : rows.first;
  }

  Future<void> updateProfileSalary({
    required String cycleType,
    required int monthlySalaryCents,
    required int firstHalfSalaryCents,
  }) async {
    final db = await LocalDatabase.instance;
    final cur = await getProfile();
    if (cur == null) return;
    final copy = Map<String, Object?>.from(cur);
    copy['cycle_type'] = cycleType;
    copy['monthly_salary_cents'] = monthlySalaryCents < 0 ? 0 : monthlySalaryCents;
    copy['first_half_salary_cents'] = firstHalfSalaryCents < 0 ? 0 : firstHalfSalaryCents;
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'profile', copy);
  }

  Future<void> updateProfileIdentity({
    required String name,
    required String fullName,
    required String birthDate,
    required int age,
  }) async {
    final db = await LocalDatabase.instance;
    final cur = await getProfile();
    if (cur == null) return;
    final cleanName = name.trim().isEmpty ? ((cur['name'] as String?) ?? 'Usuario') : name.trim();
    final cleanFull = fullName.trim();
    final cleanBirth = birthDate.trim();
    int effAge = age.clamp(0, 130);
    if (cleanBirth.isNotEmpty && effAge == 0) {
      final parsed = DateTime.tryParse(cleanBirth);
      if (parsed != null) {
        final now = DateTime.now();
        var calc = now.year - parsed.year;
        if (now.month < parsed.month || (now.month == parsed.month && now.day < parsed.day)) calc--;
        if (calc > 0 && calc < 130) effAge = calc;
      }
    }
    final copy = Map<String, Object?>.from(cur);
    copy['name'] = cleanName;
    copy['full_name'] = cleanFull;
    copy['birth_date'] = cleanBirth;
    copy['age'] = effAge;
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'profile', copy);

    final prefs = await SharedPreferences.getInstance();
    profileSlots = profileSlots
        .map((s) => s.id == activeProfileSlotId ? s.copyWith(label: cleanName) : s)
        .toList();
    await _saveSlots(prefs);
  }

  Future<void> setActiveProfileAvatarPath(String localPath) async {
    final prefs = await SharedPreferences.getInstance();
    profileSlots = profileSlots
        .map((s) => s.id == activeProfileSlotId ? s.copyWith(avatarPath: localPath) : s)
        .toList();
    await _saveSlots(prefs);
  }

  Future<Map<String, int>> getTodayExpensesSummary() async {
    final db = await LocalDatabase.instance;
    final today = Ids.todayIso();
    final rows = await db.query(
      'transactions',
      where: "deleted_at IS NULL AND tx_type = 'expense' AND occurred_at LIKE ?",
      whereArgs: ['$today%'],
    );
    int total = 0;
    int ant = 0;
    for (final r in rows) {
      final c = ((r['total_cents'] as num?) ?? 0).toInt();
      total += c;
      if (((r['is_ant_expense'] as num?) ?? 0).toInt() == 1) ant += c;
    }
    return {'count': rows.length, 'total_cents': total, 'ant_cents': ant};
  }

  Future<void> saveOnboarding({
    required String name,
    required String cycleType,
    required int cutoffDay,
    required String anchorDate,
    required int baseSalaryCents,
    required int cashCents,
    required int debitCents,
    required int creditLimitCents,
    required int creditDebtCents,
    required int savingsCents,
    bool salaryAlreadyReceived = false,
  }) async {
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final today = Ids.todayIso();
    final effAnchor = anchorDate.isEmpty ? today : anchorDate;

    await _putAndTrack(db, 'profile', {
      'id': BovedaConst.defaultProfileId,
      'name': name.trim(),
      'currency': 'USD',
      'cycle_type': cycleType,
      'cutoff_day': cutoffDay,
      'anchor_date': effAnchor,
      'onboarding_completed': 1,
      'monthly_salary_cents': cycleType == 'mensual' ? baseSalaryCents : 0,
      'first_half_salary_cents': 0,
      'full_name': '',
      'birth_date': '',
      'age': 0,
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });

    final prefs = await SharedPreferences.getInstance();
    profileSlots = profileSlots
        .map((s) => s.id == activeProfileSlotId ? s.copyWith(label: name.trim()) : s)
        .toList();
    await _saveSlots(prefs);

    final recordInitialPaycheck = salaryAlreadyReceived && baseSalaryCents > 0;
    final paycheckAccId = (debitCents == 0 && cashCents >= baseSalaryCents)
        ? BovedaConst.accCashId
        : BovedaConst.accDebitId;
    final effCash = (recordInitialPaycheck && paycheckAccId == BovedaConst.accCashId)
        ? (cashCents - baseSalaryCents)
        : cashCents;
    final effDebit = (recordInitialPaycheck && paycheckAccId == BovedaConst.accDebitId)
        ? (debitCents - baseSalaryCents)
        : debitCents;

    final accs = [
      (BovedaConst.accCashId, 'Efectivo', 'cash', effCash, 0),
      (BovedaConst.accDebitId, 'Débito Principal', 'debit', effDebit, 0),
      (BovedaConst.accCreditId, 'Tarjeta de Crédito', 'credit', creditDebtCents, creditLimitCents),
      (BovedaConst.accSavingsId, 'Ahorros', 'savings', savingsCents, 0),
    ];
    for (final a in accs) {
      await _putAndTrack(db, 'accounts', {
        'id': a.$1,
        'name': a.$2,
        'account_type': a.$3,
        'opening_balance_cents': a.$4,
        'credit_limit_cents': a.$5,
        'is_default': 1,
        'created_at': ts,
        'updated_hlc': Ids.nextHlc(deviceId),
        'device_id': deviceId,
        'deleted_at': null,
      });
    }

    await _putAndTrack(db, 'salary_history', {
      'id': Ids.uuidV7(),
      'amount_cents': baseSalaryCents,
      'effective_from': today,
      'note': 'Salario de referencia inicial',
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });

    if (recordInitialPaycheck) {
      await recordTransaction(
        txType: 'income',
        accountId: paycheckAccId,
        totalCents: baseSalaryCents,
        category: 'Ingresos',
        subcategory: 'Pago / Salario',
        description: S.isEn ? 'Initial cycle paycheck' : 'Pago inicial del ciclo',
        occurredAt: '${effAnchor}T09:00:00',
        auditNote: S.isEn ? 'Initial paycheck included in opening balance' : 'Pago inicial incluido en saldo de apertura',
      );
    }
  }

  // ---------------- CUENTAS Y LEDGER ----------------
  Future<Map<String, dynamic>> getBalancesSummary() async {
    final db = await LocalDatabase.instance;
    final accs = await db.query('accounts', where: 'deleted_at IS NULL');
    final txs = await db.query('transactions', where: 'deleted_at IS NULL');

    final deltas = <String, List<int>>{};
    for (final a in accs) {
      deltas[a['id'] as String] = [0, 0, 0, 0]; // income, expense, tin, tout
    }
    for (final t in txs) {
      final type = t['tx_type'] as String;
      final acc = t['account_id'] as String;
      final tgt = t['target_account_id'] as String?;
      final amt = (t['total_cents'] as num).toInt();
      if (type == 'income' || type == 'bonus') {
        deltas[acc]?[0] += amt;
      } else if (type == 'expense') {
        deltas[acc]?[1] += amt;
      } else if (type == 'transfer') {
        deltas[acc]?[3] += amt;
        if (tgt != null) deltas[tgt]?[2] += amt;
      }
    }

    int cash = 0, debit = 0, savings = 0, creditDebt = 0, creditLimit = 0, creditAvail = 0;
    final enriched = <Map<String, dynamic>>[];

    for (final a in accs) {
      final id = a['id'] as String;
      final type = a['account_type'] as String;
      final open = (a['opening_balance_cents'] as num).toInt();
      final lim = (a['credit_limit_cents'] as num).toInt();
      final d = deltas[id]!;
      if (type == 'credit') {
        final debt = open + d[1] - d[2] - d[0] + d[3];
        final avail = lim - debt;
        creditDebt += debt;
        creditLimit += lim;
        creditAvail += avail;
        enriched.add({...a, 'debt_cents': debt, 'available_credit_cents': avail, 'balance_cents': -debt});
      } else {
        final bal = open + d[0] + d[2] - d[1] - d[3];
        if (type == 'cash') cash += bal;
        if (type == 'debit') debit += bal;
        if (type == 'savings') savings += bal;
        enriched.add({...a, 'debt_cents': 0, 'available_credit_cents': 0, 'balance_cents': bal});
      }
    }
    final liquid = cash + debit;
    return {
      'cash_cents': cash,
      'debit_cents': debit,
      'liquid_available_cents': liquid,
      'savings_cents': savings,
      'credit_debt_cents': creditDebt,
      'credit_limit_cents': creditLimit,
      'credit_available_cents': creditAvail,
      'net_worth_cents': liquid + savings - creditDebt,
      'accounts': enriched,
    };
  }

  Future<void> recordTransaction({
    required String txType,
    required String accountId,
    String? targetAccountId,
    required int totalCents,
    required String category,
    String subcategory = '',
    required String description,
    String? occurredAt,
    bool isAntExpense = false,
    String auditNote = '',
    List<Map<String, dynamic>>? items,
  }) async {
    final db = await LocalDatabase.instance;
    final txId = Ids.uuidV7();
    final ts = Ids.nowIso();
    final occ = (occurredAt == null || occurredAt.isEmpty) ? ts : occurredAt;

    final listItems = items ??
        (txType == 'expense'
            ? [
                {
                  'product_name': description.isNotEmpty ? description : category,
                  'quantity': 1.0,
                  'unit_price_cents': totalCents,
                  'subtotal_cents': totalCents,
                  'category': category,
                  'subcategory': subcategory,
                  'is_ant_expense': isAntExpense ? 1 : 0,
                  'store_name': '',
                  'product_id': null,
                }
              ]
            : <Map<String, dynamic>>[]);

    final effectiveTotal = listItems.isNotEmpty && totalCents <= 0
        ? listItems.fold<int>(0, (s, i) => s + (i['subtotal_cents'] as int))
        : totalCents;

    final antFlag = txType == 'expense' &&
            (isAntExpense || listItems.any((i) => (i['is_ant_expense'] ?? 0) == 1))
        ? 1
        : 0;

    await _putAndTrack(db, 'transactions', {
      'id': txId,
      'tx_type': txType,
      'account_id': accountId,
      'target_account_id': targetAccountId,
      'total_cents': effectiveTotal,
      'category': category,
      'subcategory': subcategory,
      'description': description,
      'occurred_at': occ,
      'is_ant_expense': antFlag,
      'audit_note': auditNote,
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });

    for (final it in listItems) {
      await _putAndTrack(db, 'transaction_items', {
        'id': Ids.uuidV7(),
        'transaction_id': txId,
        'product_name': it['product_name'],
        'quantity': it['quantity'] ?? 1.0,
        'unit_price_cents': it['unit_price_cents'],
        'subtotal_cents': it['subtotal_cents'],
        'category': it['category'] ?? category,
        'subcategory': it['subcategory'] ?? subcategory,
        'is_ant_expense': it['is_ant_expense'] ?? antFlag,
        'store_name': it['store_name'] ?? '',
        'product_id': it['product_id'],
        'created_at': ts,
        'updated_hlc': Ids.nextHlc(deviceId),
        'device_id': deviceId,
        'deleted_at': null,
      });
    }
  }

  Future<void> advanceCycleAnchor(String dateIso) async {
    final db = await LocalDatabase.instance;
    final cur = await getProfile();
    if (cur == null) return;
    final d = DateTime.tryParse(dateIso) ?? DateTime.now();
    final ymd = '${d.year}-${d.month.toString().padLeft(2, "0")}-${d.day.toString().padLeft(2, "0")}';
    final copy = Map<String, Object?>.from(cur);
    copy['anchor_date'] = ymd;
    if ((copy['cycle_type'] as String?) == 'mensual') {
      copy['cutoff_day'] = d.day.clamp(1, 28);
    }
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'profile', copy);
  }

  Future<void> recordPaycheck({
    required int amountCents,
    String? accountId,
    String? occurredDate,
    String description = '',
    bool startNewCycle = true,
    bool alreadyInBalance = false,
  }) async {
    if (amountCents <= 0) return;
    final target = accountId ?? BovedaConst.accDebitId;
    final today = Ids.todayIso();
    final payDate = (occurredDate != null && occurredDate.trim().length >= 10)
        ? occurredDate.trim().substring(0, 10)
        : today;
    final occTs = payDate == today ? Ids.localNowIso() : '${payDate}T09:00:00';
    if (startNewCycle) {
      await advanceCycleAnchor(payDate);
    }
    if (alreadyInBalance) {
      final db = await LocalDatabase.instance;
      final rows = await db.query('accounts', where: 'id = ? AND deleted_at IS NULL', whereArgs: [target]);
      if (rows.isNotEmpty) {
        final copy = Map<String, Object?>.from(rows.first);
        final curOpen = ((copy['opening_balance_cents'] as num?) ?? 0).toInt();
        copy['opening_balance_cents'] = curOpen - amountCents;
        copy['updated_hlc'] = Ids.nextHlc(deviceId);
        copy['device_id'] = deviceId;
        await _putAndTrack(db, 'accounts', copy);
      }
    }
    await recordTransaction(
      txType: 'income',
      accountId: target,
      totalCents: amountCents,
      category: 'Ingresos',
      subcategory: 'Pago / Salario',
      description: description.trim().isEmpty
          ? (S.isEn ? 'Paycheck received' : 'Pago de salario recibido')
          : description.trim(),
      occurredAt: occTs,
      auditNote: alreadyInBalance
          ? (S.isEn ? 'Real paycheck already included in balance (no double-count)' : 'Pago real ya incluido en saldo actual (sin duplicar)')
          : (startNewCycle
              ? (S.isEn ? 'Real paycheck · started new cycle on $payDate' : 'Pago real · inició nuevo ciclo el $payDate')
              : (S.isEn ? 'Real paycheck added to active cycle' : 'Pago real sumado al ciclo activo')),
    );
  }

  Future<void> recordBonus({
    required int amountCents,
    required String description,
    String? accountId,
    String? occurredDate,
    String auditNote = '',
    bool startNewCycle = false,
  }) async {
    final target = accountId ?? BovedaConst.accDebitId;
    final today = Ids.todayIso();
    final effDate = (occurredDate != null && occurredDate.trim().length >= 10)
        ? occurredDate.trim().substring(0, 10)
        : today;
    final occTs = effDate == today ? Ids.localNowIso() : '${effDate}T12:00:00';
    if (startNewCycle) {
      await advanceCycleAnchor(effDate);
    }
    await recordTransaction(
      txType: 'bonus',
      accountId: target,
      totalCents: amountCents,
      category: 'Bono / Ingreso Extra',
      subcategory: 'Extraordinario',
      description: description,
      occurredAt: occTs,
      auditNote: auditNote.isEmpty
          ? (startNewCycle
              ? 'Bono adelantado · inició nuevo ciclo ($effDate)'
              : 'Bono auditado en Android ($effDate)')
          : auditNote,
    );
  }

  Future<void> updateTransaction({
    required String txId,
    String? txType,
    required String accountId,
    String? targetAccountId,
    required int totalCents,
    required String category,
    String? subcategory,
    required String description,
    String? occurredAt,
    required bool isAntExpense,
    String? auditNote,
  }) async {
    final db = await LocalDatabase.instance;
    final rows = await db.query('transactions', where: 'id = ?', whereArgs: [txId]);
    if (rows.isEmpty) return;
    final copy = Map<String, Object?>.from(rows.first);
    final effType = (txType != null && txType.isNotEmpty) ? txType : ((copy['tx_type'] as String?) ?? 'expense');
    copy['tx_type'] = effType;
    copy['account_id'] = accountId;
    copy['target_account_id'] = effType == 'transfer' ? targetAccountId : null;
    copy['total_cents'] = totalCents;
    copy['category'] = category.trim().isEmpty ? 'Otros' : category.trim();
    if (subcategory != null) copy['subcategory'] = subcategory.trim();
    copy['description'] = description.trim();
    if (occurredAt != null && occurredAt.trim().isNotEmpty) {
      var occ = occurredAt.trim();
      if (occ.length == 10) occ = '${occ}T12:00:00Z';
      copy['occurred_at'] = occ;
    }
    if (auditNote != null) copy['audit_note'] = auditNote.trim();
    copy['is_ant_expense'] = (effType == 'expense' && isAntExpense) ? 1 : 0;
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'transactions', copy);

    // Sincronizar ítems asociados para que el análisis refleje la nueva categoría y etiqueta
    final itemRows = await db.query('transaction_items', where: 'transaction_id = ? AND deleted_at IS NULL', whereArgs: [txId]);
    for (final it in itemRows) {
      final ic = Map<String, Object?>.from(it);
      ic['category'] = copy['category'];
      if (subcategory != null) ic['subcategory'] = subcategory.trim();
      ic['is_ant_expense'] = copy['is_ant_expense'];
      if (itemRows.length == 1) {
        ic['product_name'] = description.trim().isEmpty ? copy['category'] : description.trim();
        ic['unit_price_cents'] = totalCents;
        ic['subtotal_cents'] = totalCents;
      }
      ic['updated_hlc'] = Ids.nextHlc(deviceId);
      ic['device_id'] = deviceId;
      await _putAndTrack(db, 'transaction_items', ic);
    }
  }

  Future<void> deleteTransaction(String txId) async {
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final rows = await db.query('transactions', where: 'id = ?', whereArgs: [txId]);
    if (rows.isNotEmpty) {
      final copy = Map<String, Object?>.from(rows.first);
      copy['deleted_at'] = ts;
      copy['updated_hlc'] = Ids.nextHlc(deviceId);
      copy['device_id'] = deviceId;
      await _putAndTrack(db, 'transactions', copy);
    }
  }

  Future<List<Map<String, Object?>>> listTransactions({bool antOnly = false}) async {
    final db = await LocalDatabase.instance;
    return db.query(
      'transactions',
      where: antOnly ? 'deleted_at IS NULL AND is_ant_expense = 1' : 'deleted_at IS NULL',
      orderBy: 'occurred_at DESC, created_at DESC',
      limit: 200,
    );
  }

  // ---------------- ANÁLISIS DETERMINISTA (SIN IA) ----------------
  Future<Map<String, dynamic>> getCycleAndMonthlyAnalytics() async {
    final db = await LocalDatabase.instance;
    final prof = await getProfile();
    final now = DateTime.now();
    final cycleType = (prof?['cycle_type'] as String?) ?? 'quincenal';
    final cutoff = (prof?['cutoff_day'] as int?) ?? 15;
    final anchor = DateTime.tryParse((prof?['anchor_date'] as String?) ?? '') ?? now;
    final cycle = PayCycle.compute(cycleType, now, cutoff, anchor);

    final salRows = await db.query('salary_history', where: 'deleted_at IS NULL', orderBy: 'effective_from DESC', limit: 1);
    final histSal = salRows.isEmpty ? 0 : ((salRows.first['amount_cents'] as num?) ?? 0).toInt();
    final monthlyCfg = ((prof?['monthly_salary_cents'] as num?) ?? 0).toInt();
    final q1Cfg = ((prof?['first_half_salary_cents'] as num?) ?? 0).toInt();

    int cycleBaseSal;
    if (monthlyCfg > 0) {
      if (cycleType == 'mensual') {
        cycleBaseSal = monthlyCfg;
      } else if (cycleType == 'quincenal') {
        final q1 = q1Cfg > 0 ? q1Cfg : (monthlyCfg ~/ 2);
        final q2 = max(0, monthlyCfg - q1);
        cycleBaseSal = cycle.startDate.day == 1 ? q1 : q2;
      } else {
        if (q1Cfg > 0) {
          cycleBaseSal = q1Cfg;
        } else if (histSal > 0 && histSal < monthlyCfg) {
          cycleBaseSal = histSal;
        } else {
          cycleBaseSal = (monthlyCfg * (14.0 / 30.0)).round();
        }
      }
    } else {
      cycleBaseSal = histSal;
    }

    final txs = await db.query('transactions', where: 'deleted_at IS NULL');
    int cyPaycheck = 0, cyBonuses = 0, cyExp = 0, cyAnt = 0;
    int monthExp = 0, monthAnt = 0, monthRealIncome = 0;
    final monthPrefix = '${now.year}-${now.month.toString().padLeft(2, "0")}';
    final catSpend = <String, int>{};

    for (final t in txs) {
      final rawOcc = (t['occurred_at'] as String?) ?? '';
      final occ = rawOcc.length >= 10 ? rawOcc.substring(0, 10) : rawOcc;
      final type = (t['tx_type'] as String?) ?? 'expense';
      final amt = ((t['total_cents'] as num?) ?? 0).toInt();
      final ant = ((t['is_ant_expense'] as num?) ?? 0).toInt() == 1;
      final cat = (t['category'] as String?) ?? 'Otros';

      if (occ.compareTo(cycle.startIso) >= 0 && occ.compareTo(cycle.endIso) <= 0) {
        if (type == 'income') cyPaycheck += amt;
        if (type == 'bonus') cyBonuses += amt;
        if (type == 'expense') {
          cyExp += amt;
          if (ant) cyAnt += amt;
        }
      }
      if (occ.startsWith(monthPrefix)) {
        if (type == 'bonus' || type == 'income') monthRealIncome += amt;
        if (type == 'expense') {
          monthExp += amt;
          if (ant) monthAnt += amt;
          catSpend[cat] = (catSpend[cat] ?? 0) + amt;
        }
      }
    }

    final budgets = await db.query('category_budgets', where: 'deleted_at IS NULL');
    final exceeded = <Map<String, dynamic>>[];
    for (final b in budgets) {
      final cat = b['category'] as String;
      final lim = (b['limit_cents'] as num).toInt();
      final spent = catSpend[cat] ?? 0;
      if (spent > lim) {
        exceeded.add({'category': cat, 'spent_cents': spent, 'limit_cents': lim, 'excess_cents': spent - lim});
      }
    }
    exceeded.sort((a, b) => (b['excess_cents'] as int).compareTo(a['excess_cents'] as int));

    // Opción A (ingresos reales): solo suma pagos ('income') y bonos ('bonus') efectivamente recibidos.
    final cyTotalIncome = cyPaycheck + cyBonuses;
    final hasPaycheckInCycle = cyPaycheck > 0;
    final hasBonusWithoutPaycheck = cyBonuses > 0 && !hasPaycheckInCycle;
    final monthIncome = monthRealIncome;

    // Ahorro REAL depositado en Metas + transferencias directas a Ahorros (evita proyecciones infladas de $300+)
    final vaultMoves = await db.query('savings_movements', where: 'deleted_at IS NULL');
    int realSavedCycle = 0, realSavedMonth = 0;
    for (final vm in vaultMoves) {
      final rawOcc = (vm['occurred_at'] as String?) ?? '';
      final occ = rawOcc.length >= 10 ? rawOcc.substring(0, 10) : rawOcc;
      final amt = ((vm['amount_cents'] as num?) ?? 0).toInt();
      final delta = (vm['move_type'] == 'deposit') ? amt : -amt;
      if (occ.compareTo(cycle.startIso) >= 0 && occ.compareTo(cycle.endIso) <= 0) realSavedCycle += delta;
      if (occ.startsWith(monthPrefix)) realSavedMonth += delta;
    }
    for (final t in txs) {
      if (t['tx_type'] != 'transfer') continue;
      final note = (t['audit_note'] as String?) ?? '';
      if (note.contains('Metas') || note.contains('Bóveda')) continue;
      final rawOcc = (t['occurred_at'] as String?) ?? '';
      final occ = rawOcc.length >= 10 ? rawOcc.substring(0, 10) : rawOcc;
      final amt = ((t['total_cents'] as num?) ?? 0).toInt();
      int delta = 0;
      if (t['target_account_id'] == BovedaConst.accSavingsId) delta = amt;
      if (t['account_id'] == BovedaConst.accSavingsId) delta = -amt;
      if (delta != 0) {
        if (occ.compareTo(cycle.startIso) >= 0 && occ.compareTo(cycle.endIso) <= 0) realSavedCycle += delta;
        if (occ.startsWith(monthPrefix)) realSavedMonth += delta;
      }
    }
    if (realSavedCycle < 0) realSavedCycle = 0;
    if (realSavedMonth < 0) realSavedMonth = 0;

    final projFromCycle = cycleType == 'quincenal'
        ? realSavedCycle * 2
        : (cycleType == 'catorcenal' ? (realSavedCycle * (30.0 / 14.0)).round() : realSavedCycle);
    final realisticMonthlySavings = max(realSavedMonth, projFromCycle);

    // Diagnóstico determinista de recortes (sin IA) sobre TODOS los gastos
    Map<String, dynamic> buildDiagnosis(String scope) {
      final discretionary = {'Café y Snacks', 'Entretenimiento', 'Ropa', 'Otros'};
      final exceededNames = exceeded.map((e) => e['category'] as String).toSet();
      final scopeTxs = txs.where((t) {
        if (t['tx_type'] != 'expense') return false;
        if (scope == 'all') return true;
        final rawOcc = (t['occurred_at'] as String?) ?? '';
        final occ = rawOcc.length >= 10 ? rawOcc.substring(0, 10) : rawOcc;
        if (scope == 'monthly') return occ.startsWith(monthPrefix);
        return occ.compareTo(cycle.startIso) >= 0 && occ.compareTo(cycle.endIso) <= 0;
      }).toList();

      final scopeIncome = scope == 'cycle' ? cyTotalIncome : monthIncome;
      final scopeRealSaved = scope == 'cycle' ? realSavedCycle : realSavedMonth;
      int scopeSpent = 0, scopeAnt = 0;
      final scopeCats = <String, int>{};
      final buckets = <String, Map<String, dynamic>>{};

      for (final t in scopeTxs) {
        final amt = ((t['total_cents'] as num?) ?? 0).toInt();
        final cat = ((t['category'] as String?) ?? 'Otros').trim();
        final desc = ((t['description'] as String?) ?? '').trim();
        final label = desc.isEmpty ? cat : desc;
        final isAnt = ((t['is_ant_expense'] as num?) ?? 0).toInt() == 1;
        scopeSpent += amt;
        if (isAnt) scopeAnt += amt;
        scopeCats[cat] = (scopeCats[cat] ?? 0) + amt;

        final key = '${label.toLowerCase()}::${cat.toLowerCase()}';
        final prev = buckets[key];
        if (prev == null) {
          buckets[key] = {'name': label, 'category': cat, 'occ': 1, 'total_cents': amt, 'ant': isAnt};
        } else {
          prev['occ'] = (prev['occ'] as int) + 1;
          prev['total_cents'] = (prev['total_cents'] as int) + amt;
          prev['ant'] = (prev['ant'] as bool) || isAnt;
        }
      }

      final cuts = <Map<String, dynamic>>[];
      final coveredCats = <String>{};
      for (final b in buckets.values) {
        final occ = b['occ'] as int;
        final tot = b['total_cents'] as int;
        final cat = b['category'] as String;
        final ant = b['ant'] as bool;
        final smallRep = occ >= 2 && (tot ~/ max(1, occ)) <= 1000;
        final isDisc = discretionary.contains(cat);
        final isExc = exceededNames.contains(cat);
        final bigDisc = scopeIncome > 0 && tot >= (scopeIncome * 0.12).round() && isDisc;
        if (!ant && !smallRep && !isExc && !bigDisc) continue;

        final reasons = <String>[];
        int prio = 0;
        double factor = 0.25;
        if (ant) {
          reasons.add(S.isEn ? 'Small leak (${occ}x)' : 'Gasto hormiga (${occ}x)');
          prio += 4;
          factor = 0.50;
        } else if (smallRep) {
          reasons.add(S.isEn ? 'Repeated small leak ($occ purchases)' : 'Fuga repetida ($occ compras pequeñas)');
          prio += 3;
          factor = 0.45;
        }
        if (isExc) {
          reasons.add(S.isEn ? 'Over-budget category' : 'Categoría excedida');
          prio += 2;
          factor = max(factor, 0.35);
        }
        if (isDisc) {
          reasons.add(S.isEn ? 'Discretionary spending' : 'Consumo recortable');
          prio += 1;
          factor = max(factor, 0.30);
        }
        final sug = min(tot, max(100, (tot * factor).round()));
        cuts.add({
          'name': b['name'],
          'category': cat,
          'occ': occ,
          'total_cents': tot,
          'reason': reasons.join(' · '),
          'suggested_saving_cents': sug,
          'priority': prio,
        });
        coveredCats.add(cat);
      }

      for (final entry in scopeCats.entries) {
        final cat = entry.key;
        final spent = entry.value;
        final share = scopeIncome > 0 ? (spent * 100.0) / scopeIncome : 0.0;
        final isDisc = discretionary.contains(cat);
        if ((isDisc && spent >= 500 && !coveredCats.contains(cat)) ||
            (!isDisc && share >= 22.0 && !coveredCats.contains(cat))) {
          final rate = isDisc ? 0.30 : 0.15;
          cuts.add({
            'name': 'Total ${S.categoryLabel(cat)}',
            'category': cat,
            'occ': 1,
            'total_cents': spent,
            'reason': S.isEn
                ? 'Uses ${share.toStringAsFixed(1)}% of income (cut ${(rate * 100).round()}%)'
                : 'Consume ${share.toStringAsFixed(1)}% de tus ingresos (bajar ${(rate * 100).round()}%)',
            'suggested_saving_cents': (spent * rate).round(),
            'priority': isDisc ? 2 : 1,
          });
        }
      }

      if (cuts.isEmpty && scopeTxs.isNotEmpty) {
        scopeTxs.sort((a, b) => (((b['total_cents'] as num?) ?? 0).toInt()).compareTo(((a['total_cents'] as num?) ?? 0).toInt()));
        for (final t in scopeTxs.take(3)) {
          final tot = ((t['total_cents'] as num?) ?? 0).toInt();
          final cat = (t['category'] as String?) ?? 'Otros';
          final desc = ((t['description'] as String?) ?? '').trim();
          cuts.add({
            'name': desc.isEmpty ? S.categoryLabel(cat) : desc,
            'category': cat,
            'occ': 1,
            'total_cents': tot,
            'reason': S.isEn ? 'Top expense this period (consider cutting 20%)' : 'Mayor gasto del periodo (evaluar reducir 20%)',
            'suggested_saving_cents': (tot * 0.20).round(),
            'priority': 1,
          });
        }
      }

      cuts.sort((a, b) {
        final p = (b['priority'] as int).compareTo(a['priority'] as int);
        if (p != 0) return p;
        return (b['suggested_saving_cents'] as int).compareTo(a['suggested_saving_cents'] as int);
      });

      final extraPot = cuts.fold<int>(0, (s, c) => s + (c['suggested_saving_cents'] as int));
      final monthlyExtra = scope == 'cycle'
          ? (cycleType == 'quincenal' ? extraPot * 2 : (cycleType == 'catorcenal' ? (extraPot * (30.0 / 14.0)).round() : extraPot))
          : extraPot;

      final catList = scopeCats.entries.map((e) {
        final share = scopeIncome > 0 ? ((e.value * 1000.0) / scopeIncome).round() / 10.0 : 0.0;
        return {'category': e.key, 'spent_cents': e.value, 'share_pct': share};
      }).toList()
        ..sort((a, b) => (b['spent_cents'] as int).compareTo(a['spent_cents'] as int));

      return {
        'income_cents': scopeIncome,
        'spent_cents': scopeSpent,
        'ant_cents': scopeAnt,
        'real_saved_cents': scopeRealSaved,
        'realistic_monthly_savings_cents': realisticMonthlySavings,
        'extra_savings_potential_cents': extraPot,
        'projected_monthly_with_cuts_cents': realisticMonthlySavings + monthlyExtra,
        'cuts': cuts.take(10).toList(),
        'categories': catList,
      };
    }

    final remDays = cycle.remainingDays(now);
    final timingAdvice = S.isEn
        ? (remDays <= 3
            ? 'Great timing! $remDays days left to close your ${S.cycleLabel(cycle.cycleType)} — ideal to review expenses.'
            : 'Run this analysis anytime · Recommended at the end of your pay cycle or month (${remDays}d left).')
        : (remDays <= 3
            ? '¡Buen momento! Faltan $remDays días para cerrar tu ${cycle.cycleType} — ideal para analizar tus gastos.'
            : 'Puedes correr este análisis cuando quieras · Recomendado al cierre de tu quincena o fin de mes (faltan ${remDays}d).');

    return {
      'cycle': cycle,
      'expected_salary_cents': cycleBaseSal,
      'cycle_paycheck_cents': cyPaycheck,
      'has_paycheck_in_cycle': hasPaycheckInCycle,
      'has_bonus_without_paycheck': hasBonusWithoutPaycheck,
      'cycle_income_cents': cyTotalIncome,
      'cycle_bonuses_cents': cyBonuses,
      'cycle_expenses_cents': cyExp,
      'cycle_ant_cents': cyAnt,
      'cycle_available_cents': cyTotalIncome - cyExp,
      'month_income_cents': monthIncome,
      'month_expenses_cents': monthExp,
      'month_ant_cents': monthAnt,
      'real_saved_cycle_cents': realSavedCycle,
      'real_saved_month_cents': realSavedMonth,
      'month_projected_savings_cents': realisticMonthlySavings,
      'timing_advice': timingAdvice,
      'diagnosis_cycle': buildDiagnosis('cycle'),
      'diagnosis_monthly': buildDiagnosis('monthly'),
      'diagnosis_all': buildDiagnosis('all'),
      'top3_over_budget': exceeded.take(3).toList(),
    };
  }

  Future<void> setBudget(String category, int limitCents, String periodType) async {
    final db = await LocalDatabase.instance;
    final existing = await db.query(
      'category_budgets',
      where: 'LOWER(category) = LOWER(?) AND period_type = ? AND deleted_at IS NULL',
      whereArgs: [category, periodType],
    );
    final ts = Ids.nowIso();
    final id = existing.isNotEmpty ? existing.first['id'] as String : Ids.uuidV7();
    await _putAndTrack(db, 'category_budgets', {
      'id': id,
      'category': category,
      'limit_cents': limitCents,
      'period_type': periodType,
      'created_at': existing.isNotEmpty ? existing.first['created_at'] : ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
  }

  // ---------------- PRODUCTOS (CRUD MANUAL + COMPARADOR, SIN SCRAPING) ----------------
  Future<void> upsertProduct({
    String? id,
    required String name,
    required int priceCents,
    required String description,
    required String storeName,
    String unitLabel = 'unidad',
    String? capturedAt,
  }) async {
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final recId = id ?? Ids.uuidV7();
    await _putAndTrack(db, 'products', {
      'id': recId,
      'name': name.trim(),
      'normalized_name': Ids.normalizeProductName(name),
      'price_cents': priceCents,
      'description': description.trim(),
      'store_name': storeName,
      'unit_label': unitLabel.trim().isEmpty ? 'unidad' : unitLabel.trim(),
      'captured_at': (capturedAt == null || capturedAt.isEmpty) ? Ids.todayIso() : capturedAt,
      'source': 'manual',
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
  }

  Future<void> deleteProduct(String id) async {
    final db = await LocalDatabase.instance;
    final rows = await db.query('products', where: 'id = ?', whereArgs: [id]);
    if (rows.isEmpty) return;
    final copy = Map<String, Object?>.from(rows.first);
    copy['deleted_at'] = Ids.nowIso();
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'products', copy);
  }

  Future<List<Map<String, Object?>>> listProducts([String search = '']) async {
    final db = await LocalDatabase.instance;
    if (search.trim().isEmpty) {
      return db.query('products', where: 'deleted_at IS NULL', orderBy: 'name ASC, price_cents ASC');
    }
    final q = '%${search.trim().toLowerCase()}%';
    return db.query(
      'products',
      where: 'deleted_at IS NULL AND (LOWER(name) LIKE ? OR LOWER(description) LIKE ?)',
      whereArgs: [q, q],
      orderBy: 'name ASC, price_cents ASC',
    );
  }

  Future<List<Map<String, dynamic>>> compareBasket([String search = '']) async {
    final prods = await listProducts(search);
    final grouped = <String, List<Map<String, Object?>>>{};
    for (final p in prods) {
      final key = p['normalized_name'] as String;
      grouped.putIfAbsent(key, () => []).add(p);
    }
    final out = <Map<String, dynamic>>[];
    grouped.forEach((norm, entries) {
      final byStore = <String, Map<String, Object?>>{};
      for (final e in entries) {
        final st = e['store_name'] as String;
        byStore[st] = e;
      }
      final offers = byStore.values.toList()
        ..sort((a, b) => (a['price_cents'] as int).compareTo(b['price_cents'] as int));
      final cheapest = offers.first;
      final highest = offers.last;
      final diff = (highest['price_cents'] as int) - (cheapest['price_cents'] as int);
      out.add({
        'product_name': cheapest['name'],
        'cheapest_store': cheapest['store_name'],
        'cheapest_price_cents': cheapest['price_cents'],
        'highest_price_cents': highest['price_cents'],
        'savings_cents': diff,
        'offers': offers,
      });
    });
    out.sort((a, b) => (b['savings_cents'] as int).compareTo(a['savings_cents'] as int));
    return out;
  }

  // ---------------- METAS (CUENTAS DE AHORRO Y OBJETIVOS) ----------------
  Future<void> upsertSavingsPot({
    String? id,
    required String name,
    required String locationNote,
    required int openingBalanceCents,
    required int targetCents,
  }) async {
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final isNew = id == null;
    final recId = id ?? Ids.uuidV7();
    await _putAndTrack(db, 'savings_pots', {
      'id': recId,
      'name': name.trim(),
      'location_note': locationNote.trim(),
      'opening_balance_cents': openingBalanceCents < 0 ? 0 : openingBalanceCents,
      'target_cents': isNew ? 0 : (targetCents < 0 ? 0 : targetCents),
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
    if (isNew && targetCents > 0) {
      await _putAndTrack(db, 'savings_goals', {
        'id': Ids.uuidV7(),
        'pot_id': recId,
        'name': name.trim(),
        'target_cents': targetCents,
        'allocated_cents': 0,
        'note': '',
        'created_at': ts,
        'updated_hlc': Ids.nextHlc(deviceId),
        'device_id': deviceId,
        'deleted_at': null,
      });
    }
  }

  Future<void> _preserveLegacyPotTarget(Database db, String potId) async {
    final pRows = await db.query('savings_pots', where: 'id = ? AND deleted_at IS NULL', whereArgs: [potId]);
    if (pRows.isEmpty) return;
    final pot = pRows.first;
    final legacyTarget = ((pot['target_cents'] as num?) ?? 0).toInt();
    if (legacyTarget <= 0) return;

    final existingGoals = await db.query('savings_goals', where: 'pot_id = ?', whereArgs: [potId]);
    if (existingGoals.isEmpty) {
      await _putAndTrack(db, 'savings_goals', {
        'id': Ids.uuidV7(),
        'pot_id': potId,
        'name': (pot['name'] as String?) ?? 'Meta inicial',
        'target_cents': legacyTarget,
        'allocated_cents': 0,
        'note': '',
        'created_at': (pot['created_at'] as String?) ?? Ids.nowIso(),
        'updated_hlc': Ids.nextHlc(deviceId),
        'device_id': deviceId,
        'deleted_at': null,
      });
    }
    final copy = Map<String, Object?>.from(pot);
    copy['target_cents'] = 0;
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'savings_pots', copy);
  }

  Future<void> deleteSavingsPot(String potId) async {
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final rows = await db.query('savings_pots', where: 'id = ?', whereArgs: [potId]);
    if (rows.isNotEmpty) {
      final copy = Map<String, Object?>.from(rows.first);
      copy['deleted_at'] = ts;
      copy['updated_hlc'] = Ids.nextHlc(deviceId);
      copy['device_id'] = deviceId;
      await _putAndTrack(db, 'savings_pots', copy);
    }
    final goals = await db.query('savings_goals', where: 'pot_id = ? AND deleted_at IS NULL', whereArgs: [potId]);
    for (final g in goals) {
      final copy = Map<String, Object?>.from(g);
      copy['deleted_at'] = ts;
      copy['updated_hlc'] = Ids.nextHlc(deviceId);
      copy['device_id'] = deviceId;
      await _putAndTrack(db, 'savings_goals', copy);
    }
    final moves = await db.query('savings_movements', where: 'pot_id = ? AND deleted_at IS NULL', whereArgs: [potId]);
    for (final m in moves) {
      final copy = Map<String, Object?>.from(m);
      copy['deleted_at'] = ts;
      copy['updated_hlc'] = Ids.nextHlc(deviceId);
      copy['device_id'] = deviceId;
      await _putAndTrack(db, 'savings_movements', copy);
    }
  }

  Future<void> upsertSavingsGoal({
    String? id,
    required String potId,
    required String name,
    required int targetCents,
    int allocatedCents = 0,
    String note = '',
  }) async {
    if (name.trim().isEmpty) return;
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    String recId = id ?? Ids.uuidV7();
    String createdAt = ts;
    if (id != null) {
      final existing = await db.query('savings_goals', where: 'id = ?', whereArgs: [id]);
      if (existing.isNotEmpty) {
        createdAt = (existing.first['created_at'] as String?) ?? ts;
      }
    } else {
      await _preserveLegacyPotTarget(db, potId);
    }
    await _putAndTrack(db, 'savings_goals', {
      'id': recId,
      'pot_id': potId,
      'name': name.trim(),
      'target_cents': targetCents < 0 ? 0 : targetCents,
      'allocated_cents': allocatedCents < 0 ? 0 : allocatedCents,
      'note': note.trim(),
      'created_at': createdAt,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
  }

  Future<void> deleteSavingsGoal(String goalId) async {
    final db = await LocalDatabase.instance;
    final rows = await db.query('savings_goals', where: 'id = ?', whereArgs: [goalId]);
    if (rows.isEmpty) return;
    final copy = Map<String, Object?>.from(rows.first);
    copy['deleted_at'] = Ids.nowIso();
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'savings_goals', copy);
  }

  Future<void> recordVaultMovement({
    required String potId,
    String? goalId,
    required String moveType,
    required int amountCents,
    required String note,
    String? sourceAccountId,
  }) async {
    if (amountCents <= 0) return;
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final effSrc = (sourceAccountId == null || sourceAccountId.isEmpty) ? null : sourceAccountId;
    final effGoal = (goalId == null || goalId.isEmpty) ? null : goalId;

    if (effSrc != null && effSrc != BovedaConst.accSavingsId) {
      await recordTransaction(
        txType: 'transfer',
        accountId: moveType == 'deposit' ? effSrc : BovedaConst.accSavingsId,
        targetAccountId: moveType == 'deposit' ? BovedaConst.accSavingsId : effSrc,
        totalCents: amountCents,
        category: 'Ahorro',
        description: note.trim().isEmpty ? 'Movimiento de Metas' : note.trim(),
      );
    }

    await _putAndTrack(db, 'savings_movements', {
      'id': Ids.uuidV7(),
      'pot_id': potId,
      'goal_id': effGoal,
      'move_type': moveType,
      'amount_cents': amountCents,
      'note': note.trim().isEmpty ? (moveType == 'deposit' ? 'Aporte a Metas' : 'Retiro de Metas') : note.trim(),
      'source_account_id': effSrc,
      'occurred_at': ts,
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });

    if (effGoal != null) {
      final gRows = await db.query('savings_goals', where: 'id = ? AND deleted_at IS NULL', whereArgs: [effGoal]);
      if (gRows.isNotEmpty) {
        final gCopy = Map<String, Object?>.from(gRows.first);
        final curAlloc = ((gCopy['allocated_cents'] as num?) ?? 0).toInt();
        final nextAlloc = moveType == 'deposit' ? curAlloc + amountCents : (curAlloc - amountCents);
        gCopy['allocated_cents'] = nextAlloc < 0 ? 0 : nextAlloc;
        gCopy['updated_hlc'] = Ids.nextHlc(deviceId);
        gCopy['device_id'] = deviceId;
        await _putAndTrack(db, 'savings_goals', gCopy);
      }
    }
  }

  Future<void> deleteVaultMovement(String moveId) async {
    final db = await LocalDatabase.instance;
    final rows = await db.query('savings_movements', where: 'id = ? AND deleted_at IS NULL', whereArgs: [moveId]);
    if (rows.isEmpty) return;
    final copy = Map<String, Object?>.from(rows.first);
    final goalId = copy['goal_id'] as String?;
    final amt = ((copy['amount_cents'] as num?) ?? 0).toInt();
    final mType = (copy['move_type'] as String?) ?? 'deposit';
    copy['deleted_at'] = Ids.nowIso();
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'savings_movements', copy);

    if (goalId != null && goalId.isNotEmpty && amt > 0) {
      final gRows = await db.query('savings_goals', where: 'id = ? AND deleted_at IS NULL', whereArgs: [goalId]);
      if (gRows.isNotEmpty) {
        final gc = Map<String, Object?>.from(gRows.first);
        final cur = ((gc['allocated_cents'] as num?) ?? 0).toInt();
        final next = mType == 'deposit' ? (cur - amt) : (cur + amt);
        gc['allocated_cents'] = next < 0 ? 0 : next;
        gc['updated_hlc'] = Ids.nextHlc(deviceId);
        gc['device_id'] = deviceId;
        await _putAndTrack(db, 'savings_goals', gc);
      }
    }
  }

  Future<Map<String, dynamic>> getVaultSummary() async {
    final db = await LocalDatabase.instance;
    final legacyPots = await db.query('savings_pots', where: 'deleted_at IS NULL AND target_cents > 0');
    for (final lp in legacyPots) {
      await _preserveLegacyPotTarget(db, lp['id'] as String);
    }
    final potsRaw = await db.query('savings_pots', where: 'deleted_at IS NULL', orderBy: 'created_at ASC');
    final goalsRaw = await db.query('savings_goals', where: 'deleted_at IS NULL', orderBy: 'created_at ASC');
    final movesRaw = await db.query('savings_movements', where: 'deleted_at IS NULL', orderBy: 'occurred_at DESC, created_at DESC');

    final now = DateTime.now();
    final monthPrefix = '${now.year}-${now.month.toString().padLeft(2, "0")}';
    final potNames = <String, String>{};
    final totals = <String, List<int>>{}; // [deposits, withdrawals, deposits_this_month]
    final goalsByPot = <String, List<Map<String, dynamic>>>{};
    final goalNames = <String, String>{};
    for (final p in potsRaw) {
      final id = p['id'] as String;
      potNames[id] = p['name'] as String;
      totals[id] = [0, 0, 0];
      goalsByPot[id] = [];
    }

    for (final g in goalsRaw) {
      final pid = g['pot_id'] as String;
      if (!goalsByPot.containsKey(pid)) continue;
      final gid = g['id'] as String;
      final gName = (g['name'] as String?) ?? '';
      goalNames[gid] = gName;
      goalsByPot[pid]!.add(Map<String, dynamic>.from(g));
    }

    final validMoves = <Map<String, dynamic>>[];
    for (final m in movesRaw) {
      final pid = m['pot_id'] as String;
      if (!totals.containsKey(pid)) continue;
      final amt = ((m['amount_cents'] as num?) ?? 0).toInt();
      final type = (m['move_type'] as String?) ?? 'deposit';
      final occ = (m['occurred_at'] as String?) ?? '';
      final gid = m['goal_id'] as String?;
      if (type == 'deposit') {
        totals[pid]![0] += amt;
        if (occ.startsWith(monthPrefix)) totals[pid]![2] += amt;
      } else {
        totals[pid]![1] += amt;
      }
      validMoves.add({
        ...m,
        'pot_name': potNames[pid] ?? 'Cuenta de ahorro',
        'goal_name': (gid != null && goalNames.containsKey(gid)) ? goalNames[gid]! : '',
      });
    }

    int totalSaved = 0, savedMonth = 0, totalTarget = 0;
    final enrichedPots = <Map<String, dynamic>>[];
    for (final p in potsRaw) {
      final id = p['id'] as String;
      final open = ((p['opening_balance_cents'] as num?) ?? 0).toInt();
      final ownTarget = ((p['target_cents'] as num?) ?? 0).toInt();
      final d = totals[id]!;
      final bal = open + d[0] - d[1];
      final rawGoals = goalsByPot[id] ?? [];
      final allocatedSum = rawGoals.fold<int>(0, (s, g) => s + (((g['allocated_cents'] as num?) ?? 0).toInt()));
      final unassigned = bal - allocatedSum;

      final potGoals = <Map<String, dynamic>>[];
      int goalsTargetSum = 0;
      for (final g in rawGoals) {
        final target = ((g['target_cents'] as num?) ?? 0).toInt();
        final alloc = ((g['allocated_cents'] as num?) ?? 0).toInt();
        // Porcentaje estrictamente individual por meta: solo sube con el dinero asignado a ESA meta
        final pct = target > 0
            ? (((alloc * 1000.0) / target).round() / 10.0).clamp(0.0, 100.0)
            : (alloc > 0 ? 100.0 : 0.0);
        goalsTargetSum += target;
        potGoals.add({
          ...g,
          'target_cents': target,
          'allocated_cents': alloc,
          'effective_saved_cents': alloc,
          'is_dedicated': alloc > 0,
          'remaining_cents': target > alloc ? target - alloc : 0,
          'progress_pct': pct,
        });
      }

      final effTarget = ownTarget + goalsTargetSum;
      totalSaved += bal;
      savedMonth += d[2];
      totalTarget += effTarget;
      enrichedPots.add({
        ...p,
        'target_cents': effTarget,
        'current_balance_cents': bal,
        'deposited_this_month_cents': d[2],
        'allocated_to_goals_cents': allocatedSum,
        'unassigned_cents': unassigned,
        'goals': potGoals,
      });
    }

    return {
      'total_saved_cents': totalSaved,
      'saved_this_month_cents': savedMonth,
      'total_target_cents': totalTarget,
      'pots': enrichedPots,
      'movements': validMoves,
    };
  }

  // ---------------- DESCUBRIMIENTO UDP + SINCRONIZACIÓN LAN CON JAVA 21 ----------------
  Future<int> pendingOutboxCount() async {
    final db = await LocalDatabase.instance;
    final rows = await db.rawQuery('SELECT COUNT(*) AS c FROM outbox');
    return Sqflite.firstIntValue(rows) ?? 0;
  }

  /// Descubre automáticamente el servidor BóvedaLocal Java 21 en el Wi-Fi doméstico vía UDP 8788.
  Future<Map<String, dynamic>?> discoverPcOnLan() async {
    final completer = Completer<Map<String, dynamic>?>();
    RawDatagramSocket? sock;
    try {
      sock = await RawDatagramSocket.bind(InternetAddress.anyIPv4, 0);
      sock.broadcastEnabled = true;
      sock.listen((event) {
        if (event == RawSocketEvent.read) {
          final dg = sock?.receive();
          if (dg != null && !completer.isCompleted) {
            try {
              final map = jsonDecode(utf8.decode(dg.data)) as Map<String, dynamic>;
              completer.complete(map);
            } catch (_) {}
          }
        }
      });
      sock.send(
        utf8.encode(BovedaConst.discoveryMagic),
        InternetAddress('255.255.255.255'),
        BovedaConst.discoveryUdpPort,
      );
      return await completer.future.timeout(const Duration(seconds: 3), onTimeout: () => null);
    } catch (_) {
      return null;
    } finally {
      sock?.close();
    }
  }

  /// Sincronización bidireccional por deltas (UUIDv7 + HLC + Tombstones) con BóvedaLocal PC (Java 21).
  Future<Map<String, dynamic>> syncWithPcLan() async {
    if (peerUrl.isEmpty) {
      throw Exception('Configura o descubre primero la URL LAN de tu PC.');
    }
    final db = await LocalDatabase.instance;
    final outboxRows = await db.query('outbox');

    final changes = <String, List<Map<String, Object?>>>{
      for (final t in BovedaConst.syncTables) t: [],
    };
    final pushedKeys = <String>[];

    for (final ob in outboxRows) {
      final t = ob['table_name'] as String;
      final id = ob['record_id'] as String;
      final recRows = await db.query(t, where: 'id = ?', whereArgs: [id]);
      if (recRows.isNotEmpty) {
        changes[t]!.add(recRows.first);
        pushedKeys.add(ob['key'] as String);
      }
    }

    final resp = await http
        .post(
          Uri.parse('$peerUrl/api/sync'),
          headers: {
            'Content-Type': 'application/json',
            'X-Pairing-Token': pairingToken,
          },
          body: jsonEncode({
            'peer_device_id': deviceId,
            'peer_name': deviceName,
            'pairing_token': pairingToken,
            'since_hlc': lastSyncHlc,
            'changes': changes,
          }),
        )
        .timeout(const Duration(seconds: 8));

    final data = jsonDecode(resp.body) as Map<String, dynamic>;
    if (resp.statusCode != 200) {
      throw Exception(data['error'] ?? 'Error LAN HTTP ${resp.statusCode}');
    }

    int received = 0;
    final serverChanges = (data['changes'] as Map<String, dynamic>?) ?? {};
    await db.transaction((txn) async {
      for (final table in BovedaConst.syncTables) {
        final rows = (serverChanges[table] as List<dynamic>?) ?? [];
        for (final raw in rows) {
          final remote = Map<String, Object?>.from(raw as Map);
          final recId = remote['id'] as String;
          final remoteHlc = (remote['updated_hlc'] as String?) ?? '';
          Ids.nextHlc(deviceId, remoteHlc);

          final existing = await txn.query(table, where: 'id = ?', whereArgs: [recId]);
          if (existing.isEmpty ||
              remoteHlc.compareTo((existing.first['updated_hlc'] as String?) ?? '') >= 0) {
            await txn.insert(table, remote, conflictAlgorithm: ConflictAlgorithm.replace);
            received++;
          }
        }
      }
      for (final k in pushedKeys) {
        await txn.delete('outbox', where: 'key = ?', whereArgs: [k]);
      }
    });

    final prefs = await SharedPreferences.getInstance();
    lastSyncHlc = (data['server_hlc'] as String?) ?? lastSyncHlc;
    lastSyncAt = (data['synced_at'] as String?) ?? Ids.nowIso();
    await prefs.setString(_prefKey('last_sync_hlc'), lastSyncHlc);
    await prefs.setString(_prefKey('last_sync_at'), lastSyncAt);

    final syncedProf = await getProfile();
    final syncedName = (syncedProf?['name'] as String?)?.trim() ?? '';
    if (syncedName.isNotEmpty) {
      profileSlots = profileSlots
          .map((s) => s.id == activeProfileSlotId ? s.copyWith(label: syncedName) : s)
          .toList();
      await _saveSlots(prefs);
    }

    return {
      'pushed': pushedKeys.length,
      'received': received,
      'conflicts': (data['conflicts'] as List?)?.length ?? 0,
    };
  }

  // ---------------- GASTOS RÁPIDOS / RECURRENTES (1 TOQUE CON +) ----------------
  Future<List<Map<String, Object?>>> listQuickExpenses() async {
    final db = await LocalDatabase.instance;
    return db.query('quick_expenses', where: 'deleted_at IS NULL', orderBy: 'created_at ASC');
  }

  Future<void> upsertQuickExpense({
    String? id,
    required String name,
    required int amountCents,
    required String category,
    required String accountId,
    bool isAntExpense = false,
    String frequency = 'monthly',
  }) async {
    if (name.trim().isEmpty || amountCents <= 0) return;
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final recId = id ?? Ids.uuidV7();
    await _putAndTrack(db, 'quick_expenses', {
      'id': recId,
      'name': name.trim(),
      'amount_cents': amountCents,
      'category': category.trim().isEmpty ? 'Otros' : category.trim(),
      'account_id': accountId,
      'is_ant_expense': isAntExpense ? 1 : 0,
      'frequency': frequency,
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
  }

  Future<void> deleteQuickExpense(String id) async {
    final db = await LocalDatabase.instance;
    final rows = await db.query('quick_expenses', where: 'id = ?', whereArgs: [id]);
    if (rows.isEmpty) return;
    final copy = Map<String, Object?>.from(rows.first);
    copy['deleted_at'] = Ids.nowIso();
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, 'quick_expenses', copy);
  }

  /// Registra el gasto rápido en 1 toque y devuelve el id de la transacción creada (para Undo rápido).
  Future<String?> triggerQuickExpense(Map<String, Object?> qe) async {
    final amt = ((qe['amount_cents'] as num?) ?? 0).toInt();
    if (amt <= 0) return null;
    final txId = Ids.uuidV7();
    final db = await LocalDatabase.instance;
    final ts = Ids.nowIso();
    final nowLocal = DateTime.now();
    final localOcc = '${nowLocal.year}-${nowLocal.month.toString().padLeft(2, "0")}-${nowLocal.day.toString().padLeft(2, "0")}T${nowLocal.hour.toString().padLeft(2, "0")}:${nowLocal.minute.toString().padLeft(2, "0")}:${nowLocal.second.toString().padLeft(2, "0")}';
    final name = (qe['name'] as String?) ?? 'Gasto';
    final cat = (qe['category'] as String?) ?? 'Otros';
    final accId = (qe['account_id'] as String?) ?? BovedaConst.accCashId;
    final isAnt = ((qe['is_ant_expense'] as num?) ?? 0).toInt() == 1;

    await _putAndTrack(db, 'transactions', {
      'id': txId,
      'tx_type': 'expense',
      'account_id': accId,
      'target_account_id': null,
      'total_cents': amt,
      'category': cat,
      'subcategory': '',
      'description': name,
      'occurred_at': localOcc,
      'is_ant_expense': isAnt ? 1 : 0,
      'audit_note': 'Gasto rápido',
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
    await _putAndTrack(db, 'transaction_items', {
      'id': Ids.uuidV7(),
      'transaction_id': txId,
      'product_name': name,
      'quantity': 1.0,
      'unit_price_cents': amt,
      'subtotal_cents': amt,
      'category': cat,
      'subcategory': '',
      'is_ant_expense': isAnt ? 1 : 0,
      'store_name': '',
      'product_id': null,
      'created_at': ts,
      'updated_hlc': Ids.nextHlc(deviceId),
      'device_id': deviceId,
      'deleted_at': null,
    });
    return txId;
  }

  // ---------------- PAPELERA (UNDO / RESTAURAR REGISTROS ELIMINADOS) ----------------
  Future<List<Map<String, dynamic>>> listTrash() async {
    final db = await LocalDatabase.instance;
    final out = <Map<String, dynamic>>[];

    final txs = await db.query('transactions', where: 'deleted_at IS NOT NULL', orderBy: 'deleted_at DESC', limit: 60);
    for (final r in txs) {
      final desc = (r['description'] as String?) ?? '';
      final cat = (r['category'] as String?) ?? 'Otros';
      out.add({
        'table': 'transactions',
        'id': r['id'] as String,
        'title': desc.isNotEmpty ? desc : cat,
        'subtitle': '${r['tx_type']} · $cat',
        'amount_cents': ((r['total_cents'] as num?) ?? 0).toInt(),
        'deleted_at': (r['deleted_at'] as String?) ?? '',
      });
    }
    final prods = await db.query('products', where: 'deleted_at IS NOT NULL', orderBy: 'deleted_at DESC', limit: 30);
    for (final r in prods) {
      out.add({
        'table': 'products',
        'id': r['id'] as String,
        'title': (r['name'] as String?) ?? '',
        'subtitle': (r['store_name'] as String?) ?? '',
        'amount_cents': ((r['price_cents'] as num?) ?? 0).toInt(),
        'deleted_at': (r['deleted_at'] as String?) ?? '',
      });
    }
    final goals = await db.query('savings_goals', where: 'deleted_at IS NOT NULL', orderBy: 'deleted_at DESC', limit: 20);
    for (final r in goals) {
      out.add({
        'table': 'savings_goals',
        'id': r['id'] as String,
        'title': (r['name'] as String?) ?? '',
        'subtitle': 'Meta',
        'amount_cents': ((r['target_cents'] as num?) ?? 0).toInt(),
        'deleted_at': (r['deleted_at'] as String?) ?? '',
      });
    }
    final qes = await db.query('quick_expenses', where: 'deleted_at IS NOT NULL', orderBy: 'deleted_at DESC', limit: 20);
    for (final r in qes) {
      out.add({
        'table': 'quick_expenses',
        'id': r['id'] as String,
        'title': (r['name'] as String?) ?? '',
        'subtitle': (r['category'] as String?) ?? '',
        'amount_cents': ((r['amount_cents'] as num?) ?? 0).toInt(),
        'deleted_at': (r['deleted_at'] as String?) ?? '',
      });
    }
    out.sort((a, b) => (b['deleted_at'] as String).compareTo(a['deleted_at'] as String));
    return out;
  }

  Future<void> restoreFromTrash(String table, String id) async {
    const allowed = {'transactions', 'products', 'savings_goals', 'savings_pots', 'savings_movements', 'quick_expenses'};
    if (!allowed.contains(table)) return;
    final db = await LocalDatabase.instance;
    final rows = await db.query(table, where: 'id = ?', whereArgs: [id]);
    if (rows.isEmpty) return;
    final copy = Map<String, Object?>.from(rows.first);
    copy['deleted_at'] = null;
    copy['updated_hlc'] = Ids.nextHlc(deviceId);
    copy['device_id'] = deviceId;
    await _putAndTrack(db, table, copy);

    if (table == 'transactions') {
      final items = await db.query('transaction_items', where: 'transaction_id = ?', whereArgs: [id]);
      for (final it in items) {
        final ic = Map<String, Object?>.from(it);
        ic['deleted_at'] = null;
        ic['updated_hlc'] = Ids.nextHlc(deviceId);
        ic['device_id'] = deviceId;
        await _putAndTrack(db, 'transaction_items', ic);
      }
    }
  }

  Future<void> emptyTrash() async {
    final db = await LocalDatabase.instance;
    await db.transaction((txn) async {
      for (final t in ['transaction_items', 'transactions', 'products', 'savings_movements', 'savings_goals', 'savings_pots', 'quick_expenses']) {
        await txn.delete(t, where: 'deleted_at IS NOT NULL');
      }
    });
  }

  // ---------------- COPIA DE SEGURIDAD Y RESTAURACIÓN JSON ----------------
  Future<String> exportBackupJson() async {
    final db = await LocalDatabase.instance;
    final changes = <String, List<Map<String, Object?>>>{};
    for (final t in BovedaConst.syncTables) {
      changes[t] = await db.query(t);
    }
    return const JsonEncoder.withIndent('  ').convert({
      'app': 'PersonalBank',
      'schema_version': 6,
      'profile_label': activeProfileSlot.label,
      'exported_at': Ids.nowIso(),
      'changes': changes,
    });
  }

  Future<int> importBackupJson(String rawJson) async {
    final decoded = jsonDecode(rawJson);
    if (decoded is! Map<String, dynamic> || decoded['changes'] is! Map) {
      throw Exception('Archivo de copia de seguridad inválido');
    }
    final changes = Map<String, dynamic>.from(decoded['changes'] as Map);
    final db = await LocalDatabase.instance;
    int restored = 0;
    await db.transaction((txn) async {
      for (final table in BovedaConst.syncTables) {
        final rows = (changes[table] as List<dynamic>?) ?? [];
        for (final raw in rows) {
          final row = Map<String, Object?>.from(raw as Map);
          await txn.insert(table, row, conflictAlgorithm: ConflictAlgorithm.replace);
          restored++;
        }
      }
    });
    return restored;
  }

  // ---------------- SERIE DIARIA (ÚLTIMOS 7 DÍAS) PARA GRÁFICAS ----------------
  Future<List<Map<String, dynamic>>> getLast7DaysSpend() async {
    final db = await LocalDatabase.instance;
    final now = DateTime.now();
    final today = DateTime(now.year, now.month, now.day);
    final start = today.subtract(const Duration(days: 6));
    String fmt(DateTime d) => '${d.year}-${d.month.toString().padLeft(2, "0")}-${d.day.toString().padLeft(2, "0")}';
    final byDay = <String, int>{};
    for (int i = 0; i < 7; i++) {
      byDay[fmt(start.add(Duration(days: i)))] = 0;
    }
    final rows = await db.rawQuery(
      "SELECT substr(occurred_at, 1, 10) AS d, COALESCE(SUM(total_cents), 0) AS s "
      "FROM transactions WHERE deleted_at IS NULL AND tx_type = 'expense' "
      "AND substr(occurred_at, 1, 10) >= ? AND substr(occurred_at, 1, 10) <= ? GROUP BY d",
      [fmt(start), fmt(today)],
    );
    for (final r in rows) {
      final d = r['d'] as String?;
      if (d != null && byDay.containsKey(d)) {
        byDay[d] = ((r['s'] as num?) ?? 0).toInt();
      }
    }
    return byDay.entries.map((e) {
      final parts = e.key.split('-');
      return {
        'date': e.key,
        'label': '${parts[2]}/${parts[1]}',
        'spent_cents': e.value,
      };
    }).toList();
  }
}
