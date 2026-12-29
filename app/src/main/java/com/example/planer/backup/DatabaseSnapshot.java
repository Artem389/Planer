package com.example.planer.backup;

import android.database.Cursor;

import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.SupportSQLiteStatement;

import com.example.planer.data.AppDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Переносит таблицы приложения между базами через JSON. Тот же снимок
 * используется для переноса старой незашифрованной базы в SQLCipher и для
 * файла импорта/экспорта.
 */
public final class DatabaseSnapshot {
    private static final int FORMAT_VERSION = 1;
    private static final String[] TABLES = {
            "categories",
            "tasks",
            "schedule_entries",
            "schedule_exceptions",
            "ideas",
            "pages",
            "schedule_templates"
    };

    private DatabaseSnapshot() {
    }

    public static JSONObject dump(SupportSQLiteDatabase db) throws Exception {
        JSONObject root = new JSONObject();
        root.put("format", FORMAT_VERSION);
        root.put("schema", AppDatabase.VERSION);
        root.put("exportedAt", System.currentTimeMillis());
        JSONObject tables = new JSONObject();
        for (String table : TABLES) {
            List<String> columns = columns(db, table);
            JSONArray rows = new JSONArray();
            try (Cursor cursor = db.query("SELECT * FROM \"" + table + "\" ORDER BY rowid")) {
                while (cursor.moveToNext()) {
                    JSONArray row = new JSONArray();
                    for (int i = 0; i < cursor.getColumnCount(); i++) {
                        row.put(readValue(cursor, i));
                    }
                    rows.put(row);
                }
            }
            JSONObject tableObject = new JSONObject();
            tableObject.put("columns", new JSONArray(columns));
            tableObject.put("rows", rows);
            tables.put(table, tableObject);
        }
        root.put("tables", tables);
        return root;
    }

    public static void restore(SupportSQLiteDatabase db, JSONObject root) throws Exception {
        int schema = root == null ? 0 : root.optInt("schema", 0);
        if (root == null
                || root.optInt("format", 0) != FORMAT_VERSION
                || schema < 1
                || schema > AppDatabase.VERSION) {
            throw new BackupException("Файл создан другой версией приложения");
        }
        JSONObject tables = root.optJSONObject("tables");
        if (tables == null) throw new BackupException("Файл повреждён");
        boolean oldSchema = schema < AppDatabase.VERSION;

        for (String table : TABLES) {
            JSONObject tableObject = tables.optJSONObject(table);
            if (tableObject == null) {
                if (oldSchema) continue;
                throw new BackupException("Файл повреждён");
            }
            validateColumns(db, table, tableObject.optJSONArray("columns"), oldSchema);
        }

        db.beginTransaction();
        try {
            for (String table : TABLES) {
                db.execSQL("DELETE FROM \"" + table + "\"");
            }
            for (String table : TABLES) {
                JSONObject tableObject = tables.optJSONObject(table);
                if (tableObject != null) insertRows(db, table, tableObject);
            }
            if (oldSchema) normalizeImportedSchema(db, schema);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Старые резервные копии не содержат новых таблиц и колонок. */
    private static void normalizeImportedSchema(SupportSQLiteDatabase db, int schema) {
        if (schema < 6) {
            long now = System.currentTimeMillis();
            Cursor templates = db.query("SELECT id FROM schedule_templates ORDER BY position, id LIMIT 1");
            long templateId = -1;
            try {
                if (templates.moveToFirst()) templateId = templates.getLong(0);
            } finally {
                templates.close();
            }
            if (templateId == -1) {
                db.execSQL("INSERT INTO schedule_templates (name, enabled, position, createdAt, updatedAt) "
                        + "VALUES ('Основное', 1, 0, ?, ?)", new Object[]{now, now});
                templateId = 1;
                Cursor created = db.query("SELECT id FROM schedule_templates ORDER BY position, id LIMIT 1");
                try {
                    if (created.moveToFirst()) templateId = created.getLong(0);
                } finally {
                    created.close();
                }
            }
            db.execSQL("UPDATE schedule_entries SET templateId = ? WHERE templateId IS NULL",
                    new Object[]{templateId});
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
        }
        if (schema < 5) {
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
    }

    private static void validateColumns(SupportSQLiteDatabase db, String table, JSONArray stored,
                                        boolean allowMissing) throws Exception {
        if (stored == null) throw new BackupException("Файл повреждён");
        List<String> actual = columns(db, table);
        Set<String> actualSet = new HashSet<>(actual);
        Set<String> storedSet = new HashSet<>();
        for (int i = 0; i < stored.length(); i++) {
            String column = stored.optString(i, "");
            if (column.isEmpty() || !actualSet.contains(column)) {
                throw new BackupException("Файл не подходит этой версии приложения");
            }
            storedSet.add(column);
        }
        if (storedSet.size() != stored.length()
                || (!allowMissing && storedSet.size() != actualSet.size())) {
            throw new BackupException("Файл не подходит этой версии приложения");
        }
    }

    private static void insertRows(SupportSQLiteDatabase db, String table, JSONObject tableObject)
            throws Exception {
        JSONArray columns = tableObject.getJSONArray("columns");
        JSONArray rows = tableObject.getJSONArray("rows");
        StringBuilder sql = new StringBuilder("INSERT INTO \"").append(table).append("\" (");
        for (int i = 0; i < columns.length(); i++) {
            if (i > 0) sql.append(", ");
            sql.append('"').append(columns.getString(i)).append('"');
        }
        sql.append(") VALUES (");
        for (int i = 0; i < columns.length(); i++) {
            if (i > 0) sql.append(", ");
            sql.append('?');
        }
        sql.append(')');

        SupportSQLiteStatement statement = db.compileStatement(sql.toString());
        try {
            for (int r = 0; r < rows.length(); r++) {
                JSONArray row = rows.getJSONArray(r);
                if (row.length() != columns.length()) {
                    throw new BackupException("Файл повреждён");
                }
                for (int c = 0; c < columns.length(); c++) {
                    bindValue(statement, c + 1, row.get(c));
                }
                statement.executeInsert();
            }
        } finally {
            statement.close();
        }
    }

    private static void bindValue(SupportSQLiteStatement statement, int index, Object value)
            throws BackupException {
        if (value == null || value == JSONObject.NULL) {
            statement.bindNull(index);
        } else if (value instanceof Boolean) {
            statement.bindLong(index, ((Boolean) value) ? 1 : 0);
        } else if (value instanceof Integer || value instanceof Long) {
            statement.bindLong(index, ((Number) value).longValue());
        } else if (value instanceof Number) {
            statement.bindDouble(index, ((Number) value).doubleValue());
        } else if (value instanceof String) {
            statement.bindString(index, (String) value);
        } else {
            throw new BackupException("Файл повреждён");
        }
    }

    private static Object readValue(Cursor cursor, int index) throws BackupException {
        switch (cursor.getType(index)) {
            case Cursor.FIELD_TYPE_NULL:
                return JSONObject.NULL;
            case Cursor.FIELD_TYPE_INTEGER:
                return cursor.getLong(index);
            case Cursor.FIELD_TYPE_FLOAT:
                return cursor.getDouble(index);
            case Cursor.FIELD_TYPE_STRING:
                return cursor.getString(index);
            default:
                throw new BackupException("В базе есть данные неподдерживаемого типа");
        }
    }

    private static List<String> columns(SupportSQLiteDatabase db, String table) {
        List<String> result = new ArrayList<>();
        try (Cursor cursor = db.query("PRAGMA table_info(\"" + table + "\")")) {
            int nameIndex = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                result.add(cursor.getString(nameIndex));
            }
        }
        return result;
    }
}
