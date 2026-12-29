package com.example.planer.updates;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.example.planer.BuildConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * Проверяет update.json в GitHub и скачивает APK из GitHub Releases.
 * Манифест статический, поэтому проверка не расходует лимит GitHub API.
 */
public final class UpdateChecker {
    public static final String MANIFEST_URL =
            "https://raw.githubusercontent.com/Artem389/Planer/main/update.json";

    public interface CheckCallback {
        void onResult(UpdateInfo info, String error);
    }

    public interface DownloadCallback {
        void onProgress(int percent);

        void onFinished(File file, String error);
    }

    private static final int TIMEOUT_MS = 10000;
    private static final int MAX_MANIFEST_BYTES = 1024 * 1024;
    private static final long MAX_APK_BYTES = 200L * 1024L * 1024L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private UpdateChecker() {
    }

    public static void check(CheckCallback callback) {
        new Thread(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(MANIFEST_URL + "?t=" + System.currentTimeMillis());
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(TIMEOUT_MS);
                connection.setReadTimeout(TIMEOUT_MS);
                connection.setRequestProperty("User-Agent", userAgent());
                connection.setRequestProperty("Accept", "application/json");
                int code = connection.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new IOException("HTTP " + code);
                }
                String body;
                try (InputStream in = connection.getInputStream()) {
                    body = new String(readLimited(in, MAX_MANIFEST_BYTES), StandardCharsets.UTF_8);
                }
                UpdateInfo info = UpdateInfo.fromJson(body);
                MAIN.post(() -> callback.onResult(info, null));
            } catch (Exception e) {
                MAIN.post(() -> callback.onResult(null, "Не удалось проверить обновления"));
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "PlanerUpdateCheck").start();
    }

    public static void download(Context context, UpdateInfo info, DownloadCallback callback) {
        final Context appContext = context.getApplicationContext();
        new Thread(() -> {
            HttpURLConnection connection = null;
            File temp = null;
            try {
                if (!info.apkUrl.startsWith("https://")) {
                    throw new IOException("Небезопасная ссылка");
                }
                URL url = new URL(info.apkUrl);
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(TIMEOUT_MS);
                connection.setReadTimeout(30000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", userAgent());
                connection.setRequestProperty("Accept", "application/octet-stream");
                int code = connection.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new IOException("HTTP " + code);
                }

                File dir = new File(appContext.getCacheDir(), "updates");
                if (!dir.exists() && !dir.mkdirs()) throw new IOException("Нет папки обновлений");
                File target = new File(dir, "Planer-release.apk");
                temp = new File(dir, "Planer-release.apk.part");
                if (temp.exists() && !temp.delete()) throw new IOException("Файл занят");

                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                long total = 0;
                long contentLength = connection.getContentLengthLong();
                int lastPercent = -1;
                byte[] buffer = new byte[32 * 1024];
                try (InputStream in = connection.getInputStream();
                     FileOutputStream out = new FileOutputStream(temp)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        total += read;
                        if (total > MAX_APK_BYTES) throw new IOException("Файл слишком большой");
                        out.write(buffer, 0, read);
                        digest.update(buffer, 0, read);
                        if (contentLength > 0) {
                            int percent = (int) Math.min(100, total * 100 / contentLength);
                            if (percent != lastPercent) {
                                lastPercent = percent;
                                int value = percent;
                                MAIN.post(() -> callback.onProgress(value));
                            }
                        }
                    }
                }
                if (total == 0) throw new IOException("Пустой файл");

                if (info.sha256 != null && !info.sha256.isEmpty()) {
                    String actual = hex(digest.digest());
                    if (!info.sha256.equalsIgnoreCase(actual)) {
                        throw new IOException("Контрольная сумма не совпала");
                    }
                }
                if (target.exists() && !target.delete()) throw new IOException("Старый файл занят");
                if (!temp.renameTo(target)) throw new IOException("Не удалось сохранить APK");
                temp = null;
                final File downloaded = target;
                MAIN.post(() -> callback.onFinished(downloaded, null));
            } catch (Exception e) {
                if (temp != null && temp.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    temp.delete();
                }
                MAIN.post(() -> callback.onFinished(null, "Не удалось скачать обновление"));
            } finally {
                if (connection != null) connection.disconnect();
            }
        }, "PlanerUpdateDownload").start();
    }

    private static String userAgent() {
        return "Planer/" + BuildConfig.VERSION_NAME + " (Android)";
    }

    private static byte[] readLimited(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (out.size() + read > limit) throw new IOException("Слишком большой ответ");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static String hex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format(Locale.ROOT, "%02x", value & 0xff));
        }
        return builder.toString();
    }
}
