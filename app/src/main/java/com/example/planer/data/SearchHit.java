package com.example.planer.data;

public class SearchHit {
    public static final int KIND_TASK = 0;
    public static final int KIND_IDEA = 1;
    public static final int KIND_PAGE = 2;
    public static final int KIND_SCHEDULE = 3;

    public int kind;
    public long id;
    public long templateId;
    public String title = "";
    public String snippet = "";

    public SearchHit() {
    }

    public SearchHit(int kind, long id, String title, String snippet) {
        this.kind = kind;
        this.id = id;
        this.title = title == null ? "" : title;
        this.snippet = snippet == null ? "" : snippet;
    }
}
