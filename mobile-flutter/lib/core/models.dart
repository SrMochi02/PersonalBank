import 'dart:math';

/// Constantes y utilidades deterministas compartidas 1:1 con el núcleo Java 21.
class BovedaConst {
  static const String defaultProfileId = '01900000-0000-7000-8000-000000000001';
  static const String accCashId = '01900000-0000-7000-8000-000000000010';
  static const String accDebitId = '01900000-0000-7000-8000-000000000011';
  static const String accCreditId = '01900000-0000-7000-8000-000000000012';
  static const String accSavingsId = '01900000-0000-7000-8000-000000000013';

  static const int lanPort = 8787;
  static const int discoveryUdpPort = 8788;
  static const String discoveryMagic = 'BOVEDALOCAL_DISCOVER_V1';

  static const List<String> stores = [
    'Super Selectos',
    'Walmart',
    'Despensa Familiar',
    'Don Juan',
    'Otro',
  ];

  static const List<String> categories = [
    'Alimentación',
    'Supermercado',
    'Transporte',
    'Vivienda',
    'Servicios',
    'Salud',
    'Café y Snacks',
    'Entretenimiento',
    'Educación',
    'Ropa',
    'Deudas',
    'Ahorro',
    'Otros',
  ];

  static const List<String> syncTables = [
    'profile',
    'accounts',
    'salary_history',
    'transactions',
    'transaction_items',
    'category_budgets',
    'products',
    'savings_pots',
    'savings_goals',
    'savings_movements',
    'quick_expenses',
  ];
}

/// Representa un perfil independiente (persona) en el dispositivo, con su propia base SQLite aislada.
class UserProfileSlot {
  final String id;
  final String label;
  final String dbFile;
  final int colorHex;
  final String avatarPath;

  const UserProfileSlot({
    required this.id,
    required this.label,
    required this.dbFile,
    required this.colorHex,
    this.avatarPath = '',
  });

  UserProfileSlot copyWith({String? label, int? colorHex, String? avatarPath}) => UserProfileSlot(
        id: id,
        label: label ?? this.label,
        dbFile: dbFile,
        colorHex: colorHex ?? this.colorHex,
        avatarPath: avatarPath ?? this.avatarPath,
      );

  Map<String, dynamic> toJson() => {
        'id': id,
        'label': label,
        'db_file': dbFile,
        'color_hex': colorHex,
        'avatar_path': avatarPath,
      };

  factory UserProfileSlot.fromJson(Map<String, dynamic> json) => UserProfileSlot(
        id: (json['id'] as String?) ?? 'default',
        label: (json['label'] as String?) ?? 'Principal',
        dbFile: (json['db_file'] as String?) ?? 'bovedalocal_android.db',
        colorHex: ((json['color_hex'] as num?) ?? 0xFF007AFF).toInt(),
        avatarPath: (json['avatar_path'] as String?) ?? '',
      );
}

class Money {
  static String activeCode = 'USD';
  static String activeSymbol = '\$';

  static const Map<String, String> _symbols = {
    'USD': '\$', 'EUR': '€', 'GBP': '£', 'JPY': '¥', 'CNY': '¥',
    'MXN': 'MX\$', 'CAD': 'CA\$', 'GTQ': 'Q', 'HNL': 'L', 'NIO': 'C\$',
    'CRC': '₡', 'COP': 'COP\$', 'PEN': 'S/', 'BRL': 'R\$', 'ARS': 'AR\$',
    'CLP': 'CL\$', 'DOP': 'RD\$', 'PAB': 'B/.', 'CHF': 'CHF ',
  };

  static void setActiveCurrency(String? code) {
    final c = (code ?? 'USD').trim().toUpperCase();
    if (c.length != 3) return;
    activeCode = c;
    activeSymbol = _symbols[c] ?? '$c ';
  }

  static int parseUsdToCents(String raw) {
    final cleaned = raw.trim().replaceAll(RegExp(r'[^0-9.\-]'), '');
    if (cleaned.isEmpty || cleaned == '-' || cleaned == '.') return 0;
    final val = double.tryParse(cleaned) ?? 0.0;
    return (val * 100).round();
  }

  static String formatUsd(int cents) {
    final neg = cents < 0;
    final abs = cents.abs();
    final dollars = abs ~/ 100;
    final rem = abs % 100;
    final dStr = dollars.toString().replaceAllMapped(
      RegExp(r'(\d{1,3})(?=(\d{3})+(?!\d))'),
      (m) => '${m[1]},',
    );
    return '${neg ? "-" : ""}$activeSymbol$dStr.${rem.toString().padLeft(2, "0")}';
  }

  static String formatPlain(int cents) {
    final dollars = cents ~/ 100;
    final rem = cents.abs() % 100;
    return '$dollars.${rem.toString().padLeft(2, "0")}';
  }
}

class Ids {
  static final Random _rng = Random.secure();
  static int _lastMs = 0;
  static int _counter = 0;

  static String uuidV7() {
    final ts = DateTime.now().millisecondsSinceEpoch;
    final bytes = List<int>.filled(16, 0);
    bytes[0] = (ts >> 40) & 0xFF;
    bytes[1] = (ts >> 32) & 0xFF;
    bytes[2] = (ts >> 24) & 0xFF;
    bytes[3] = (ts >> 16) & 0xFF;
    bytes[4] = (ts >> 8) & 0xFF;
    bytes[5] = ts & 0xFF;
    for (int i = 6; i < 16; i++) {
      bytes[i] = _rng.nextInt(256);
    }
    bytes[6] = (bytes[6] & 0x0F) | 0x70;
    bytes[8] = (bytes[8] & 0x3F) | 0x80;
    final hex = bytes.map((b) => b.toRadixString(16).padLeft(2, '0')).join();
    return '${hex.substring(0, 8)}-${hex.substring(8, 12)}-'
        '${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20)}';
  }

  static String nextHlc(String deviceId, [String? remoteHlc]) {
    final physMs = DateTime.now().millisecondsSinceEpoch;
    int remMs = 0;
    int remCnt = 0;
    if (remoteHlc != null && remoteHlc.isNotEmpty) {
      final parts = remoteHlc.split('-');
      if (parts.length >= 2) {
        remMs = int.tryParse(parts[0]) ?? 0;
        remCnt = int.tryParse(parts[1]) ?? 0;
      }
    }
    final maxMs = max(physMs, max(_lastMs, remMs));
    if (maxMs == _lastMs && maxMs == remMs) {
      _counter = max(_counter, remCnt) + 1;
    } else if (maxMs == _lastMs) {
      _counter += 1;
    } else if (maxMs == remMs) {
      _counter = remCnt + 1;
    } else {
      _counter = 0;
    }
    _lastMs = maxMs;
    return '${_lastMs.toString().padLeft(13, "0")}-${_counter.toString().padLeft(4, "0")}-$deviceId';
  }

  static String nowIso() {
    final u = DateTime.now().toUtc();
    String p(int n) => n.toString().padLeft(2, '0');
    return '${u.year}-${p(u.month)}-${p(u.day)}T${p(u.hour)}:${p(u.minute)}:${p(u.second)}Z';
  }

  static String localNowIso() {
    final d = DateTime.now();
    String p(int n) => n.toString().padLeft(2, '0');
    return '${d.year}-${p(d.month)}-${p(d.day)}T${p(d.hour)}:${p(d.minute)}:${p(d.second)}';
  }

  static String todayIso() {
    final d = DateTime.now();
    String p(int n) => n.toString().padLeft(2, '0');
    return '${d.year}-${p(d.month)}-${p(d.day)}';
  }

  static String normalizeProductName(String name) {
    const map = {
      'á': 'a', 'é': 'e', 'í': 'i', 'ó': 'o', 'ú': 'u', 'ñ': 'n', 'ü': 'u',
    };
    var s = name.trim().toLowerCase();
    map.forEach((k, v) => s = s.replaceAll(k, v));
    s = s.replaceAll(RegExp(r'[^a-z0-9]+'), ' ').trim();
    return s;
  }
}

class PayCycle {
  final String cycleType;
  final DateTime startDate;
  final DateTime endDate;

  const PayCycle(this.cycleType, this.startDate, this.endDate);

  int get totalDays => endDate.difference(startDate).inDays + 1;
  String get startIso => _fmtYmd(startDate);
  String get endIso => _fmtYmd(endDate);
  String get label => '${_fmtDmy(startDate)} - ${_fmtDmy(endDate)}';

  int elapsedDays(DateTime ref) {
    final r = DateTime(ref.year, ref.month, ref.day);
    if (r.isBefore(startDate)) return 0;
    if (r.isAfter(endDate)) return totalDays;
    return r.difference(startDate).inDays + 1;
  }

  int remainingDays(DateTime ref) {
    final r = DateTime(ref.year, ref.month, ref.day);
    if (r.isBefore(startDate)) return totalDays;
    if (r.isAfter(endDate)) return 0;
    return endDate.difference(r).inDays;
  }

  static PayCycle compute(String cycleType, DateTime ref, int cutoffDay, DateTime anchor) {
    final target = DateTime(ref.year, ref.month, ref.day);
    final ctype = cycleType.toLowerCase().trim();
    if (ctype == 'catorcenal') {
      final a = DateTime(anchor.year, anchor.month, anchor.day);
      final diff = target.difference(a).inDays;
      final idx = (diff / 14).floor();
      final s = a.add(Duration(days: idx * 14));
      return PayCycle('catorcenal', s, s.add(const Duration(days: 13)));
    }
    if (ctype == 'mensual') {
      final cday = cutoffDay.clamp(1, 28);
      if (cday == 1) {
        return PayCycle('mensual', DateTime(target.year, target.month, 1),
            DateTime(target.year, target.month + 1, 0));
      }
      if (target.day >= cday) {
        final s = DateTime(target.year, target.month, cday);
        final next = DateTime(target.year, target.month + 1, cday);
        return PayCycle('mensual', s, next.subtract(const Duration(days: 1)));
      } else {
        final s = DateTime(target.year, target.month - 1, cday);
        final next = DateTime(target.year, target.month, cday);
        return PayCycle('mensual', s, next.subtract(const Duration(days: 1)));
      }
    }
    final split = (cutoffDay >= 10 && cutoffDay <= 20) ? cutoffDay : 15;
    final a = DateTime(anchor.year, anchor.month, anchor.day);
    if (!target.isBefore(a)) {
      final daysFromAnchor = target.difference(a).inDays;
      final aLastDay = DateTime(a.year, a.month + 1, 0).day;
      final isCustomAnchor = a.day != 1 && a.day != (split + 1);
      if (isCustomAnchor && daysFromAnchor <= 17) {
        late DateTime customEnd;
        if (a.day <= split && a.day >= split - 4) {
          customEnd = DateTime(a.year, a.month + 1, 0);
        } else if (a.day >= aLastDay - 4) {
          final nextMonthLast = DateTime(a.year, a.month + 2, 0).day;
          customEnd = DateTime(a.year, a.month + 1, split.clamp(1, nextMonthLast));
        } else {
          customEnd = a.add(const Duration(days: 14));
        }
        if (!target.isAfter(customEnd)) {
          return PayCycle('quincenal', a, customEnd);
        }
      }
    }
    if (target.day <= split) {
      return PayCycle('quincenal', DateTime(target.year, target.month, 1), DateTime(target.year, target.month, split));
    }
    return PayCycle('quincenal', DateTime(target.year, target.month, split + 1), DateTime(target.year, target.month + 1, 0));
  }

  static String _fmtYmd(DateTime d) =>
      '${d.year}-${d.month.toString().padLeft(2, "0")}-${d.day.toString().padLeft(2, "0")}';
  static String _fmtDmy(DateTime d) =>
      '${d.day.toString().padLeft(2, "0")}/${d.month.toString().padLeft(2, "0")}/${d.year}';
}
