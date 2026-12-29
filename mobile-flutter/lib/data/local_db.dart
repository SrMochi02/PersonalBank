import 'package:path/path.dart' as p;
import 'package:sqflite/sqflite.dart';

/// Base SQLite local en Android (esquema 1:1 con desktop-java/Database.java) con aislamiento por perfil.
class LocalDatabase {
  static Database? _instance;
  static String _activeDbFile = 'bovedalocal_android.db';

  static String get activeDbFile => _activeDbFile;

  /// Cambia a la base de datos SQLite de otro perfil, cerrando limpiamente la conexión anterior.
  static Future<void> useDatabaseFile(String dbFileName) async {
    final next = dbFileName.trim().isEmpty ? 'bovedalocal_android.db' : dbFileName.trim();
    if (_activeDbFile == next && _instance != null) return;
    if (_instance != null) {
      await _instance!.close();
      _instance = null;
    }
    _activeDbFile = next;
  }

  /// Elimina físicamente la base de datos de un perfil secundario borrado.
  static Future<void> deleteDatabaseFile(String dbFileName) async {
    if (dbFileName == _activeDbFile && _instance != null) {
      await _instance!.close();
      _instance = null;
    }
    final dir = await getDatabasesPath();
    final path = p.join(dir, dbFileName);
    await deleteDatabase(path);
  }

  static Future<Database> get instance async {
    if (_instance != null) return _instance!;
    final dir = await getDatabasesPath();
    final path = p.join(dir, _activeDbFile);
    _instance = await openDatabase(
      path,
      version: 6,
      onConfigure: (db) async {
        await db.execute('PRAGMA foreign_keys = ON;');
      },
      onUpgrade: (db, oldVersion, newVersion) async {
        if (oldVersion < 2) {
          try {
            await db.execute('ALTER TABLE profile ADD COLUMN monthly_salary_cents INTEGER NOT NULL DEFAULT 0');
          } catch (_) {}
          try {
            await db.execute('ALTER TABLE profile ADD COLUMN first_half_salary_cents INTEGER NOT NULL DEFAULT 0');
          } catch (_) {}
        }
        if (oldVersion < 3) {
          await _createVaultTables(db);
        }
        if (oldVersion < 4) {
          await _createVaultGoalSchema(db);
        }
        if (oldVersion < 5) {
          for (final sql in [
            "ALTER TABLE profile ADD COLUMN full_name TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE profile ADD COLUMN birth_date TEXT NOT NULL DEFAULT ''",
            'ALTER TABLE profile ADD COLUMN age INTEGER NOT NULL DEFAULT 0',
          ]) {
            try {
              await db.execute(sql);
            } catch (_) {}
          }
        }
        if (oldVersion < 6) {
          await _createQuickExpensesTable(db);
        }
      },
      onCreate: (db, version) async {
        await db.execute('''
          CREATE TABLE profile (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            currency TEXT NOT NULL DEFAULT 'USD',
            cycle_type TEXT NOT NULL DEFAULT 'quincenal',
            cutoff_day INTEGER NOT NULL DEFAULT 15,
            anchor_date TEXT NOT NULL,
            onboarding_completed INTEGER NOT NULL DEFAULT 0,
            monthly_salary_cents INTEGER NOT NULL DEFAULT 0,
            first_half_salary_cents INTEGER NOT NULL DEFAULT 0,
            full_name TEXT NOT NULL DEFAULT '',
            birth_date TEXT NOT NULL DEFAULT '',
            age INTEGER NOT NULL DEFAULT 0,
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE accounts (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            account_type TEXT NOT NULL,
            opening_balance_cents INTEGER NOT NULL DEFAULT 0,
            credit_limit_cents INTEGER NOT NULL DEFAULT 0,
            is_default INTEGER NOT NULL DEFAULT 0,
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE salary_history (
            id TEXT PRIMARY KEY,
            amount_cents INTEGER NOT NULL,
            effective_from TEXT NOT NULL,
            note TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE transactions (
            id TEXT PRIMARY KEY,
            tx_type TEXT NOT NULL,
            account_id TEXT NOT NULL,
            target_account_id TEXT,
            total_cents INTEGER NOT NULL,
            category TEXT NOT NULL DEFAULT 'Otros',
            subcategory TEXT NOT NULL DEFAULT '',
            description TEXT NOT NULL DEFAULT '',
            occurred_at TEXT NOT NULL,
            is_ant_expense INTEGER NOT NULL DEFAULT 0,
            audit_note TEXT NOT NULL DEFAULT '',
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE transaction_items (
            id TEXT PRIMARY KEY,
            transaction_id TEXT NOT NULL,
            product_name TEXT NOT NULL,
            quantity REAL NOT NULL DEFAULT 1,
            unit_price_cents INTEGER NOT NULL,
            subtotal_cents INTEGER NOT NULL,
            category TEXT NOT NULL DEFAULT 'Otros',
            subcategory TEXT NOT NULL DEFAULT '',
            is_ant_expense INTEGER NOT NULL DEFAULT 0,
            store_name TEXT NOT NULL DEFAULT '',
            product_id TEXT,
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE category_budgets (
            id TEXT PRIMARY KEY,
            category TEXT NOT NULL,
            limit_cents INTEGER NOT NULL,
            period_type TEXT NOT NULL DEFAULT 'monthly',
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE products (
            id TEXT PRIMARY KEY,
            name TEXT NOT NULL,
            normalized_name TEXT NOT NULL,
            price_cents INTEGER NOT NULL,
            description TEXT NOT NULL DEFAULT '',
            store_name TEXT NOT NULL DEFAULT 'Otro',
            unit_label TEXT NOT NULL DEFAULT 'unidad',
            captured_at TEXT NOT NULL,
            source TEXT NOT NULL DEFAULT 'manual',
            created_at TEXT NOT NULL,
            updated_hlc TEXT NOT NULL,
            device_id TEXT NOT NULL,
            deleted_at TEXT
          )
        ''');
        await db.execute('''
          CREATE TABLE outbox (
            key TEXT PRIMARY KEY,
            table_name TEXT NOT NULL,
            record_id TEXT NOT NULL,
            updated_hlc TEXT NOT NULL
          )
        ''');
        await _createVaultTables(db);
        await _createQuickExpensesTable(db);
      },
    );
    return _instance!;
  }

  static Future<void> _createQuickExpensesTable(Database db) async {
    await db.execute('''
      CREATE TABLE IF NOT EXISTS quick_expenses (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        amount_cents INTEGER NOT NULL,
        category TEXT NOT NULL DEFAULT 'Otros',
        account_id TEXT NOT NULL,
        is_ant_expense INTEGER NOT NULL DEFAULT 0,
        frequency TEXT NOT NULL DEFAULT 'monthly',
        created_at TEXT NOT NULL,
        updated_hlc TEXT NOT NULL,
        device_id TEXT NOT NULL,
        deleted_at TEXT
      )
    ''');
  }

  static Future<void> _createVaultTables(Database db) async {
    await db.execute('''
      CREATE TABLE IF NOT EXISTS savings_pots (
        id TEXT PRIMARY KEY,
        name TEXT NOT NULL,
        location_note TEXT NOT NULL DEFAULT '',
        opening_balance_cents INTEGER NOT NULL DEFAULT 0,
        target_cents INTEGER NOT NULL DEFAULT 0,
        created_at TEXT NOT NULL,
        updated_hlc TEXT NOT NULL,
        device_id TEXT NOT NULL,
        deleted_at TEXT
      )
    ''');
    await db.execute('''
      CREATE TABLE IF NOT EXISTS savings_movements (
        id TEXT PRIMARY KEY,
        pot_id TEXT NOT NULL,
        goal_id TEXT,
        move_type TEXT NOT NULL,
        amount_cents INTEGER NOT NULL,
        note TEXT NOT NULL DEFAULT '',
        source_account_id TEXT,
        occurred_at TEXT NOT NULL,
        created_at TEXT NOT NULL,
        updated_hlc TEXT NOT NULL,
        device_id TEXT NOT NULL,
        deleted_at TEXT
      )
    ''');
    await _createVaultGoalSchema(db);
  }

  static Future<void> _createVaultGoalSchema(Database db) async {
    await db.execute('''
      CREATE TABLE IF NOT EXISTS savings_goals (
        id TEXT PRIMARY KEY,
        pot_id TEXT NOT NULL,
        name TEXT NOT NULL,
        target_cents INTEGER NOT NULL DEFAULT 0,
        allocated_cents INTEGER NOT NULL DEFAULT 0,
        note TEXT NOT NULL DEFAULT '',
        created_at TEXT NOT NULL,
        updated_hlc TEXT NOT NULL,
        device_id TEXT NOT NULL,
        deleted_at TEXT
      )
    ''');
    try {
      await db.execute('ALTER TABLE savings_movements ADD COLUMN goal_id TEXT');
    } catch (_) {}
  }
}
