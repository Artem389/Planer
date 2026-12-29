package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "schedule_templates")
public class ScheduleTemplate {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @NonNull
    public String name = "";
    public boolean enabled = true;
    public int position;
    public long createdAt;
    public long updatedAt;

    public ScheduleTemplate() {
    }
}
