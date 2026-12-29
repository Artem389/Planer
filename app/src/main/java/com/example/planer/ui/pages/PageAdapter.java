package com.example.planer.ui.pages;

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
import com.example.planer.data.PlannerPage;
import com.example.planer.util.DateUtils;
import com.example.planer.util.RichText;
import com.example.planer.util.UiUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PageAdapter extends RecyclerView.Adapter<PageAdapter.Holder> {
    public interface Listener {
        void onPageClick(PlannerPage page);

        void onPageLongClick(PlannerPage page);

        void onPagesReordered(List<PlannerPage> pages);
    }

    private final Context context;
    private final Listener listener;
    private final List<PlannerPage> items = new ArrayList<>();
    private boolean reorderMode;

    public PageAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<PlannerPage> pages) {
        items.clear();
        if (pages != null) items.addAll(pages);
        notifyDataSetChanged();
    }

    public void setReorderMode(boolean value) {
        if (reorderMode == value) return;
        reorderMode = value;
        notifyDataSetChanged();
    }

    public List<PlannerPage> snapshot() {
        return new ArrayList<>(items);
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(context).inflate(R.layout.item_page, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        PlannerPage page = items.get(position);
        holder.title.setText(RichText.fromStored(page.title));
        holder.purpose.setText(RichText.fromStored(page.purpose));
        holder.purpose.setVisibility(RichText.toPlain(page.purpose).trim().isEmpty() ? View.GONE : View.VISIBLE);
        holder.template.setText(PageTemplates.labelFor(page.templateKey).toUpperCase(DateUtils.RU));
        holder.updated.setText("изм. " + DateUtils.formatDateTime(page.updatedAt));
        int railColor;
        if (PageTemplates.PROJECT.equals(page.templateKey)) {
            railColor = ContextCompat.getColor(context, R.color.secondary);
        } else if (PageTemplates.NOTES.equals(page.templateKey)) {
            railColor = ContextCompat.getColor(context, R.color.primary);
        } else if (PageTemplates.WEEK.equals(page.templateKey)) {
            railColor = ContextCompat.getColor(context, R.color.tertiary);
        } else if (PageTemplates.CHECKLIST.equals(page.templateKey)) {
            railColor = UiUtils.categoryColor(2);
        } else {
            railColor = ContextCompat.getColor(context, R.color.primaryContainer);
        }
        holder.rail.setBackgroundColor(railColor);

        holder.orderControls.setVisibility(reorderMode ? View.VISIBLE : View.GONE);
        holder.moveUp.setEnabled(position > 0);
        holder.moveUp.setAlpha(position > 0 ? 1f : 0.3f);
        holder.moveDown.setEnabled(position < items.size() - 1);
        holder.moveDown.setAlpha(position < items.size() - 1 ? 1f : 0.3f);
        holder.moveUp.setOnClickListener(v -> {
            int current = holder.getBindingAdapterPosition();
            if (current == RecyclerView.NO_POSITION || current <= 0) return;
            move(current, current - 1);
        });
        holder.moveDown.setOnClickListener(v -> {
            int current = holder.getBindingAdapterPosition();
            if (current == RecyclerView.NO_POSITION || current >= items.size() - 1) return;
            move(current, current + 1);
        });

        holder.itemView.setOnClickListener(v -> {
            if (!reorderMode) listener.onPageClick(page);
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (reorderMode) return true;
            listener.onPageLongClick(page);
            return true;
        });
    }

    private void move(int from, int to) {
        if (from < 0 || to < 0 || from >= items.size() || to >= items.size()) return;
        Collections.swap(items, from, to);
        notifyItemMoved(from, to);
        notifyItemChanged(from);
        notifyItemChanged(to);
        if (listener != null) listener.onPagesReordered(new ArrayList<>(items));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView purpose;
        final TextView template;
        final TextView updated;
        final View rail;
        final View orderControls;
        final ImageButton moveUp;
        final ImageButton moveDown;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.pageTitle);
            purpose = itemView.findViewById(R.id.pagePurpose);
            template = itemView.findViewById(R.id.pageTemplate);
            updated = itemView.findViewById(R.id.pageUpdated);
            rail = itemView.findViewById(R.id.pageRail);
            orderControls = itemView.findViewById(R.id.pageOrderControls);
            moveUp = itemView.findViewById(R.id.pageMoveUp);
            moveDown = itemView.findViewById(R.id.pageMoveDown);
        }
    }
}
