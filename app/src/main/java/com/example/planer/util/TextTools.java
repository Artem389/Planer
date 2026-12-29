package com.example.planer.util;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.example.planer.R;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * Контекстное меню текста: одинаковые действия для ПК (правая кнопка) и телефона
 * (долгое нажатие/выделение). Оформление хранится как HTML через RichText.
 */
public final class TextTools {
    private static final int ID_BOLD = 1;
    private static final int ID_ITALIC = 2;
    private static final int ID_BIGGER = 3;
    private static final int ID_SMALLER = 4;
    private static final int ID_MORE = 5;
    private static final int ID_SPECIAL = 6;
    private static final int ID_CHECK = 10;
    private static final int ID_IN_PROGRESS = 11;
    private static final int ID_DONE = 12;
    private static final int ID_CANCELED = 13;
    private static final int ID_SEPARATOR = 14;

    private static final String CHECK_PREFIX = "✅ ";
    private static final String IN_PROGRESS_PREFIX = "🟡 В работе · ";
    private static final String DONE_PREFIX = "✅ Выполнен · ";
    private static final String CANCELED_PREFIX = "🔴 Отменён · ";
    public static final String SEPARATOR = "────────────";

    private TextTools() {
    }

    public static void attach(EditText input, Runnable onChanged) {
        attach(input, onChanged, null);
    }

    public static void attach(EditText input, Runnable onChanged, String[] stateKeyRef) {
        input.setOnContextClickListener(v -> {
            showMenu(input, onChanged);
            return true;
        });
        // Долгое нажатие оставляем системе: она выделяет слово и открывает меню
        // выделения, куда ниже добавляются действия форматирования.
        input.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(0, ID_BOLD, 0, "Жирный");
                menu.add(0, ID_ITALIC, 0, "Курсив");
                menu.add(0, ID_BIGGER, 0, "Крупнее");
                menu.add(0, ID_SMALLER, 0, "Мельче");
                menu.add(0, ID_MORE, 0, "Ещё…");
                menu.add(0, ID_SPECIAL, 0, "Спецсимволы");
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return true;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int id = item.getItemId();
                boolean changed = false;
                if (id == ID_BOLD) changed = applyStyle(input, Typeface.BOLD, onChanged);
                else if (id == ID_ITALIC) changed = applyStyle(input, Typeface.ITALIC, onChanged);
                else if (id == ID_BIGGER) changed = applySize(input, true, onChanged);
                else if (id == ID_SMALLER) changed = applySize(input, false, onChanged);
                else if (id == ID_MORE || id == ID_SPECIAL) showMenu(input, onChanged);
                return changed || id == ID_MORE || id == ID_SPECIAL;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        });
        CollapsibleText.attach(input, stateKeyRef);
        input.setCustomInsertionActionModeCallback(new ActionMode.Callback() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(0, ID_CHECK, 0, "Галочка");
                menu.add(0, ID_IN_PROGRESS, 0, "В работе");
                menu.add(0, ID_DONE, 0, "Выполнен");
                menu.add(0, ID_CANCELED, 0, "Отменён");
                menu.add(0, ID_SEPARATOR, 0, "Разделитель");
                menu.add(0, ID_MORE, 0, "Ещё…");
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return true;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int id = item.getItemId();
                if (id == ID_CHECK) applyLinePrefix(input, CHECK_PREFIX, onChanged);
                else if (id == ID_IN_PROGRESS) applyLinePrefix(input, IN_PROGRESS_PREFIX, onChanged);
                else if (id == ID_DONE) applyLinePrefix(input, DONE_PREFIX, onChanged);
                else if (id == ID_CANCELED) applyLinePrefix(input, CANCELED_PREFIX, onChanged);
                else if (id == ID_SEPARATOR) insertSeparator(input, onChanged);
                else if (id == ID_MORE) showMenu(input, onChanged);
                return id == ID_CHECK || id == ID_IN_PROGRESS || id == ID_DONE
                        || id == ID_CANCELED || id == ID_SEPARATOR || id == ID_MORE;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
            }
        });
    }

    private static void showMenu(EditText input, Runnable onChanged) {
        int start = input.getSelectionStart();
        int end = input.getSelectionEnd();
        boolean hasSelection = start >= 0 && end >= 0 && start != end;
        Context context = input.getContext();

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        int padding = UiUtils.dp(context, 12);
        list.setPadding(padding, UiUtils.dp(context, 4), padding, padding);

        if (hasSelection) {
            section(list, context, "ВЫДЕЛЕННЫЙ ТЕКСТ");
            action(list, context, "Жирный", () -> applyStyle(input, Typeface.BOLD, onChanged));
            action(list, context, "Курсив", () -> applyStyle(input, Typeface.ITALIC, onChanged));
            action(list, context, "Крупнее", () -> applySize(input, true, onChanged));
            action(list, context, "Мельче", () -> applySize(input, false, onChanged));
            action(list, context, "Обычный текст", () -> clearFormatting(input, onChanged));
        } else {
            section(list, context, "СПЕЦСИМВОЛЫ И СТАТУСЫ");
            action(list, context, "Отметить строку галочкой", () ->
                    applyLinePrefix(input, CHECK_PREFIX, onChanged));
            action(list, context, "В работе", () ->
                    applyLinePrefix(input, IN_PROGRESS_PREFIX, onChanged));
            action(list, context, "Выполнен", () ->
                    applyLinePrefix(input, DONE_PREFIX, onChanged));
            action(list, context, "Отменён", () ->
                    applyLinePrefix(input, CANCELED_PREFIX, onChanged));
            action(list, context, "Разделитель", () -> insertSeparator(input, onChanged));
        }

        action(list, context, "Копировать", () -> copy(input, false));
        action(list, context, "Вырезать", () -> copy(input, true));
        action(list, context, "Вставить", () -> paste(input, onChanged));
        action(list, context, "Выделить всё", () -> {
            input.requestFocus();
            input.setSelection(0, input.getText().length());
        });
        if (!hasSelection) {
            action(list, context, "Жирный, курсив и размер", () -> {
                Toast.makeText(context, "Сначала выделите текст", Toast.LENGTH_SHORT).show();
            });
        }

        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        AlertDialog dialog = new SecureMaterialAlertDialogBuilder(context)
                .setTitle("Текст")
                .setView(scroll)
                .setPositiveButton("Закрыть", null)
                .create();
        dialog.show();
    }

    private static void section(LinearLayout list, Context context, String title) {
        TextView label = new TextView(context);
        label.setText(title);
        label.setTextAppearance(R.style.TextAppearance_Planer_Section);
        label.setPadding(UiUtils.dp(context, 8), UiUtils.dp(context, 10),
                UiUtils.dp(context, 8), UiUtils.dp(context, 2));
        list.addView(label);
    }

    private static void action(LinearLayout list, Context context, String title, Runnable runnable) {
        MaterialButton button = (MaterialButton) LayoutInflater.from(context)
                .inflate(R.layout.view_small_text_button, list, false);
        button.setText(title);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setAllCaps(false);
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setMinHeight(UiUtils.dp(context, 48));
        button.setOnClickListener(v -> {
            // Закрываем меню, чтобы не потерять выделение при возврате к полю.
            if (v.getParent() instanceof LinearLayout) {
                // Диалог закроется по кнопке «Закрыть»; действие можно применить сразу.
            }
            runnable.run();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        list.addView(button, params);
    }

    private static boolean applyStyle(EditText input, int style, Runnable onChanged) {
        int[] range = selection(input);
        if (range[0] == range[1]) {
            Toast.makeText(input.getContext(), "Выделите текст", Toast.LENGTH_SHORT).show();
            return false;
        }
        Editable editable = input.getText();
        if (editable == null) return false;
        splitStyleSpans(editable, range[0], range[1], style);
        editable.setSpan(new StyleSpan(style), range[0], range[1],
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (onChanged != null) onChanged.run();
        return true;
    }

    private static void splitStyleSpans(Editable editable, int start, int end, int style) {
        StyleSpan[] spans = editable.getSpans(start, end, StyleSpan.class);
        for (StyleSpan span : spans) {
            if ((span.getStyle() & style) == 0) continue;
            int spanStart = editable.getSpanStart(span);
            int spanEnd = editable.getSpanEnd(span);
            editable.removeSpan(span);
            if (spanStart < start) {
                editable.setSpan(new StyleSpan(span.getStyle()), spanStart, start,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (spanEnd > end) {
                editable.setSpan(new StyleSpan(span.getStyle()), end, spanEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
    }

    private static boolean applySize(EditText input, boolean bigger, Runnable onChanged) {
        int[] range = selection(input);
        if (range[0] == range[1]) {
            Toast.makeText(input.getContext(), "Выделите текст", Toast.LENGTH_SHORT).show();
            return false;
        }
        Editable editable = input.getText();
        if (editable == null) return false;
        for (RelativeSizeSpan span : editable.getSpans(range[0], range[1], RelativeSizeSpan.class)) {
            int spanStart = editable.getSpanStart(span);
            int spanEnd = editable.getSpanEnd(span);
            editable.removeSpan(span);
            if (spanStart < range[0]) {
                editable.setSpan(new RelativeSizeSpan(span.getSizeChange()), spanStart, range[0],
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (spanEnd > range[1]) {
                editable.setSpan(new RelativeSizeSpan(span.getSizeChange()), range[1], spanEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        editable.setSpan(new RelativeSizeSpan(bigger ? 1.25f : 0.85f),
                range[0], range[1], Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (onChanged != null) onChanged.run();
        return true;
    }

    private static void clearFormatting(EditText input, Runnable onChanged) {
        int[] range = selection(input);
        Editable editable = input.getText();
        if (editable == null) return;
        int start = range[0];
        int end = range[1];
        if (start == end) {
            start = 0;
            end = editable.length();
        }
        for (StyleSpan span : editable.getSpans(start, end, StyleSpan.class)) {
            editable.removeSpan(span);
        }
        for (RelativeSizeSpan span : editable.getSpans(start, end, RelativeSizeSpan.class)) {
            editable.removeSpan(span);
        }
        if (onChanged != null) onChanged.run();
    }

    private static void applyLinePrefix(EditText input, String prefix, Runnable onChanged) {
        Editable editable = input.getText();
        if (editable == null) return;
        int cursor = Math.max(0, input.getSelectionStart());
        String text = editable.toString();
        int lineStart = text.lastIndexOf('\n', Math.max(0, cursor - 1)) + 1;
        int lineEnd = text.indexOf('\n', cursor);
        if (lineEnd < 0) lineEnd = text.length();
        if (lineStart > lineEnd) lineStart = lineEnd;
        String line = text.substring(lineStart, lineEnd);
        boolean already = line.startsWith(prefix);
        String clean = stripLinePrefixes(line);
        editable.replace(lineStart, lineEnd, already ? clean : prefix + clean);
        input.setSelection(already ? lineStart : lineStart + prefix.length());
        if (onChanged != null) onChanged.run();
    }

    private static String stripLinePrefixes(String line) {
        String value = line;
        boolean changed = true;
        while (changed) {
            changed = false;
            for (String prefix : new String[]{CHECK_PREFIX, IN_PROGRESS_PREFIX,
                    DONE_PREFIX, CANCELED_PREFIX}) {
                if (value.startsWith(prefix)) {
                    value = value.substring(prefix.length());
                    changed = true;
                }
            }
        }
        return value;
    }

    private static void insertSeparator(EditText input, Runnable onChanged) {
        Editable editable = input.getText();
        if (editable == null) return;
        int cursor = Math.max(0, input.getSelectionStart());
        String text = editable.toString();
        int lineEnd = text.indexOf('\n', cursor);
        if (lineEnd < 0) lineEnd = text.length();
        editable.insert(lineEnd, "\n" + SEPARATOR + "\n");
        input.setSelection(Math.min(editable.length(), lineEnd + SEPARATOR.length() + 2));
        if (onChanged != null) onChanged.run();
    }

    private static void copy(EditText input, boolean cut) {
        int[] range = selection(input);
        if (range[0] == range[1]) {
            Toast.makeText(input.getContext(), "Выделите текст", Toast.LENGTH_SHORT).show();
            return;
        }
        String text = input.getText().subSequence(range[0], range[1]).toString();
        ClipboardManager clipboard = (ClipboardManager) input.getContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText("Текст", text));
        if (cut) input.getText().delete(range[0], range[1]);
    }

    private static void paste(EditText input, Runnable onChanged) {
        ClipboardManager clipboard = (ClipboardManager) input.getContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip()
                || clipboard.getPrimaryClip() == null
                || clipboard.getPrimaryClip().getItemCount() == 0) {
            Toast.makeText(input.getContext(), "Буфер обмена пуст", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(input.getContext());
        if (text == null) return;
        int[] range = selection(input);
        input.getText().replace(range[0], range[1], text);
        if (onChanged != null) onChanged.run();
    }

    private static int[] selection(EditText input) {
        int start = input.getSelectionStart();
        int end = input.getSelectionEnd();
        if (start < 0) start = 0;
        if (end < 0) end = 0;
        if (start > end) {
            int swap = start;
            start = end;
            end = swap;
        }
        return new int[]{start, end};
    }
}
