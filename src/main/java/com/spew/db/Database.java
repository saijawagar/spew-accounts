package com.spew.db;

import com.spew.model.AccountType;
import com.spew.model.CostKind;
import com.spew.model.Workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Manages the single-file SQLite database connection, schema, and seed data.
 * Portable across Fedora and other Linux systems via XDG data dir or explicit data dir.
 */
public class Database {

    private final Path dataDir;
    private final Path dbPath;
    private final String jdbcUrl;

    public Database() {
        this(resolveDefaultDataDir());
    }

    public Database(Path dataDir) {
        this.dataDir = dataDir;
        try {
            Files.createDirectories(dataDir);
        } catch (IOException e) {
            throw new RuntimeException("Could not create data directory: " + dataDir, e);
        }
        this.dbPath = dataDir.resolve("spew.db");
        this.jdbcUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
    }

    public static Path resolveDefaultDataDir() {
        String envDir = System.getenv("SPEW_DATA_DIR");
        if (envDir != null && !envDir.isBlank()) {
            return Paths.get(envDir.trim());
        }
        // Portable mode: if ./data/spew.db exists alongside the app, use it
        Path localPortable = Paths.get("data");
        if (Files.exists(localPortable.resolve("spew.db"))) {
            return localPortable.toAbsolutePath();
        }
        String xdgData = System.getenv("XDG_DATA_HOME");
        if (xdgData != null && !xdgData.isBlank()) {
            return Paths.get(xdgData, "spew-accounts");
        }
        return Paths.get(System.getProperty("user.home"), ".local", "share", "spew-accounts");
    }

    public Path getDataDir() {
        return dataDir;
    }

    public Path getDbPath() {
        return dbPath;
    }

    public Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON;");
            st.execute("PRAGMA busy_timeout = 5000;");
        }
        return conn;
    }

    public void initialize() throws SQLException {
        try (Connection conn = getConnection(); Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode = WAL;");

            st.execute("""
                CREATE TABLE IF NOT EXISTS app_setting (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS account (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    workspace TEXT NOT NULL,
                    type TEXT NOT NULL,
                    name TEXT NOT NULL,
                    opening_balance_paise INTEGER NOT NULL DEFAULT 0,
                    UNIQUE(workspace, type)
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS party (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    type TEXT NOT NULL DEFAULT 'Customer',
                    phone TEXT DEFAULT ''
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS category (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL COLLATE NOCASE,
                    workspace TEXT NOT NULL,
                    cost_kind TEXT,
                    general_expense INTEGER NOT NULL DEFAULT 0,
                    UNIQUE(name, workspace)
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS job (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    party_id INTEGER NOT NULL REFERENCES party(id),
                    title TEXT NOT NULL,
                    size TEXT DEFAULT '',
                    quoted_amount_paise INTEGER NOT NULL DEFAULT 0,
                    estimated_days INTEGER NOT NULL DEFAULT 0,
                    estimated_labour_cost_paise INTEGER NOT NULL DEFAULT 0,
                    estimated_material_cost_paise INTEGER NOT NULL DEFAULT 0,
                    status TEXT NOT NULL DEFAULT 'QUOTED',
                    start_date TEXT,
                    completed_date TEXT,
                    notes TEXT DEFAULT ''
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS job_change (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    job_id INTEGER NOT NULL REFERENCES job(id) ON DELETE CASCADE,
                    date TEXT NOT NULL,
                    amount_delta_paise INTEGER NOT NULL,
                    note TEXT DEFAULT ''
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS entry (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    date TEXT NOT NULL,
                    workspace TEXT NOT NULL,
                    party_id INTEGER REFERENCES party(id),
                    category_id INTEGER REFERENCES category(id),
                    category_name TEXT NOT NULL,
                    cost_kind TEXT,
                    job_id INTEGER REFERENCES job(id) ON DELETE SET NULL,
                    account_id INTEGER NOT NULL REFERENCES account(id),
                    paid_from TEXT NOT NULL,
                    direction TEXT NOT NULL,
                    amount_paise INTEGER NOT NULL,
                    reason TEXT DEFAULT '',
                    workers_count INTEGER,
                    faulty_or_replaced INTEGER NOT NULL DEFAULT 0,
                    taken_for_home INTEGER NOT NULL DEFAULT 0,
                    general_expense INTEGER NOT NULL DEFAULT 0
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS small_work (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    date TEXT NOT NULL,
                    description TEXT NOT NULL,
                    amount_received_paise INTEGER NOT NULL,
                    product_cost_paise INTEGER NOT NULL DEFAULT 0,
                    customer_name TEXT DEFAULT '',
                    account_id INTEGER NOT NULL REFERENCES account(id)
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS cash_count (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    date TEXT NOT NULL,
                    account_id INTEGER NOT NULL REFERENCES account(id),
                    expected_amount_paise INTEGER NOT NULL,
                    counted_amount_paise INTEGER NOT NULL,
                    note TEXT DEFAULT ''
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS balance_correction (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    date_time TEXT NOT NULL,
                    account_id INTEGER NOT NULL REFERENCES account(id),
                    old_amount_paise INTEGER NOT NULL,
                    new_amount_paise INTEGER NOT NULL,
                    note TEXT DEFAULT ''
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS bill (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    number TEXT NOT NULL,
                    date TEXT NOT NULL,
                    party_id INTEGER REFERENCES party(id),
                    job_id INTEGER REFERENCES job(id),
                    kind TEXT NOT NULL DEFAULT 'BILL'
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS bill_item (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    bill_id INTEGER NOT NULL REFERENCES bill(id) ON DELETE CASCADE,
                    description TEXT NOT NULL,
                    quantity INTEGER NOT NULL DEFAULT 1,
                    rate_paise INTEGER NOT NULL DEFAULT 0
                );
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS shop_ledger (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    date TEXT NOT NULL,
                    party_id INTEGER NOT NULL REFERENCES party(id),
                    tx_type TEXT NOT NULL,
                    amount_paise INTEGER NOT NULL,
                    paid_from TEXT,
                    account_id INTEGER REFERENCES account(id),
                    entry_id INTEGER REFERENCES entry(id) ON DELETE SET NULL,
                    job_id INTEGER REFERENCES job(id) ON DELETE SET NULL,
                    note TEXT DEFAULT ''
                );
            """);

            st.execute("CREATE INDEX IF NOT EXISTS idx_entry_ws_date ON entry(workspace, date);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_entry_job ON entry(job_id);");
            st.execute("CREATE INDEX IF NOT EXISTS idx_entry_party ON entry(party_id);");

            // Safe migration for existing databases created before estimated_labour_cost_paise
            try {
                st.execute("ALTER TABLE job ADD COLUMN estimated_labour_cost_paise INTEGER NOT NULL DEFAULT 0;");
            } catch (SQLException ignored) {
                // Column already exists
            }

            seedDefaults(conn);
        }
    }

    private void seedDefaults(Connection conn) throws SQLException {
        // Seed 4 accounts: Office Cash, Office Bank, Family Cash, Family Bank
        seedAccount(conn, Workspace.OFFICE, AccountType.CASH, "Office Cash");
        seedAccount(conn, Workspace.OFFICE, AccountType.BANK, "Office Bank");
        seedAccount(conn, Workspace.FAMILY, AccountType.CASH, "Family Cash");
        seedAccount(conn, Workspace.FAMILY, AccountType.BANK, "Family Bank");

        // Seed Office job cost categories
        seedCategory(conn, "Raw material", Workspace.OFFICE, CostKind.RAW_MATERIAL, false);
        seedCategory(conn, "Labour", Workspace.OFFICE, CostKind.LABOUR, false);
        seedCategory(conn, "Machine rent", Workspace.OFFICE, CostKind.MACHINE_RENT, false);
        seedCategory(conn, "Transportation", Workspace.OFFICE, CostKind.TRANSPORTATION, false);
        seedCategory(conn, "Miscellaneous", Workspace.OFFICE, CostKind.MISCELLANEOUS, false);

        // Seed Office General Expenses
        seedCategory(conn, "Fuel", Workspace.OFFICE, null, true);
        seedCategory(conn, "Machine service & repair", Workspace.OFFICE, null, true);
        seedCategory(conn, "Shop rent", Workspace.OFFICE, null, true);
        seedCategory(conn, "Electricity", Workspace.OFFICE, null, true);
        seedCategory(conn, "Switches, lights & fittings", Workspace.OFFICE, null, true);
        seedCategory(conn, "Shop labour", Workspace.OFFICE, null, true);
        seedCategory(conn, "Shop tea & snacks", Workspace.OFFICE, null, true);
        seedCategory(conn, "Stationery", Workspace.OFFICE, null, true);

        // Seed Office income / transfer categories
        seedCategory(conn, "Customer payment", Workspace.OFFICE, null, false);
        seedCategory(conn, "Job advance", Workspace.OFFICE, null, false);
        seedCategory(conn, "Taken for home", Workspace.OFFICE, null, false);

        // Seed Family categories
        seedCategory(conn, "Fuel (Personal)", Workspace.FAMILY, null, false);
        seedCategory(conn, "Household", Workspace.FAMILY, null, false);
        seedCategory(conn, "Groceries", Workspace.FAMILY, null, false);
        seedCategory(conn, "Temple", Workspace.FAMILY, null, false);
        seedCategory(conn, "Medical", Workspace.FAMILY, null, false);
        seedCategory(conn, "House shifting", Workspace.FAMILY, null, false);
        seedCategory(conn, "Taken from shop", Workspace.FAMILY, null, false);
        seedCategory(conn, "Personal account", Workspace.FAMILY, null, false);
    }

    private void seedAccount(Connection conn, Workspace ws, AccountType type, String name) throws SQLException {
        String sql = "INSERT OR IGNORE INTO account (workspace, type, name, opening_balance_paise) VALUES (?, ?, ?, 0)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ws.name());
            ps.setString(2, type.name());
            ps.setString(3, name);
            ps.executeUpdate();
        }
    }

    private void seedCategory(Connection conn, String name, Workspace ws, CostKind costKind, boolean generalExpense) throws SQLException {
        String sql = "INSERT OR IGNORE INTO category (name, workspace, cost_kind, general_expense) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, ws.name());
            ps.setString(3, costKind == null ? null : costKind.name());
            ps.setInt(4, generalExpense ? 1 : 0);
            ps.executeUpdate();
        }
    }

    public boolean isFirstStart() throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT value FROM app_setting WHERE key = 'initialized'")) {
            try (ResultSet rs = ps.executeQuery()) {
                return !rs.next();
            }
        }
    }

    public void markInitialized() throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT OR REPLACE INTO app_setting (key, value) VALUES ('initialized', '1')")) {
            ps.executeUpdate();
        }
    }
}
