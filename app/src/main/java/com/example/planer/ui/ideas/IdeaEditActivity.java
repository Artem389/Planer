package com.example.planer.ui.ideas;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.data.Idea;
import com.example.planer.data.PlannerRepository;
import com.example.planer.ui.SecureActivity;
import com.example.planer.util.CollapsibleText;
import com.example.planer.util.RichText;
import com.example.planer.util.TextTools;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public class IdeaEditActivity extends SecureActivity {
    public static final String EXTRA_IDEA_ID = "idea_id";
    private static final long SAVE_DELAY_MS = 450;

    private PlannerRepository repository;
    private long ideaId;
    private Idea editingIdea;
    private boolean loaded;
    private boolean deleted;
    private boolean createInFlight;
    private boolean pendingSave;
    private long selectedCategoryId;
    private final List<Category> categories = new ArrayList<>();
    private List<IdeaItem> checklist = new ArrayList<>();
    private final String[] bodyCollapseKey = {null};

    private MaterialToolbar toolbar;
    private TextView titleView;
    private TextView metaView;
    private EditText bodyInput;
    private LinearLayout checklistContainer;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable saveRunnable = this::saveNow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_idea_edit);
        repository = PlannerRepository.get(this);
        ideaId = getIntent().getLongExtra(EXTRA_IDEA_ID, 0);

        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_delete_idea) {
                confirmDelete();
                return true;
            }
            return false;
        });
        titleView = findViewById(R.id.ideaTitleView);
        metaView = findViewById(R.id.ideaMetaView);
        bodyInput = findViewById(R.id.ideaBodyInput);
        checklistContainer = findViewById(R.id.ideaChecklistContainer);

        bodyInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!loaded || editingIdea == null) return;
                editingIdea.body = RichText.toStored(s);
                scheduleSave();
            }
        });
        TextTools.attach(bodyInput, () -> {
            if (!loaded || editingIdea == null) return;
            editingIdea.body = RichText.toStored(bodyInput.getText());
            scheduleSave();
        }, bodyCollapseKey);

        findViewById(R.id.ideaParamsButton).setOnClickListener(v -> showParamsDialog());
        findViewById(R.id.ideaAddItemButton).setOnClickListener(v -> {
            if (editingIdea == null) return;
            checklist.add(new IdeaItem());
            renderChecklist();
            scheduleSave();
        });

        if (ideaId > 0) {
            toolbar.setTitle("Идея");
            repository.idea(ideaId).observe(this, source -> {
                if (source == null || loaded) return;
                loadIdea(source);
            });
        } else {
            toolbar.setTitle("Новая идея");
            editingIdea = new Idea();
            editingIdea.title = "";
            editingIdea.body = "";
            editingIdea.checklistJson = "[]";
            checklist = new ArrayList<>();
            updateHeader();
            renderChecklist();
            loaded = true;
            setDeleteVisible(false);
            bodyInput.requestFocus();
            getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }

        repository.categories(Category.KIND_IDEAS).observe(this, list -> {
            categories.clear();
            categories.addAll(list);
            updateHeader();
        });
    }

    private void loadIdea(Idea source) {
        editingIdea = copyIdea(source);
        ideaId = source.id;
        selectedCategoryId = source.categoryId == null ? 0 : source.categoryId;
        bodyCollapseKey[0] = "idea:" + source.id + ":body";
        CollapsibleText.setKey(bodyInput, bodyCollapseKey[0], false);
        bodyInput.setText(RichText.fromStored(editingIdea.body));
        checklist = IdeaChecklist.fromJson(editingIdea.checklistJson);
        updateHeader();
        renderChecklist();
        loaded = true;
        setDeleteVisible(true);
    }

    private void setDeleteVisible(boolean visible) {
        MenuItem item = toolbar.getMenu().findItem(R.id.action_delete_idea);
        if (item != null) item.setVisible(visible);
    }

    private void updateHeader() {
        if (editingIdea == null) return;
        String title = editingIdea.title == null ? "" : editingIdea.title.trim();
        titleView.setText(title.isEmpty() ? "Новая идея" : RichText.fromStored(title));
        List<String> parts = new ArrayList<>();
        Category category = findCategory(editingIdea.categoryId == null ? 0 : editingIdea.categoryId);
        parts.add(category == null ? "Без категории" : category.name);
        parts.add(Idea.statusLabel(editingIdea.status).toLowerCase());
        if (editingIdea.important) parts.add("важная");
        if (editingIdea.pinned) parts.add("закреплена");
        metaView.setText(TextUtils.join(" · ", parts));
    }

    private Category findCategory(long id) {
        if (id == 0) return null;
        for (Category category : categories) {
            if (category.id == id) return category;
        }
        return null;
    }

    private void scheduleSave() {
        if (!loaded || editingIdea == null) return;
        handler.removeCallbacks(saveRunnable);
        handler.postDelayed(saveRunnable, SAVE_DELAY_MS);
    }

    private void saveNow() {
        handler.removeCallbacks(saveRunnable);
        if (!loaded || editingIdea == null) return;
        if (createInFlight) {
            pendingSave = true;
            return;
        }
        Idea idea = buildIdea();
        boolean creating = idea.id == 0;
        if (creating && !hasUserData(idea)) {
            updateHeader();
            return;
        }
        if (creating) createInFlight = true;
        final boolean wasCreating = creating;
        repository.saveIdeaWithId(idea, id -> {
            createInFlight = false;
            ideaId = id;
            editingIdea.id = id;
            editingIdea.updatedAt = idea.updatedAt;
            if (wasCreating) {
                editingIdea.title = idea.title;
                updateHeader();
                setDeleteVisible(true);
                bodyCollapseKey[0] = "idea:" + id + ":body";
                CollapsibleText.setKey(bodyInput, bodyCollapseKey[0], true);
            }
            if (pendingSave) {
                pendingSave = false;
                saveNow();
            }
        });
    }

    private Idea buildIdea() {
        if (editingIdea.title == null || editingIdea.title.trim().isEmpty()) {
            editingIdea.title = deriveTitle();
        }
        Idea copy = copyIdea(editingIdea);
        copy.body = editingIdea.body == null ? "" : editingIdea.body.trim();
        copy.checklistJson = IdeaChecklist.toJson(checklist);
        return copy;
    }

    private String deriveTitle() {
        String body = RichText.toPlain(editingIdea.body).trim();
        if (!body.isEmpty()) {
            int newline = body.indexOf('\n');
            String first = newline >= 0 ? body.substring(0, newline) : body;
            return truncate(first.trim());
        }
        for (IdeaItem item : checklist) {
            String text = RichText.toPlain(item.text).trim();
            if (!text.isEmpty()) return truncate(text);
            for (IdeaItem child : item.children) {
                String childText = RichText.toPlain(child.text).trim();
                if (!childText.isEmpty()) return truncate(childText);
            }
        }
        return "Без названия";
    }

    private String truncate(String value) {
        return value.length() > 70 ? value.substring(0, 70).trim() : value;
    }

    private boolean hasUserData(Idea idea) {
        if (!RichText.toPlain(idea.title).trim().isEmpty()) return true;
        if (!RichText.toPlain(idea.body).trim().isEmpty()) return true;
        if (idea.categoryId != null || idea.important || idea.pinned
                || idea.status != Idea.STATUS_OPEN) return true;
        for (IdeaItem item : checklist) {
            if (!RichText.toPlain(item.text).trim().isEmpty()) return true;
            for (IdeaItem child : item.children) {
                if (!RichText.toPlain(child.text).trim().isEmpty()) return true;
            }
        }
        return false;
    }

    private void renderChecklist() {
        checklistContainer.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (IdeaItem item : checklist) {
            addChecklistRow(item, false, null, inflater);
            for (IdeaItem child : item.children) {
                addChecklistRow(child, true, item, inflater);
            }
            MaterialButton addChild = (MaterialButton) inflater.inflate(
                    R.layout.view_small_text_button, checklistContainer, false);
            addChild.setText("Подпункт");
            addChild.setIconResource(R.drawable.ic_add);
            LinearLayout.LayoutParams childButtonParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            childButtonParams.setMarginStart(dp(30));
            addChild.setLayoutParams(childButtonParams);
            addChild.setOnClickListener(v -> {
                item.children.add(new IdeaItem());
                renderChecklist();
                scheduleSave();
            });
            checklistContainer.addView(addChild);
        }
    }

    private void addChecklistRow(IdeaItem item, boolean child, IdeaItem parent,
                                 LayoutInflater inflater) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (child) rowParams.setMarginStart(dp(30));
        row.setLayoutParams(rowParams);

        MaterialCheckBox check = new MaterialCheckBox(this);
        check.setChecked(item.checked);
        check.setContentDescription(child ? "Отметить подпункт" : "Отметить пункт");
        check.setOnCheckedChangeListener((buttonView, isChecked) -> {
            item.checked = isChecked;
            scheduleSave();
        });
        row.addView(check, new LinearLayout.LayoutParams(dp(38), dp(38)));

        EditText input = createChecklistInput(child ? "Подпункт" : "Пункт", item.text);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                item.text = RichText.toStored(s);
                scheduleSave();
            }
        });
        TextTools.attach(input, () -> {
            item.text = RichText.toStored(input.getText());
            scheduleSave();
        });
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageButton up = (ImageButton) inflater.inflate(
                R.layout.view_small_icon_button, row, false);
        up.setImageResource(R.drawable.ic_arrow_up);
        up.setContentDescription("Переместить выше");
        up.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(34)));
        up.setOnClickListener(v -> {
            List<IdeaItem> siblings = child ? parent.children : checklist;
            int index = siblings.indexOf(item);
            if (index > 0) {
                java.util.Collections.swap(siblings, index, index - 1);
                renderChecklist();
                scheduleSave();
            }
        });
        row.addView(up);

        ImageButton down = (ImageButton) inflater.inflate(
                R.layout.view_small_icon_button, row, false);
        down.setImageResource(R.drawable.ic_arrow_down);
        down.setContentDescription("Переместить ниже");
        down.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(34)));
        down.setOnClickListener(v -> {
            List<IdeaItem> siblings = child ? parent.children : checklist;
            int index = siblings.indexOf(item);
            if (index >= 0 && index < siblings.size() - 1) {
                java.util.Collections.swap(siblings, index, index + 1);
                renderChecklist();
                scheduleSave();
            }
        });
        row.addView(down);

        ImageButton remove = (ImageButton) inflater.inflate(
                R.layout.view_small_icon_button, row, false);
        remove.setImageResource(R.drawable.ic_close);
        remove.setContentDescription(child ? "Удалить подпункт" : "Удалить пункт");
        remove.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        remove.setOnClickListener(v -> {
            if (child) parent.children.remove(item);
            else checklist.remove(item);
            renderChecklist();
            scheduleSave();
        });
        row.addView(remove);
        checklistContainer.addView(row);
    }

    private EditText createChecklistInput(String hint, String text) {
        EditText input = new EditText(this);
        input.setBackground(null);
        input.setPadding(dp(2), dp(4), dp(2), dp(4));
        input.setTextColor(ContextCompat.getColor(this, R.color.onSurface));
        input.setHintTextColor(ContextCompat.getColor(this, R.color.muted));
        input.setHint(hint);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setTypeface(ResourcesCompat.getFont(this, R.font.manrope_regular));
        input.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(1);
        input.setMaxLines(4);
        input.setText(RichText.fromStored(text));
        return input;
    }

    private void showParamsDialog() {
        if (editingIdea == null) return;
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_idea_params, null, false);
        TextInputLayout titleLayout = view.findViewById(R.id.ideaParamsTitleLayout);
        EditText titleInput = view.findViewById(R.id.ideaParamsTitle);
        MaterialAutoCompleteTextView categoryDropdown = view.findViewById(R.id.ideaParamsCategory);
        MaterialAutoCompleteTextView statusDropdown = view.findViewById(R.id.ideaParamsStatus);
        MaterialSwitch importantSwitch = view.findViewById(R.id.ideaParamsImportant);
        MaterialSwitch pinnedSwitch = view.findViewById(R.id.ideaParamsPinned);

        titleInput.setText(RichText.fromStored(editingIdea.title));
        TextTools.attach(titleInput, null);
        importantSwitch.setChecked(editingIdea.important);
        pinnedSwitch.setChecked(editingIdea.pinned);

        final long[] selected = {editingIdea.categoryId == null ? 0 : editingIdea.categoryId};
        List<String> names = new ArrayList<>();
        names.add("Без категории");
        int selectedPosition = 0;
        for (int i = 0; i < categories.size(); i++) {
            Category category = categories.get(i);
            names.add(category.name);
            if (category.id == selected[0]) selectedPosition = i + 1;
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, R.layout.item_dropdown, names);
        categoryDropdown.setAdapter(adapter);
        categoryDropdown.setText(names.get(selectedPosition), false);
        if (selected[0] != 0 && selectedPosition == 0) selected[0] = 0;
        categoryDropdown.setThreshold(0);
        categoryDropdown.setOnItemClickListener((parent, v, position, id) -> {
            if (position == 0) selected[0] = 0;
            else if (position - 1 < categories.size()) selected[0] = categories.get(position - 1).id;
        });

        final int[] statusOptions = {
                Idea.STATUS_OPEN, Idea.STATUS_IN_PROGRESS, Idea.STATUS_DONE, Idea.STATUS_CANCELED
        };
        String[] statusNames = {"Открыта", "В работе", "Выполнена", "Отменена"};
        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(this, R.layout.item_dropdown, statusNames);
        statusDropdown.setAdapter(statusAdapter);
        final int[] selectedStatus = {editingIdea.status};
        int statusIndex = 0;
        for (int i = 0; i < statusOptions.length; i++) {
            if (statusOptions[i] == editingIdea.status) statusIndex = i;
        }
        statusDropdown.setText(statusNames[statusIndex], false);
        statusDropdown.setThreshold(0);
        statusDropdown.setOnItemClickListener((parent, v, position, id) -> {
            if (position >= 0 && position < statusOptions.length) selectedStatus[0] = statusOptions[position];
        });

        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Параметры идеи")
                .setView(view)
                .setPositiveButton("Сохранить", null)
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = RichText.toPlain(titleInput.getText()).trim();
            if (title.isEmpty()) {
                titleLayout.setError("Введите заголовок");
                return;
            }
            editingIdea.title = RichText.toStored(titleInput.getText());
            editingIdea.categoryId = selected[0] == 0 ? null : selected[0];
            editingIdea.important = importantSwitch.isChecked();
            editingIdea.pinned = pinnedSwitch.isChecked();
            editingIdea.status = selectedStatus[0];
            selectedCategoryId = selected[0];
            updateHeader();
            saveNow();
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void confirmDelete() {
        if (ideaId == 0) {
            finish();
            return;
        }
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Удалить идею?")
                .setMessage("Идею и её чек-лист нельзя будет вернуть.")
                .setPositiveButton("Удалить", (dialog, which) -> {
                    handler.removeCallbacks(saveRunnable);
                    deleted = true;
                    repository.deleteIdea(ideaId, this::finish);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    @Override
    protected void onPause() {
        if (!deleted) saveNow();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(saveRunnable);
        super.onDestroy();
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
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
}
