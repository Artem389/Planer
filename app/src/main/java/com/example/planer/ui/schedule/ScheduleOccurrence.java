package com.example.planer.ui.schedule;

import com.example.planer.data.Category;
import com.example.planer.data.ScheduleEntry;
import com.example.planer.data.ScheduleException;
import com.example.planer.data.Task;

import java.time.LocalDate;

public class ScheduleOccurrence {
    public ScheduleEntry entry;
    public ScheduleException exception;
    public Category category;
    public LocalDate date;
    public String title;
    public String startTime;
    public String endTime;
    public String note;
    public boolean overlaps;
    public Task task;
}
