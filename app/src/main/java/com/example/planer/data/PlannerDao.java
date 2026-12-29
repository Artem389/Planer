package com.example.planer.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface PlannerDao {

    @Query("SELECT * FROM tasks")
    LiveData<List<Task>> observeTasks();

    @Query("SELECT * FROM tasks")
    List<Task> getTasksSync();

    @Query("SELECT * FROM tasks WHERE id = :id")
    Task getTaskSync(long id);

    @Query("SELECT * FROM tasks WHERE id = :id")
    LiveData<Task> observeTask(long id);

    @Query("SELECT * FROM tasks WHERE parentId = :parentId ORDER BY sortOrder, id")
    LiveData<List<Task>> observeSubtasks(long parentId);

    @Query("SELECT * FROM tasks WHERE parentId = :parentId ORDER BY sortOrder, id")
    List<Task> getSubtasksSync(long parentId);

    @Insert
    long insertTask(Task task);

    @Update
    int updateTask(Task task);

    @Query("DELETE FROM tasks WHERE id = :id")
    void deleteTaskById(long id);

    @Query("DELETE FROM tasks WHERE parentId = :parentId")
    void deleteSubtasks(long parentId);

    @Query("UPDATE tasks SET status = :status, completedAt = :completedAt, updatedAt = :updatedAt WHERE parentId = :parentId AND status IN (0, 1)")
    void closeActiveSubtasks(long parentId, int status, Long completedAt, long updatedAt);

    @Query("SELECT * FROM categories WHERE kind = :kind ORDER BY sortOrder, id")
    LiveData<List<Category>> observeCategories(int kind);

    @Query("SELECT * FROM categories WHERE kind = :kind ORDER BY sortOrder, id")
    List<Category> getCategoriesSync(int kind);

    @Query("SELECT * FROM categories")
    List<Category> getAllCategoriesSync();

    @Query("SELECT * FROM categories WHERE id = :id")
    Category getCategorySync(long id);

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM categories WHERE kind = :kind")
    int getMaxCategoryOrder(int kind);

    @Insert
    long insertCategory(Category category);

    @Update
    int updateCategory(Category category);

    @Query("DELETE FROM categories WHERE id = :id")
    void deleteCategoryById(long id);

    @Query("UPDATE tasks SET categoryId = NULL WHERE categoryId = :categoryId")
    void clearTaskCategory(long categoryId);

    @Query("UPDATE ideas SET categoryId = NULL WHERE categoryId = :categoryId")
    void clearIdeaCategory(long categoryId);

    @Query("DELETE FROM schedule_exceptions WHERE entryId IN (SELECT id FROM schedule_entries WHERE categoryId = :categoryId)")
    void deleteScheduleExceptionsForCategory(long categoryId);

    @Query("DELETE FROM schedule_entries WHERE categoryId = :categoryId")
    void deleteScheduleEntriesForCategory(long categoryId);

    @Query("UPDATE tasks SET scheduleEntryId = NULL, scheduleDate = NULL WHERE scheduleEntryId = :entryId")
    void clearTasksForScheduleEntry(long entryId);

    @Query("UPDATE tasks SET scheduleEntryId = NULL, scheduleDate = NULL WHERE scheduleEntryId IN (SELECT id FROM schedule_entries WHERE categoryId = :categoryId)")
    void clearTasksForScheduleCategory(long categoryId);

    @Query("SELECT * FROM schedule_entries")
    LiveData<List<ScheduleEntry>> observeScheduleEntries();

    @Query("SELECT * FROM schedule_entries WHERE categoryId = :categoryId ORDER BY dayOfWeek, startTime, id")
    List<ScheduleEntry> getScheduleEntriesSync(long categoryId);

    @Query("SELECT * FROM schedule_entries ORDER BY dayOfWeek, startTime, id")
    List<ScheduleEntry> getAllScheduleEntriesSync();

    @Query("SELECT * FROM schedule_templates ORDER BY position, id")
    LiveData<List<ScheduleTemplate>> observeScheduleTemplates();

    @Query("SELECT * FROM schedule_templates ORDER BY position, id")
    List<ScheduleTemplate> getScheduleTemplatesSync();

    @Query("SELECT * FROM schedule_templates WHERE id = :id")
    ScheduleTemplate getScheduleTemplateSync(long id);

    @Query("SELECT COALESCE(MAX(position), -1) FROM schedule_templates")
    int maxScheduleTemplatePosition();

    @Insert
    long insertScheduleTemplate(ScheduleTemplate template);

    @Update
    int updateScheduleTemplate(ScheduleTemplate template);

    @Query("DELETE FROM schedule_templates WHERE id = :id")
    void deleteScheduleTemplate(long id);

    @Query("UPDATE tasks SET scheduleEntryId = NULL, scheduleDate = NULL WHERE scheduleEntryId IN (SELECT id FROM schedule_entries WHERE templateId = :templateId)")
    void clearTasksForScheduleTemplate(long templateId);

    @Query("DELETE FROM schedule_exceptions WHERE entryId IN (SELECT id FROM schedule_entries WHERE templateId = :templateId)")
    void deleteScheduleExceptionsForTemplate(long templateId);

    @Query("DELETE FROM schedule_entries WHERE templateId = :templateId")
    void deleteScheduleEntriesForTemplate(long templateId);

    @Insert
    long insertScheduleEntry(ScheduleEntry entry);

    @Update
    int updateScheduleEntry(ScheduleEntry entry);

    @Query("DELETE FROM schedule_entries WHERE id = :id")
    void deleteScheduleEntry(long id);

    @Query("SELECT * FROM schedule_exceptions")
    LiveData<List<ScheduleException>> observeScheduleExceptions();

    @Query("SELECT * FROM schedule_exceptions WHERE entryId = :entryId AND date = :date LIMIT 1")
    ScheduleException getScheduleExceptionSync(long entryId, String date);

    @Insert
    long insertScheduleException(ScheduleException exception);

    @Update
    int updateScheduleException(ScheduleException exception);

    @Query("DELETE FROM schedule_exceptions WHERE id = :id")
    void deleteScheduleException(long id);

    @Query("DELETE FROM schedule_exceptions WHERE entryId = :entryId")
    void deleteExceptionsForEntry(long entryId);

    @Query("DELETE FROM schedule_exceptions WHERE entryId = :entryId AND date = :date")
    void deleteExceptionForEntryDate(long entryId, String date);

    @Query("SELECT * FROM ideas ORDER BY position ASC, id ASC")
    LiveData<List<Idea>> observeIdeas();

    @Query("SELECT * FROM ideas ORDER BY position ASC, id ASC")
    List<Idea> getIdeasSync();

    @Query("SELECT * FROM ideas WHERE id = :id")
    LiveData<Idea> observeIdea(long id);

    @Query("SELECT * FROM ideas WHERE id = :id")
    Idea getIdeaSync(long id);

    @Query("SELECT COALESCE(MIN(position), 0) FROM ideas")
    int minIdeaPosition();

    @Query("UPDATE ideas SET position = :position WHERE id = :id")
    void setIdeaPosition(long id, int position);

    @Insert
    long insertIdea(Idea idea);

    @Update
    int updateIdea(Idea idea);

    @Query("DELETE FROM ideas WHERE id = :id")
    void deleteIdea(long id);

    @Query("SELECT * FROM pages ORDER BY position ASC, updatedAt DESC")
    LiveData<List<PlannerPage>> observePages();

    @Query("SELECT * FROM pages ORDER BY position ASC, updatedAt DESC")
    List<PlannerPage> getPagesSync();

    @Query("SELECT COALESCE(MIN(position), 0) FROM pages")
    int minPagePosition();

    @Query("UPDATE pages SET position = :position WHERE id = :id")
    void setPagePosition(long id, int position);

    @Query("SELECT * FROM pages WHERE id = :id")
    PlannerPage getPageSync(long id);

    @Query("SELECT * FROM pages WHERE id = :id")
    LiveData<PlannerPage> observePage(long id);

    @Insert
    long insertPage(PlannerPage page);

    @Update
    int updatePage(PlannerPage page);

    @Query("DELETE FROM pages WHERE id = :id")
    void deletePage(long id);
}
