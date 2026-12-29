package com.example.planer.backup;

import android.content.Context;
import android.net.Uri;
import android.util.Base64;

import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.planer.data.AppDatabase;
import com.example.planer.notifications.ReminderScheduler;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.AEADBadTagException;

public final class BackupManager {
    private static final long MAX_BACKUP_BYTES = 50L * 1024L * 1024L;

    private BackupManager() {
    }

    public static void export(Context context, Uri uri, String password) throws BackupException {
        byte[] encrypted;
        try {
            AppDatabase db = AppDatabase.get(context);
            SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
            JSONObject snapshot;
            sql.beginTransaction();
            try {
                snapshot = DatabaseSnapshot.dump(sql);
                sql.setTransactionSuccessful();
            } finally {
                sql.endTransaction();
            }
            appendImages(context, snapshot);
            byte[] plain = snapshot.toString().getBytes(StandardCharsets.UTF_8);
            encrypted = BackupCrypto.encrypt(plain, password);
        } catch (BackupException e) {
            throw e;
        } catch (Exception e) {
            throw new BackupException("Не удалось подготовить данные", e);
        }

        try (OutputStream out = context.getContentResolver().openOutputStream(uri, "w")) {
            if (out == null) throw new IOException("Поток не открыт");
            out.write(encrypted);
            out.flush();
        } catch (Exception e) {
            throw new BackupException("Не удалось сохранить файл", e);
        }
    }

    public static void importData(Context context, Uri uri, String password) throws BackupException {
        byte[] encrypted;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Поток не открыт");
            encrypted = readAll(in);
        } catch (Exception e) {
            throw new BackupException("Не удалось прочитать файл", e);
        }

        byte[] decrypted;
        try {
            decrypted = BackupCrypto.decrypt(encrypted, password);
        } catch (AEADBadTagException e) {
            throw new BackupException("Неверный пароль или файл повреждён", e);
        } catch (GeneralSecurityException e) {
            throw new BackupException("Файл повреждён или не подходит", e);
        }
        JSONObject snapshot;
        try {
            snapshot = new JSONObject(new String(decrypted, StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new BackupException("Файл повреждён", e);
        }

        Map<String, byte[]> images = readImages(snapshot);

        AppDatabase db = AppDatabase.get(context);
        SupportSQLiteDatabase sql = db.getOpenHelper().getWritableDatabase();
        boolean imported = false;
        try {
            refreshReminders(context);
            DatabaseSnapshot.restore(sql, snapshot);
            writeImages(context, images);
            imported = true;
        } catch (BackupException e) {
            throw e;
        } catch (Exception e) {
            throw new BackupException("Не удалось импортировать данные", e);
        } finally {
            if (!imported) refreshReminders(context);
        }
        refreshReminders(context);
        db.getInvalidationTracker().refreshVersionsAsync();
    }

    private static void appendImages(Context context, JSONObject snapshot) throws Exception {
        File dir = new File(context.getFilesDir(), "page_images");
        if (!dir.isDirectory()) return;
        JSONObject images = new JSONObject();
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                if (!file.isFile()) continue;
                images.put(file.getName(), Base64.encodeToString(readFile(file), Base64.NO_WRAP));
            }
        }
        snapshot.put("images", images);
    }

    private static Map<String, byte[]> readImages(JSONObject snapshot) throws BackupException {
        Map<String, byte[]> result = new LinkedHashMap<>();
        JSONObject images = snapshot.optJSONObject("images");
        if (images == null) return result;
        for (java.util.Iterator<String> it = images.keys(); it.hasNext(); ) {
            String name = it.next();
            if (name == null || name.isEmpty() || !new File(name).getName().equals(name)) {
                throw new BackupException("Файл повреждён");
            }
            try {
                result.put(name, Base64.decode(images.getString(name), Base64.DEFAULT));
            } catch (Exception e) {
                throw new BackupException("Файл повреждён", e);
            }
        }
        return result;
    }

    private static void writeImages(Context context, Map<String, byte[]> images) throws IOException {
        File dir = new File(context.getFilesDir(), "page_images");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("Не удалось создать папку");
        File[] old = dir.listFiles();
        if (old != null) {
            for (File file : old) {
                if (file.isFile()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
        }
        for (Map.Entry<String, byte[]> entry : images.entrySet()) {
            File file = new File(dir, entry.getKey());
            if (!file.getName().equals(entry.getKey())) continue;
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(entry.getValue());
            }
        }
    }

    private static byte[] readFile(File file) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void refreshReminders(Context context) {
        try {
            ReminderScheduler.refreshAllNow(context);
        } catch (Exception ignored) {
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > MAX_BACKUP_BYTES) {
                throw new IOException("Файл слишком большой");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
