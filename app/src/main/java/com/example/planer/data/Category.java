package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "categories")
public class Category {
    public static final int KIND_TASKS = 0;
    public static final int KIND_SCHEDULE = 1;
    public static final int KIND_IDEAS = 2;

    @PrimaryKey(autoGenerate = true)
    public long id;
    public int kind;
    @NonNull
    public String name = "";
    public int colorIndex;
    public int sortOrder;

    public Category() {
    }

    public Category(int kind, @NonNull String name, int colorIndex, int sortOrder) {
        this.kind = kind;
        this.name = name;
        this.colorIndex = colorIndex;
        this.sortOrder = sortOrder;
    }
}
