package com.example.planer.ui.schedule;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.ScheduleEntry;
import com.example.planer.ui.CategoryDialogs;
import com.example.planer.ui.SecureActivity;
import com.example.planer.util.DateUtils;
import com.example.planer.util.ScheduleRepeat;
import com.example.planer.util.UiUtils;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class ScheduleTemplateActivity extends SecureActivity {
    public static final String EXTRA_DEFAULT_CATEGORY_ID = "default_category_id";
    public static final String EXTRA_TEMPLATE_ID = "template_id";

    private static final String[] DAY_NAMES = {
            "Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"
    };

    private PlannerRepository repository;
    private LinearLayout daysContainer;
    private MaterialToolbar toolbar;
    private long templateId;
    private long preferredCategoryId;
    private final List<ScheduleEntry> entries = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_schedule_template);
        repository = PlannerRepository.get(this);
        preferredCategoryId = getIntent().getLongExtra(EXTRA_DEFAULT_CATEGORY_ID, 0);
        templateId = getIntent().getLongExtra(EXTRA_TEMPLATE_ID, 0);

        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        daysContainer = findViewById(R.id.templateDaysContainer);

        findViewById(R.id.templateCategoriesButton).setOnClickListener(v ->
                CategoryDialogs.showManager(this, Category.KIND_SCHEDULE, categories, categoryListener));

        repository.scheduleEntries().observe(this, list -> {
            entries.clear();
            entries.addAll(list);
            render();
        });
        repository.scheduleTemplates().observe(this, list -> {
            if (templateId == 0 && !list.isEmpty()) templateId = list.get(0).id;
            for (com.example.planer.data.ScheduleTemplate template : list) {
                if (template.id == templateId) {
                    toolbar.setTitle(template.name);
                    toolbar.setSubtitle(template.enabled ? "включён" : "выключен");
                    break;
                }
            }
            render();
        });
        repository.categories(Category.KIND_SCHEDULE).observe(this, list -> {
            categories.clear();
            categories.addAll(list);
            if (preferredCategoryId != 0 && findCategory(preferredCategoryId) == null) {
                preferredCategoryId = 0;
            }
            render();
        });
    }

    private final CategoryDialogs.Listener categoryListener = new CategoryDialogs.Listener() {
        @Override
        public void onSave(Category category, boolean isNew) {
            if (isNew) {
                repository.createCategory(category.kind, category.name, category.colorIndex, id -> {
                    preferredCategoryId = id;
                });
            } else {
                repository.updateCategory(category, null);
            }
        }

        @Override
        public void onDelete(Category category) {
            repository.deleteCategory(category, () -> {
                if (preferredCategoryId == category.id) preferredCategoryId = 0;
            });
        }
    };

    private Category findCategory(long id) {
        for (Category category : categories) {
            if (category.id == id) return category;
        }
        return null;
    }

    private void render() {
        if (daysContainer == null) return;
        daysContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        if (categories.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Сначала создайте категорию для событий.");
            empty.setTextAppearance(R.style.TextAppearance_Planer_Body);
            empty.setGravity(android.view.Gravity.CENTER);
            int padding = UiUtils.dp(this, 16);
            empty.setPadding(padding, padding, padding, padding);
            daysContainer.addView(empty);
            MaterialButton create = (MaterialButton) inflater.inflate(
                    R.layout.view_small_text_button, daysContainer, false);
            create.setText("Создать категорию");
            create.setIconResource(R.drawable.ic_add);
            create.setOnClickListener(v -> CategoryDialogs.showEditor(
                    this, null, Category.KIND_SCHEDULE, categoryListener));
            daysContainer.addView(create);
            return;
        }

        for (int day = 1; day <= 7; day++) {
            final int dayOfWeek = day;
            View dayView = inflater.inflate(R.layout.view_template_day, daysContainer, false);
            TextView dayName = dayView.findViewById(R.id.templateDayName);
            LinearLayout rows = dayView.findViewById(R.id.templateDayRows);
            dayName.setText(DAY_NAMES[day - 1].toUpperCase(DateUtils.RU));

            List<ScheduleEntry> dayEntries = new ArrayList<>();
            for (ScheduleEntry entry : entries) {
                if (entry.dayOfWeek != day) continue;
                if (entry.templateId != null && templateId != 0 && entry.templateId != templateId) continue;
                dayEntries.add(entry);
            }
            dayEntries.sort(Comparator
                    .comparing((ScheduleEntry entry) -> entry.startTime == null ? "99:99" : entry.startTime)
                    .thenComparing(entry -> entry.title, String.CASE_INSENSITIVE_ORDER)
                    .thenComparingLong(entry -> entry.id));

            for (Category category : categories) {
                List<ScheduleEntry> group = new ArrayList<>();
                for (ScheduleEntry entry : dayEntries) {
                    if (entry.categoryId == category.id) group.add(entry);
                }
                if (group.isEmpty()) continue;
                UiUtils.addCategoryHeader(rows, category);
                for (ScheduleEntry entry : group) {
                    addEntryRow(inflater, rows, dayOfWeek, entry);
                }
            }

            final long defaultCategoryId = preferredCategoryId != 0
                    ? preferredCategoryId : categories.get(0).id;
            dayView.findViewById(R.id.templateAddDayButton).setOnClickListener(v ->
                    ScheduleEntryDialog.show(this, repository, categories,
                            defaultCategoryId, templateId, dayOfWeek, null));
            daysContainer.addView(dayView);
        }
    }

    private void addEntryRow(LayoutInflater inflater, LinearLayout rows,
                             int dayOfWeek, ScheduleEntry entry) {
        View row = inflater.inflate(R.layout.item_schedule_template, rows, false);
        TextView start = row.findViewById(R.id.templateStart);
        TextView end = row.findViewById(R.id.templateEnd);
        TextView title = row.findViewById(R.id.templateTitle);
        TextView repeat = row.findViewById(R.id.templateRepeat);
        start.setText(entry.startTime == null ? "—" : entry.startTime);
        end.setText(entry.endTime == null ? "" : entry.endTime);
        end.setVisibility(entry.endTime == null ? View.GONE : View.VISIBLE);
        title.setText(com.example.planer.util.RichText.fromStored(entry.title));
        repeat.setText(repeatCaption(entry));
        View.OnClickListener edit = v ->
                ScheduleEntryDialog.show(this, repository, categories,
                        entry.categoryId, templateId, dayOfWeek, entry);
        row.setOnClickListener(edit);
        row.findViewById(R.id.templateEdit).setOnClickListener(edit);
        rows.addView(row);
    }

    private String repeatCaption(ScheduleEntry entry) {
        StringBuilder caption = new StringBuilder(ScheduleRepeat.lowerLabel(entry.repeatWeeks));
        if (entry.repeatWeeks > 1) {
            LocalDate anchor = DateUtils.parseDate(entry.anchorDate);
            if (anchor != null) caption.append(", с ").append(DateUtils.formatDate(anchor));
        }
        return caption.toString();
    }
}
