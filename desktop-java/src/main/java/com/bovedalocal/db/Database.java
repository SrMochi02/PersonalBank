package com.bovedalocal.db;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Capa de persistencia SQLite JDBC (modo WAL, integridad referencial estricta).
 * Esquema 100% idéntico al cliente móvil Flutter (sqflite) para sincronización LAN sin fricción.
 */
public final class Database {
    public static final List<String> SYNC_TABLES = List.of(
            "profile",
            "accounts",
            "salary_history",
            "transactions",
            "transaction_items",
            "category_budgets",
            "products",
            "savings_pots",
            "savings_goals",
            "savings_movements",
            "quick_expenses"
    );

    private static final String[] SCHEMA_STATEMENTS = {
            """
            CREATE TABLE IF NOT EXISTS profile (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                currency TEXT NOT NULL DEFAULT 'USD' CHECK (length(currency) = 3),
                cycle_type TEXT NOT NULL DEFAULT 'quincenal' CHECK (cycle_type IN ('quincenal', 'catorcenal', 'mensual')),
                cutoff_day INTEGER NOT NULL DEFAULT 15 CHECK (cutoff_day BETWEEN 1 AND 31),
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
            """,
            """
            CREATE TABLE IF NOT EXISTS accounts (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                account_type TEXT NOT NULL CHECK (account_type IN ('cash', 'debit', 'credit', 'savings')),
                opening_balance_cents INTEGER NOT NULL DEFAULT 0,
                credit_limit_cents INTEGER NOT NULL DEFAULT 0,
                is_default INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS salary_history (
                id TEXT PRIMARY KEY,
                amount_cents INTEGER NOT NULL CHECK (amount_cents >= 0),
                effective_from TEXT NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS transactions (
                id TEXT PRIMARY KEY,
                tx_type TEXT NOT NULL CHECK (tx_type IN ('expense', 'income', 'bonus', 'transfer')),
                account_id TEXT NOT NULL,
                target_account_id TEXT,
                total_cents INTEGER NOT NULL CHECK (total_cents > 0),
                category TEXT NOT NULL DEFAULT 'Otros',
                subcategory TEXT NOT NULL DEFAULT '',
                description TEXT NOT NULL DEFAULT '',
                occurred_at TEXT NOT NULL,
                is_ant_expense INTEGER NOT NULL DEFAULT 0 CHECK (is_ant_expense IN (0, 1)),
                audit_note TEXT NOT NULL DEFAULT '',
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT,
                FOREIGN KEY (account_id) REFERENCES accounts(id),
                FOREIGN KEY (target_account_id) REFERENCES accounts(id)
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS transaction_items (
                id TEXT PRIMARY KEY,
                transaction_id TEXT NOT NULL,
                product_name TEXT NOT NULL,
                quantity REAL NOT NULL DEFAULT 1 CHECK (quantity > 0),
                unit_price_cents INTEGER NOT NULL CHECK (unit_price_cents >= 0),
                subtotal_cents INTEGER NOT NULL CHECK (subtotal_cents >= 0),
                category TEXT NOT NULL DEFAULT 'Otros',
                subcategory TEXT NOT NULL DEFAULT '',
                is_ant_expense INTEGER NOT NULL DEFAULT 0 CHECK (is_ant_expense IN (0, 1)),
                store_name TEXT NOT NULL DEFAULT '',
                product_id TEXT,
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT,
                FOREIGN KEY (transaction_id) REFERENCES transactions(id) ON DELETE CASCADE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS category_budgets (
                id TEXT PRIMARY KEY,
                category TEXT NOT NULL,
                limit_cents INTEGER NOT NULL CHECK (limit_cents >= 0),
                period_type TEXT NOT NULL DEFAULT 'cycle' CHECK (period_type IN ('cycle', 'monthly')),
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS products (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                normalized_name TEXT NOT NULL,
                price_cents INTEGER NOT NULL CHECK (price_cents >= 0),
                description TEXT NOT NULL DEFAULT '',
                store_name TEXT NOT NULL DEFAULT 'Otro',
                unit_label TEXT NOT NULL DEFAULT 'unidad',
                captured_at TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'manual' CHECK (source IN ('manual', 'csv', 'ledger')),
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS sync_peers (
                peer_device_id TEXT PRIMARY KEY,
                peer_name TEXT NOT NULL DEFAULT '',
                last_sync_at TEXT,
                last_remote_hlc TEXT NOT NULL DEFAULT '',
                last_local_hlc TEXT NOT NULL DEFAULT '',
                sync_count INTEGER NOT NULL DEFAULT 0
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS conflict_log (
                id TEXT PRIMARY KEY,
                table_name TEXT NOT NULL,
                record_id TEXT NOT NULL,
                local_device_id TEXT NOT NULL,
                remote_device_id TEXT NOT NULL,
                local_hlc TEXT NOT NULL,
                remote_hlc TEXT NOT NULL,
                winner TEXT NOT NULL,
                local_payload TEXT NOT NULL,
                remote_payload TEXT NOT NULL,
                resolved INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL
            )
            """,
            """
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
            """,
            """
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
                deleted_at TEXT,
                FOREIGN KEY (pot_id) REFERENCES savings_pots(id) ON DELETE CASCADE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS savings_movements (
                id TEXT PRIMARY KEY,
                pot_id TEXT NOT NULL,
                goal_id TEXT,
                move_type TEXT NOT NULL CHECK (move_type IN ('deposit', 'withdraw')),
                amount_cents INTEGER NOT NULL CHECK (amount_cents > 0),
                note TEXT NOT NULL DEFAULT '',
                source_account_id TEXT,
                occurred_at TEXT NOT NULL,
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT,
                FOREIGN KEY (pot_id) REFERENCES savings_pots(id) ON DELETE CASCADE
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS quick_expenses (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                amount_cents INTEGER NOT NULL CHECK (amount_cents > 0),
                category TEXT NOT NULL DEFAULT 'Otros',
                account_id TEXT NOT NULL,
                is_ant_expense INTEGER NOT NULL DEFAULT 0 CHECK (is_ant_expense IN (0, 1)),
                frequency TEXT NOT NULL DEFAULT 'monthly',
                created_at TEXT NOT NULL,
                updated_hlc TEXT NOT NULL,
                device_id TEXT NOT NULL,
                deleted_at TEXT
            )
            """,
            """
            CREATE TABLE IF NOT EXISTS currency_rates (
                code TEXT PRIMARY KEY,
                rate_from_usd REAL NOT NULL,
                updated_at TEXT NOT NULL
            )
            """,
            "CREATE INDEX IF NOT EXISTS idx_tx_occurred ON transactions(occurred_at)",
            "CREATE INDEX IF NOT EXISTS idx_tx_account ON transactions(account_id)",
            "CREATE INDEX IF NOT EXISTS idx_tx_hlc ON transactions(updated_hlc)",
            "CREATE INDEX IF NOT EXISTS idx_items_tx ON transaction_items(transaction_id)",
            "CREATE INDEX IF NOT EXISTS idx_products_norm ON products(normalized_name)",
            "CREATE INDEX IF NOT EXISTS idx_products_store ON products(store_name)",
            "CREATE INDEX IF NOT EXISTS idx_products_hlc ON products(updated_hlc)"
    };

    private final Path dbPath;
    private final String jdbcUrl;

    public Database(Path dbPath) {
        this.dbPath = dbPath;
        try {
            if (dbPath.getParent() != null) {
                Files.createDirectories(dbPath.getParent());
            }
            Class.forName("org.sqlite.JDBC");
        } catch (Exception e) {
            throw new RuntimeException("No se pudo inicializar el driver SQLite JDBC", e);
        }
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
        initSchema();
    }

    public Path getDbPath() {
        return dbPath;
    }

    public Connection open() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");
            st.execute("PRAGMA busy_timeout = 10000;");
            st.execute("PRAGMA journal_mode = WAL;");
        }
        return conn;
    }

    private void initSchema() {
        try (Connection conn = open(); Statement st = conn.createStatement()) {
            for (String sql : SCHEMA_STATEMENTS) {
                st.execute(sql);
            }
            migrateLegacyCurrencyCheck(conn);
            migrateProfileSalaryColumns(conn);
            migrateProfileExtendedColumns(conn);
            migrateVaultGoalColumn(conn);
        } catch (SQLException e) {
            throw new RuntimeException("Error inicializando esquema SQLite", e);
        }
    }

    private void migrateVaultGoalColumn(Connection conn) throws SQLException {
        boolean hasGoalId = false;
        try (var ps = conn.prepareStatement("PRAGMA table_info(savings_movements)");
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                if ("goal_id".equals(rs.getString("name"))) hasGoalId = true;
            }
        }
        if (!hasGoalId) {
            try (Statement st = conn.createStatement()) {
                st.execute("ALTER TABLE savings_movements ADD COLUMN goal_id TEXT;");
            }
        }
    }

    /** Agrega columnas de salario mensual y 1ra quincena si la base existente no las tiene. */
    private void migrateProfileSalaryColumns(Connection conn) throws SQLException {
        boolean hasMonthly = false;
        boolean hasFirstHalf = false;
        try (var ps = conn.prepareStatement("PRAGMA table_info(profile)");
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                String col = rs.getString("name");
                if ("monthly_salary_cents".equals(col)) hasMonthly = true;
                if ("first_half_salary_cents".equals(col)) hasFirstHalf = true;
            }
        }
        try (Statement st = conn.createStatement()) {
            if (!hasMonthly) st.execute("ALTER TABLE profile ADD COLUMN monthly_salary_cents INTEGER NOT NULL DEFAULT 0;");
            if (!hasFirstHalf) st.execute("ALTER TABLE profile ADD COLUMN first_half_salary_cents INTEGER NOT NULL DEFAULT 0;");
        }
    }

    /** Agrega columnas de identidad personal (nombre completo, fecha nacimiento, edad) si no existen. */
    private void migrateProfileExtendedColumns(Connection conn) throws SQLException {
        boolean hasFullName = false, hasBirthDate = false, hasAge = false;
        try (var ps = conn.prepareStatement("PRAGMA table_info(profile)");
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                String col = rs.getString("name");
                if ("full_name".equals(col)) hasFullName = true;
                if ("birth_date".equals(col)) hasBirthDate = true;
                if ("age".equals(col)) hasAge = true;
            }
        }
        try (Statement st = conn.createStatement()) {
            if (!hasFullName) st.execute("ALTER TABLE profile ADD COLUMN full_name TEXT NOT NULL DEFAULT '';");
            if (!hasBirthDate) st.execute("ALTER TABLE profile ADD COLUMN birth_date TEXT NOT NULL DEFAULT '';");
            if (!hasAge) st.execute("ALTER TABLE profile ADD COLUMN age INTEGER NOT NULL DEFAULT 0;");
        }
    }

    /** Migra bases existentes creadas con CHECK (currency = 'USD') para admitir cualquier moneda ISO 4217. */
    private void migrateLegacyCurrencyCheck(Connection conn) throws SQLException {
        String ddl = null;
        try (var ps = conn.prepareStatement("SELECT sql FROM sqlite_master WHERE type='table' AND name='profile'");
             var rs = ps.executeQuery()) {
            if (rs.next()) ddl = rs.getString("sql");
        }
        if (ddl != null && ddl.contains("currency = 'USD'")) {
            conn.setAutoCommit(false);
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = OFF;");
                st.execute("""
                    CREATE TABLE profile_new (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        currency TEXT NOT NULL DEFAULT 'USD' CHECK (length(currency) = 3),
                        cycle_type TEXT NOT NULL DEFAULT 'quincenal' CHECK (cycle_type IN ('quincenal', 'catorcenal', 'mensual')),
                        cutoff_day INTEGER NOT NULL DEFAULT 15 CHECK (cutoff_day BETWEEN 1 AND 31),
                        anchor_date TEXT NOT NULL,
                        onboarding_completed INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT NOT NULL,
                        updated_hlc TEXT NOT NULL,
                        device_id TEXT NOT NULL,
                        deleted_at TEXT
                    )
                    """);
                st.execute("INSERT INTO profile_new SELECT * FROM profile;");
                st.execute("DROP TABLE profile;");
                st.execute("ALTER TABLE profile_new RENAME TO profile;");
                st.execute("PRAGMA foreign_keys = ON;");
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw ex;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }
}
