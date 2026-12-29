package com.example.planer.ui.pages;

import java.util.ArrayList;
import java.util.List;

public class PageBlock {
    public static final String TYPE_HEADING = "heading";
    public static final String TYPE_PARAGRAPH = "paragraph";
    public static final String TYPE_CHECKLIST = "checklist";
    public static final String TYPE_TABLE = "table";
    public static final String TYPE_IMAGE = "image";

    public String type = TYPE_PARAGRAPH;
    public String text = "";
    public String imagePath = "";
    public List<ChecklistItem> items = new ArrayList<>();
    public List<List<PageCell>> cells = new ArrayList<>();

    public static PageBlock heading(String text) {
        PageBlock block = new PageBlock();
        block.type = TYPE_HEADING;
        block.text = text == null ? "" : text;
        return block;
    }

    public static PageBlock paragraph(String text) {
        PageBlock block = new PageBlock();
        block.type = TYPE_PARAGRAPH;
        block.text = text == null ? "" : text;
        return block;
    }

    public static PageBlock checklist(String... texts) {
        PageBlock block = new PageBlock();
        block.type = TYPE_CHECKLIST;
        if (texts != null) {
            for (String text : texts) block.items.add(new ChecklistItem(text));
        }
        return block;
    }

    public static PageBlock image(String imagePath, String caption) {
        PageBlock block = new PageBlock();
        block.type = TYPE_IMAGE;
        block.imagePath = imagePath == null ? "" : imagePath;
        block.text = caption == null ? "" : caption;
        return block;
    }

    public static PageBlock table(int rows, int cols) {
        PageBlock block = new PageBlock();
        block.type = TYPE_TABLE;
        rows = Math.max(1, rows);
        cols = Math.max(1, cols);
        for (int r = 0; r < rows; r++) {
            List<PageCell> row = new ArrayList<>();
            for (int c = 0; c < cols; c++) row.add(new PageCell());
            block.cells.add(row);
        }
        return block;
    }

    public void ensureTableShape() {
        if (type == null || !TYPE_TABLE.equals(type)) return;
        if (cells.isEmpty()) cells.add(new ArrayList<>());
        int cols = 0;
        for (List<PageCell> row : cells) {
            if (row == null) continue;
            cols = Math.max(cols, row.size());
        }
        if (cols == 0) {
            cells.get(0).add(new PageCell());
            cols = 1;
        }
        for (int r = 0; r < cells.size(); r++) {
            List<PageCell> row = cells.get(r);
            if (row == null) {
                row = new ArrayList<>();
                cells.set(r, row);
            }
            while (row.size() < cols) row.add(new PageCell());
            while (row.size() > cols) row.remove(row.size() - 1);
            for (int c = 0; c < row.size(); c++) {
                if (row.get(c) == null) row.set(c, new PageCell());
            }
        }
    }

    public int rowCount() {
        return cells == null ? 0 : cells.size();
    }

    public int columnCount() {
        if (cells == null || cells.isEmpty() || cells.get(0) == null) return 0;
        return cells.get(0).size();
    }

    public void addRow() {
        ensureTableShape();
        int cols = Math.max(1, columnCount());
        List<PageCell> row = new ArrayList<>();
        for (int c = 0; c < cols; c++) row.add(new PageCell());
        cells.add(row);
    }

    public void addColumn() {
        ensureTableShape();
        for (List<PageCell> row : cells) row.add(new PageCell());
    }

    public void removeLastRow() {
        ensureTableShape();
        if (cells.size() > 1) cells.remove(cells.size() - 1);
    }

    public void removeLastColumn() {
        ensureTableShape();
        if (columnCount() <= 1) return;
        for (List<PageCell> row : cells) {
            if (!row.isEmpty()) row.remove(row.size() - 1);
        }
    }
}
