package com.example.planer.data;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.planer.backup.BackupException;
import com.example.planer.backup.DatabaseSnapshot;
import com.example.planer.security.DatabaseKeyStore;

import net.zetetic.database.sqlcipher.SupportOpenHelperFactory;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;

@Database(
        entities = {
                Category.class,
                Task.class,
                ScheduleEntry.class,
                ScheduleException.class,
                Idea.class,
                PlannerPage.class,
                ScheduleTemplate.class
        },
        version = 6,
        exportSchema = false
)
public abstract class AppDatabase extends RoomDatabase {
    public static final int VERSION = 6;
    private static final String DB_NAME = "planner.db";
    private static final String PLAINTEXT_BACKUP_SUFFIX = ".plaintext";
    private static final byte[] SQLITE_HEADER = "SQLite format 3\u0000".getBytes(StandardCharsets.US_ASCII);
    private static volatile AppDatabase instance;

    public abstract PlannerDao plannerDao();

    /**
     * Версия 2 добавляет закрепление идей, чек-лист идей и связь задачи с событием
     * расписания. Старые заметки расписания переносятся в задачи на ближайшую
     * дату события, иначе они продолжали бы повторяться каждую неделю.
     */
    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE ideas ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE ideas ADD COLUMN checklistJson TEXT");
            db.execSQL("ALTER TABLE tasks ADD COLUMN scheduleEntryId INTEGER");
            db.execSQL("ALTER TABLE tasks ADD COLUMN scheduleDate TEXT");
            migrateScheduleNotes(db);
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE schedule_entries ADD COLUMN repeatWeeks INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE schedule_entries ADD COLUMN anchorDate TEXT");
        }
    };

    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0");
        }
    };

    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE pages ADD COLUMN position INTEGER NOT NULL DEFAULT 0");
            Cursor pages = db.query("SELECT id FROM pages ORDER BY updatedAt DESC, id DESC");
            try {
                int position = 0;
                while (pages.moveToNext()) {
                    db.execSQL("UPDATE pages SET position = ? WHERE id = ?",
                            new Object[]{position++, pages.getLong(0)});
                }
            } finally {
                pages.close();
            }
        }
    };

    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE ideas ADD COLUMN status INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE ideas ADD COLUMN position INTEGER NOT NULL DEFAULT 0");
            Cursor ideas = db.query("SELECT id FROM ideas "
                    + "ORDER BY pinned DESC, important DESC, updatedAt DESC, id DESC");
            try {
                int position = 0;
                while (ideas.moveToNext()) {
                    db.execSQL("UPDATE ideas SET position = ? WHERE id = ?",
                            new Object[]{position++, ideas.getLong(0)});
                }
            } finally {
                ideas.close();
            }

            db.execSQL("CREATE TABLE IF NOT EXISTS `schedule_templates` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`name` TEXT NOT NULL, "
                    + "`enabled` INTEGER NOT NULL, "
                    + "`position` INTEGER NOT NULL, "
                    + "`createdAt` INTEGER NOT NULL, "
                    + "`updatedAt` INTEGER NOT NULL)");
            long now = System.currentTimeMillis();
            db.execSQL("INSERT INTO schedule_templates (name, enabled, position, createdAt, updatedAt) "
                    + "VALUES ('Основное', 1, 0, ?, ?)", new Object[]{now, now});
            long templateId = 1;
            Cursor templates = db.query("SELECT id FROM schedule_templates ORDER BY position, id LIMIT 1");
            try {
                if (templates.moveToFirst()) templateId = templates.getLong(0);
            } finally {
                templates.close();
            }
            db.execSQL("ALTER TABLE schedule_entries ADD COLUMN templateId INTEGER");
            db.execSQL("UPDATE schedule_entries SET templateId = ? WHERE templateId IS NULL",
                    new Object[]{templateId});
        }
    };

    private static final Migration[] MIGRATIONS = {
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6
    };

    private static void migrateScheduleNotes(SupportSQLiteDatabase db) {
        long now = System.currentTimeMillis();
        LocalDate today = LocalDate.now();
        Cursor entries = db.query("SELECT id, note, dayOfWeek, startTime FROM schedule_entries "
                + "WHERE note IS NOT NULL AND TRIM(note) != ''");
        try {
            while (entries.moveToNext()) {
                long entryId = entries.getLong(0);
                String note = entries.getString(1) == null ? "" : entries.getString(1).trim();
                int dayOfWeek = entries.getInt(2);
                String startTime = entries.isNull(3) ? null : entries.getString(3);
                LocalDate date = nextDateForDay(today, dayOfWeek);
                insertScheduledTask(db, entryId, date.toString(), note, startTime, now);
                db.execSQL("UPDATE schedule_entries SET note = '' WHERE id = ?",
                        new Object[]{entryId});
            }
        } finally {
            entries.close();
        }

        Cursor exceptions = db.query("SELECT e.id, e.entryId, e.date, e.canceled, e.note, e.startTime, "
                + "s.startTime FROM schedule_exceptions e LEFT JOIN schedule_entries s "
                + "ON s.id = e.entryId WHERE e.note IS NOT NULL AND TRIM(e.note) != ''");
        try {
            while (exceptions.moveToNext()) {
                long exceptionId = exceptions.getLong(0);
                long entryId = exceptions.getLong(1);
                String date = exceptions.getString(2);
                boolean canceled = exceptions.getInt(3) != 0;
                String note = exceptions.getString(4) == null ? "" : exceptions.getString(4).trim();
                String exceptionTime = exceptions.isNull(5) ? null : exceptions.getString(5);
                String entryTime = exceptions.isNull(6) ? null : exceptions.getString(6);
                if (!canceled && !note.isEmpty() && date != null && !date.isEmpty()) {
                    String dueTime = exceptionTime != null ? exceptionTime : entryTime;
                    insertScheduledTask(db, entryId, date, note, dueTime, now);
                }
                db.execSQL("UPDATE schedule_exceptions SET note = '' WHERE id = ?",
                        new Object[]{exceptionId});
            }
        } finally {
            exceptions.close();
        }
    }

    private static LocalDate nextDateForDay(LocalDate from, int dayOfWeek) {
        int target = dayOfWeek;
        if (target < 1 || target > 7) target = 1;
        int diff = (target - from.getDayOfWeek().getValue() + 7) % 7;
        return from.plusDays(diff);
    }

    private static void insertScheduledTask(SupportSQLiteDatabase db, long entryId, String date,
                                            String title, String time, long now) {
        Cursor same = db.query("SELECT id, title, note FROM tasks WHERE scheduleEntryId = ? "
                        + "AND scheduleDate = ? LIMIT 1",
                new Object[]{entryId, date});
        long existingId = -1;
        String existingTitle = "";
        String existingNote = "";
        try {
            if (same.moveToFirst()) {
                existingId = same.getLong(0);
                existingTitle = same.getString(1) == null ? "" : same.getString(1);
                existingNote = same.getString(2) == null ? "" : same.getString(2);
            }
        } finally {
            same.close();
        }
        if (existingId != -1) {
            if (existingTitle.equals(title) || existingNote.contains(title)) return;
            String merged = existingNote.trim().isEmpty() ? title : existingNote.trim() + "\n" + title;
            db.execSQL("UPDATE tasks SET note = ? WHERE id = ?", new Object[]{merged, existingId});
            return;
        }
        db.execSQL("INSERT INTO tasks (parentId, title, note, categoryId, dueDate, dueTime, status, "
                        + "completedAt, createdAt, updatedAt, sortOrder, scheduleEntryId, scheduleDate) "
                        + "VALUES (NULL, ?, '', NULL, ?, ?, 0, NULL, ?, ?, 0, ?, ?)",
                new Object[]{title, date, time, now, now, entryId, date});
    }

    public static AppDatabase get(Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    Context app = context.getApplicationContext();
                    System.loadLibrary("sqlcipher");
                    File dbFile = app.getDatabasePath(DB_NAME);
                    byte[] key;
                    try {
                        key = DatabaseKeyStore.getOrCreateKey(app);
                    } catch (Exception e) {
                        throw new IllegalStateException("Не удалось получить ключ базы", e);
                    }
                    try {
                        migratePlaintextIfNeeded(app, dbFile, key);
                    } catch (Exception e) {
                        throw new IllegalStateException("Не удалось зашифровать базу", e);
                    }
                    instance = buildEncrypted(app, dbFile, key);
                }
            }
        }
        return instance;
    }

    private static AppDatabase buildEncrypted(Context app, File dbFile, byte[] key) {
        return Room.databaseBuilder(app, AppDatabase.class, dbFile.getAbsolutePath())
                .openHelperFactory(new SupportOpenHelperFactory(key))
                .addMigrations(MIGRATIONS)
                .build();
    }

    private static void migratePlaintextIfNeeded(Context app, File dbFile, byte[] key) throws Exception {
        File backup = new File(dbFile.getParentFile(), dbFile.getName() + PLAINTEXT_BACKUP_SUFFIX);
        if (backup.exists()) {
            // Предыдущая попытка не доехала до конца: возвращаем старое содержимое.
            deleteWithSidecars(dbFile);
            moveWithSidecars(backup, dbFile);
        }
        if (!dbFile.exists() || !isPlaintext(dbFile)) return;

        JSONObject snapshot = null;
        try {
            AppDatabase legacy = Room.databaseBuilder(app, AppDatabase.class, dbFile.getAbsolutePath())
                    .addMigrations(MIGRATIONS)
                    .build();
            try {
                SupportSQLiteDatabase legacyDb = legacy.getOpenHelper().getWritableDatabase();
                legacyDb.beginTransaction();
                try {
                    snapshot = DatabaseSnapshot.dump(legacyDb);
                    legacyDb.setTransactionSuccessful();
                } finally {
                    legacyDb.endTransaction();
                }
            } finally {
                legacy.close();
            }
        } catch (Exception e) {
            throw new BackupException("Не удалось прочитать старую базу", e);
        }

        deleteWithSidecars(backup);
        moveWithSidecars(dbFile, backup);
        AppDatabase encrypted = buildEncrypted(app, dbFile, key);
        try {
            SupportSQLiteDatabase encryptedDb = encrypted.getOpenHelper().getWritableDatabase();
            DatabaseSnapshot.restore(encryptedDb, snapshot);
            encrypted.close();
            deleteWithSidecars(backup);
        } catch (Exception e) {
            try {
                encrypted.close();
            } catch (Exception ignored) {
            }
            deleteWithSidecars(dbFile);
            moveWithSidecars(backup, dbFile);
            throw e;
        }
    }

    private static boolean isPlaintext(File file) {
        if (!file.exists() || file.length() < SQLITE_HEADER.length) return false;
        byte[] header = new byte[SQLITE_HEADER.length];
        try (InputStream in = new FileInputStream(file)) {
            if (in.read(header) != header.length) return false;
        } catch (IOException e) {
            return false;
        }
        return Arrays.equals(header, SQLITE_HEADER);
    }

    private static void moveWithSidecars(File from, File to) throws IOException {
        moveIfExists(from, to);
        moveIfExists(new File(from.getPath() + "-wal"), new File(to.getPath() + "-wal"));
        moveIfExists(new File(from.getPath() + "-shm"), new File(to.getPath() + "-shm"));
        moveIfExists(new File(from.getPath() + "-journal"), new File(to.getPath() + "-journal"));
    }

    private static void moveIfExists(File from, File to) throws IOException {
        if (!from.exists()) return;
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void deleteWithSidecars(File file) {
        deleteIfExists(file);
        deleteIfExists(new File(file.getPath() + "-wal"));
        deleteIfExists(new File(file.getPath() + "-shm"));
        deleteIfExists(new File(file.getPath() + "-journal"));
    }

    private static void deleteIfExists(File file) {
        if (file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
