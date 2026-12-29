package com.example.planer.ui.calendar;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.Task;
import com.example.planer.util.RichText;
import com.example.planer.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

public class CalendarAdapter extends RecyclerView.Adapter<CalendarAdapter.Holder> {
    public static class Event {
        public Task task;
        public Task root;
        public Category category;
        public String stateLabel;
        public int tone;
        public boolean closed;
        public String subtitle;
    }

    public interface Listener {
        void onEventClick(Event event);
    }

    private final Context context;
    private final Listener listener;
    private List<Event> items = new ArrayList<>();

    public CalendarAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<Event> items) {
        this.items = items == null ? new ArrayList<>() : items;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(context).inflate(R.layout.item_calendar_event, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Event event = items.get(position);
        holder.time.setText(event.task.dueTime == null ? "Весь день" : event.task.dueTime);
        holder.title.setText(RichText.fromStored(event.root.title));
        holder.subtitle.setText(event.subtitle);
        holder.subtitle.setVisibility(event.subtitle == null || event.subtitle.isEmpty() ? View.GONE : View.VISIBLE);
        holder.state.setText(event.stateLabel);
        holder.state.setTextColor(UiUtils.toneColor(context, event.tone));
        holder.itemView.setAlpha(event.closed ? 0.58f : 1f);
        UiUtils.setStrikeThrough(holder.title, event.closed);

        if (event.category == null) {
            holder.dot.setVisibility(View.GONE);
        } else {
            holder.dot.setVisibility(View.VISIBLE);
            holder.dot.setBackground(UiUtils.circle(
                    UiUtils.categoryColor(event.category.colorIndex), 8, context));
        }
        holder.itemView.setOnClickListener(v -> listener.onEventClick(event));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView time;
        final TextView title;
        final TextView subtitle;
        final TextView state;
        final View dot;

        Holder(@NonNull View itemView) {
            super(itemView);
            time = itemView.findViewById(R.id.eventTime);
            title = itemView.findViewById(R.id.eventTitle);
            subtitle = itemView.findViewById(R.id.eventSubtitle);
            state = itemView.findViewById(R.id.eventState);
            dot = itemView.findViewById(R.id.eventDot);
        }
    }
}
