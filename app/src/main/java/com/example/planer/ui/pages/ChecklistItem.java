package com.example.planer.ui.pages;

import java.util.ArrayList;
import java.util.List;

public class ChecklistItem {
    public String text = "";
    public boolean checked;
    public List<ChecklistItem> children = new ArrayList<>();

    public ChecklistItem() {
    }

    public ChecklistItem(String text) {
        this.text = text;
    }
}
