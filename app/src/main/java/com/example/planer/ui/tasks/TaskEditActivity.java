package com.example.planer.ui.tasks;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.planer.ui.SecureActivity;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.Task;
import com.example.planer.util.DateUtils;
import com.example.planer.util.RichText;
import com.example.planer.util.TaskLogic;
import com.example.planer.util.TextTools;
import com.example.planer.util.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.example.planer.ui.SecureDialogs;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class TaskEditActivity extends SecureActivity {
    public static final String EXTRA_TASK_ID = "task_id";
    public static final String EXTRA_PARENT_ID = "parent_id";
    public static final String EXTRA_SCHEDULE_ENTRY_ID = "schedule_entry_id";
    public static final String EXTRA_SCHEDULE_DATE = "schedule_date";
    public static final String EXTRA_SCHEDULE_TIME = "schedule_time";
    public static final String EXTRA_SCHEDULE_TITLE = "schedule_title";

    private PlannerRepository repository;
    private long taskId;
    private long parentId;
    private long scheduleEntryId;
    private String scheduleDate;
    private String scheduleTime;
    private String scheduleTitle;
    private Task editingTask;
    private boolean loadedOnce;
    private boolean subtaskObserverStarted;
    private LocalDate dueDate;
    private LocalTime dueTime;
    private long selectedCategoryId;

    private final List<Category> categories = new ArrayList<>();
    private final List<Task> currentSubtasks = new ArrayList<>();

    private EditText titleInput;
    private EditText noteInput;
    private MaterialAutoCompleteTextView categoryDropdown;
    private TextInputLayout categoryField;
    private MaterialButton dateButton;
    private MaterialButton timeButton;
    private MaterialButton clearDueButton;
    private ChipGroup statusChips;
    private LinearLayout subtasksSection;
    private LinearLayout subtaskContainer;
    private MaterialButton addSubtaskButton;
    private TextView subtasksTitle;
    private MaterialButton deleteButton;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_task_edit);
        repository = PlannerRepository.get(this);

        taskId = getIntent().getLongExtra(EXTRA_TASK_ID, 0);
        parentId = getIntent().getLongExtra(EXTRA_PARENT_ID, 0);
        scheduleEntryId = getIntent().getLongExtra(EXTRA_SCHEDULE_ENTRY_ID, 0);
        scheduleDate = getIntent().getStringExtra(EXTRA_SCHEDULE_DATE);
        scheduleTime = getIntent().getStringExtra(EXTRA_SCHEDULE_TIME);
        scheduleTitle = getIntent().getStringExtra(EXTRA_SCHEDULE_TITLE);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        titleInput = findViewById(R.id.titleInput);
        noteInput = findViewById(R.id.noteInput);
        categoryDropdown = findViewById(R.id.categoryDropdown);
        categoryField = findViewById(R.id.categoryField);
        dateButton = findViewById(R.id.dateButton);
        timeButton = findViewById(R.id.timeButton);
        clearDueButton = findViewById(R.id.clearDueButton);
        TextTools.attach(titleInput, null);
        TextTools.attach(noteInput, null);
        statusChips = findViewById(R.id.statusChips);
        subtasksSection = findViewById(R.id.subtasksSection);
        subtaskContainer = findViewById(R.id.subtaskContainer);
        addSubtaskButton = findViewById(R.id.addSubtaskButton);
        subtasksTitle = findViewById(R.id.subtasksTitle);
        deleteButton = findViewById(R.id.deleteButton);

        dateButton.setOnClickListener(v -> pickDate());
        timeButton.setOnClickListener(v -> pickTime());
        clearDueButton.setOnClickListener(v -> {
            dueDate = null;
            dueTime = null;
            updateDueUi();
        });
        findViewById(R.id.saveButton).setOnClickListener(v -> saveTask());
        deleteButton.setOnClickListener(v -> confirmDelete());
        addSubtaskButton.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(this, TaskEditActivity.class);
            intent.putExtra(EXTRA_PARENT_ID, taskId);
            startActivity(intent);
        });

        categoryDropdown.setThreshold(0);
        categoryDropdown.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) {
                selectedCategoryId = 0;
            } else if (position - 1 < categories.size()) {
                selectedCategoryId = categories.get(position - 1).id;
            }
        });

        if (taskId > 0) {
            toolbar.setTitle("Задача");
            deleteButton.setVisibility(View.VISIBLE);
            repository.task(taskId).observe(this, task -> {
                if (task == null || loadedOnce) return;
                loadedOnce = true;
                editingTask = copyTask(task);
                populateFromTask(task);
                observeSubtasks();
            });
        } else {
            editingTask = new Task();
            editingTask.parentId = parentId > 0 ? parentId : null;
            boolean fromSchedule = scheduleEntryId > 0 && parentId == 0;
            if (fromSchedule) {
                editingTask.scheduleEntryId = scheduleEntryId;
                editingTask.scheduleDate = scheduleDate;
                dueDate = DateUtils.parseDate(scheduleDate);
                dueTime = DateUtils.parseTime(scheduleTime);
                toolbar.setTitle("Задача");
                if (scheduleTitle != null && !scheduleTitle.isEmpty()) {
                    toolbar.setSubtitle(RichText.fromStored(scheduleTitle));
                }
            } else {
                toolbar.setTitle(parentId > 0 ? "Подпункт" : "Новая задача");
            }
            deleteButton.setVisibility(View.GONE);
            subtasksSection.setVisibility(View.GONE);
            categoryField.setVisibility(parentId > 0 || fromSchedule ? View.GONE : View.VISIBLE);
            statusChips.check(R.id.statusOpen);
            updateDueUi();
            loadedOnce = true;
            if (fromSchedule) {
                titleInput.requestFocus();
                getWindow().setSoftInputMode(
                        android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            }
        }

        repository.categories(Category.KIND_TASKS).observe(this, list -> {
            categories.clear();
            categories.addAll(list);
            rebuildCategoryDropdown();
        });
    }

    private void populateFromTask(Task task) {
        titleInput.setText(RichText.fromStored(task.title));
        noteInput.setText(RichText.fromStored(task.note));
        selectedCategoryId = task.categoryId == null ? 0 : task.categoryId;
        dueDate = DateUtils.parseDate(task.dueDate);
        dueTime = DateUtils.parseTime(task.dueTime);
        rebuildCategoryDropdown();
        updateDueUi();
        setStatusChecked(task.status);
        boolean fromSchedule = task.scheduleEntryId != null;
        categoryField.setVisibility(task.isSubtask() || fromSchedule ? View.GONE : View.VISIBLE);
        if (fromSchedule && !task.isSubtask()) {
            ((MaterialToolbar) findViewById(R.id.toolbar)).setTitle("Задача");
            if (scheduleTitle != null && !scheduleTitle.isEmpty()) {
                ((MaterialToolbar) findViewById(R.id.toolbar)).setSubtitle(RichText.fromStored(scheduleTitle));
            }
        }
        if (task.isSubtask()) {
            ((MaterialToolbar) findViewById(R.id.toolbar)).setTitle("Подпункт");
            subtasksSection.setVisibility(View.GONE);
        } else {
            subtasksSection.setVisibility(View.VISIBLE);
            subtasksTitle.setText("ПОДПУНКТЫ");
        }
        addSubtaskButton.setVisibility(task.isClosed() ? View.GONE : View.VISIBLE);
    }

    private void rebuildCategoryDropdown() {
        List<String> names = new ArrayList<>();
        names.add("Без категории");
        int selectedPosition = 0;
        for (int i = 0; i < categories.size(); i++) {
            Category category = categories.get(i);
            names.add(category.name);
            if (category.id == selectedCategoryId) selectedPosition = i + 1;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.item_dropdown, names);
        categoryDropdown.setAdapter(adapter);
        categoryDropdown.setText(names.get(selectedPosition), false);
        // Категории приходят отдельным LiveData: пока список пуст, не сбрасываем выбор.
        if (!categories.isEmpty() && selectedCategoryId != 0 && selectedPosition == 0) {
            selectedCategoryId = 0;
        }
    }

    private void updateDueUi() {
        if (dueDate == null) {
            dateButton.setText("Дата не выбрана");
            timeButton.setText("Время");
            timeButton.setEnabled(false);
            clearDueButton.setEnabled(false);
        } else {
            dateButton.setText(DateUtils.formatRelativeDate(dueDate));
            timeButton.setEnabled(true);
            timeButton.setText(dueTime == null ? "Время не задано" : DateUtils.formatTime(dueTime));
            clearDueButton.setEnabled(true);
        }
    }

    private void pickDate() {
        LocalDate initial = dueDate != null ? dueDate : LocalDate.now();
        SecureDialogs.secure(new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            dueDate = LocalDate.of(year, month + 1, dayOfMonth);
            updateDueUi();
        }, initial.getYear(), initial.getMonthValue() - 1, initial.getDayOfMonth())).show();
    }

    private void pickTime() {
        if (dueDate == null) return;
        LocalTime initial = dueTime != null ? dueTime : LocalTime.now().withSecond(0).withNano(0);
        SecureDialogs.secure(new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            dueTime = LocalTime.of(hourOfDay, minute);
            updateDueUi();
        }, initial.getHour(), initial.getMinute(), true)).show();
    }

    private void setStatusChecked(int status) {
        if (status == Task.STATUS_IN_PROGRESS) {
            statusChips.check(R.id.statusProgress);
        } else if (status == Task.STATUS_DONE) {
            statusChips.check(R.id.statusDone);
        } else if (status == Task.STATUS_CANCELED) {
            statusChips.check(R.id.statusCanceled);
        } else {
            statusChips.check(R.id.statusOpen);
        }
    }

    private int selectedStatus() {
        int checked = statusChips.getCheckedChipId();
        if (checked == R.id.statusProgress) return Task.STATUS_IN_PROGRESS;
        if (checked == R.id.statusDone) return Task.STATUS_DONE;
        if (checked == R.id.statusCanceled) return Task.STATUS_CANCELED;
        return Task.STATUS_OPEN;
    }

    private void observeSubtasks() {
        if (taskId <= 0 || subtaskObserverStarted || editingTask == null || editingTask.isSubtask()) return;
        subtaskObserverStarted = true;
        repository.subtasks(taskId).observe(this, list -> {
            currentSubtasks.clear();
            currentSubtasks.addAll(list);
            renderSubtasks();
        });
    }

    private void renderSubtasks() {
        subtaskContainer.removeAllViews();
        for (Task subtask : currentSubtasks) {
            View row = LayoutInflater.from(this).inflate(R.layout.item_subtask, subtaskContainer, false);
            CheckBox check = row.findViewById(R.id.subtaskCheck);
            TextView title = row.findViewById(R.id.subtaskTitle);
            TextView due = row.findViewById(R.id.subtaskDue);
            title.setText(RichText.fromStored(subtask.title));
            UiUtils.setStrikeThrough(title, subtask.isClosed());
            title.setAlpha(subtask.status == Task.STATUS_CANCELED ? 0.55f : 1f);
            TaskLogic.Due ownDue = TaskLogic.ownDue(subtask);
            due.setText(ownDue == null ? "Без срока" : TaskLogic.dueLabel(ownDue));
            check.setOnCheckedChangeListener(null);
            check.setEnabled(subtask.status != Task.STATUS_CANCELED);
            check.setChecked(subtask.status == Task.STATUS_DONE);
            check.setOnCheckedChangeListener((buttonView, isChecked) -> {
                Task copy = copyTask(subtask);
                copy.status = isChecked ? Task.STATUS_DONE : Task.STATUS_OPEN;
                repository.saveTask(copy, null);
            });
            row.findViewById(R.id.subtaskContent).setOnClickListener(v -> {
                android.content.Intent intent = new android.content.Intent(this, TaskEditActivity.class);
                intent.putExtra(EXTRA_TASK_ID, subtask.id);
                startActivity(intent);
            });
            subtaskContainer.addView(row);
        }
        subtasksTitle.setText(currentSubtasks.isEmpty() ? "ПОДПУНКТЫ" : "ПОДПУНКТЫ · " + currentSubtasks.size());
    }

    private void saveTask() {
        String title = RichText.toPlain(titleInput.getText()).trim();
        if (title.isEmpty()) {
            titleInput.setError("Введите название");
            titleInput.requestFocus();
            return;
        }
        Task task = editingTask == null ? new Task() : copyTask(editingTask);
        task.title = RichText.toStored(titleInput.getText());
        task.note = RichText.toStored(noteInput.getText()).trim();
        task.status = selectedStatus();
        task.categoryId = task.parentId == null && task.scheduleEntryId == null
                ? (selectedCategoryId == 0 ? null : selectedCategoryId) : null;
        task.dueDate = dueDate == null ? null : dueDate.toString();
        task.dueTime = dueDate == null || dueTime == null ? null : dueTime.toString();
        if (task.parentId == null && taskId == 0 && parentId > 0) {
            task.parentId = parentId;
        }

        boolean closes = task.status == Task.STATUS_DONE || task.status == Task.STATUS_CANCELED;
        int activeChildren = 0;
        for (Task subtask : currentSubtasks) {
            if (subtask.isActive()) activeChildren++;
        }
        if (closes && task.parentId == null && activeChildren > 0) {
            new SecureMaterialAlertDialogBuilder(this)
                    .setTitle("Закрыть задачу с подпунктами?")
                    .setMessage("Открытых подпунктов: " + activeChildren
                            + ". Они тоже будут отмечены выполненными или отменёнными.")
                    .setPositiveButton("Закрыть всё", (dialog, which) -> persistTask(task))
                    .setNegativeButton("Отмена", null)
                    .show();
        } else {
            persistTask(task);
        }
    }

    private void persistTask(Task task) {
        repository.saveTask(task, () -> {
            setResult(RESULT_OK);
            finish();
        });
    }

    private void confirmDelete() {
        int activeChildren = 0;
        for (Task subtask : currentSubtasks) if (subtask.isActive()) activeChildren++;
        String message = editingTask != null && editingTask.parentId == null
                ? "Задача и её подпункты будут удалены без возможности вернуть."
                : "Подпункт будет удалён без возможности вернуть.";
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Удалить задачу?")
                .setMessage(message)
                .setPositiveButton("Удалить", (dialog, which) ->
                        repository.deleteTask(taskId, () -> {
                            setResult(RESULT_OK);
                            finish();
                        }))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private Task copyTask(Task source) {
        Task copy = new Task();
        copy.id = source.id;
        copy.parentId = source.parentId;
        copy.title = source.title;
        copy.note = source.note;
        copy.categoryId = source.categoryId;
        copy.dueDate = source.dueDate;
        copy.dueTime = source.dueTime;
        copy.status = source.status;
        copy.pinned = source.pinned;
        copy.completedAt = source.completedAt;
        copy.createdAt = source.createdAt;
        copy.updatedAt = source.updatedAt;
        copy.sortOrder = source.sortOrder;
        copy.scheduleEntryId = source.scheduleEntryId;
        copy.scheduleDate = source.scheduleDate;
        return copy;
    }
}
