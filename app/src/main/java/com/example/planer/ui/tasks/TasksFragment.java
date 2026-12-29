package com.example.planer.ui.tasks;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.Task;
import com.example.planer.ui.CategoryDialogs;
import com.example.planer.ui.calendar.CalendarActivity;
import com.example.planer.util.DateUtils;
import com.example.planer.util.TaskLogic;
import com.example.planer.util.UiUtils;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TasksFragment extends Fragment {
    private PlannerRepository repository;
    private TaskListAdapter adapter;
    private ChipGroup categoryChips;
    private View emptyState;
    private View addTaskButton;

    private final List<Task> allTasks = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();
    private long selectedCategoryId = 0;
    private long pendingSelectCategoryId = -1;
    private boolean rebuildingChips = false;
    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private final Runnable timeTicker = new Runnable() {
        @Override
        public void run() {
            if (isAdded()) renderList();
            timeHandler.postDelayed(this, 30000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_tasks, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = PlannerRepository.get(requireContext());

        categoryChips = view.findViewById(R.id.categoryChips);
        emptyState = view.findViewById(R.id.emptyState);
        addTaskButton = view.findViewById(R.id.addTaskButton);
        RecyclerView taskList = view.findViewById(R.id.taskList);
        taskList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new TaskListAdapter(requireContext(), new TaskListAdapter.Listener() {
            @Override
            public void onTaskClick(Task task) {
                openTask(task.id);
            }

            @Override
            public void onCheckChanged(Task task, boolean checked) {
                handleCheck(task, checked);
            }

            @Override
            public void onPinToggle(Task task) {
                Task copy = copyTask(task);
                copy.pinned = !task.pinned;
                repository.saveTask(copy, null);
            }
        });
        taskList.setAdapter(adapter);

        categoryChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (rebuildingChips) return;
            for (int id : checkedIds) {
                View chip = group.findViewById(id);
                if (chip != null && chip.getTag() instanceof Long) {
                    selectedCategoryId = (Long) chip.getTag();
                    renderList();
                    return;
                }
            }
        });

        view.findViewById(R.id.calendarButton).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CalendarActivity.class)));
        view.findViewById(R.id.manageCategoriesButton).setOnClickListener(v ->
                CategoryDialogs.showManager(requireContext(), Category.KIND_TASKS, categories, categoryListener));
        addTaskButton.setOnClickListener(v -> openTask(0));
        view.findViewById(R.id.emptyAddButton).setOnClickListener(v -> openTask(0));

        repository.tasks().observe(getViewLifecycleOwner(), tasks -> {
            allTasks.clear();
            allTasks.addAll(tasks);
            renderList();
        });
        repository.categories(Category.KIND_TASKS).observe(getViewLifecycleOwner(), list -> {
            categories.clear();
            categories.addAll(list);
            rebuildChips();
            renderList();
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        timeHandler.removeCallbacks(timeTicker);
        timeHandler.post(timeTicker);
    }

    @Override
    public void onPause() {
        timeHandler.removeCallbacks(timeTicker);
        super.onPause();
    }

    private final CategoryDialogs.Listener categoryListener = new CategoryDialogs.Listener() {
        @Override
        public void onSave(Category category, boolean isNew) {
            if (isNew) {
                repository.createCategory(category.kind, category.name, category.colorIndex, id -> {
                    selectedCategoryId = id;
                    pendingSelectCategoryId = id;
                });
            } else {
                repository.updateCategory(category, null);
            }
        }

        @Override
        public void onDelete(Category category) {
            repository.deleteCategory(category, () -> {
                if (selectedCategoryId == category.id) selectedCategoryId = 0;
            });
        }
    };

    private void rebuildChips() {
        rebuildingChips = true;
        categoryChips.removeAllViews();

        if (pendingSelectCategoryId != -1) {
            selectedCategoryId = pendingSelectCategoryId;
            pendingSelectCategoryId = -1;
        }
        boolean selectedExists = false;
        if (selectedCategoryId != 0) {
            for (Category category : categories) {
                if (category.id == selectedCategoryId) {
                    selectedExists = true;
                    break;
                }
            }
        }
        if (!selectedExists) selectedCategoryId = 0;

        Chip allChip = UiUtils.createFilterChip(requireContext(), "Все", true, -1);
        allChip.setId(View.generateViewId());
        allChip.setTag(0L);
        categoryChips.addView(allChip);

        Chip selectedChip = selectedCategoryId == 0 ? allChip : null;
        for (Category category : categories) {
            Chip chip = UiUtils.createFilterChip(requireContext(), category.name, true, category.colorIndex);
            chip.setId(View.generateViewId());
            chip.setTag(category.id);
            chip.setOnLongClickListener(v -> {
                CategoryDialogs.showEditor(requireContext(), category, Category.KIND_TASKS, categoryListener);
                return true;
            });
            categoryChips.addView(chip);
            if (category.id == selectedCategoryId) selectedChip = chip;
        }
        if (selectedChip == null) selectedChip = allChip;

        Chip addChip = UiUtils.createActionChip(requireContext(), "Категория", R.drawable.ic_add);
        addChip.setId(View.generateViewId());
        addChip.setOnClickListener(v -> CategoryDialogs.showEditor(
                requireContext(), null, Category.KIND_TASKS, categoryListener));
        categoryChips.addView(addChip);

        selectedChip.setChecked(true);
        rebuildingChips = false;
    }

    private void renderList() {
        if (!isAdded()) return;
        List<Task> roots = TaskLogic.roots(allTasks);
        List<Task> filtered = new ArrayList<>();
        for (Task root : roots) {
            if (selectedCategoryId == 0 || (root.categoryId != null && root.categoryId == selectedCategoryId)) {
                filtered.add(root);
            }
        }

        Map<Long, Category> categoryMap = new HashMap<>();
        for (Category category : categories) categoryMap.put(category.id, category);

        List<TaskListAdapter.Row> pinnedRows = new ArrayList<>();
        List<TaskListAdapter.Row> overdue = new ArrayList<>();
        List<TaskListAdapter.Row> today = new ArrayList<>();
        List<TaskListAdapter.Row> tomorrow = new ArrayList<>();
        List<TaskListAdapter.Row> later = new ArrayList<>();
        List<TaskListAdapter.Row> noDate = new ArrayList<>();
        List<TaskListAdapter.Row> closed = new ArrayList<>();
        List<TaskListAdapter.Row> overdueRows = overdue;
        List<TaskListAdapter.Row> todayRows = today;
        List<TaskListAdapter.Row> tomorrowRows = tomorrow;
        List<TaskListAdapter.Row> laterRows = later;
        List<TaskListAdapter.Row> noDateRows = noDate;
        List<TaskListAdapter.Row> closedRows = closed;

        LocalDate todayDate = LocalDate.now();
        LocalDate tomorrowDate = todayDate.plusDays(1);
        LocalDateTime now = LocalDateTime.now();

        for (Task root : filtered) {
            List<Task> subtasks = TaskLogic.subtasks(root, allTasks);
            TaskListAdapter.Row row = TaskListAdapter.Row.task(root);
            row.subtasks = subtasks;
            row.category = root.categoryId == null ? null : categoryMap.get(root.categoryId);
            row.closed = root.isClosed();

            if (root.isActive()) {
                TaskLogic.Due due = TaskLogic.nearestDue(root, allTasks);
                row.due = due;
                row.tone = TaskLogic.tone(root, due);
                row.stateLabel = TaskLogic.stateLabel(root, due);
                if (root.pinned) {
                    pinnedRows.add(row);
                } else if (due == null) {
                    noDateRows.add(row);
                } else if (due.sortAt().isBefore(now)) {
                    overdueRows.add(row);
                } else if (due.date.equals(todayDate)) {
                    todayRows.add(row);
                } else if (due.date.equals(tomorrowDate)) {
                    tomorrowRows.add(row);
                } else {
                    laterRows.add(row);
                }
            } else {
                TaskLogic.Due due = TaskLogic.nearestDueIncludingClosed(root, allTasks);
                row.due = due;
                row.tone = TaskLogic.tone(root, due);
                row.stateLabel = TaskLogic.stateLabel(root, due);
                closedRows.add(row);
            }
        }

        Comparator<TaskListAdapter.Row> comparator = (ra, rb) -> {
            if (ra.due == null && rb.due == null) return Long.compare(rb.task.id, ra.task.id);
            if (ra.due == null) return 1;
            if (rb.due == null) return -1;
            return ra.due.sortAt().compareTo(rb.due.sortAt());
        };
        Collections.sort(pinnedRows, comparator);
        Collections.sort(overdueRows, comparator);
        Collections.sort(todayRows, comparator);
        Collections.sort(tomorrowRows, comparator);
        Collections.sort(laterRows, comparator);
        Collections.sort(noDateRows, (a, b) -> Long.compare(b.task.updatedAt, a.task.updatedAt));
        Collections.sort(closedRows, (a, b) -> {
            if (a.task.pinned != b.task.pinned) return a.task.pinned ? -1 : 1;
            return Long.compare(b.task.updatedAt, a.task.updatedAt);
        });

        List<TaskListAdapter.Row> rows = new ArrayList<>();
        appendSection(rows, "ЗАКРЕПЛЁННЫЕ · " + pinnedRows.size(), pinnedRows, R.color.secondary);
        appendSection(rows, "ПРОСРОЧЕНО · " + overdueRows.size(), overdueRows, R.color.error);
        appendSection(rows, "СЕГОДНЯ · " + todayRows.size(), todayRows, R.color.secondary);
        appendSection(rows, "ЗАВТРА · " + tomorrowRows.size(), tomorrowRows, R.color.primary);
        appendSection(rows, "ПОЗЖЕ · " + laterRows.size(), laterRows, R.color.primary);
        appendSection(rows, "БЕЗ ДАТЫ · " + noDateRows.size(), noDateRows, R.color.onSurfaceVariant);
        appendSection(rows, "ЗАКРЫТЫЕ · " + closedRows.size(), closedRows, R.color.muted);

        adapter.submit(rows);
        emptyState.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void appendSection(List<TaskListAdapter.Row> rows, String header,
                               List<TaskListAdapter.Row> items, int colorRes) {
        if (items.isEmpty()) return;
        rows.add(TaskListAdapter.Row.header(header, colorRes));
        rows.addAll(items);
    }

    private void handleCheck(Task task, boolean checked) {
        if (task.status == Task.STATUS_CANCELED) {
            renderList();
            return;
        }
        List<Task> subtasks = TaskLogic.subtasks(task, allTasks);
        int activeSubtasks = 0;
        for (Task subtask : subtasks) {
            if (subtask.isActive()) activeSubtasks++;
        }

        if (checked && activeSubtasks > 0 && task.parentId == null) {
            new SecureMaterialAlertDialogBuilder(requireContext())
                    .setTitle("Закрыть задачу с подпунктами?")
                    .setMessage("Открытых подпунктов: " + activeSubtasks
                            + ". Они тоже будут отмечены выполненными.")
                    .setPositiveButton("Завершить всё", (dialog, which) -> {
                        Task copy = copyTask(task);
                        copy.status = Task.STATUS_DONE;
                        repository.saveTask(copy, null);
                    })
                    .setNegativeButton("Отмена", (dialog, which) -> renderList())
                    .setOnCancelListener(dialog -> renderList())
                    .show();
            return;
        }

        Task copy = copyTask(task);
        copy.status = checked ? Task.STATUS_DONE : Task.STATUS_OPEN;
        repository.saveTask(copy, null);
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

    private void openTask(long id) {
        Intent intent = new Intent(requireContext(), TaskEditActivity.class);
        if (id > 0) intent.putExtra(TaskEditActivity.EXTRA_TASK_ID, id);
        startActivity(intent);
    }
}
