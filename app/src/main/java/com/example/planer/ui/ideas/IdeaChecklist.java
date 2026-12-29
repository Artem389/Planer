package com.example.planer.ui.ideas;

import com.example.planer.util.RichText;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Хранит чек-лист идеи в JSON: пункты и один уровень подпунктов. */
public final class IdeaChecklist {
    private IdeaChecklist() {
    }

    public static List<IdeaItem> fromJson(String json) {
        List<IdeaItem> items = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return items;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                IdeaItem item = new IdeaItem(object.optString("text", ""));
                item.checked = object.optBoolean("checked", false);
                JSONArray children = object.optJSONArray("children");
                if (children != null) {
                    for (int j = 0; j < children.length(); j++) {
                        JSONObject childObject = children.optJSONObject(j);
                        if (childObject == null) continue;
                        IdeaItem child = new IdeaItem(childObject.optString("text", ""));
                        child.checked = childObject.optBoolean("checked", false);
                        item.children.add(child);
                    }
                }
                items.add(item);
            }
        } catch (Exception ignored) {
        }
        return items;
    }

    public static String toJson(List<IdeaItem> items) {
        JSONArray array = new JSONArray();
        if (items != null) {
            for (IdeaItem item : items) {
                if (item == null) continue;
                JSONObject object = new JSONObject();
                try {
                    object.put("text", item.text == null ? "" : item.text);
                    object.put("checked", item.checked);
                    JSONArray children = new JSONArray();
                    for (IdeaItem child : item.children) {
                        if (child == null) continue;
                        JSONObject childObject = new JSONObject();
                        childObject.put("text", child.text == null ? "" : child.text);
                        childObject.put("checked", child.checked);
                        children.put(childObject);
                    }
                    object.put("children", children);
                } catch (JSONException ignored) {
                }
                array.put(object);
            }
        }
        return array.toString();
    }

    public static String summary(List<IdeaItem> items) {
        int total = 0;
        int done = 0;
        if (items != null) {
            for (IdeaItem item : items) {
                if (item == null) continue;
                if (!RichText.toPlain(item.text).trim().isEmpty()) {
                    total++;
                    if (item.checked) done++;
                }
                for (IdeaItem child : item.children) {
                    if (child == null || RichText.toPlain(child.text).trim().isEmpty()) continue;
                    total++;
                    if (child.checked) done++;
                }
            }
        }
        return total == 0 ? "" : "Чек-лист: " + done + " из " + total;
    }
}
