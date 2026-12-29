package com.example.planer.ui.pages;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.PlannerPage;
import com.example.planer.data.PlannerRepository;
import com.google.android.material.button.MaterialButton;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

public class PagesFragment extends Fragment {
    private PlannerRepository repository;
    private PageAdapter adapter;
    private View emptyState;
    private MaterialButton orderButton;
    private View reorderHint;
    private View addPageButton;
    private boolean reorderMode;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_pages, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = PlannerRepository.get(requireContext());
        reorderMode = false;
        emptyState = view.findViewById(R.id.pagesEmptyState);
        orderButton = view.findViewById(R.id.pagesOrderButton);
        reorderHint = view.findViewById(R.id.pagesReorderHint);
        addPageButton = view.findViewById(R.id.addPageButton);
        RecyclerView pageList = view.findViewById(R.id.pageList);
        pageList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new PageAdapter(requireContext(), new PageAdapter.Listener() {
            @Override
            public void onPageClick(PlannerPage page) {
                Intent intent = new Intent(requireContext(), PageEditorActivity.class);
                intent.putExtra(PageEditorActivity.EXTRA_PAGE_ID, page.id);
                startActivity(intent);
            }

            @Override
            public void onPageLongClick(PlannerPage page) {
                confirmDelete(page);
            }

            @Override
            public void onPagesReordered(List<PlannerPage> pages) {
                persistOrder(pages);
            }
        });
        pageList.setAdapter(adapter);

        orderButton.setOnClickListener(v -> setReorderMode(!reorderMode));
        view.findViewById(R.id.addPageButton).setOnClickListener(v ->
                PageCreateDialog.show(requireContext(), repository));
        view.findViewById(R.id.emptyAddPageButton).setOnClickListener(v ->
                PageCreateDialog.show(requireContext(), repository));

        repository.pages().observe(getViewLifecycleOwner(), pages -> {
            if (!reorderMode) adapter.submit(pages);
            emptyState.setVisibility(pages.isEmpty() ? View.VISIBLE : View.GONE);
            if (!reorderMode) {
                orderButton.setVisibility(pages.size() > 1 ? View.VISIBLE : View.GONE);
            }
        });
    }

    private void setReorderMode(boolean enabled) {
        if (reorderMode == enabled) return;
        reorderMode = enabled;
        adapter.setReorderMode(enabled);
        orderButton.setText(enabled ? "Готово" : "Порядок");
        orderButton.setVisibility(enabled || adapter.getItemCount() > 1 ? View.VISIBLE : View.GONE);
        reorderHint.setVisibility(enabled ? View.VISIBLE : View.GONE);
        addPageButton.setVisibility(enabled ? View.GONE : View.VISIBLE);
        if (!enabled) persistOrder(adapter.snapshot());
    }

    private void persistOrder(List<PlannerPage> pages) {
        if (pages == null) return;
        List<Long> ids = new ArrayList<>();
        for (PlannerPage page : pages) ids.add(page.id);
        repository.reorderPages(ids, null);
    }

    private void confirmDelete(PlannerPage page) {
        new SecureMaterialAlertDialogBuilder(requireContext())
                .setTitle("Удалить страницу?")
                .setMessage("Страница и всё её содержимое будут удалены.")
                .setPositiveButton("Удалить", (dialog, which) -> repository.deletePage(page.id, null))
                .setNegativeButton("Отмена", null)
                .show();
    }
}
