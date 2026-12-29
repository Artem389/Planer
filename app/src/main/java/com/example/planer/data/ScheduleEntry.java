package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "schedule_entries")
public class ScheduleEntry {
    @PrimaryKey(autoGenerate = true)
    public long id;
    public long categoryId;
    @NonNull
    public String title = "";
    public int dayOfWeek;
    public String startTime;
    public String endTime;
    public String note = "";
    public int sortOrder;
    public int repeatWeeks = 1;
    public String anchorDate;
    public Long templateId;

    public ScheduleEntry() {
    }
}
