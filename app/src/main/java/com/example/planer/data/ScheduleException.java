package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "schedule_exceptions")
public class ScheduleException {
    @PrimaryKey(autoGenerate = true)
    public long id;
    public long entryId;
    @NonNull
    public String date = "";
    public boolean canceled;
    @NonNull
    public String title = "";
    public String startTime;
    public String endTime;
    public String note = "";

    public ScheduleException() {
    }
}
