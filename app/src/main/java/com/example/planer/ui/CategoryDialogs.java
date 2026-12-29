package com.example.planer.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.example.planer.R;
import com.example.planer.data.Category;
import com.example.planer.util.UiUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

public final class CategoryDialogs {
    public interface Listener {
        void onSave(Category category, boolean isNew);

        void onDelete(Category category);
    }

    private static final int COLOR_COUNT = 8;

    private CategoryDialogs() {
    }

    public static void showManager(Context context, int kind, List<Category> categories, Listener listener) {
        if (categories == null || categories.isEmpty()) {
            showEditor(context, null, kind, listener);
            return;
        }
        List<String> names = new ArrayList<>();
        for (Category category : categories) names.add(category.name);
        MaterialAlertDialogBuilder builder = new SecureMaterialAlertDialogBuilder(context)
                .setTitle("Категории")
                .setItems(names.toArray(new String[0]), (dialog, which) ->
                        showEditor(context, categories.get(which), kind, listener))
                .setPositiveButton("Добавить", (dialog, which) ->
                        showEditor(context, null, kind, listener))
                .setNegativeButton("Закрыть", null);
        builder.show();
    }

    public static void showEditor(Context context, @Nullable Category existing, int kind, Listener listener) {
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_category, null, false);
        TextInputLayout nameLayout = view.findViewById(R.id.categoryNameLayout);
        EditText nameInput = view.findViewById(R.id.categoryNameInput);
        GridLayout colorGrid = view.findViewById(R.id.colorGrid);

        if (existing != null) nameInput.setText(existing.name);

        final int[] selectedColor = {existing == null ? 0 : existing.colorIndex};
        final List<ImageView> swatches = new ArrayList<>();
        for (int i = 0; i < COLOR_COUNT; i++) {
            final int colorIndex = i;
            ImageView swatch = new ImageView(context);
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = UiUtils.dp(context, 44);
            params.height = UiUtils.dp(context, 44);
            params.setMargins(UiUtils.dp(context, 4), UiUtils.dp(context, 4),
                    UiUtils.dp(context, 4), UiUtils.dp(context, 4));
            swatch.setLayoutParams(params);
            swatch.setScaleType(ImageView.ScaleType.CENTER);
            swatch.setContentDescription("Цвет " + (i + 1));
            swatch.setOnClickListener(v -> {
                selectedColor[0] = colorIndex;
                for (int j = 0; j < swatches.size(); j++) updateSwatch(swatches.get(j), j, selectedColor[0], context);
            });
            swatches.add(swatch);
            colorGrid.addView(swatch);
        }
        for (int i = 0; i < swatches.size(); i++) updateSwatch(swatches.get(i), i, selectedColor[0], context);

        MaterialAlertDialogBuilder builder = new SecureMaterialAlertDialogBuilder(context)
                .setTitle(existing == null ? "Новая категория" : "Изменить категорию")
                .setView(view)
                .setPositiveButton("Сохранить", null)
                .setNegativeButton("Отмена", null);
        if (existing != null) {
            builder.setNeutralButton("Удалить", null);
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String name = nameInput.getText().toString().trim();
                if (name.isEmpty()) {
                    nameLayout.setError("Введите название");
                    return;
                }
                Category category = existing == null
                        ? new Category(kind, name, selectedColor[0], 0)
                        : existing;
                category.name = name;
                category.colorIndex = selectedColor[0];
                listener.onSave(category, existing == null);
                dialog.dismiss();
            });
            if (existing != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                        confirmDelete(context, existing, kind, dialog, listener));
            }
        });
        dialog.show();
    }

    private static void updateSwatch(ImageView swatch, int index, int selected, Context context) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(UiUtils.categoryColor(index));
        if (index == selected) {
            shape.setStroke(UiUtils.dp(context, 3), 0xFFFFFFFF);
            swatch.setImageResource(R.drawable.ic_check);
            swatch.setColorFilter(0xFFFFFFFF);
        } else {
            shape.setStroke(UiUtils.dp(context, 1), 0x55FFFFFF);
            swatch.setImageDrawable(null);
        }
        swatch.setBackground(shape);
    }

    private static void confirmDelete(Context context, Category category, int kind,
                                      AlertDialog editor, Listener listener) {
        String message;
        if (kind == Category.KIND_SCHEDULE) {
            message = "Все события этой категории будут удалены. Задачи по ним останутся в разделе «Дела».";
        } else if (kind == Category.KIND_IDEAS) {
            message = "Идеи останутся, но без категории.";
        } else {
            message = "Дела останутся, но без категории.";
        }
        new SecureMaterialAlertDialogBuilder(context)
                .setTitle("Удалить «" + category.name + "»?")
                .setMessage(message)
                .setPositiveButton("Удалить", (dialog, which) -> {
                    editor.dismiss();
                    listener.onDelete(category);
                })
                .setNegativeButton("Отмена", null)
                .show();
    }
}
