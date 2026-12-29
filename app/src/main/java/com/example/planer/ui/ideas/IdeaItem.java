package com.example.planer.ui.ideas;

import java.util.ArrayList;
import java.util.List;

public class IdeaItem {
    public String text = "";
    public boolean checked;
    public List<IdeaItem> children = new ArrayList<>();

    public IdeaItem() {
    }

    public IdeaItem(String text) {
        this.text = text;
    }
}
