package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "ideas")
public class Idea {
    public static final int STATUS_OPEN = 0;
    public static final int STATUS_IN_PROGRESS = 1;
    public static final int STATUS_DONE = 2;
    public static final int STATUS_CANCELED = 3;

    @PrimaryKey(autoGenerate = true)
    public long id;
    public Long categoryId;
    @NonNull
    public String title = "";
    public String body = "";
    public boolean important;
    public boolean pinned;
    public String checklistJson = "[]";
    public int status = STATUS_OPEN;
    public int position;
    public long createdAt;
    public long updatedAt;

    public Idea() {
    }

    public static String statusLabel(int status) {
        switch (status) {
            case STATUS_IN_PROGRESS:
                return "В работе";
            case STATUS_DONE:
                return "Выполнена";
            case STATUS_CANCELED:
                return "Отменена";
            default:
                return "Открыта";
        }
    }

    public boolean isClosed() {
        return status == STATUS_DONE || status == STATUS_CANCELED;
    }
}
