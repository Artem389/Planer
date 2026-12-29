package com.example.planer.ui.calendar;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.GridLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.Task;
import com.example.planer.ui.SecureActivity;
import com.example.planer.ui.tasks.TaskEditActivity;
import com.example.planer.util.DateUtils;
import com.example.planer.util.TaskLogic;
import com.example.planer.util.UiUtils;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CalendarActivity extends SecureActivity {
    private PlannerRepository repository;
    private TextView headerDate;
    private TextView monthLabel;
    private TextView selectedDateView;
    private GridLayout monthGrid;
    private CalendarAdapter adapter;
    private View emptyAgenda;

    private LocalDate selectedDate = LocalDate.now();
    private YearMonth displayedMonth = YearMonth.from(selectedDate);
    private final List<Task> allTasks = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();
    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private final Runnable timeTicker = new Runnable() {
        @Override
        public void run() {
            updateTopDate();
            updateHeader();
            renderMonth();
            renderAgenda();
            timeHandler.postDelayed(this, 30000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_calendar);
        repository = PlannerRepository.get(this);

        headerDate = findViewById(R.id.headerDate);
        findViewById(R.id.backButton).setOnClickListener(v -> finish());
        monthLabel = findViewById(R.id.monthLabel);
        monthGrid = findViewById(R.id.monthGrid);
        selectedDateView = findViewById(R.id.selectedDate);
        emptyAgenda = findViewById(R.id.emptyAgenda);
        ImageButton previousMonth = findViewById(R.id.previousMonthButton);
        ImageButton nextMonth = findViewById(R.id.nextMonthButton);

        RecyclerView agenda = findViewById(R.id.agendaList);
        agenda.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CalendarAdapter(this, event -> {
            Intent intent = new Intent(this, TaskEditActivity.class);
            intent.putExtra(TaskEditActivity.EXTRA_TASK_ID, event.task.id);
            startActivity(intent);
        });
        agenda.setAdapter(adapter);

        previousMonth.setOnClickListener(v -> shiftMonth(-1));
        nextMonth.setOnClickListener(v -> shiftMonth(1));
        findViewById(R.id.todayButton).setOnClickListener(v -> {
            selectedDate = LocalDate.now();
            displayedMonth = YearMonth.from(selectedDate);
            renderMonth();
            updateHeader();
            renderAgenda();
        });

        updateTopDate();
        updateHeader();
        renderMonth();
        renderAgenda();

        repository.tasks().observe(this, tasks -> {
            allTasks.clear();
            allTasks.addAll(tasks);
            renderMonth();
            renderAgenda();
        });
        repository.categories(Category.KIND_TASKS).observe(this, list -> {
            categories.clear();
            categories.addAll(list);
            renderMonth();
            renderAgenda();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        timeHandler.removeCallbacks(timeTicker);
        timeHandler.post(timeTicker);
    }

    @Override
    protected void onPause() {
        timeHandler.removeCallbacks(timeTicker);
        super.onPause();
    }

    private void shiftMonth(int delta) {
        displayedMonth = displayedMonth.plusMonths(delta);
        int desiredDay = Math.min(selectedDate.getDayOfMonth(), displayedMonth.lengthOfMonth());
        selectedDate = displayedMonth.atDay(desiredDay);
        renderMonth();
        updateHeader();
        renderAgenda();
    }

    private void updateTopDate() {
        LocalDate today = LocalDate.now();
        headerDate.setText(DateUtils.dayName(today).toUpperCase(DateUtils.RU)
                + " · " + DateUtils.formatDate(today).toUpperCase(DateUtils.RU));
    }

    private void updateHeader() {
        selectedDateView.setText(DateUtils.dayName(selectedDate) + ", "
                + (selectedDate.getYear() == LocalDate.now().getYear()
                ? DateUtils.formatDate(selectedDate)
                : DateUtils.formatDateWithYear(selectedDate)));
    }

    private void renderMonth() {
        monthLabel.setText(DateUtils.monthYearLabel(displayedMonth));
        Map<LocalDate, List<Integer>> dotsByDate = buildDotsByDate();

        monthGrid.removeAllViews();
        LocalDate first = displayedMonth.atDay(1);
        int offset = first.getDayOfWeek().getValue() - 1;
        LocalDate start = first.minusDays(offset);

        for (int i = 0; i < 42; i++) {
            LocalDate date = start.plusDays(i);
            boolean inMonth = YearMonth.from(date).equals(displayedMonth);
            boolean selected = date.equals(selectedDate);
            boolean today = date.equals(LocalDate.now());

            View dayView = getLayoutInflater().inflate(R.layout.item_calendar_day, monthGrid, false);
            TextView number = dayView.findViewById(R.id.dayNumber);
            LinearLayout dots = dayView.findViewById(R.id.dayDots);

            number.setText(String.valueOf(date.getDayOfMonth()));
            dayView.setAlpha(inMonth ? 1f : 0.38f);

            if (selected) {
                GradientDrawable circle = new GradientDrawable();
                circle.setShape(GradientDrawable.OVAL);
                circle.setColor(ContextCompat.getColor(this, R.color.primary));
                number.setBackground(circle);
                number.setTextColor(ContextCompat.getColor(this, R.color.onPrimary));
            } else {
                number.setBackground(null);
                int color = today
                        ? ContextCompat.getColor(this, R.color.secondary)
                        : ContextCompat.getColor(this, R.color.onSurface);
                number.setTextColor(color);
            }

            List<Integer> dotsColors = dotsByDate.get(date);
            if (dotsColors != null) {
                int count = Math.min(3, dotsColors.size());
                for (int j = 0; j < count; j++) {
                    View dot = new View(this);
                    GradientDrawable dotDrawable = new GradientDrawable();
                    dotDrawable.setShape(GradientDrawable.OVAL);
                    dotDrawable.setColor(dotsColors.get(j));
                    dot.setBackground(dotDrawable);
                    LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                            UiUtils.dp(this, 4), UiUtils.dp(this, 4));
                    dotParams.setMargins(UiUtils.dp(this, 1), 0, UiUtils.dp(this, 1), 0);
                    dots.addView(dot, dotParams);
                }
            }

            dayView.setContentDescription(DateUtils.dayName(date) + ", "
                    + DateUtils.formatDateWithYear(date));
            dayView.setOnClickListener(v -> {
                selectedDate = date;
                if (!YearMonth.from(date).equals(displayedMonth)) {
                    displayedMonth = YearMonth.from(date);
                    renderMonth();
                } else {
                    renderMonth();
                }
                updateHeader();
                renderAgenda();
            });

            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = 0;
            params.height = UiUtils.dp(this, 46);
            params.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            params.rowSpec = GridLayout.spec(GridLayout.UNDEFINED);
            monthGrid.addView(dayView, params);
        }
    }

    private Map<LocalDate, List<Integer>> buildDotsByDate() {
        Map<Long, Category> categoryMap = new HashMap<>();
        for (Category category : categories) categoryMap.put(category.id, category);
        Map<LocalDate, List<Integer>> result = new HashMap<>();
        for (Task task : allTasks) {
            LocalDate date = DateUtils.parseDate(task.dueDate);
            if (date == null) continue;
            Task root = TaskLogic.rootOf(task, allTasks);
            if (root == null) continue;
            Category category = root.categoryId == null ? null : categoryMap.get(root.categoryId);
            int color = category == null
                    ? ContextCompat.getColor(this, R.color.primary)
                    : UiUtils.categoryColor(category.colorIndex);
            List<Integer> colors = result.get(date);
            if (colors == null) {
                colors = new ArrayList<>();
                result.put(date, colors);
            }
            if (!colors.contains(color) && colors.size() < 3) colors.add(color);
        }
        return result;
    }

    private void renderAgenda() {
        Map<Long, Category> categoryMap = new HashMap<>();
        for (Category category : categories) categoryMap.put(category.id, category);

        List<CalendarAdapter.Event> events = new ArrayList<>();
        String selected = selectedDate.toString();
        for (Task task : allTasks) {
            if (task.dueDate == null || !task.dueDate.equals(selected)) continue;
            Task root = TaskLogic.rootOf(task, allTasks);
            if (root == null) continue;
            CalendarAdapter.Event event = new CalendarAdapter.Event();
            event.task = task;
            event.root = root;
            event.category = root.categoryId == null ? null : categoryMap.get(root.categoryId);
            event.subtitle = task.parentId == null
                    ? (event.category == null ? "Без категории" : event.category.name)
                    : "Подпункт: " + com.example.planer.util.RichText.toPlain(task.title);
            event.stateLabel = TaskLogic.stateLabel(task, TaskLogic.ownDue(task));
            event.tone = TaskLogic.tone(task, TaskLogic.ownDue(task));
            event.closed = task.isClosed();
            events.add(event);
        }
        events.sort((a, b) -> {
            String ta = a.task.dueTime == null ? "" : a.task.dueTime;
            String tb = b.task.dueTime == null ? "" : b.task.dueTime;
            int byTime = ta.compareTo(tb);
            if (byTime != 0) return byTime;
            return com.example.planer.util.RichText.toPlain(a.root.title)
                    .compareToIgnoreCase(com.example.planer.util.RichText.toPlain(b.root.title));
        });

        adapter.submit(events);
        emptyAgenda.setVisibility(events.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
