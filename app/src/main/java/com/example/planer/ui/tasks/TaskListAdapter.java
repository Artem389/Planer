package com.example.planer.ui.tasks;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.Task;
import com.example.planer.util.RichText;
import com.example.planer.util.TaskLogic;
import com.example.planer.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

public class TaskListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int TYPE_HEADER = 0;
    private static final int TYPE_TASK = 1;

    public static class Row {
        public int type;
        public String header;
        public int headerColorRes;
        public Task task;
        public TaskLogic.Due due;
        public Category category;
        public List<Task> subtasks = new ArrayList<>();
        public int tone;
        public String stateLabel;
        public boolean closed;

        public static Row header(String text, int headerColorRes) {
            Row row = new Row();
            row.type = TYPE_HEADER;
            row.header = text;
            row.headerColorRes = headerColorRes;
            return row;
        }

        public static Row task(Task task) {
            Row row = new Row();
            row.type = TYPE_TASK;
            row.task = task;
            return row;
        }
    }

    public interface Listener {
        void onTaskClick(Task task);

        void onCheckChanged(Task task, boolean checked);

        void onPinToggle(Task task);
    }

    private final Context context;
    private final Listener listener;
    private List<Row> rows = new ArrayList<>();

    public TaskListAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<Row> rows) {
        this.rows = rows == null ? new ArrayList<>() : rows;
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).type;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(context);
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(inflater.inflate(R.layout.item_section_header, parent, false));
        }
        return new TaskHolder(inflater.inflate(R.layout.item_task, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Row row = rows.get(position);
        if (holder instanceof HeaderHolder) {
            HeaderHolder headerHolder = (HeaderHolder) holder;
            headerHolder.title.setText(row.header);
            int headerColor = ContextCompat.getColor(context,
                    row.headerColorRes == 0 ? R.color.onSurfaceVariant : row.headerColorRes);
            headerHolder.title.setTextColor(headerColor);
            headerHolder.dash.setBackgroundTintList(ColorStateList.valueOf(headerColor));
            return;
        }

        TaskHolder taskHolder = (TaskHolder) holder;
        Task task = row.task;
        taskHolder.title.setText(RichText.fromStored(task.title));
        boolean closed = task.isClosed();
        UiUtils.setStrikeThrough(taskHolder.title, closed);
        taskHolder.itemView.setAlpha(closed ? 0.58f : 1f);
        taskHolder.itemView.setOnClickListener(v -> listener.onTaskClick(task));

        boolean showPin = task.isActive();
        taskHolder.pin.setVisibility(showPin ? View.VISIBLE : View.GONE);
        if (showPin) {
            taskHolder.pin.setColorFilter(ContextCompat.getColor(context,
                    task.pinned ? R.color.secondary : R.color.onSurfaceVariant));
            taskHolder.pin.setAlpha(task.pinned ? 1f : 0.55f);
            taskHolder.pin.setContentDescription(task.pinned
                    ? "Открепить задачу" : "Закрепить задачу");
            taskHolder.pin.setOnClickListener(v -> listener.onPinToggle(task));
        } else {
            taskHolder.pin.setOnClickListener(null);
        }

        taskHolder.check.setOnCheckedChangeListener(null);
        taskHolder.check.setEnabled(task.status != Task.STATUS_CANCELED);
        taskHolder.check.setChecked(task.status == Task.STATUS_DONE);
        taskHolder.check.setContentDescription(task.status == Task.STATUS_DONE
                ? "Вернуть задачу в работу" : "Отметить задачу выполненной");
        taskHolder.check.setOnCheckedChangeListener((buttonView, isChecked) ->
                listener.onCheckChanged(task, isChecked));

        if (row.category == null) {
            taskHolder.categoryDot.setVisibility(View.GONE);
            taskHolder.categoryName.setText(task.scheduleEntryId != null ? "Расписание" : "Без категории");
            taskHolder.categoryRail.setBackgroundColor(ContextCompat.getColor(context, R.color.primaryContainer));
        } else {
            taskHolder.categoryDot.setVisibility(View.VISIBLE);
            int categoryColor = UiUtils.categoryColor(row.category.colorIndex);
            taskHolder.categoryDot.setBackground(UiUtils.circle(categoryColor, 7, context));
            taskHolder.categoryRail.setBackgroundColor(categoryColor);
            taskHolder.categoryName.setText(row.category.name);
        }

        if (row.due == null) {
            taskHolder.due.setText("Без даты");
            taskHolder.due.setTextColor(ContextCompat.getColor(context, R.color.onSurfaceVariant));
            taskHolder.due.setBackground(null);
            taskHolder.due.setPadding(0, 0, 0, 0);
        } else {
            taskHolder.due.setText(TaskLogic.dueLabel(row.due));
            int pillBackground;
            int pillText;
            if (row.tone == TaskLogic.TONE_OVERDUE) {
                pillBackground = R.color.errorContainer;
                pillText = R.color.error;
            } else if (closed) {
                pillBackground = R.color.surfaceVariant;
                pillText = R.color.onSurfaceVariant;
            } else {
                pillBackground = R.color.primaryContainer;
                pillText = R.color.onPrimaryContainer;
            }
            taskHolder.due.setBackgroundResource(R.drawable.bg_due_pill);
            taskHolder.due.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, pillBackground)));
            taskHolder.due.setTextColor(ContextCompat.getColor(context, pillText));
            int h = UiUtils.dp(context, 9);
            int v = UiUtils.dp(context, 4);
            taskHolder.due.setPadding(h, v, h, v);
        }

        StringBuilder meta = new StringBuilder();
        if (!row.subtasks.isEmpty()) {
            int done = 0;
            for (Task subtask : row.subtasks) {
                if (subtask.status == Task.STATUS_DONE) done++;
            }
            meta.append("Подпункты: ").append(done).append(" из ").append(row.subtasks.size());
        }
        if (row.due != null && row.due.fromSubtask) {
            if (meta.length() > 0) meta.append(" · ");
            meta.append("Ближайший срок у подпункта");
        }
        String note = RichText.toPlain(task.note).trim();
        if (!note.isEmpty() && meta.length() == 0) {
            meta.append(note);
            int newline = meta.indexOf("\n");
            if (newline > 0) meta.setLength(newline);
            if (meta.length() > 80) meta.setLength(80);
        }
        taskHolder.meta.setText(meta);
        taskHolder.meta.setVisibility(meta.length() == 0 ? View.GONE : View.VISIBLE);

        boolean showState = row.stateLabel != null && !row.stateLabel.equals("Открыта");
        taskHolder.state.setText(row.stateLabel);
        taskHolder.state.setTextColor(UiUtils.toneColor(context, row.tone));
        taskHolder.state.setVisibility(showState ? View.VISIBLE : View.GONE);
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        final TextView title;
        final View dash;

        HeaderHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.sectionTitle);
            dash = itemView.findViewById(R.id.sectionDash);
        }
    }

    class TaskHolder extends RecyclerView.ViewHolder {
        final CheckBox check;
        final ImageButton pin;
        final TextView title;
        final TextView categoryName;
        final TextView due;
        final TextView meta;
        final TextView state;
        final View categoryDot;
        final View categoryRail;

        TaskHolder(@NonNull View itemView) {
            super(itemView);
            check = itemView.findViewById(R.id.taskCheck);
            pin = itemView.findViewById(R.id.taskPin);
            title = itemView.findViewById(R.id.taskTitle);
            categoryName = itemView.findViewById(R.id.categoryName);
            due = itemView.findViewById(R.id.taskDue);
            meta = itemView.findViewById(R.id.taskMeta);
            state = itemView.findViewById(R.id.taskState);
            categoryDot = itemView.findViewById(R.id.categoryDot);
            categoryRail = itemView.findViewById(R.id.categoryRail);
        }
    }
}
