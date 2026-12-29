package com.example.planer;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.example.planer.data.PlannerRepository;
import com.example.planer.data.Task;
import com.example.planer.notifications.ReminderScheduler;
import com.example.planer.settings.PlannerSettings;
import com.example.planer.ui.ideas.IdeasFragment;
import com.example.planer.ui.pages.PagesFragment;
import com.example.planer.ui.schedule.ScheduleFragment;
import com.example.planer.ui.SecureActivity;
import com.example.planer.ui.tasks.TaskEditActivity;
import com.example.planer.ui.tasks.TasksFragment;
import com.example.planer.updates.UpdatePrompt;
import com.example.planer.util.DateUtils;
import com.example.planer.util.TaskLogic;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends SecureActivity {
    private static final String TAG_TASKS = "tasks";
    private static final String TAG_SCHEDULE = "schedule";
    private static final String TAG_IDEAS = "ideas";
    private static final String TAG_PAGES = "pages";

    private TextView headerTitle;
    private TextView headerDate;
    private MaterialCardView upcomingBar;
    private String currentTag = TAG_TASKS;
    private SharedPreferences prefs;
    private PlannerRepository repository;
    private boolean notificationPromptInFlight;
    private boolean backupInProgress;
    private String pendingBackupPassword;
    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private final List<Task> latestTasks = new ArrayList<>();
    private final Runnable upcomingTicker = new Runnable() {
        @Override
        public void run() {
            updateUpcoming(latestTasks);
            updateHeaderDate();
            timeHandler.postDelayed(this, 30000);
        }
    };

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                notificationPromptInFlight = false;
                if (granted) ReminderScheduler.refreshAll(this);
                maybePromptExactAlarm();
            });

    private final ActivityResultLauncher<String> createBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/octet-stream"),
                    this::onBackupExportUri);

    private final ActivityResultLauncher<String[]> openBackupLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onBackupImportUri);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        prefs = getSharedPreferences("planner_settings", MODE_PRIVATE);

        headerTitle = findViewById(R.id.headerTitle);
        headerDate = findViewById(R.id.headerDate);
        ImageButton moreButton = findViewById(R.id.moreButton);
        findViewById(R.id.searchButton).setOnClickListener(v ->
                startActivity(new Intent(this, com.example.planer.ui.search.SearchActivity.class)));
        moreButton.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(this, moreButton);
            popup.inflate(R.menu.menu_main);
            popup.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == R.id.action_search) {
                    startActivity(new Intent(this, com.example.planer.ui.search.SearchActivity.class));
                    return true;
                }
                if (item.getItemId() == R.id.action_check_updates) {
                    UpdatePrompt.checkAndPrompt(this, true);
                    return true;
                }
                if (item.getItemId() == R.id.action_theme) {
                    showThemeDialog();
                    return true;
                }
                if (item.getItemId() == R.id.action_reminder_settings) {
                    showReminderSettings();
                    return true;
                }
                if (item.getItemId() == R.id.action_backup) {
                    showBackupMenu();
                    return true;
                }
                return false;
            });
            popup.show();
        });
        updateHeaderDate();
        upcomingBar = findViewById(R.id.upcomingBar);
        BottomNavigationView bottomNav = findViewById(R.id.bottomNav);
        repository = PlannerRepository.get(this);
        repository.tasks().observe(this, tasks -> {
            latestTasks.clear();
            latestTasks.addAll(tasks);
            updateUpcoming(latestTasks);
        });

        if (savedInstanceState != null) {
            currentTag = savedInstanceState.getString("current_tag", TAG_TASKS);
        }

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_tasks) {
                showTab(TAG_TASKS);
            } else if (id == R.id.nav_schedule) {
                showTab(TAG_SCHEDULE);
            } else if (id == R.id.nav_ideas) {
                showTab(TAG_IDEAS);
            } else if (id == R.id.nav_pages) {
                showTab(TAG_PAGES);
            }
            return true;
        });

        bottomNav.setSelectedItemId(itemForTag(currentTag));
        if (savedInstanceState == null) {
            showTab(TAG_TASKS);
        }

        upcomingBar.setOnClickListener(v -> {
            Object tag = upcomingBar.getTag();
            if (tag instanceof Long) {
                android.content.Intent intent = new android.content.Intent(this, TaskEditActivity.class);
                intent.putExtra(TaskEditActivity.EXTRA_TASK_ID, (Long) tag);
                startActivity(intent);
            }
        });

        if (!askNotificationPermissionIfNeeded()) maybePromptExactAlarm();
        timeHandler.postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) UpdatePrompt.checkAndPrompt(this, false);
        }, 1500);
    }

    @Override
    protected void onResume() {
        super.onResume();
        ReminderScheduler.refreshAll(this);
        timeHandler.removeCallbacks(upcomingTicker);
        timeHandler.post(upcomingTicker);
        if (!notificationPromptInFlight) maybePromptExactAlarm();
        UpdatePrompt.retryPendingInstall(this);
    }

    @Override
    protected void onPause() {
        timeHandler.removeCallbacks(upcomingTicker);
        super.onPause();
    }

    private boolean askNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
                && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply();
            notificationPromptInFlight = true;
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            return true;
        }
        return false;
    }

    private void maybePromptExactAlarm() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        if (notificationPromptInFlight) return;
        if (!notificationAllowed()) return;
        AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (alarmManager == null || alarmManager.canScheduleExactAlarms()) return;
        if (prefs.getBoolean("asked_exact_alarm", false)) return;
        prefs.edit().putBoolean("asked_exact_alarm", true).apply();
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Точные напоминания")
                .setMessage("Чтобы напоминание приходило в назначенное время, разрешите точные будильники. Без этого система может сдвинуть время.")
                .setPositiveButton("Открыть настройки", (dialog, which) -> openExactAlarmSettings())
                .setNegativeButton("Позже", null)
                .show();
    }

    private boolean notificationAllowed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(this).areNotificationsEnabled();
    }

    private void showBackupMenu() {
        if (backupInProgress) {
            Toast.makeText(this, "Операция с файлом уже выполняется", Toast.LENGTH_SHORT).show();
            return;
        }
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Импорт и экспорт")
                .setItems(new String[]{"Экспортировать данные", "Импортировать данные"},
                        (dialog, which) -> showBackupPasswordDialog(which == 0))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showBackupPasswordDialog(boolean export) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_backup_password, null, false);
        TextView message = view.findViewById(R.id.backupPasswordMessage);
        TextInputLayout passwordLayout = view.findViewById(R.id.backupPasswordLayout);
        EditText passwordInput = view.findViewById(R.id.backupPasswordInput);
        TextInputLayout confirmLayout = view.findViewById(R.id.backupPasswordConfirmLayout);
        EditText confirmInput = view.findViewById(R.id.backupPasswordConfirm);

        if (export) {
            message.setText("Придумайте пароль от 8 символов. Он понадобится при импорте на другом устройстве. В приложении пароль не сохраняется.");
            confirmLayout.setVisibility(View.VISIBLE);
        } else {
            message.setText("Введите пароль, которым был зашифрован файл.");
            confirmLayout.setVisibility(View.GONE);
        }

        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(this)
                .setTitle(export ? "Экспорт данных" : "Импорт данных")
                .setView(view)
                .setPositiveButton("Продолжить", null)
                .setNegativeButton("Отмена", (d, which) -> pendingBackupPassword = null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            passwordLayout.setError(null);
            confirmLayout.setError(null);
            String password = passwordInput.getText().toString();
            if (password.length() < 8) {
                passwordLayout.setError("Минимум 8 символов");
                return;
            }
            if (export && !password.equals(confirmInput.getText().toString())) {
                confirmLayout.setError("Пароли не совпадают");
                return;
            }
            pendingBackupPassword = password;
            dialog.dismiss();
            if (export) {
                createBackupLauncher.launch("planer-backup-" + LocalDate.now() + ".planerbak");
            } else {
                openBackupLauncher.launch(new String[]{"*/*"});
            }
        }));
        dialog.show();
    }

    private void onBackupExportUri(Uri uri) {
        String password = pendingBackupPassword;
        pendingBackupPassword = null;
        if (uri == null || password == null) return;
        if (backupInProgress) {
            Toast.makeText(this, "Операция с файлом уже выполняется", Toast.LENGTH_SHORT).show();
            return;
        }
        backupInProgress = true;
        Toast.makeText(this, "Сохранение файла…", Toast.LENGTH_SHORT).show();
        repository.exportBackup(uri, password, error -> {
            backupInProgress = false;
            if (error == null) {
                Toast.makeText(this, "Файл сохранён", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void onBackupImportUri(Uri uri) {
        String password = pendingBackupPassword;
        pendingBackupPassword = null;
        if (uri == null || password == null) return;
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Импортировать данные?")
                .setMessage("Все текущие дела, идеи и страницы будут заменены содержимым файла.")
                .setPositiveButton("Импортировать", (dialog, which) -> startImport(uri, password))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void startImport(Uri uri, String password) {
        if (backupInProgress) {
            Toast.makeText(this, "Операция с файлом уже выполняется", Toast.LENGTH_SHORT).show();
            return;
        }
        backupInProgress = true;
        Toast.makeText(this, "Импорт данных…", Toast.LENGTH_SHORT).show();
        repository.importBackup(uri, password, error -> {
            backupInProgress = false;
            if (error == null) {
                Toast.makeText(this, "Данные импортированы", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    protected void onDestroy() {
        pendingBackupPassword = null;
        super.onDestroy();
    }

    private void showThemeDialog() {
        final int[] modes = {
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                AppCompatDelegate.MODE_NIGHT_NO,
                AppCompatDelegate.MODE_NIGHT_YES
        };
        final String[] labels = {
                PlannerSettings.themeLabel(modes[0]),
                PlannerSettings.themeLabel(modes[1]),
                PlannerSettings.themeLabel(modes[2])
        };
        int current = PlannerSettings.getThemeMode(this);
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) checked = i;
        }
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Тема")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    PlannerSettings.setThemeMode(this, modes[which]);
                    dialog.dismiss();
                    PlannerSettings.applySavedTheme(this);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showReminderSettings() {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_notification_settings, null, false);
        MaterialSwitch enabledSwitch = view.findViewById(R.id.notificationsEnabledSwitch);
        MaterialSwitch pinnedSwitch = view.findViewById(R.id.pinnedEnabledSwitch);
        TextInputLayout leadField = view.findViewById(R.id.reminderLeadField);
        MaterialAutoCompleteTextView leadDropdown = view.findViewById(R.id.reminderLeadDropdown);
        TextView permissionStatus = view.findViewById(R.id.notificationPermissionStatus);

        enabledSwitch.setChecked(PlannerSettings.notificationsEnabled(this));
        pinnedSwitch.setChecked(PlannerSettings.pinnedEnabled(this));

        final int[] leadOptions = PlannerSettings.REMINDER_LEAD_OPTIONS;
        List<String> leadLabels = new ArrayList<>();
        int selectedIndex = 0;
        int currentLead = PlannerSettings.getReminderLeadMinutes(this);
        for (int i = 0; i < leadOptions.length; i++) {
            leadLabels.add(PlannerSettings.leadLabel(leadOptions[i]));
            if (leadOptions[i] == currentLead) selectedIndex = i;
        }
        ArrayAdapter<String> leadAdapter = new ArrayAdapter<>(this, R.layout.item_dropdown, leadLabels);
        leadDropdown.setAdapter(leadAdapter);
        leadDropdown.setText(leadLabels.get(selectedIndex), false);
        final int[] selectedLead = {leadOptions[selectedIndex]};
        leadDropdown.setOnItemClickListener((parent, v, position, id) -> {
            if (position >= 0 && position < leadOptions.length) {
                selectedLead[0] = leadOptions[position];
            }
        });

        Runnable updateEnabledState = () -> {
            boolean enabled = enabledSwitch.isChecked();
            leadField.setEnabled(enabled);
            leadDropdown.setEnabled(enabled);
            pinnedSwitch.setEnabled(enabled);
        };
        enabledSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> updateEnabledState.run());
        updateEnabledState.run();
        permissionStatus.setText(permissionStatusText());

        view.findViewById(R.id.notificationSystemButton).setOnClickListener(v -> openNotificationSettings());
        View exactButton = view.findViewById(R.id.exactAlarmSystemButton);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) exactButton.setVisibility(View.GONE);
        exactButton.setOnClickListener(v -> openExactAlarmSettings());

        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Напоминания")
                .setView(view)
                .setPositiveButton("Сохранить", null)
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            boolean enabled = enabledSwitch.isChecked();
            PlannerSettings.setNotificationsEnabled(this, enabled);
            PlannerSettings.setReminderLeadMinutes(this, selectedLead[0]);
            PlannerSettings.setPinnedEnabled(this, pinnedSwitch.isChecked());
            ReminderScheduler.refreshAll(this);
            if (enabled && !notificationAllowed()) {
                Toast.makeText(this, "Разрешите уведомления в настройках Android", Toast.LENGTH_LONG).show();
            }
            dialog.dismiss();
        }));
        dialog.show();
    }

    private String permissionStatusText() {
        AlarmManager alarmManager = (AlarmManager) getSystemService(ALARM_SERVICE);
        String exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                ? "не требуется"
                : (alarmManager != null && alarmManager.canScheduleExactAlarms() ? "разрешены" : "не разрешены");
        return "Системные уведомления: " + (notificationAllowed() ? "включены" : "выключены")
                + "\nТочные напоминания: " + exact;
    }

    private void openNotificationSettings() {
        Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        try {
            startActivity(intent);
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
        intent.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (Exception e) {
            openAppDetails();
        }
    }

    private void openAppDetails() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void updateHeaderDate() {
        LocalDate today = LocalDate.now();
        String text = DateUtils.dayName(today).toUpperCase(DateUtils.RU)
                + " · " + DateUtils.formatDate(today).toUpperCase(DateUtils.RU);
        headerDate.setText(text);
    }

    private void updateUpcoming(java.util.List<Task> tasks) {
        TaskLogic.Overview overview = TaskLogic.overview(tasks);
        Task root = overview.displayedRoot();
        if (root == null) {
            upcomingBar.setVisibility(View.GONE);
            upcomingBar.setTag(null);
            return;
        }
        upcomingBar.setVisibility(View.VISIBLE);
        upcomingBar.setTag(root.id);
        ((TextView) findViewById(R.id.upcomingLabel)).setText(
                overview.nextRoot != null ? "БЛИЖАЙШАЯ" : "ПРОСРОЧЕНО");
        ((TextView) findViewById(R.id.upcomingTitle)).setText(
                com.example.planer.util.RichText.fromStored(root.title));
        ((TextView) findViewById(R.id.upcomingMeta)).setText(TaskLogic.overviewSummary(overview));
    }

    private int itemForTag(String tag) {
        if (TAG_SCHEDULE.equals(tag)) return R.id.nav_schedule;
        if (TAG_IDEAS.equals(tag)) return R.id.nav_ideas;
        if (TAG_PAGES.equals(tag)) return R.id.nav_pages;
        return R.id.nav_tasks;
    }

    private void showTab(String tag) {
        currentTag = tag;
        FragmentManager fm = getSupportFragmentManager();
        Fragment fragment = fm.findFragmentByTag(tag);
        if (fragment == null) {
            if (TAG_TASKS.equals(tag)) {
                fragment = new TasksFragment();
            } else if (TAG_SCHEDULE.equals(tag)) {
                fragment = new ScheduleFragment();
            } else if (TAG_IDEAS.equals(tag)) {
                fragment = new IdeasFragment();
            } else {
                fragment = new PagesFragment();
            }
            fm.beginTransaction().replace(R.id.fragmentContainer, fragment, tag).commit();
        } else {
            fm.beginTransaction().replace(R.id.fragmentContainer, fragment, tag).commit();
        }
        setTitleForTag(tag);
    }

    private void setTitleForTag(String tag) {
        int titleRes;
        if (TAG_SCHEDULE.equals(tag)) titleRes = R.string.tab_schedule;
        else if (TAG_IDEAS.equals(tag)) titleRes = R.string.tab_ideas;
        else if (TAG_PAGES.equals(tag)) titleRes = R.string.tab_pages;
        else titleRes = R.string.tab_tasks;
        headerTitle.setText(titleRes);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("current_tag", currentTag);
    }
}
