package com.example.planer.ui.pages;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.example.planer.R;
import com.example.planer.util.ImageStore;
import com.example.planer.util.RichText;
import com.example.planer.util.TextTools;
import com.example.planer.util.UiUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.example.planer.ui.SecureMaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;

public class PageBlockEditor {
    public interface Listener {
        void onChanged();
    }

    public interface CellOpener {
        void openCell(PageCell cell, String label);
    }

    public interface ImagePicker {
        void pick(ImageCallback callback);
    }

    public interface ImageCallback {
        void onPicked(String imageName);
    }

    private final Context context;
    private final LinearLayout container;
    private final List<PageBlock> blocks;
    private final Listener listener;
    private final CellOpener cellOpener;
    private final LayoutInflater inflater;
    private final String statePrefix;
    private boolean structuralEditing;
    private ImagePicker imagePicker;

    public PageBlockEditor(Context context, LinearLayout container, List<PageBlock> blocks,
                           Listener listener, CellOpener cellOpener, boolean structuralEditing) {
        this(context, container, blocks, listener, cellOpener, structuralEditing, null);
    }

    public PageBlockEditor(Context context, LinearLayout container, List<PageBlock> blocks,
                           Listener listener, CellOpener cellOpener, boolean structuralEditing,
                           String statePrefix) {
        this.context = context;
        this.container = container;
        this.blocks = blocks;
        this.listener = listener;
        this.cellOpener = cellOpener;
        this.inflater = LayoutInflater.from(context);
        this.structuralEditing = structuralEditing;
        this.statePrefix = statePrefix;
        render();
    }

    public List<PageBlock> getBlocks() {
        return blocks;
    }

    public void setImagePicker(ImagePicker picker) {
        imagePicker = picker;
    }

    public void setStructuralEditing(boolean value) {
        if (this.structuralEditing == value) return;
        this.structuralEditing = value;
        render();
    }

    public void refresh() {
        render();
    }

    private void notifyChanged() {
        if (listener != null) listener.onChanged();
    }

    private void render() {
        container.removeAllViews();
        if (!structuralEditing && blocks.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText("Страница пустая. Нажмите «Редактировать», чтобы добавить блоки.");
            empty.setTextAppearance(R.style.TextAppearance_Planer_Body);
            empty.setTextColor(ContextCompat.getColor(context, R.color.onSurfaceVariant));
            empty.setGravity(Gravity.CENTER);
            int padding = UiUtils.dp(context, 24);
            empty.setPadding(padding, padding, padding, padding);
            container.addView(empty);
        }
        for (int i = 0; i < blocks.size(); i++) {
            addBlockView(blocks.get(i), i);
        }
        if (structuralEditing) {
            MaterialButton addButton = createTextButton(container, "Добавить блок", R.drawable.ic_add, this::showBlockMenu);
            container.addView(addButton);
        }
    }

    private void addBlockView(PageBlock block, int index) {
        if (structuralEditing) {
            View card = inflater.inflate(R.layout.view_page_block_card, container, false);
            TextView label = card.findViewById(R.id.blockTypeLabel);
            ImageButton up = card.findViewById(R.id.blockMoveUp);
            ImageButton down = card.findViewById(R.id.blockMoveDown);
            ImageButton delete = card.findViewById(R.id.blockDelete);
            LinearLayout body = card.findViewById(R.id.blockBody);

            label.setText(blockLabel(block));
            up.setEnabled(index > 0);
            up.setAlpha(index > 0 ? 1f : 0.3f);
            down.setEnabled(index < blocks.size() - 1);
            down.setAlpha(index < blocks.size() - 1 ? 1f : 0.3f);

            up.setOnClickListener(v -> {
                if (index <= 0) return;
                Collections.swap(blocks, index, index - 1);
                notifyChanged();
                refresh();
            });
            down.setOnClickListener(v -> {
                if (index >= blocks.size() - 1) return;
                Collections.swap(blocks, index, index + 1);
                notifyChanged();
                refresh();
            });
            delete.setOnClickListener(v -> {
                if (index >= 0 && index < blocks.size()) {
                    blocks.remove(index);
                    notifyChanged();
                    refresh();
                }
            });

            buildBlockContent(block, body);
            container.addView(card);
        } else {
            LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            buildBlockContent(block, body);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = UiUtils.dp(context, 2);
            container.addView(body, params);
        }
    }

    private void buildBlockContent(PageBlock block, LinearLayout body) {
        if (PageBlock.TYPE_CHECKLIST.equals(block.type)) {
            buildChecklist(block, body);
        } else if (PageBlock.TYPE_TABLE.equals(block.type)) {
            buildTable(block, body);
        } else if (PageBlock.TYPE_IMAGE.equals(block.type)) {
            buildImage(block, body);
        } else {
            buildText(block, body, PageBlock.TYPE_HEADING.equals(block.type));
        }
    }

    private String blockLabel(PageBlock block) {
        if (PageBlock.TYPE_HEADING.equals(block.type)) return "ЗАГОЛОВОК";
        if (PageBlock.TYPE_CHECKLIST.equals(block.type)) return "ЧЕК-ЛИСТ";
        if (PageBlock.TYPE_TABLE.equals(block.type)) return "ТАБЛИЦА";
        if (PageBlock.TYPE_IMAGE.equals(block.type)) return "КАРТИНКА";
        return "ТЕКСТ";
    }

    private void buildText(PageBlock block, LinearLayout body, boolean heading) {
        EditText input = createInput(heading ? "Заголовок" : "Текст",
                block.text == null ? "" : block.text, heading ? 20 : 15, heading, true);
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                block.text = RichText.toStored(s);
                notifyChanged();
            }
        });
        TextTools.attach(input, () -> {
            block.text = RichText.toStored(input.getText());
            notifyChanged();
        }, blockStateKey(block, "text"));
        body.addView(input);
    }

    private String[] blockStateKey(PageBlock block, String suffix) {
        if (statePrefix == null) return null;
        String content = block.text == null ? "" : block.text;
        return new String[]{statePrefix + ":" + suffix + ":" + blocks.indexOf(block)
                + ":" + block.type + ":" + content.hashCode()};
    }

    private void buildImage(PageBlock block, LinearLayout body) {
        String path = block.imagePath == null ? "" : block.imagePath;
        if (!path.isEmpty()) {
            Bitmap bitmap = ImageStore.load(context, path, 1200);
            if (bitmap != null) {
                ImageView image = new ImageView(context);
                image.setAdjustViewBounds(true);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setMaxHeight(UiUtils.dp(context, 360));
                image.setImageBitmap(bitmap);
                image.setContentDescription(block.text == null || block.text.trim().isEmpty()
                        ? "Картинка" : block.text.trim());
                body.addView(image, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            } else {
                addImagePlaceholder(body, "Картинка не найдена");
            }
        } else if (!structuralEditing) {
            addImagePlaceholder(body, "Картинка не выбрана");
        }

        if (structuralEditing) {
            if (path.isEmpty()) addImagePlaceholder(body, "Картинка не выбрана");
            MaterialButton choose = createTextButton(body,
                    path.isEmpty() ? "Выбрать картинку" : "Заменить картинку", 0,
                    () -> pickImageFor(block));
            body.addView(choose);
        }

        EditText caption = createInput("Подпись к картинке", block.text == null ? "" : block.text,
                14, false, false);
        caption.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                block.text = RichText.toStored(s);
                notifyChanged();
            }
        });
        TextTools.attach(caption, () -> {
            block.text = RichText.toStored(caption.getText());
            notifyChanged();
        }, blockStateKey(block, "caption"));
        body.addView(caption);
    }

    private void addImagePlaceholder(LinearLayout body, String text) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextAppearance(R.style.TextAppearance_Planer_Caption);
        view.setTextColor(ContextCompat.getColor(context, R.color.onSurfaceVariant));
        view.setGravity(Gravity.CENTER);
        int padding = UiUtils.dp(context, 20);
        view.setPadding(padding, padding, padding, padding);
        body.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void pickImageFor(PageBlock block) {
        if (imagePicker == null) {
            Toast.makeText(context, "Выбор картинки недоступен", Toast.LENGTH_SHORT).show();
            return;
        }
        imagePicker.pick(name -> {
            block.imagePath = name;
            notifyChanged();
            refresh();
        });
    }

    private void buildChecklist(PageBlock block, LinearLayout body) {
        for (ChecklistItem item : block.items) {
            addChecklistItem(block, body, item, null, 0);
        }
        if (structuralEditing) {
            MaterialButton addItem = createTextButton(body, "Добавить пункт", R.drawable.ic_add, () -> {
                block.items.add(new ChecklistItem());
                notifyChanged();
                refresh();
            });
            body.addView(addItem);
        }
    }

    private void addChecklistItem(PageBlock block, LinearLayout body, ChecklistItem item,
                                  ChecklistItem parent, int depth) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (depth > 0) row.setPadding(UiUtils.dp(context, 28 * depth), 0, 0, 0);

        CheckBox check = new com.google.android.material.checkbox.MaterialCheckBox(context);
        check.setChecked(item.checked);
        check.setContentDescription(depth > 0 ? "Отметить подпункт" : "Отметить пункт");
        check.setOnCheckedChangeListener((buttonView, isChecked) -> {
            item.checked = isChecked;
            notifyChanged();
        });
        row.addView(check, new LinearLayout.LayoutParams(UiUtils.dp(context, 36), UiUtils.dp(context, 36)));

        EditText input = createInput(depth > 0 ? "Подпункт" : "Пункт",
                item.text == null ? "" : item.text, 15, false, false);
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
                notifyChanged();
            }
        });
        TextTools.attach(input, () -> {
            item.text = RichText.toStored(input.getText());
            notifyChanged();
        });
        row.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (structuralEditing) {
            ImageButton remove = inflateIconButton(row, R.drawable.ic_delete,
                    depth > 0 ? "Удалить подпункт" : "Удалить пункт");
            remove.setOnClickListener(v -> {
                if (parent == null) block.items.remove(item);
                else parent.children.remove(item);
                notifyChanged();
                refresh();
            });
            row.addView(remove, new LinearLayout.LayoutParams(UiUtils.dp(context, 34), UiUtils.dp(context, 34)));
        }
        body.addView(row);

        for (ChecklistItem child : item.children) {
            if (child != null) addChecklistItem(block, body, child, item, depth + 1);
        }
        if (structuralEditing && depth == 0) {
            MaterialButton addChild = createTextButton(body, "Подпункт", R.drawable.ic_add, () -> {
                item.children.add(new ChecklistItem());
                notifyChanged();
                refresh();
            });
            LinearLayout.LayoutParams childParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            childParams.setMarginStart(UiUtils.dp(context, 28 * (depth + 1)));
            body.addView(addChild, childParams);
        }
    }

    private void buildTable(PageBlock block, LinearLayout body) {
        block.ensureTableShape();
        if (structuralEditing) {
            TextView summary = new TextView(context);
            summary.setText("Таблица " + block.rowCount() + " × " + block.columnCount());
            summary.setTextAppearance(R.style.TextAppearance_Planer_Caption);
            summary.setTextColor(ContextCompat.getColor(context, R.color.onSurfaceVariant));
            body.addView(summary);

            HorizontalScrollView controlsScroll = new HorizontalScrollView(context);
            controlsScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout controls = new LinearLayout(context);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controlsScroll.addView(controls, new HorizontalScrollView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            body.addView(controlsScroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            MaterialButton addRow = createTextButton(controls, "Строка", R.drawable.ic_add, () -> {
                block.addRow();
                notifyChanged();
                refresh();
            });
            controls.addView(addRow);
            MaterialButton addColumn = createTextButton(controls, "Столбец", R.drawable.ic_add, () -> {
                block.addColumn();
                notifyChanged();
                refresh();
            });
            controls.addView(addColumn);
            MaterialButton removeRow = createTextButton(controls, "Строка", R.drawable.ic_remove, () -> {
                block.removeLastRow();
                notifyChanged();
                refresh();
            });
            removeRow.setEnabled(block.rowCount() > 1);
            controls.addView(removeRow);
            MaterialButton removeColumn = createTextButton(controls, "Столбец", R.drawable.ic_remove, () -> {
                block.removeLastColumn();
                notifyChanged();
                refresh();
            });
            removeColumn.setEnabled(block.columnCount() > 1);
            controls.addView(removeColumn);
        }

        HorizontalScrollView tableScroll = new HorizontalScrollView(context);
        tableScroll.setHorizontalScrollBarEnabled(false);
        TableLayout table = new TableLayout(context);
        table.setStretchAllColumns(false);
        table.setShrinkAllColumns(false);
        for (int r = 0; r < block.cells.size(); r++) {
            TableRow tableRow = new TableRow(context);
            List<PageCell> rowCells = block.cells.get(r);
            for (int c = 0; c < rowCells.size(); c++) {
                final int rowIndex = r;
                final int colIndex = c;
                PageCell cell = rowCells.get(c);
                MaterialCardView cellCard = (MaterialCardView) inflater.inflate(
                        R.layout.view_table_cell, tableRow, false);
                TextView cellText = cellCard.findViewById(R.id.cellText);
                cellText.setText(PageContent.preview(cell.blocks));
                cellCard.setMinimumWidth(UiUtils.dp(context, 110));
                if (!structuralEditing) {
                    cellCard.setCardElevation(0f);
                    cellCard.setMinimumWidth(UiUtils.dp(context, 92));
                    ViewGroup.LayoutParams cellParams = cellCard.getLayoutParams();
                    if (cellParams instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) cellParams;
                        int margin = UiUtils.dp(context, 2);
                        margins.setMargins(margin, margin, margin, margin);
                        cellCard.setLayoutParams(margins);
                    }
                    cellText.setPadding(UiUtils.dp(context, 8), UiUtils.dp(context, 6),
                            UiUtils.dp(context, 8), UiUtils.dp(context, 6));
                    cellText.setMinWidth(UiUtils.dp(context, 90));
                    cellText.setMinHeight(UiUtils.dp(context, 36));
                    cellText.setMaxLines(3);
                    cellText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                }
                cellCard.setOnClickListener(v -> {
                    if (cellOpener != null) {
                        cellOpener.openCell(cell, "Ячейка " + (rowIndex + 1) + "×" + (colIndex + 1));
                    }
                });
                tableRow.addView(cellCard);
            }
            table.addView(tableRow);
        }
        tableScroll.addView(table, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(tableScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private EditText createInput(String hint, String text, float textSizeSp, boolean bold, boolean multiline) {
        EditText input = new EditText(context);
        input.setBackground(null);
        input.setPadding(UiUtils.dp(context, 2), UiUtils.dp(context, 3),
                UiUtils.dp(context, 2), UiUtils.dp(context, 3));
        input.setTextColor(ContextCompat.getColor(context, R.color.onSurface));
        input.setHintTextColor(ContextCompat.getColor(context, R.color.muted));
        input.setHint(hint);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        input.setTypeface(ResourcesCompat.getFont(context,
                bold ? R.font.lora_semibold : R.font.manrope_regular));
        input.setGravity(Gravity.TOP | Gravity.START);
        if (multiline) {
            input.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            if (bold) input.setMaxLines(3);
            else input.setMinLines(2);
        } else {
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setSingleLine(true);
        }
        input.setText(RichText.fromStored(text));
        if (!structuralEditing) gateReadOnly(input);
        return input;
    }

    /** В режиме чтения текст открывается для правки двойным нажатием. */
    private void gateReadOnly(EditText input) {
        input.setFocusable(false);
        input.setFocusableInTouchMode(false);
        input.setCursorVisible(false);
        final long[] lastTap = {0};
        input.setOnClickListener(v -> {
            long now = SystemClock.uptimeMillis();
            if (now - lastTap[0] > 350) {
                lastTap[0] = now;
                return;
            }
            lastTap[0] = 0;
            input.setFocusableInTouchMode(true);
            input.setFocusable(true);
            input.setCursorVisible(true);
            input.requestFocus();
            input.setSelection(input.getText().length());
            InputMethodManager keyboard = (InputMethodManager) context
                    .getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
        input.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) return;
            input.post(() -> {
                if (input.hasFocus()) return;
                input.setFocusable(false);
                input.setFocusableInTouchMode(false);
                input.setCursorVisible(false);
            });
        });
    }

    private MaterialButton createTextButton(ViewGroup parent, String text, int iconRes, Runnable action) {
        MaterialButton button = (MaterialButton) inflater.inflate(R.layout.view_small_text_button, parent, false);
        button.setText(text);
        if (iconRes != 0) button.setIconResource(iconRes);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private ImageButton inflateIconButton(ViewGroup parent, int iconRes, String description) {
        ImageButton button = (ImageButton) inflater.inflate(R.layout.view_small_icon_button, parent, false);
        button.setImageResource(iconRes);
        button.setContentDescription(description);
        return button;
    }

    private void showBlockMenu() {
        new SecureMaterialAlertDialogBuilder(context)
                .setTitle("Добавить блок")
                .setItems(new String[]{"Заголовок", "Текст", "Чек-лист", "Таблица", "Картинка"},
                        (dialog, which) -> {
                    if (which == 0) {
                        blocks.add(PageBlock.heading(""));
                    } else if (which == 1) {
                        blocks.add(PageBlock.paragraph(""));
                    } else if (which == 2) {
                        blocks.add(PageBlock.checklist(""));
                    } else if (which == 3) {
                        blocks.add(PageBlock.table(2, 2));
                    } else {
                        PageBlock image = PageBlock.image("", "");
                        blocks.add(image);
                        notifyChanged();
                        refresh();
                        pickImageFor(image);
                        return;
                    }
                    notifyChanged();
                    refresh();
                })
                .show();
    }
}
