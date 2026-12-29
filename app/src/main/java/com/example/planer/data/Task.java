package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "tasks")
public class Task {
    public static final int STATUS_OPEN = 0;
    public static final int STATUS_IN_PROGRESS = 1;
    public static final int STATUS_DONE = 2;
    public static final int STATUS_CANCELED = 3;

    @PrimaryKey(autoGenerate = true)
    public long id;
    public Long parentId;
    @NonNull
    public String title = "";
    public String note = "";
    public Long categoryId;
    public String dueDate;
    public String dueTime;
    public int status = STATUS_OPEN;
    public boolean pinned;
    public Long completedAt;
    public long createdAt;
    public long updatedAt;
    public int sortOrder;
    public Long scheduleEntryId;
    public String scheduleDate;

    public Task() {
    }

    public boolean isSubtask() {
        return parentId != null;
    }

    public boolean isClosed() {
        return status == STATUS_DONE || status == STATUS_CANCELED;
    }

    public boolean isActive() {
        return status == STATUS_OPEN || status == STATUS_IN_PROGRESS;
    }
}
