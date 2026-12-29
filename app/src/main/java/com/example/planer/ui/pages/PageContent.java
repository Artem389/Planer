package com.example.planer.ui.pages;

import com.example.planer.util.RichText;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class PageContent {
    private PageContent() {
    }

    public static String toJson(List<PageBlock> blocks) {
        return blocksToArray(blocks).toString();
    }

    private static JSONArray blocksToArray(List<PageBlock> blocks) {
        JSONArray array = new JSONArray();
        if (blocks == null) return array;
        for (PageBlock block : blocks) {
            if (block != null) array.put(blockToJson(block));
        }
        return array;
    }

    private static JSONObject blockToJson(PageBlock block) {
        JSONObject object = new JSONObject();
        try {
            object.put("type", block.type);
            if (PageBlock.TYPE_HEADING.equals(block.type) || PageBlock.TYPE_PARAGRAPH.equals(block.type)) {
                object.put("text", block.text == null ? "" : block.text);
            } else if (PageBlock.TYPE_IMAGE.equals(block.type)) {
                object.put("text", block.text == null ? "" : block.text);
                object.put("imagePath", block.imagePath == null ? "" : block.imagePath);
            } else if (PageBlock.TYPE_CHECKLIST.equals(block.type)) {
                JSONArray items = new JSONArray();
                for (ChecklistItem item : block.items) {
                    items.put(checklistItemToJson(item));
                }
                object.put("items", items);
            } else if (PageBlock.TYPE_TABLE.equals(block.type)) {
                block.ensureTableShape();
                JSONArray rows = new JSONArray();
                for (List<PageCell> row : block.cells) {
                    JSONArray cells = new JSONArray();
                    for (PageCell cell : row) {
                        cells.put(blocksToArray(cell.blocks));
                    }
                    rows.put(cells);
                }
                object.put("rows", rows);
            } else {
                object.put("type", PageBlock.TYPE_PARAGRAPH);
                object.put("text", block.text == null ? "" : block.text);
            }
        } catch (JSONException ignored) {
        }
        return object;
    }

    private static JSONObject checklistItemToJson(ChecklistItem item) throws JSONException {
        JSONObject object = new JSONObject();
        object.put("text", item.text == null ? "" : item.text);
        object.put("checked", item.checked);
        if (item.children != null && !item.children.isEmpty()) {
            JSONArray children = new JSONArray();
            for (ChecklistItem child : item.children) {
                if (child != null) children.put(checklistItemToJson(child));
            }
            object.put("children", children);
        }
        return object;
    }

    private static ChecklistItem checklistItemFromJson(JSONObject object) {
        ChecklistItem item = new ChecklistItem(object.optString("text", ""));
        item.checked = object.optBoolean("checked", false);
        JSONArray children = object.optJSONArray("children");
        if (children != null) {
            for (int i = 0; i < children.length(); i++) {
                JSONObject childObject = children.optJSONObject(i);
                if (childObject != null) item.children.add(checklistItemFromJson(childObject));
            }
        }
        return item;
    }

    public static List<PageBlock> fromJson(String json) {
        List<PageBlock> blocks = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return blocks;
        try {
            JSONArray array = new JSONArray(json);
            blocks.addAll(blocksFromArray(array));
        } catch (Exception ignored) {
            blocks.add(PageBlock.paragraph(""));
        }
        return blocks;
    }

    private static List<PageBlock> blocksFromArray(JSONArray array) {
        List<PageBlock> blocks = new ArrayList<>();
        if (array == null) return blocks;
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object == null) continue;
            PageBlock block = blockFromJson(object);
            if (block != null) blocks.add(block);
        }
        return blocks;
    }

    private static PageBlock blockFromJson(JSONObject object) {
        String type = object.optString("type", PageBlock.TYPE_PARAGRAPH);
        PageBlock block = new PageBlock();
        block.type = type;
        if (PageBlock.TYPE_HEADING.equals(type) || PageBlock.TYPE_PARAGRAPH.equals(type)) {
            block.text = object.optString("text", "");
        } else if (PageBlock.TYPE_IMAGE.equals(type)) {
            block.text = object.optString("text", "");
            block.imagePath = object.optString("imagePath", "");
        } else if (PageBlock.TYPE_CHECKLIST.equals(type)) {
            JSONArray items = object.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject itemObject = items.optJSONObject(i);
                    if (itemObject == null) continue;
                    block.items.add(checklistItemFromJson(itemObject));
                }
            }
        } else if (PageBlock.TYPE_TABLE.equals(type)) {
            JSONArray rows = object.optJSONArray("rows");
            if (rows != null) {
                for (int r = 0; r < rows.length(); r++) {
                    JSONArray rowArray = rows.optJSONArray(r);
                    List<PageCell> row = new ArrayList<>();
                    if (rowArray != null) {
                        for (int c = 0; c < rowArray.length(); c++) {
                            JSONArray cellArray = rowArray.optJSONArray(c);
                            PageCell cell = new PageCell();
                            if (cellArray != null) cell.blocks.addAll(blocksFromArray(cellArray));
                            row.add(cell);
                        }
                    }
                    block.cells.add(row);
                }
            }
            block.ensureTableShape();
        } else {
            block.type = PageBlock.TYPE_PARAGRAPH;
            block.text = object.optString("text", "");
        }
        return block;
    }

    /** Весь текст страницы для поиска, включая вложенные таблицы. */
    public static String allText(List<PageBlock> blocks) {
        StringBuilder builder = new StringBuilder();
        if (blocks == null) return "";
        for (PageBlock block : blocks) {
            appendBlockText(builder, block);
        }
        return builder.toString();
    }

    public static String blockText(PageBlock block) {
        StringBuilder builder = new StringBuilder();
        appendBlockText(builder, block);
        return builder.toString();
    }

    private static void appendBlockText(StringBuilder builder, PageBlock block) {
        if (block == null) return;
        if (PageBlock.TYPE_HEADING.equals(block.type) || PageBlock.TYPE_PARAGRAPH.equals(block.type)
                || PageBlock.TYPE_IMAGE.equals(block.type)) {
            appendLine(builder, RichText.toPlain(block.text));
        } else if (PageBlock.TYPE_CHECKLIST.equals(block.type)) {
            for (ChecklistItem item : block.items) appendChecklistText(builder, item);
        } else if (PageBlock.TYPE_TABLE.equals(block.type)) {
            block.ensureTableShape();
            for (List<PageCell> row : block.cells) {
                for (PageCell cell : row) {
                    appendBlockText(builder, cell == null ? null : cell.blocks);
                }
            }
        }
    }

    private static void appendBlockText(StringBuilder builder, List<PageBlock> blocks) {
        if (blocks == null) return;
        for (PageBlock block : blocks) appendBlockText(builder, block);
    }

    private static void appendChecklistText(StringBuilder builder, ChecklistItem item) {
        if (item == null) return;
        appendLine(builder, RichText.toPlain(item.text));
        for (ChecklistItem child : item.children) appendChecklistText(builder, child);
    }

    private static void appendLine(StringBuilder builder, String text) {
        if (text == null || text.trim().isEmpty()) return;
        if (builder.length() > 0) builder.append('\n');
        builder.append(text.trim());
    }

    public static String preview(List<PageBlock> blocks) {
        String result = previewBlocks(blocks, 0);
        return result.isEmpty() ? "Пусто" : result;
    }

    private static String previewBlocks(List<PageBlock> blocks, int depth) {
        if (blocks == null || blocks.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        for (PageBlock block : blocks) {
            String part = previewBlock(block, depth);
            if (part == null || part.isEmpty()) continue;
            if (builder.length() > 0) builder.append(" · ");
            builder.append(part);
            if (builder.length() > 150) break;
        }
        if (builder.length() > 160) builder.setLength(160);
        return builder.toString();
    }

    private static String previewBlock(PageBlock block, int depth) {
        if (block == null) return "";
        if (PageBlock.TYPE_HEADING.equals(block.type) || PageBlock.TYPE_PARAGRAPH.equals(block.type)) {
            return RichText.toPlain(block.text).trim();
        }
        if (PageBlock.TYPE_IMAGE.equals(block.type)) {
            String caption = RichText.toPlain(block.text).trim();
            return caption.isEmpty() ? "[Картинка]" : "Картинка: " + caption;
        }
        if (PageBlock.TYPE_CHECKLIST.equals(block.type)) {
            if (block.items.isEmpty()) return "";
            StringBuilder builder = new StringBuilder();
            for (ChecklistItem item : block.items) {
                appendChecklistPreview(builder, item, false);
            }
            return builder.toString();
        }
        if (PageBlock.TYPE_TABLE.equals(block.type)) {
            block.ensureTableShape();
            StringBuilder builder = new StringBuilder();
            builder.append("Таблица ").append(block.rowCount()).append("×").append(block.columnCount());
            if (depth < 1) {
                String nested = "";
                for (List<PageCell> row : block.cells) {
                    for (PageCell cell : row) {
                        String part = previewBlocks(cell.blocks, depth + 1);
                        if (!part.isEmpty()) {
                            nested = part;
                            break;
                        }
                    }
                    if (!nested.isEmpty()) break;
                }
                if (!nested.isEmpty()) builder.append(": ").append(nested);
            }
            return builder.toString();
        }
        return "";
    }

    private static void appendChecklistPreview(StringBuilder builder, ChecklistItem item, boolean child) {
        if (item == null) return;
        if (builder.length() > 0) builder.append(child ? " / " : "; ");
        builder.append(item.checked ? "✓ " : "• ").append(RichText.toPlain(item.text));
        if (item.children != null) {
            for (ChecklistItem subitem : item.children) {
                appendChecklistPreview(builder, subitem, true);
            }
        }
    }
}
