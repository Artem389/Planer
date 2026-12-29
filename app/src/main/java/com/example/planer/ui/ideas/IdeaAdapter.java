package com.example.planer.ui.ideas;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.Idea;
import com.example.planer.util.RichText;
import com.example.planer.util.UiUtils;

import java.util.ArrayList;
import java.util.List;

public class IdeaAdapter extends RecyclerView.Adapter<IdeaAdapter.Holder> {
    public interface Listener {
        void onIdeaClick(Idea idea);

        void onImportantToggle(Idea idea);

        void onPinToggle(Idea idea);

        void onIdeasReordered(List<Idea> ideas);
    }

    private final Context context;
    private final Listener listener;
    private List<Idea> items = new ArrayList<>();
    private final java.util.Map<Long, Category> categories = new java.util.HashMap<>();
    private boolean reorderMode;

    public IdeaAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<Idea> items, List<Category> categoryList) {
        this.items = items == null ? new ArrayList<>() : items;
        categories.clear();
        if (categoryList != null) {
            for (Category category : categoryList) categories.put(category.id, category);
        }
        notifyDataSetChanged();
    }

    public void setReorderMode(boolean value) {
        if (reorderMode == value) return;
        reorderMode = value;
        notifyDataSetChanged();
    }

    public List<Idea> snapshot() {
        return new ArrayList<>(items);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(context).inflate(R.layout.item_idea, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Idea idea = items.get(position);
        holder.title.setText(RichText.fromStored(idea.title));
        String body = RichText.toPlain(idea.body).trim();
        String title = RichText.toPlain(idea.title).trim();
        boolean duplicate = !title.isEmpty() && body.equals(title);
        holder.body.setText(RichText.fromStored(idea.body));
        holder.body.setVisibility(duplicate || body.isEmpty() ? View.GONE : View.VISIBLE);

        holder.star.setImageResource(idea.important ? R.drawable.ic_star : R.drawable.ic_star_border);
        holder.star.setColorFilter(ContextCompat.getColor(context,
                idea.important ? R.color.star : R.color.onSurfaceVariant));
        holder.star.setContentDescription(idea.important ? "Убрать из важных" : "Отметить важной");

        holder.pin.setColorFilter(ContextCompat.getColor(context,
                idea.pinned ? R.color.secondary : R.color.onSurfaceVariant));
        holder.pin.setAlpha(idea.pinned ? 1f : 0.55f);
        holder.pin.setContentDescription(idea.pinned ? "Открепить" : "Закрепить сверху");
        holder.pin.setOnClickListener(v -> {
            if (!reorderMode) listener.onPinToggle(idea);
        });
        holder.star.setOnClickListener(v -> {
            if (!reorderMode) listener.onImportantToggle(idea);
        });

        String checklistSummary = IdeaChecklist.summary(IdeaChecklist.fromJson(idea.checklistJson));
        holder.checklist.setText(checklistSummary);
        holder.checklist.setVisibility(checklistSummary.isEmpty() ? View.GONE : View.VISIBLE);

        holder.status.setText(Idea.statusLabel(idea.status));
        int statusColor;
        if (idea.status == Idea.STATUS_IN_PROGRESS) statusColor = R.color.warning;
        else if (idea.status == Idea.STATUS_DONE) statusColor = R.color.success;
        else if (idea.status == Idea.STATUS_CANCELED) statusColor = R.color.error;
        else statusColor = R.color.onSurfaceVariant;
        holder.status.setTextColor(ContextCompat.getColor(context, statusColor));
        holder.itemView.setAlpha(idea.isClosed() ? 0.62f : 1f);

        holder.orderControls.setVisibility(reorderMode ? View.VISIBLE : View.GONE);
        holder.moveUp.setEnabled(position > 0);
        holder.moveUp.setAlpha(position > 0 ? 1f : 0.3f);
        holder.moveDown.setEnabled(position < items.size() - 1);
        holder.moveDown.setAlpha(position < items.size() - 1 ? 1f : 0.3f);
        holder.moveUp.setOnClickListener(v -> {
            int current = holder.getBindingAdapterPosition();
            if (current <= 0) return;
            move(current, current - 1);
        });
        holder.moveDown.setOnClickListener(v -> {
            int current = holder.getBindingAdapterPosition();
            if (current == RecyclerView.NO_POSITION || current >= items.size() - 1) return;
            move(current, current + 1);
        });

        Category category = idea.categoryId == null ? null : categories.get(idea.categoryId);
        if (category == null) {
            holder.dot.setVisibility(View.GONE);
            holder.categoryName.setText("Без категории");
            holder.rail.setBackgroundColor(ContextCompat.getColor(context, R.color.primaryContainer));
        } else {
            holder.dot.setVisibility(View.VISIBLE);
            int categoryColor = UiUtils.categoryColor(category.colorIndex);
            holder.dot.setBackground(UiUtils.circle(categoryColor, 7, context));
            holder.rail.setBackgroundColor(categoryColor);
            holder.categoryName.setText(category.name);
        }
        holder.itemView.setOnClickListener(v -> {
            if (!reorderMode) listener.onIdeaClick(idea);
        });
    }

    private void move(int from, int to) {
        if (from < 0 || to < 0 || from >= items.size() || to >= items.size()) return;
        java.util.Collections.swap(items, from, to);
        notifyItemMoved(from, to);
        notifyItemChanged(from);
        notifyItemChanged(to);
        if (listener != null) listener.onIdeasReordered(new ArrayList<>(items));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView body;
        final TextView checklist;
        final TextView categoryName;
        final TextView status;
        final View dot;
        final View rail;
        final ImageButton star;
        final ImageButton pin;
        final View orderControls;
        final ImageButton moveUp;
        final ImageButton moveDown;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.ideaTitle);
            body = itemView.findViewById(R.id.ideaBody);
            checklist = itemView.findViewById(R.id.ideaChecklist);
            categoryName = itemView.findViewById(R.id.ideaCategoryName);
            status = itemView.findViewById(R.id.ideaStatus);
            dot = itemView.findViewById(R.id.ideaCategoryDot);
            rail = itemView.findViewById(R.id.ideaRail);
            star = itemView.findViewById(R.id.ideaStar);
            pin = itemView.findViewById(R.id.ideaPin);
            orderControls = itemView.findViewById(R.id.ideaOrderControls);
            moveUp = itemView.findViewById(R.id.ideaMoveUp);
            moveDown = itemView.findViewById(R.id.ideaMoveDown);
        }
    }
}
