package com.example.planer.ui.ideas;

import android.content.Intent;
import android.os.Bundle;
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
import com.example.planer.data.Idea;
import com.example.planer.data.PlannerRepository;
import com.example.planer.ui.CategoryDialogs;
import com.example.planer.util.UiUtils;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;

public class IdeasFragment extends Fragment {
    private PlannerRepository repository;
    private IdeaAdapter adapter;
    private ChipGroup categoryChips;
    private Chip importantFilter;
    private View emptyState;
    private View emptyTitle;
    private View emptyText;
    private View reorderHint;
    private View addIdeaButton;
    private com.google.android.material.button.MaterialButton orderButton;
    private boolean reorderMode;

    private final List<Idea> allIdeas = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();
    private long selectedCategoryId = 0;
    private long pendingSelectCategoryId = -1;
    private boolean importantOnly = false;
    private boolean rebuildingChips = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_ideas, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = PlannerRepository.get(requireContext());

        categoryChips = view.findViewById(R.id.ideaCategoryChips);
        importantFilter = view.findViewById(R.id.importantFilter);
        emptyState = view.findViewById(R.id.ideasEmptyState);
        emptyTitle = view.findViewById(R.id.ideasEmptyTitle);
        emptyText = view.findViewById(R.id.ideasEmptyText);
        reorderHint = view.findViewById(R.id.ideasReorderHint);
        orderButton = view.findViewById(R.id.ideasOrderButton);
        addIdeaButton = view.findViewById(R.id.addIdeaButton);
        RecyclerView ideaList = view.findViewById(R.id.ideaList);
        ideaList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new IdeaAdapter(requireContext(), new IdeaAdapter.Listener() {
            @Override
            public void onIdeaClick(Idea idea) {
                openIdea(idea.id);
            }

            @Override
            public void onImportantToggle(Idea idea) {
                Idea copy = copyIdea(idea);
                copy.important = !idea.important;
                if (copy.important) repository.saveIdeaAtTop(copy, null);
                else repository.saveIdea(copy, null);
            }

            @Override
            public void onPinToggle(Idea idea) {
                Idea copy = copyIdea(idea);
                copy.pinned = !idea.pinned;
                if (copy.pinned) repository.saveIdeaAtTop(copy, null);
                else repository.saveIdea(copy, null);
            }

            @Override
            public void onIdeasReordered(List<Idea> ideas) {
                persistOrder(ideas);
            }
        });
        ideaList.setAdapter(adapter);

        categoryChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (rebuildingChips || reorderMode) return;
            for (int id : checkedIds) {
                View chip = group.findViewById(id);
                if (chip != null && chip.getTag() instanceof Long) {
                    selectedCategoryId = (Long) chip.getTag();
                    render();
                    return;
                }
            }
        });
        importantFilter.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (reorderMode) return;
            importantOnly = isChecked;
            render();
        });
        orderButton.setOnClickListener(v -> setReorderMode(!reorderMode));

        view.findViewById(R.id.manageIdeaCategoriesButton).setOnClickListener(v ->
                CategoryDialogs.showManager(requireContext(), Category.KIND_IDEAS, categories, categoryListener));
        view.findViewById(R.id.addIdeaButton).setOnClickListener(v -> openIdea(0));
        view.findViewById(R.id.emptyAddIdeaButton).setOnClickListener(v -> openIdea(0));

        repository.ideas().observe(getViewLifecycleOwner(), list -> {
            allIdeas.clear();
            allIdeas.addAll(list);
            if (!reorderMode) render();
        });
        repository.categories(Category.KIND_IDEAS).observe(getViewLifecycleOwner(), list -> {
            categories.clear();
            categories.addAll(list);
            rebuildChips();
            render();
        });

        rebuildChips();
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
                CategoryDialogs.showEditor(requireContext(), category, Category.KIND_IDEAS, categoryListener);
                return true;
            });
            categoryChips.addView(chip);
            if (category.id == selectedCategoryId) selectedChip = chip;
        }
        if (selectedChip == null) selectedChip = allChip;
        Chip addChip = UiUtils.createActionChip(requireContext(), "Категория", R.drawable.ic_add);
        addChip.setId(View.generateViewId());
        addChip.setOnClickListener(v -> CategoryDialogs.showEditor(
                requireContext(), null, Category.KIND_IDEAS, categoryListener));
        categoryChips.addView(addChip);

        selectedChip.setChecked(true);
        rebuildingChips = false;
    }

    private void render() {
        List<Idea> filtered = new ArrayList<>();
        if (reorderMode) {
            filtered.addAll(allIdeas);
        } else {
            for (Idea idea : allIdeas) {
                if (importantOnly && !idea.important) continue;
                if (selectedCategoryId != 0 && (idea.categoryId == null || idea.categoryId != selectedCategoryId)) continue;
                filtered.add(idea);
            }
        }
        filtered.sort((a, b) -> {
            int byPosition = Integer.compare(a.position, b.position);
            if (byPosition != 0) return byPosition;
            return Long.compare(b.updatedAt, a.updatedAt);
        });
        adapter.submit(filtered, categories);

        boolean empty = filtered.isEmpty();
        orderButton.setVisibility(reorderMode || allIdeas.size() > 1 ? View.VISIBLE : View.GONE);
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty && !reorderMode) {
            if (importantOnly) {
                ((android.widget.TextView) emptyTitle).setText("Важных идей нет");
                ((android.widget.TextView) emptyText).setText("Отметьте идею звездой, чтобы она появилась здесь");
            } else if (selectedCategoryId != 0) {
                ((android.widget.TextView) emptyTitle).setText("В этой категории пусто");
                ((android.widget.TextView) emptyText).setText("Добавьте идею или выберите другую категорию");
            } else {
                ((android.widget.TextView) emptyTitle).setText("Идей пока нет");
                ((android.widget.TextView) emptyText).setText("Записывайте мысли, отмечайте важные и раскладывайте по категориям");
            }
        }
    }

    private void setReorderMode(boolean enabled) {
        if (reorderMode == enabled) return;
        reorderMode = enabled;
        adapter.setReorderMode(enabled);
        orderButton.setText(enabled ? "Готово" : "Порядок");
        reorderHint.setVisibility(enabled ? View.VISIBLE : View.GONE);
        importantFilter.setEnabled(!enabled);
        categoryChips.setAlpha(enabled ? 0.4f : 1f);
        addIdeaButton.setVisibility(enabled ? View.GONE : View.VISIBLE);
        if (!enabled) persistOrder(adapter.snapshot());
        render();
    }

    private void persistOrder(List<Idea> ideas) {
        if (ideas == null) return;
        List<Long> ids = new ArrayList<>();
        for (Idea idea : ideas) ids.add(idea.id);
        repository.reorderIdeas(ids, null);
    }

    private Idea copyIdea(Idea source) {
        Idea copy = new Idea();
        copy.id = source.id;
        copy.categoryId = source.categoryId;
        copy.title = source.title;
        copy.body = source.body;
        copy.important = source.important;
        copy.pinned = source.pinned;
        copy.checklistJson = source.checklistJson == null ? "[]" : source.checklistJson;
        copy.status = source.status;
        copy.position = source.position;
        copy.createdAt = source.createdAt;
        copy.updatedAt = source.updatedAt;
        return copy;
    }

    private void openIdea(long id) {
        Intent intent = new Intent(requireContext(), IdeaEditActivity.class);
        if (id > 0) intent.putExtra(IdeaEditActivity.EXTRA_IDEA_ID, id);
        startActivity(intent);
    }
}
