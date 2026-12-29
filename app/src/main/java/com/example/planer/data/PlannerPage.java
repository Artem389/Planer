package com.example.planer.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "pages")
public class PlannerPage {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @NonNull
    public String title = "";
    public String purpose = "";
    public String templateKey = "blank";
    public String contentJson = "[]";
    public long createdAt;
    public long updatedAt;
    public int position;

    public PlannerPage() {
    }
}
