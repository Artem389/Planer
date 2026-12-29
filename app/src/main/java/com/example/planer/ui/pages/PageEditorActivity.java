package com.example.planer.ui.pages;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;

import com.example.planer.R;
import com.example.planer.data.PlannerPage;
import com.example.planer.data.PlannerRepository;
import com.example.planer.ui.SecureActivity;
import com.example.planer.util.ImageStore;
import com.example.planer.util.RichText;
import com.example.planer.util.TextTools;
import com.google.android.material.appbar.MaterialToolbar;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public class PageEditorActivity extends SecureActivity {
    public static final String EXTRA_PAGE_ID = "page_id";
    public static final String EXTRA_CELL_JSON = "cell_json";
    public static final String EXTRA_CELL_LABEL = "cell_label";
    public static final String EXTRA_EDIT_MODE = "edit_mode";
    private static final int REQUEST_CELL = 401;

    private PlannerRepository repository;
    private long pageId;
    private PlannerPage page;
    private boolean loaded;
    private boolean deleted;
    private boolean structuralEditing;
    private PageBlockEditor editor;
    private TextView titleView;
    private TextView purposeView;
    private TextView editHint;
    private LinearLayout blocksContainer;
    private ScrollView pageScroll;
    private MaterialToolbar toolbar;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable saveRunnable = () -> saveNow(null);
    private PageCell pendingCell;
    private PageBlockEditor.ImageCallback pendingImageCallback;
    private final ActivityResultLauncher<String> imagePicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), this::onImagePicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_page_editor);
        repository = PlannerRepository.get(this);
        pageId = getIntent().getLongExtra(EXTRA_PAGE_ID, 0);

        toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_search_page) {
                Intent search = new Intent(this, com.example.planer.ui.search.SearchActivity.class);
                search.putExtra(com.example.planer.ui.search.SearchActivity.EXTRA_PAGE_ID, pageId);
                startActivity(search);
                return true;
            }
            if (item.getItemId() == R.id.action_edit_page) {
                toggleEditMode();
                return true;
            }
            if (item.getItemId() == R.id.action_delete_page) {
                confirmDelete();
                return true;
            }
            return false;
        });

        titleView = findViewById(R.id.pageTitleView);
        purposeView = findViewById(R.id.pagePurposeView);
        editHint = findViewById(R.id.pageEditHint);
        blocksContainer = findViewById(R.id.pageBlocksContainer);
        pageScroll = findViewById(R.id.pageScroll);
        findViewById(R.id.pageParamsButton).setOnClickListener(v -> showParamsDialog());

        repository.page(pageId).observe(this, source -> {
            if (source == null || loaded) return;
            loaded = true;
            page = copyPage(source);
            applyHeader();
            List<PageBlock> blocks = PageContent.fromJson(page.contentJson);
            editor = new PageBlockEditor(this, blocksContainer, blocks,
                    this::scheduleSave, this::openCell, structuralEditing,
                    "page:" + pageId);
            editor.setImagePicker(callback -> {
                pendingImageCallback = callback;
                imagePicker.launch("image/*");
            });
            updateModeUi();
        });
    }

    private void applyHeader() {
        if (page == null) return;
        titleView.setText(RichText.fromStored(page.title));
        String purpose = RichText.toPlain(page.purpose).trim();
        purposeView.setText(RichText.fromStored(page.purpose));
        purposeView.setVisibility(purpose.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void updateModeUi() {
        if (editor != null) editor.setStructuralEditing(structuralEditing);
        editHint.setVisibility(structuralEditing ? View.VISIBLE : View.GONE);
        MenuItem editItem = toolbar.getMenu().findItem(R.id.action_edit_page);
        if (editItem != null) {
            editItem.setIcon(structuralEditing ? R.drawable.ic_check : R.drawable.ic_edit);
            editItem.setTitle(structuralEditing ? "Готово" : "Редактировать");
        }
    }

    private void toggleEditMode() {
        int scrollY = pageScroll.getScrollY();
        structuralEditing = !structuralEditing;
        if (!structuralEditing) saveNow(null);
        updateModeUi();
        pageScroll.post(() -> pageScroll.scrollTo(0, scrollY));
    }

    private void scheduleSave() {
        if (!loaded || page == null) return;
        handler.removeCallbacks(saveRunnable);
        handler.postDelayed(saveRunnable, 600);
    }

    private void saveNow(Runnable after) {
        handler.removeCallbacks(saveRunnable);
        if (!loaded || page == null || editor == null) return;
        page.contentJson = PageContent.toJson(editor.getBlocks());
        repository.updatePage(page, after);
    }

    private void showParamsDialog() {
        if (page == null) return;
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_page_params, null, false);
        TextInputLayout titleLayout = view.findViewById(R.id.pageParamsTitleLayout);
        EditText titleInput = view.findViewById(R.id.pageParamsTitle);
        EditText purposeInput = view.findViewById(R.id.pageParamsPurpose);
        titleInput.setText(RichText.fromStored(page.title));
        purposeInput.setText(RichText.fromStored(page.purpose));
        TextTools.attach(titleInput, null,
                new String[]{"page:" + pageId + ":title"});
        TextTools.attach(purposeInput, null,
                new String[]{"page:" + pageId + ":purpose"});

        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Параметры страницы")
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
            page.title = RichText.toStored(titleInput.getText());
            page.purpose = RichText.toStored(purposeInput.getText());
            applyHeader();
            saveNow(null);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void onImagePicked(Uri uri) {
        PageBlockEditor.ImageCallback callback = pendingImageCallback;
        pendingImageCallback = null;
        if (uri == null || callback == null) return;
        final android.content.Context appContext = getApplicationContext();
        new Thread(() -> {
            try {
                String name = ImageStore.importImage(appContext, uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    callback.onPicked(name);
                    saveNow(null);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Не удалось добавить картинку", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void openCell(PageCell cell, String label) {
        pendingCell = cell;
        saveNow(null);
        Intent intent = new Intent(this, CellEditorActivity.class);
        intent.putExtra(EXTRA_CELL_JSON, PageContent.toJson(cell.blocks));
        intent.putExtra(EXTRA_CELL_LABEL, label);
        intent.putExtra(EXTRA_EDIT_MODE, structuralEditing);
        startActivityForResult(intent, REQUEST_CELL);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CELL && resultCode == RESULT_OK && data != null && pendingCell != null) {
            String json = data.getStringExtra(EXTRA_CELL_JSON);
            int scrollY = pageScroll.getScrollY();
            List<PageBlock> blocks = PageContent.fromJson(json);
            pendingCell.blocks = new ArrayList<>(blocks);
            editor.refresh();
            saveNow(null);
            pageScroll.post(() -> pageScroll.scrollTo(0, scrollY));
        }
        pendingCell = null;
    }

    private void confirmDelete() {
        if (page == null) return;
        new SecureMaterialAlertDialogBuilder(this)
                .setTitle("Удалить страницу?")
                .setMessage("Страница и всё её содержимое будут удалены.")
                .setPositiveButton("Удалить", (dialog, which) -> {
                    handler.removeCallbacks(saveRunnable);
                    deleted = true;
                    repository.deletePage(pageId, this::finish);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    @Override
    protected void onPause() {
        if (!deleted) saveNow(null);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(saveRunnable);
        super.onDestroy();
    }

    private PlannerPage copyPage(PlannerPage source) {
        PlannerPage copy = new PlannerPage();
        copy.id = source.id;
        copy.title = source.title;
        copy.purpose = source.purpose;
        copy.templateKey = source.templateKey;
        copy.contentJson = source.contentJson;
        copy.createdAt = source.createdAt;
        copy.updatedAt = source.updatedAt;
        copy.position = source.position;
        return copy;
    }
}
