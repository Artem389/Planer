package com.example.planer.ui.pages;

import java.util.ArrayList;
import java.util.List;

public final class PageTemplates {
    public static final String BLANK = "blank";
    public static final String PROJECT = "project";
    public static final String NOTES = "notes";
    public static final String WEEK = "week";
    public static final String CHECKLIST = "checklist";

    public static class Template {
        public final String key;
        public final String label;

        public Template(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    private PageTemplates() {
    }

    public static List<Template> all() {
        List<Template> templates = new ArrayList<>();
        templates.add(new Template(BLANK, "Бланк"));
        templates.add(new Template(PROJECT, "План проекта"));
        templates.add(new Template(NOTES, "Конспект"));
        templates.add(new Template(WEEK, "Недельный план"));
        templates.add(new Template(CHECKLIST, "Чек-лист"));
        return templates;
    }

    public static String labelFor(String key) {
        for (Template template : all()) {
            if (template.key.equals(key)) return template.label;
        }
        return "Бланк";
    }

    public static List<PageBlock> contentFor(String key) {
        List<PageBlock> blocks = new ArrayList<>();
        if (PROJECT.equals(key)) {
            blocks.add(PageBlock.heading("План проекта"));
            blocks.add(PageBlock.paragraph("Цель и результат:"));
            blocks.add(PageBlock.checklist("Собрать требования", "Разбить на этапы", "Проверить результат"));
            blocks.add(PageBlock.heading("Этапы"));
            PageBlock table = PageBlock.table(3, 3);
            fillCell(table, 0, 0, "Этап");
            fillCell(table, 0, 1, "Срок");
            fillCell(table, 0, 2, "Статус");
            fillCell(table, 1, 0, "Подготовка");
            fillCell(table, 2, 0, "Основная работа");
            blocks.add(table);
        } else if (NOTES.equals(key)) {
            blocks.add(PageBlock.heading("Конспект"));
            blocks.add(PageBlock.paragraph("Главная мысль:"));
            blocks.add(PageBlock.paragraph(""));
        } else if (WEEK.equals(key)) {
            blocks.add(PageBlock.heading("Недельный план"));
            PageBlock table = PageBlock.table(8, 2);
            fillCell(table, 0, 0, "День");
            fillCell(table, 0, 1, "Задачи");
            String[] days = {"Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье"};
            for (int i = 0; i < days.length; i++) fillCell(table, i + 1, 0, days[i]);
            blocks.add(table);
        } else if (CHECKLIST.equals(key)) {
            blocks.add(PageBlock.heading("Список"));
            blocks.add(PageBlock.checklist());
        }
        return blocks;
    }

    private static void fillCell(PageBlock table, int row, int col, String text) {
        table.ensureTableShape();
        if (row >= table.cells.size()) return;
        List<PageCell> tableRow = table.cells.get(row);
        if (col >= tableRow.size()) return;
        PageCell cell = tableRow.get(col);
        if (cell.blocks.isEmpty()) cell.blocks.add(PageBlock.paragraph(text));
    }
}
