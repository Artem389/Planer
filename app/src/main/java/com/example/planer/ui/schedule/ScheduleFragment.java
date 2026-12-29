package com.example.planer.ui.schedule;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.ScheduleEntry;
import com.example.planer.data.ScheduleException;
import com.example.planer.data.ScheduleTemplate;
import com.example.planer.data.Task;
import com.example.planer.ui.CategoryDialogs;
import com.example.planer.ui.tasks.TaskEditActivity;
import com.example.planer.util.DateUtils;
import com.example.planer.util.ScheduleRepeat;
import com.example.planer.util.TaskLogic;
import com.example.planer.util.UiUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ScheduleFragment extends Fragment {
    private static final String KEY_WEEK_START = "week_start";
    private static final String KEY_SELECTED_DATE = "selected_date";

    private PlannerRepository repository;
    private ChipGroup categoryChips;
    private TextView weekLabel;
    private TextView dayTitle;
    private TextView daySubtitle;
    private View scheduleContent;
    private View emptyState;
    private ScrollView weekScroll;
    private LinearLayout weekContainer;
    private LinearLayout weekdayStrip;
    private MaterialButton templateButton;

    private final List<Category> categories = new ArrayList<>();
    private final List<ScheduleEntry> entries = new ArrayList<>();
    private final List<ScheduleException> exceptions = new ArrayList<>();
    private final List<ScheduleTemplate> templates = new ArrayList<>();
    private final List<Task> tasks = new ArrayList<>();
    private LocalDate weekStart = DateUtils.mondayOf(LocalDate.now());
    private LocalDate selectedDate = LocalDate.now();
    private long selectedCategoryId = 0;
    private long pendingSelectCategoryId = -1;
    private boolean rebuildingChips = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_schedule, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = PlannerRepository.get(requireContext());
        if (savedInstanceState != null) {
            LocalDate savedWeek = DateUtils.parseDate(savedInstanceState.getString(KEY_WEEK_START));
            LocalDate savedDate = DateUtils.parseDate(savedInstanceState.getString(KEY_SELECTED_DATE));
            if (savedWeek != null) weekStart = savedWeek;
            if (savedDate != null) selectedDate = savedDate;
        }

        categoryChips = view.findViewById(R.id.scheduleCategoryChips);
        weekLabel = view.findViewById(R.id.weekLabel);
        dayTitle = view.findViewById(R.id.dayTitle);
        daySubtitle = view.findViewById(R.id.daySubtitle);
        scheduleContent = view.findViewById(R.id.scheduleContent);
        emptyState = view.findViewById(R.id.scheduleEmptyState);
        weekScroll = view.findViewById(R.id.weekScroll);
        weekContainer = view.findViewById(R.id.weekContainer);
        weekdayStrip = view.findViewById(R.id.weekdayStrip);
        templateButton = view.findViewById(R.id.templateButton);

        categoryChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (rebuildingChips) return;
            for (int id : checkedIds) {
                View chip = group.findViewById(id);
                if (chip != null && chip.getTag() instanceof Long) {
                    selectedCategoryId = (Long) chip.getTag();
                    renderWeek(true);
                    return;
                }
            }
        });

        view.findViewById(R.id.manageScheduleCategoriesButton).setOnClickListener(v ->
                CategoryDialogs.showManager(requireContext(), Category.KIND_SCHEDULE, categories, categoryListener));
        view.findViewById(R.id.createScheduleCategoryButton).setOnClickListener(v ->
                CategoryDialogs.showEditor(requireContext(), null, Category.KIND_SCHEDULE, categoryListener));
        view.findViewById(R.id.previousWeekButton).setOnClickListener(v -> shiftWeek(-1));
        view.findViewById(R.id.nextWeekButton).setOnClickListener(v -> shiftWeek(1));
        weekLabel.setOnClickListener(v -> {
            weekStart = DateUtils.mondayOf(LocalDate.now());
            selectedDate = LocalDate.now();
            renderWeek(true);
        });
        templateButton.setOnClickListener(v -> openTemplate());

        repository.categories(Category.KIND_SCHEDULE).observe(getViewLifecycleOwner(), list -> {
            categories.clear();
            categories.addAll(list);
            rebuildChips();
            renderWeek(false);
        });
        repository.scheduleEntries().observe(getViewLifecycleOwner(), list -> {
            entries.clear();
            entries.addAll(list);
            renderWeek(false);
        });
        repository.scheduleTemplates().observe(getViewLifecycleOwner(), list -> {
            templates.clear();
            templates.addAll(list);
            renderWeek(false);
        });
        repository.scheduleExceptions().observe(getViewLifecycleOwner(), list -> {
            exceptions.clear();
            exceptions.addAll(list);
            renderWeek(false);
        });
        repository.tasks().observe(getViewLifecycleOwner(), list -> {
            tasks.clear();
            tasks.addAll(list);
            renderWeek(false);
        });

        rebuildChips();
        renderWeek(true);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(KEY_WEEK_START, weekStart.toString());
        outState.putString(KEY_SELECTED_DATE, selectedDate.toString());
    }

    private void shiftWeek(int weeks) {
        int dayOfWeek = selectedDate.getDayOfWeek().getValue();
        weekStart = weekStart.plusWeeks(weeks);
        selectedDate = weekStart.plusDays(dayOfWeek - 1);
        renderWeek(true);
    }

    private final CategoryDialogs.Listener categoryListener = new CategoryDialogs.Listener() {
        @Override
        public void onSave(Category category, boolean isNew) {
            if (isNew) {
                repository.createCategory(category.kind, category.name, category.colorIndex, id -> {
                    selectedCategoryId = id;
                    pendingSelectCategoryId = id;
                    weekStart = DateUtils.mondayOf(LocalDate.now());
                    selectedDate = LocalDate.now();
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
                CategoryDialogs.showEditor(requireContext(), category, Category.KIND_SCHEDULE, categoryListener);
                return true;
            });
            categoryChips.addView(chip);
            if (category.id == selectedCategoryId) selectedChip = chip;
        }
        if (selectedChip == null) selectedChip = allChip;

        Chip addChip = UiUtils.createActionChip(requireContext(), "Категория", R.drawable.ic_add);
        addChip.setId(View.generateViewId());
        addChip.setOnClickListener(v -> CategoryDialogs.showEditor(
                requireContext(), null, Category.KIND_SCHEDULE, categoryListener));
        categoryChips.addView(addChip);

        selectedChip.setChecked(true);
        rebuildingChips = false;

        boolean hasCategories = !categories.isEmpty();
        scheduleContent.setVisibility(hasCategories ? View.VISIBLE : View.GONE);
        emptyState.setVisibility(hasCategories ? View.GONE : View.VISIBLE);
    }

    private void renderWeek(boolean resetScroll) {
        if (!isAdded() || weekContainer == null) return;
        boolean hasCategories = !categories.isEmpty();
        scheduleContent.setVisibility(hasCategories ? View.VISIBLE : View.GONE);
        emptyState.setVisibility(hasCategories ? View.GONE : View.VISIBLE);
        if (!hasCategories) {
            weekdayStrip.removeAllViews();
            weekContainer.removeAllViews();
            return;
        }
        ensureSelectedDateInWeek();
        int savedScroll = weekScroll.getScrollY();
        weekLabel.setText(DateUtils.weekRangeLabel(weekStart));
        rebuildWeekdayStrip();

        Map<Long, Category> categoryMap = new HashMap<>();
        for (Category category : categories) categoryMap.put(category.id, category);
        Map<String, ScheduleException> exceptionMap = new HashMap<>();
        for (ScheduleException exception : exceptions) {
            exceptionMap.put(exception.entryId + "|" + exception.date, exception);
        }
        Map<String, Task> taskMap = new HashMap<>();
        for (Task task : tasks) {
            if (task.scheduleEntryId != null && task.scheduleDate != null) {
                taskMap.putIfAbsent(task.scheduleEntryId + "|" + task.scheduleDate, task);
            }
        }

        LocalDate date = selectedDate;
        dayTitle.setText(DateUtils.capitalize(DateUtils.dayName(date)) + ", "
                + DateUtils.formatDate(date));
        List<ScheduleOccurrence> occurrences = buildOccurrences(date, categoryMap, exceptionMap);
        for (ScheduleOccurrence occurrence : occurrences) {
            occurrence.task = taskMap.get(occurrence.entry.id + "|" + date);
        }
        daySubtitle.setText(eventCountLabel(occurrences.size()));

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        weekContainer.removeAllViews();
        if (occurrences.isEmpty()) {
            addEmptyDayCard(inflater);
        } else {
            View card = inflater.inflate(R.layout.view_schedule_day_card, weekContainer, false);
            LinearLayout rows = card.findViewById(R.id.scheduleDayRows);
            if (selectedCategoryId == 0) {
                for (Category category : categories) {
                    List<ScheduleOccurrence> group = new ArrayList<>();
                    for (ScheduleOccurrence occurrence : occurrences) {
                        if (occurrence.category.id == category.id) group.add(occurrence);
                    }
                    if (group.isEmpty()) continue;
                    UiUtils.addCategoryHeader(rows, category);
                    addOccurrenceRows(inflater, rows, group);
                }
            } else {
                addOccurrenceRows(inflater, rows, occurrences);
            }
            weekContainer.addView(card);
        }

        if (resetScroll) {
            weekScroll.post(() -> weekScroll.scrollTo(0, 0));
        } else {
            weekScroll.post(() -> weekScroll.scrollTo(0, savedScroll));
        }
    }

    private void addOccurrenceRows(LayoutInflater inflater, LinearLayout rows,
                                   List<ScheduleOccurrence> occurrences) {
        for (int i = 0; i < occurrences.size(); i++) {
            if (i > 0) rows.addView(createDivider(inflater, rows));
            View entryView = inflater.inflate(R.layout.item_schedule_entry, rows, false);
            bindOccurrence(entryView, occurrences.get(i));
            rows.addView(entryView);
        }
    }

    private String eventCountLabel(int count) {
        if (count == 0) return "Событий нет";
        int mod10 = count % 10;
        int mod100 = count % 100;
        if (mod10 == 1 && mod100 != 11) return count + " событие";
        if (mod10 >= 2 && mod10 <= 4 && (mod100 < 12 || mod100 > 14)) return count + " события";
        return count + " событий";
    }

    private void ensureSelectedDateInWeek() {
        LocalDate weekEnd = weekStart.plusDays(6);
        if (selectedDate.isBefore(weekStart) || selectedDate.isAfter(weekEnd)) {
            LocalDate today = LocalDate.now();
            if (!today.isBefore(weekStart) && !today.isAfter(weekEnd)) selectedDate = today;
            else selectedDate = weekStart;
        }
    }

    private void rebuildWeekdayStrip() {
        weekdayStrip.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        LocalDate today = LocalDate.now();
        Set<LocalDate> datesWithTasks = new HashSet<>();
        for (Task task : tasks) {
            LocalDate dueDate = DateUtils.parseDate(task.dueDate);
            if (dueDate != null) datesWithTasks.add(dueDate);
        }
        for (int i = 0; i < 7; i++) {
            LocalDate date = weekStart.plusDays(i);
            View cell = inflater.inflate(R.layout.item_weekday, weekdayStrip, false);
            TextView name = cell.findViewById(R.id.weekdayName);
            TextView dateView = cell.findViewById(R.id.weekdayDate);
            View todayDot = cell.findViewById(R.id.weekdayTodayDot);
            View taskDot = cell.findViewById(R.id.weekdayTaskDot);
            MaterialCardView card = (MaterialCardView) cell;
            boolean selected = date.equals(selectedDate);
            name.setText(DateUtils.dayShort(date));
            dateView.setText(String.valueOf(date.getDayOfMonth()));
            int background = selected
                    ? ContextCompat.getColor(requireContext(), R.color.primaryContainer)
                    : android.graphics.Color.TRANSPARENT;
            card.setCardBackgroundColor(background);
            int nameColor = selected
                    ? ContextCompat.getColor(requireContext(), R.color.primary)
                    : ContextCompat.getColor(requireContext(), R.color.onSurfaceVariant);
            int dateColor = selected
                    ? ContextCompat.getColor(requireContext(), R.color.onPrimaryContainer)
                    : ContextCompat.getColor(requireContext(), R.color.onSurface);
            name.setTextColor(nameColor);
            dateView.setTextColor(dateColor);
            todayDot.setVisibility(date.equals(today) ? View.VISIBLE : View.GONE);
            taskDot.setVisibility(datesWithTasks.contains(date) ? View.VISIBLE : View.GONE);
            cell.setOnClickListener(v -> {
                selectedDate = date;
                renderWeek(true);
            });
            weekdayStrip.addView(cell);
        }
    }

    private View createDivider(LayoutInflater inflater, ViewGroup parent) {
        View divider = new View(requireContext());
        divider.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.outlineVariant));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiUtils.dp(requireContext(), 1));
        int margin = UiUtils.dp(requireContext(), 12);
        params.setMarginStart(margin);
        params.setMarginEnd(margin);
        divider.setLayoutParams(params);
        return divider;
    }

    private void addEmptyDayCard(LayoutInflater inflater) {
        View card = inflater.inflate(R.layout.view_schedule_day_card, weekContainer, false);
        LinearLayout rows = card.findViewById(R.id.scheduleDayRows);
        TextView empty = new TextView(requireContext());
        empty.setText("На этот день в выбранных шаблонах нет событий");
        empty.setTextAppearance(R.style.TextAppearance_Planer_Body);
        empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.onSurfaceVariant));
        int padding = UiUtils.dp(requireContext(), 12);
        empty.setPadding(padding, padding, padding, UiUtils.dp(requireContext(), 4));
        rows.addView(empty);
        MaterialButton openTemplate = (MaterialButton) inflater.inflate(
                R.layout.view_small_text_button, rows, false);
        openTemplate.setText("Открыть шаблоны");
        openTemplate.setIconResource(R.drawable.ic_edit);
        openTemplate.setOnClickListener(v -> openTemplate());
        rows.addView(openTemplate);
        weekContainer.addView(card);
    }

    private List<ScheduleOccurrence> buildOccurrences(LocalDate date,
                                                      Map<Long, Category> categoryMap,
                                                      Map<String, ScheduleException> exceptionMap) {
        List<ScheduleOccurrence> result = new ArrayList<>();
        int dayOfWeek = date.getDayOfWeek().getValue();
        for (ScheduleEntry entry : entries) {
            if (entry.dayOfWeek != dayOfWeek) continue;
            if (selectedCategoryId != 0 && entry.categoryId != selectedCategoryId) continue;
            if (entry.templateId != null && !templateEnabled(entry.templateId)) continue;
            if (!ScheduleRepeat.occursOn(entry, date)) continue;
            Category category = categoryMap.get(entry.categoryId);
            if (category == null) continue;
            ScheduleException exception = exceptionMap.get(entry.id + "|" + date);
            if (exception != null && exception.canceled) continue;

            ScheduleOccurrence occurrence = new ScheduleOccurrence();
            occurrence.entry = entry;
            occurrence.exception = exception;
            occurrence.category = category;
            occurrence.date = date;
            if (exception != null) {
                occurrence.title = exception.title;
                occurrence.startTime = exception.startTime;
                occurrence.endTime = exception.endTime;
                occurrence.note = exception.note;
            } else {
                occurrence.title = entry.title;
                occurrence.startTime = entry.startTime;
                occurrence.endTime = entry.endTime;
                occurrence.note = entry.note;
            }
            result.add(occurrence);
        }

        result.sort((a, b) -> {
            String sa = a.startTime == null ? "99:99" : a.startTime;
            String sb = b.startTime == null ? "99:99" : b.startTime;
            int byTime = sa.compareTo(sb);
            if (byTime != 0) return byTime;
            int byTitle = com.example.planer.util.RichText.toPlain(a.title)
                    .compareToIgnoreCase(com.example.planer.util.RichText.toPlain(b.title));
            if (byTitle != 0) return byTitle;
            return Long.compare(a.entry.id, b.entry.id);
        });

        for (int i = 0; i < result.size(); i++) {
            for (int j = i + 1; j < result.size(); j++) {
                if (overlaps(result.get(i), result.get(j))) {
                    result.get(i).overlaps = true;
                    result.get(j).overlaps = true;
                }
            }
        }
        return result;
    }

    private boolean overlaps(ScheduleOccurrence a, ScheduleOccurrence b) {
        if (a.startTime == null || b.startTime == null) return false;
        String aEnd = a.endTime == null ? a.startTime : a.endTime;
        String bEnd = b.endTime == null ? b.startTime : b.endTime;
        if (a.startTime.equals(b.startTime)) return true;
        boolean aPoint = aEnd.equals(a.startTime);
        boolean bPoint = bEnd.equals(b.startTime);
        if (aPoint && bPoint) return false;
        if (aPoint) return b.startTime.compareTo(a.startTime) <= 0 && a.startTime.compareTo(bEnd) < 0;
        if (bPoint) return a.startTime.compareTo(b.startTime) <= 0 && b.startTime.compareTo(aEnd) < 0;
        return a.startTime.compareTo(bEnd) < 0 && b.startTime.compareTo(aEnd) < 0;
    }

    private void bindOccurrence(View view, ScheduleOccurrence occurrence) {
        TextView start = view.findViewById(R.id.entryStart);
        TextView end = view.findViewById(R.id.entryEnd);
        TextView title = view.findViewById(R.id.entryTitle);
        TextView overlap = view.findViewById(R.id.entryOverlap);
        View dot = view.findViewById(R.id.entryCategoryDot);
        TextView addHint = view.findViewById(R.id.entryAddHint);
        View taskRow = view.findViewById(R.id.entryTaskRow);
        android.widget.CheckBox taskCheck = view.findViewById(R.id.entryTaskCheck);
        TextView taskTitle = view.findViewById(R.id.entryTaskTitle);
        View edit = view.findViewById(R.id.entryEditTemplate);

        start.setText(occurrence.startTime == null ? "—" : occurrence.startTime);
        end.setText(occurrence.endTime == null ? "" : occurrence.endTime);
        end.setVisibility(occurrence.endTime == null ? View.GONE : View.VISIBLE);
        title.setText(com.example.planer.util.RichText.fromStored(occurrence.title));
        dot.setBackground(UiUtils.circle(
                UiUtils.categoryColor(occurrence.category.colorIndex), 6, requireContext()));
        overlap.setVisibility(occurrence.overlaps ? View.VISIBLE : View.GONE);
        overlap.setContentDescription("Пересечение с другим событием");

        Task task = occurrence.task;
        if (task == null) {
            addHint.setVisibility(View.VISIBLE);
            taskRow.setVisibility(View.GONE);
        } else {
            addHint.setVisibility(View.GONE);
            taskRow.setVisibility(View.VISIBLE);
            taskTitle.setText(com.example.planer.util.RichText.fromStored(task.title));
            boolean closed = task.isClosed();
            UiUtils.setStrikeThrough(taskTitle, closed);
            taskTitle.setAlpha(task.status == Task.STATUS_CANCELED ? 0.55f : 1f);
            taskCheck.setOnCheckedChangeListener(null);
            taskCheck.setEnabled(task.status != Task.STATUS_CANCELED);
            taskCheck.setChecked(task.status == Task.STATUS_DONE);
            taskCheck.setContentDescription(task.status == Task.STATUS_DONE
                    ? "Вернуть задачу в работу" : "Отметить задачу выполненной");
            taskCheck.setOnCheckedChangeListener((buttonView, isChecked) ->
                    toggleTask(task, isChecked));
        }

        view.setOnClickListener(v -> openTask(occurrence));
        edit.setOnClickListener(v -> ScheduleEntryDialog.show(
                requireContext(), repository, categories, occurrence.entry.categoryId,
                occurrence.entry.templateId == null ? 0 : occurrence.entry.templateId,
                occurrence.entry.dayOfWeek, occurrence.entry));
    }

    private void toggleTask(Task task, boolean checked) {
        if (task.status == Task.STATUS_CANCELED) {
            renderWeek(false);
            return;
        }
        int activeSubtasks = 0;
        for (Task subtask : TaskLogic.subtasks(task, tasks)) {
            if (subtask.isActive()) activeSubtasks++;
        }
        if (checked && activeSubtasks > 0 && task.parentId == null) {
            new SecureMaterialAlertDialogBuilder(requireContext())
                    .setTitle("Закрыть задачу с подпунктами?")
                    .setMessage("Открытых подпунктов: " + activeSubtasks
                            + ". Они тоже будут отмечены выполненными.")
                    .setPositiveButton("Завершить всё", (dialog, which) -> saveTaskStatus(task, true))
                    .setNegativeButton("Отмена", (dialog, which) -> renderWeek(false))
                    .setOnCancelListener(dialog -> renderWeek(false))
                    .show();
            return;
        }
        saveTaskStatus(task, checked);
    }

    private void saveTaskStatus(Task task, boolean done) {
        Task copy = copyTask(task);
        copy.status = done ? Task.STATUS_DONE : Task.STATUS_OPEN;
        repository.saveTask(copy, null);
    }

    private void openTask(ScheduleOccurrence occurrence) {
        Intent intent = new Intent(requireContext(), TaskEditActivity.class);
        if (occurrence.task != null) {
            intent.putExtra(TaskEditActivity.EXTRA_TASK_ID, occurrence.task.id);
        } else {
            intent.putExtra(TaskEditActivity.EXTRA_SCHEDULE_ENTRY_ID, occurrence.entry.id);
            intent.putExtra(TaskEditActivity.EXTRA_SCHEDULE_DATE, occurrence.date.toString());
            if (occurrence.startTime != null) {
                intent.putExtra(TaskEditActivity.EXTRA_SCHEDULE_TIME, occurrence.startTime);
            }
        }
        intent.putExtra(TaskEditActivity.EXTRA_SCHEDULE_TITLE, occurrence.title);
        startActivity(intent);
    }

    private boolean templateEnabled(long templateId) {
        if (templates.isEmpty()) return true;
        for (ScheduleTemplate template : templates) {
            if (template.id == templateId) return template.enabled;
        }
        return true;
    }

    private void openTemplate() {
        if (categories.isEmpty()) return;
        startActivity(new Intent(requireContext(), ScheduleTemplatesActivity.class));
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
