package com.example.planer.ui.search;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.planer.R;
import com.example.planer.data.PlannerRepository;
import com.example.planer.data.SearchHit;
import com.example.planer.ui.SecureActivity;
import com.example.planer.ui.ideas.IdeaEditActivity;
import com.example.planer.ui.pages.PageEditorActivity;
import com.example.planer.ui.schedule.ScheduleTemplateActivity;
import com.example.planer.ui.schedule.ScheduleTemplatesActivity;
import com.example.planer.ui.tasks.TaskEditActivity;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;

import java.util.List;

public class SearchActivity extends SecureActivity {
    public static final String EXTRA_PAGE_ID = "page_id";
    private static final long DEBOUNCE_MS = 250;

    private PlannerRepository repository;
    private TextInputEditText searchInput;
    private MaterialSwitch globalSwitch;
    private android.widget.TextView summary;
    private RecyclerView results;
    private android.widget.TextView empty;
    private SearchAdapter adapter;
    private long pageId;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable searchRunnable = this::runSearch;
    private int searchToken;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_search);
        repository = PlannerRepository.get(this);
        pageId = getIntent().getLongExtra(EXTRA_PAGE_ID, 0);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        searchInput = findViewById(R.id.searchInput);
        globalSwitch = findViewById(R.id.searchGlobalSwitch);
        summary = findViewById(R.id.searchSummary);
        results = findViewById(R.id.searchResults);
        empty = findViewById(R.id.searchEmpty);

        results.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SearchAdapter(this, this::openHit);
        results.setAdapter(adapter);

        globalSwitch.setChecked(pageId == 0);
        globalSwitch.setEnabled(pageId != 0);
        globalSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> scheduleSearch());

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleSearch();
            }
        });
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch();
                return true;
            }
            return false;
        });

        searchInput.requestFocus();
        searchInput.postDelayed(() -> {
            InputMethodManager keyboard = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
        }, 150);
        updateHint();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(searchRunnable);
        super.onDestroy();
    }

    private void updateHint() {
        summary.setText(globalSwitch.isChecked()
                ? "Поиск идёт по делам, идеям, страницам, блокам и расписанию."
                : "Поиск идёт по текущей странице и всем её блокам.");
    }

    private void scheduleSearch() {
        handler.removeCallbacks(searchRunnable);
        handler.postDelayed(searchRunnable, DEBOUNCE_MS);
    }

    private void runSearch() {
        handler.removeCallbacks(searchRunnable);
        updateHint();
        String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        if (query.isEmpty()) {
            searchToken++;
            adapter.submit(null);
            empty.setVisibility(android.view.View.GONE);
            return;
        }
        final int token = ++searchToken;
        final boolean global = globalSwitch.isChecked();
        repository.search(query, pageId, global, (hits, elapsed) -> {
            if (token != searchToken || isFinishing()) return;
            showResults(hits, elapsed);
        });
    }

    private void showResults(List<SearchHit> hits, long elapsed) {
        adapter.submit(hits);
        boolean none = hits.isEmpty();
        empty.setVisibility(none ? android.view.View.VISIBLE : android.view.View.GONE);
        if (none) {
            summary.setText("Ничего не найдено · " + elapsed + " мс");
        } else {
            String limit = hits.size() >= PlannerRepository.SEARCH_LIMIT
                    ? " (показаны первые " + PlannerRepository.SEARCH_LIMIT + ")"
                    : "";
            summary.setText("Найдено: " + hits.size() + limit + " · " + elapsed + " мс");
        }
    }

    private void openHit(SearchHit hit) {
        Intent intent;
        if (hit.kind == SearchHit.KIND_TASK) {
            intent = new Intent(this, TaskEditActivity.class);
            intent.putExtra(TaskEditActivity.EXTRA_TASK_ID, hit.id);
        } else if (hit.kind == SearchHit.KIND_IDEA) {
            intent = new Intent(this, IdeaEditActivity.class);
            intent.putExtra(IdeaEditActivity.EXTRA_IDEA_ID, hit.id);
        } else if (hit.kind == SearchHit.KIND_PAGE) {
            intent = new Intent(this, PageEditorActivity.class);
            intent.putExtra(PageEditorActivity.EXTRA_PAGE_ID, hit.id);
        } else {
            if (hit.templateId > 0) {
                intent = new Intent(this, ScheduleTemplateActivity.class);
                intent.putExtra(ScheduleTemplateActivity.EXTRA_TEMPLATE_ID, hit.templateId);
            } else {
                intent = new Intent(this, ScheduleTemplatesActivity.class);
            }
        }
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Не удалось открыть результат", Toast.LENGTH_SHORT).show();
        }
    }
}
