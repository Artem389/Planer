package com.example.planer.ui.pages;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.example.planer.R;
import com.example.planer.ui.SecureActivity;
import com.example.planer.util.ImageStore;
import com.google.android.material.appbar.MaterialToolbar;

import java.util.ArrayList;
import java.util.List;

public class CellEditorActivity extends SecureActivity {
    private static final int REQUEST_NESTED_CELL = 402;

    private PageBlockEditor editor;
    private List<PageBlock> blocks = new ArrayList<>();
    private PageCell pendingCell;
    private boolean structuralEditing;
    private PageBlockEditor.ImageCallback pendingImageCallback;
    private final ActivityResultLauncher<String> imagePicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(), this::onImagePicked);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cell_editor);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        String label = getIntent().getStringExtra(PageEditorActivity.EXTRA_CELL_LABEL);
        if (label != null && !label.isEmpty()) toolbar.setTitle(label);
        toolbar.setNavigationOnClickListener(v -> finishWithResult());
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_cell_done) {
                finishWithResult();
                return true;
            }
            return false;
        });

        blocks = PageContent.fromJson(getIntent().getStringExtra(PageEditorActivity.EXTRA_CELL_JSON));
        structuralEditing = getIntent().getBooleanExtra(PageEditorActivity.EXTRA_EDIT_MODE, true);
        LinearLayout container = findViewById(R.id.cellBlocksContainer);
        editor = new PageBlockEditor(this, container, blocks, null, this::openNestedCell, structuralEditing);
        editor.setImagePicker(callback -> {
            pendingImageCallback = callback;
            imagePicker.launch("image/*");
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finishWithResult();
            }
        });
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
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Не удалось добавить картинку", Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void openNestedCell(PageCell cell, String label) {
        pendingCell = cell;
        Intent intent = new Intent(this, CellEditorActivity.class);
        intent.putExtra(PageEditorActivity.EXTRA_CELL_JSON, PageContent.toJson(cell.blocks));
        intent.putExtra(PageEditorActivity.EXTRA_CELL_LABEL, label);
        intent.putExtra(PageEditorActivity.EXTRA_EDIT_MODE, structuralEditing);
        startActivityForResult(intent, REQUEST_NESTED_CELL);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_NESTED_CELL && resultCode == RESULT_OK && data != null && pendingCell != null) {
            List<PageBlock> updated = PageContent.fromJson(data.getStringExtra(PageEditorActivity.EXTRA_CELL_JSON));
            pendingCell.blocks = new ArrayList<>(updated);
            editor.refresh();
        }
        pendingCell = null;
    }

    private void finishWithResult() {
        Intent result = new Intent();
        result.putExtra(PageEditorActivity.EXTRA_CELL_JSON, PageContent.toJson(blocks));
        setResult(RESULT_OK, result);
        finish();
    }
}
