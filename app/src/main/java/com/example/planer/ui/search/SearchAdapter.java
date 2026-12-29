package com.example.planer.ui.search;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.SearchHit;

import java.util.ArrayList;
import java.util.List;

public class SearchAdapter extends RecyclerView.Adapter<SearchAdapter.Holder> {
    public interface Listener {
        void onHitClick(SearchHit hit);
    }

    private final Context context;
    private final Listener listener;
    private final List<SearchHit> items = new ArrayList<>();

    public SearchAdapter(Context context, Listener listener) {
        this.context = context;
        this.listener = listener;
    }

    public void submit(List<SearchHit> hits) {
        items.clear();
        if (hits != null) items.addAll(hits);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(context)
                .inflate(R.layout.item_search_result, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        SearchHit hit = items.get(position);
        holder.source.setText(sourceLabel(hit.kind));
        holder.source.setTextColor(ContextCompat.getColor(context, R.color.secondary));
        holder.title.setText(hit.title == null || hit.title.trim().isEmpty()
                ? "Без названия" : hit.title);
        holder.snippet.setText(hit.snippet);
        holder.itemView.setOnClickListener(v -> listener.onHitClick(hit));
    }

    private String sourceLabel(int kind) {
        if (kind == SearchHit.KIND_TASK) return "ДЕЛО";
        if (kind == SearchHit.KIND_IDEA) return "ИДЕЯ";
        if (kind == SearchHit.KIND_PAGE) return "СТРАНИЦА";
        return "РАСПИСАНИЕ";
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView source;
        final TextView title;
        final TextView snippet;

        Holder(@NonNull View itemView) {
            super(itemView);
            source = itemView.findViewById(R.id.searchHitSource);
            title = itemView.findViewById(R.id.searchHitTitle);
            snippet = itemView.findViewById(R.id.searchHitSnippet);
        }
    }
}
