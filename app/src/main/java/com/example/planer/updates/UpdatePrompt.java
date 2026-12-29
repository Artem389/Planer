package com.example.planer.updates;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.core.content.pm.PackageInfoCompat;

import com.example.planer.BuildConfig;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;

import java.io.File;
import java.lang.ref.WeakReference;

public final class UpdatePrompt {
    private static final String PREFS = "planner_updates";
    private static final long SKIP_MS = 24L * 60L * 60L * 1000L;
    private static final String RELEASES_URL =
            "https://github.com/Artem389/Planer/releases/latest";

    private static boolean checking;
    private static boolean downloading;
    private static File pendingInstall;

    private UpdatePrompt() {
    }

    public static void checkAndPrompt(Activity activity, boolean manual) {
        if (checking) {
            if (manual) Toast.makeText(activity, "Проверка уже идёт", Toast.LENGTH_SHORT).show();
            return;
        }
        checking = true;
        WeakReference<Activity> ref = new WeakReference<>(activity);
        UpdateChecker.check((info, error) -> {
            checking = false;
            Activity current = ref.get();
            if (current == null || current.isFinishing() || current.isDestroyed()) return;
            if (error != null) {
                if (manual) {
                    Toast.makeText(current, error, Toast.LENGTH_SHORT).show();
                }
                return;
            }
            if (info == null) {
                if (manual) {
                    Toast.makeText(current, "Не удалось проверить обновления",
                            Toast.LENGTH_SHORT).show();
                }
                return;
            }
            if (info.versionCode <= BuildConfig.VERSION_CODE) {
                if (manual) {
                    Toast.makeText(current, "Установлена последняя версия", Toast.LENGTH_SHORT).show();
                }
                return;
            }
            if (!manual && wasSkipped(current, info.versionCode)) return;
            showUpdateDialog(current, info);
        });
    }

    public static void retryPendingInstall(Activity activity) {
        if (pendingInstall == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            return;
        }
        File file = pendingInstall;
        pendingInstall = null;
        installApk(activity, file);
    }

    private static void showUpdateDialog(Activity activity, UpdateInfo info) {
        String notes = info.notes == null ? "" : info.notes.trim();
        StringBuilder message = new StringBuilder();
        message.append("Доступна версия ").append(info.versionName).append(".");
        if (!notes.isEmpty()) message.append("\n\n").append(notes);

        if (BuildConfig.DEBUG) {
            message.append("\n\nТекущая сборка отладочная и подписана другим ключом. ")
                    .append("Release APK поверх неё не установится: скачайте подписанный APK вручную.");
            AlertDialog dialog = new SecureMaterialAlertDialogBuilder(activity)
                    .setTitle("Доступно обновление")
                    .setMessage(message.toString())
                    .setPositiveButton("Открыть релиз", (d, which) -> openRelease(activity, info))
                    .setNegativeButton("Позже", (d, which) ->
                            markSkipped(activity, info.versionCode))
                    .setOnCancelListener(d -> markSkipped(activity, info.versionCode))
                    .create();
            dialog.show();
            return;
        }

        message.append("\n\nОбновление ставится поверх текущей версии. ")
                .append("Дела, идеи, страницы, расписание и ключ шифрования сохраняются. ")
                .append("После загрузки Android попросит подтвердить установку.");
        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(activity)
                .setTitle("Доступно обновление")
                .setMessage(message.toString())
                .setPositiveButton("Обновить", (d, which) -> startDownload(activity, info))
                .setNegativeButton("Позже", (d, which) -> markSkipped(activity, info.versionCode))
                .setOnCancelListener(d -> markSkipped(activity, info.versionCode))
                .create();
        dialog.show();
    }

    private static void startDownload(Activity activity, UpdateInfo info) {
        if (downloading) {
            Toast.makeText(activity, "Обновление уже скачивается", Toast.LENGTH_SHORT).show();
            return;
        }
        downloading = true;
        AlertDialog progress = new SecureMaterialAlertDialogBuilder(activity)
                .setTitle("Обновление")
                .setMessage("Скачивание обновления…")
                .setCancelable(false)
                .create();
        progress.show();
        WeakReference<Activity> ref = new WeakReference<>(activity);
        UpdateChecker.download(activity.getApplicationContext(), info,
                new UpdateChecker.DownloadCallback() {
                    @Override
                    public void onProgress(int percent) {
                        if (percent < 0 || !progress.isShowing()) return;
                        progress.setMessage("Скачивание обновления… " + percent + "%");
                    }

                    @Override
                    public void onFinished(File file, String error) {
                        downloading = false;
                        if (progress.isShowing()) progress.dismiss();
                        Activity current = ref.get();
                        if (current == null || current.isFinishing() || current.isDestroyed()) return;
                        if (error != null) {
                            Toast.makeText(current, error, Toast.LENGTH_LONG).show();
                            return;
                        }
                        installApk(current, file);
                    }
                });
    }

    private static void installApk(Activity activity, File file) {
        if (BuildConfig.DEBUG) {
            Toast.makeText(activity, "Отладочная сборка не обновляется автоматически",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            PackageInfo archive = activity.getPackageManager().getPackageArchiveInfo(
                    file.getAbsolutePath(), 0);
            if (archive == null || !activity.getPackageName().equals(archive.packageName)) {
                Toast.makeText(activity, "Скачанный файл не подходит приложению",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (PackageInfoCompat.getLongVersionCode(archive) <= BuildConfig.VERSION_CODE) {
                Toast.makeText(activity, "Скачанный файл не новее установленного",
                        Toast.LENGTH_LONG).show();
                return;
            }
        } catch (Exception e) {
            Toast.makeText(activity, "Не удалось проверить обновление",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            pendingInstall = file;
            Toast.makeText(activity, "Разрешите установку и вернитесь в приложение",
                    Toast.LENGTH_LONG).show();
            try {
                Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(settings);
            } catch (Exception e) {
                Toast.makeText(activity, "Откройте настройки разрешений вручную",
                        Toast.LENGTH_LONG).show();
            }
            return;
        }

        pendingInstall = null;
        try {
            Uri uri = FileProvider.getUriForFile(activity,
                    activity.getPackageName() + ".fileprovider", file);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(activity, "Не удалось открыть установщик",
                    Toast.LENGTH_LONG).show();
        }
    }

    private static void openRelease(Activity activity, UpdateInfo info) {
        String url = info.releaseUrl == null || info.releaseUrl.isEmpty()
                ? RELEASES_URL : info.releaseUrl;
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(activity, "Не удалось открыть страницу релиза",
                    Toast.LENGTH_LONG).show();
        }
    }

    private static boolean wasSkipped(Context context, int versionCode) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getInt("skipped_code", 0) == versionCode
                && System.currentTimeMillis() - prefs.getLong("skipped_at", 0) < SKIP_MS;
    }

    private static void markSkipped(Context context, int versionCode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putInt("skipped_code", versionCode)
                .putLong("skipped_at", System.currentTimeMillis())
                .apply();
    }
}
