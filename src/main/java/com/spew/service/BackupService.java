package com.spew.service;

import com.spew.db.Database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class BackupService {

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private final Database db;

    public BackupService(Database db) {
        this.db = db;
    }

    public Path getBackupDir() {
        return db.getDataDir().resolve("backups");
    }

    /**
     * Creates a consistent, self-contained SQLite backup using VACUUM INTO.
     * Called automatically on every application close.
     */
    public Path createBackup() throws SQLException, IOException {
        Path backupDir = getBackupDir();
        Files.createDirectories(backupDir);
        Path target = backupDir.resolve("spew-" + LocalDateTime.now().format(TS_FMT) + ".db");
        String escaped = target.toAbsolutePath().toString().replace("'", "''");
        try (Connection conn = db.getConnection(); Statement st = conn.createStatement()) {
            st.execute("VACUUM INTO '" + escaped + "'");
        }
        return target;
    }

    /**
     * Copies a fresh backup to a user-selected directory (e.g. USB pen drive or Google Drive folder).
     */
    public Path copyBackupToFolder(Path destinationFolder) throws SQLException, IOException {
        Path internalBackup = createBackup();
        Files.createDirectories(destinationFolder);
        Path dest = destinationFolder.resolve(internalBackup.getFileName());
        Files.copy(internalBackup, dest, StandardCopyOption.REPLACE_EXISTING);
        return dest;
    }
}
