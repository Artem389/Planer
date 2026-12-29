package com.example.planer.data;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.lifecycle.LiveData;

import com.example.planer.backup.BackupException;
import com.example.planer.backup.BackupManager;
import com.example.planer.notifications.ReminderScheduler;
import com.example.planer.ui.ideas.IdeaChecklist;
import com.example.planer.ui.ideas.IdeaItem;
import com.example.planer.ui.pages.PageBlock;
import com.example.planer.ui.pages.PageContent;
import com.example.planer.util.RichText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PlannerRepository {
    public interface LongCallback {
        void onResult(long id);
    }

    public interface BackupCallback {
        void onFinished(String error);
    }

    public interface SearchCallback {
        void onResult(List<SearchHit> hits, long elapsedMillis);
    }

    public static final int SEARCH_LIMIT = 300;

    private static volatile PlannerRepository instance;

    private final PlannerDao dao;
    private final AppDatabase database;
    private final Context appContext;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private PlannerRepository(Context context) {
        appContext = context.getApplicationContext();
        database = AppDatabase.get(context);
        dao = database.plannerDao();
    }

    public static PlannerRepository get(Context context) {
        if (instance == null) {
            synchronized (PlannerRepository.class) {
                if (instance == null) {
                    instance = new PlannerRepository(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private void post(Runnable runnable) {
        if (runnable != null) main.post(runnable);
    }

    public LiveData<List<Task>> tasks() {
        return dao.observeTasks();
    }

    public LiveData<Task> task(long id) {
        return dao.observeTask(id);
    }

    public LiveData<List<Task>> subtasks(long parentId) {
        return dao.observeSubtasks(parentId);
    }

    public LiveData<List<Category>> categories(int kind) {
        return dao.observeCategories(kind);
    }

    public LiveData<List<ScheduleEntry>> scheduleEntries() {
        return dao.observeScheduleEntries();
    }

    public LiveData<List<ScheduleTemplate>> scheduleTemplates() {
        return dao.observeScheduleTemplates();
    }

    public LiveData<List<ScheduleException>> scheduleExceptions() {
        return dao.observeScheduleExceptions();
    }

    public LiveData<List<Idea>> ideas() {
        return dao.observeIdeas();
    }

    public LiveData<Idea> idea(long id) {
        return dao.observeIdea(id);
    }

    public LiveData<List<PlannerPage>> pages() {
        return dao.observePages();
    }

    public LiveData<PlannerPage> page(long id) {
        return dao.observePage(id);
    }

    public void saveTask(Task task, Runnable after) {
        io.execute(() -> {
            long now = System.currentTimeMillis();
            Task existing = task.id > 0 ? dao.getTaskSync(task.id) : null;
            if (existing != null) {
                task.parentId = existing.parentId;
                task.createdAt = existing.createdAt;
                if (task.status == Task.STATUS_DONE) {
                    if (existing.status != Task.STATUS_DONE || existing.completedAt == null) {
                        task.completedAt = now;
                    } else {
                        task.completedAt = existing.completedAt;
                    }
                } else {
                    task.completedAt = null;
                }
            } else {
                task.createdAt = now;
                task.completedAt = task.status == Task.STATUS_DONE ? now : null;
            }
            task.updatedAt = now;

            if (task.id == 0) {
                task.id = dao.insertTask(task);
            } else {
                dao.updateTask(task);
                if (task.status == Task.STATUS_DONE || task.status == Task.STATUS_CANCELED) {
                    dao.closeActiveSubtasks(task.id, task.status,
                            task.status == Task.STATUS_DONE ? now : null, now);
                }
                if (task.parentId != null && task.status != Task.STATUS_DONE && task.status != Task.STATUS_CANCELED) {
                    Task parent = dao.getTaskSync(task.parentId);
                    if (parent != null && parent.isClosed()) {
                        parent.status = Task.STATUS_IN_PROGRESS;
                        parent.completedAt = null;
                        parent.updatedAt = now;
                        dao.updateTask(parent);
                    }
                }
            }
            ReminderScheduler.refreshAll(appContext);
            post(after);
        });
    }

    public void deleteTask(long id, Runnable after) {
        io.execute(() -> {
            Task task = dao.getTaskSync(id);
            if (task != null) {
                if (task.parentId == null) {
                    dao.deleteSubtasks(task.id);
                }
                dao.deleteTaskById(task.id);
            }
            ReminderScheduler.refreshAll(appContext);
            post(after);
        });
    }

    public long[] getTaskIdsSync() {
        java.util.ArrayList<Long> ids = new java.util.ArrayList<>();
        for (Task task : dao.getTasksSync()) ids.add(task.id);
        return ids.stream().mapToLong(Long::longValue).toArray();
    }

    public void createCategory(int kind, String name, int colorIndex, LongCallback cb) {
        io.execute(() -> {
            Category category = new Category(kind, name, colorIndex, dao.getMaxCategoryOrder(kind) + 1);
            long id = dao.insertCategory(category);
            main.post(() -> cb.onResult(id));
        });
    }

    public void updateCategory(Category category, Runnable after) {
        io.execute(() -> {
            dao.updateCategory(category);
            post(after);
        });
    }

    public void deleteCategory(Category category, Runnable after) {
        io.execute(() -> {
            if (category.kind == Category.KIND_TASKS) {
                dao.clearTaskCategory(category.id);
            } else if (category.kind == Category.KIND_IDEAS) {
                dao.clearIdeaCategory(category.id);
            } else if (category.kind == Category.KIND_SCHEDULE) {
                dao.clearTasksForScheduleCategory(category.id);
                dao.deleteScheduleExceptionsForCategory(category.id);
                dao.deleteScheduleEntriesForCategory(category.id);
            }
            dao.deleteCategoryById(category.id);
            post(after);
        });
    }

    public void createScheduleEntry(ScheduleEntry entry, LongCallback cb) {
        io.execute(() -> {
            long id = dao.insertScheduleEntry(entry);
            main.post(() -> cb.onResult(id));
        });
    }

    public void updateScheduleEntry(ScheduleEntry entry, Runnable after) {
        io.execute(() -> {
            dao.updateScheduleEntry(entry);
            post(after);
        });
    }

    public void createScheduleTemplate(String name, boolean enabled, LongCallback cb) {
        io.execute(() -> {
            long now = System.currentTimeMillis();
            ScheduleTemplate template = new ScheduleTemplate();
            template.name = name;
            template.enabled = enabled;
            template.position = dao.maxScheduleTemplatePosition() + 1;
            template.createdAt = now;
            template.updatedAt = now;
            long id = dao.insertScheduleTemplate(template);
            main.post(() -> cb.onResult(id));
        });
    }

    public void updateScheduleTemplate(ScheduleTemplate template, Runnable after) {
        io.execute(() -> {
            template.updatedAt = System.currentTimeMillis();
            dao.updateScheduleTemplate(template);
            post(after);
        });
    }

    public void deleteScheduleTemplate(long templateId, Runnable after) {
        io.execute(() -> {
            dao.clearTasksForScheduleTemplate(templateId);
            dao.deleteScheduleExceptionsForTemplate(templateId);
            dao.deleteScheduleEntriesForTemplate(templateId);
            dao.deleteScheduleTemplate(templateId);
            post(after);
        });
    }

    public void deleteScheduleEntry(long entryId, Runnable after) {
        io.execute(() -> {
            dao.clearTasksForScheduleEntry(entryId);
            dao.deleteExceptionsForEntry(entryId);
            dao.deleteScheduleEntry(entryId);
            post(after);
        });
    }

    public void saveScheduleException(ScheduleException exception, Runnable after) {
        io.execute(() -> {
            if (exception.id == 0) {
                dao.insertScheduleException(exception);
            } else {
                dao.updateScheduleException(exception);
            }
            post(after);
        });
    }

    public void deleteScheduleException(long exceptionId, Runnable after) {
        io.execute(() -> {
            dao.deleteScheduleException(exceptionId);
            post(after);
        });
    }

    public void deleteScheduleExceptionForEntryDate(long entryId, String date, Runnable after) {
        io.execute(() -> {
            dao.deleteExceptionForEntryDate(entryId, date);
            post(after);
        });
    }

    public void saveIdea(Idea idea, Runnable after) {
        saveIdeaWithId(idea, after == null ? null : id -> after.run());
    }

    public void saveIdeaWithId(Idea idea, LongCallback cb) {
        saveIdeaInternal(idea, false, cb);
    }

    /** Закрепление и важность поднимают карточку наверх, не ломая ручной порядок. */
    public void saveIdeaAtTop(Idea idea, Runnable after) {
        saveIdeaInternal(idea, true, after == null ? null : id -> after.run());
    }

    private void saveIdeaInternal(Idea idea, boolean moveToTop, LongCallback cb) {
        io.execute(() -> {
            long now = System.currentTimeMillis();
            if (idea.checklistJson == null) idea.checklistJson = "[]";
            long savedId;
            if (idea.id == 0) {
                idea.createdAt = now;
                idea.updatedAt = now;
                idea.position = dao.minIdeaPosition() - 1;
                idea.id = dao.insertIdea(idea);
                savedId = idea.id;
            } else {
                Idea existing = dao.getIdeaSync(idea.id);
                idea.createdAt = existing == null ? now : existing.createdAt;
                idea.position = moveToTop || existing == null
                        ? dao.minIdeaPosition() - 1
                        : existing.position;
                idea.updatedAt = now;
                dao.updateIdea(idea);
                savedId = idea.id;
            }
            main.post(() -> {
                if (cb != null) cb.onResult(savedId);
            });
        });
    }

    public void search(String query, long pageId, boolean global, SearchCallback callback) {
        final String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        io.execute(() -> {
            long started = SystemClock.elapsedRealtime();
            List<SearchHit> hits = new ArrayList<>();
            if (!needle.isEmpty() && global) {
                searchGlobal(needle, hits);
            } else if (!needle.isEmpty()) {
                searchPage(pageId, needle, hits);
            }
            long elapsed = SystemClock.elapsedRealtime() - started;
            main.post(() -> callback.onResult(hits, elapsed));
        });
    }

    private void searchGlobal(String needle, List<SearchHit> hits) {
        for (Task task : dao.getTasksSync()) {
            String title = RichText.toPlain(task.title);
            String content = title + "\n" + RichText.toPlain(task.note);
            addHit(hits, SearchHit.KIND_TASK, task.id, 0, title, content, needle);
        }
        for (Idea idea : dao.getIdeasSync()) {
            String title = RichText.toPlain(idea.title);
            StringBuilder content = new StringBuilder(title).append('\n')
                    .append(RichText.toPlain(idea.body));
            for (IdeaItem item : IdeaChecklist.fromJson(idea.checklistJson)) {
                appendIdeaItemText(content, item);
            }
            addHit(hits, SearchHit.KIND_IDEA, idea.id, 0, title, content.toString(), needle);
        }
        for (PlannerPage page : dao.getPagesSync()) {
            addPageHits(page, needle, hits);
        }
        for (ScheduleEntry entry : dao.getAllScheduleEntriesSync()) {
            String title = RichText.toPlain(entry.title);
            String content = title + "\n" + (entry.note == null ? "" : entry.note);
            if (addHit(hits, SearchHit.KIND_SCHEDULE, entry.id,
                    entry.templateId == null ? 0 : entry.templateId,
                    title, content, needle)) {
                hits.get(hits.size() - 1).templateId = entry.templateId == null ? 0 : entry.templateId;
            }
        }
    }

    private void appendIdeaItemText(StringBuilder builder, IdeaItem item) {
        if (item == null) return;
        String text = RichText.toPlain(item.text);
        if (!text.trim().isEmpty()) builder.append('\n').append(text);
        for (IdeaItem child : item.children) appendIdeaItemText(builder, child);
    }

    private void searchPage(long pageId, String needle, List<SearchHit> hits) {
        PlannerPage page = dao.getPageSync(pageId);
        if (page != null) addPageHits(page, needle, hits);
    }

    private void addPageHits(PlannerPage page, String needle, List<SearchHit> hits) {
        String title = RichText.toPlain(page.title);
        addHit(hits, SearchHit.KIND_PAGE, page.id, 0, title,
                title + "\n" + RichText.toPlain(page.purpose), needle);
        for (PageBlock block : PageContent.fromJson(page.contentJson)) {
            String text = PageContent.blockText(block);
            if (text.trim().isEmpty()) continue;
            addHit(hits, SearchHit.KIND_PAGE, page.id, 0, title, text, needle);
        }
    }

    private boolean addHit(List<SearchHit> hits, int kind, long id, long templateId,
                           String title, String content, String needle) {
        if (hits.size() >= SEARCH_LIMIT) return false;
        String lower = content == null ? "" : content.toLowerCase(Locale.ROOT);
        int index = lower.indexOf(needle);
        if (index < 0) return false;
        String plain = content == null ? "" : content.replaceAll("\\s+", " ").trim();
        String lowerPlain = plain.toLowerCase(Locale.ROOT);
        int plainIndex = lowerPlain.indexOf(needle);
        if (plainIndex < 0) plainIndex = 0;
        int from = Math.max(0, plainIndex - 35);
        int to = Math.min(plain.length(), plainIndex + needle.length() + 55);
        String snippet = (from > 0 ? "…" : "") + plain.substring(from, to)
                + (to < plain.length() ? "…" : "");
        SearchHit hit = new SearchHit(kind, id, title, snippet);
        hit.templateId = templateId;
        hits.add(hit);
        return true;
    }

    public void reorderIdeas(List<Long> orderedIds, Runnable after) {
        if (orderedIds == null) return;
        io.execute(() -> {
            database.runInTransaction(() -> {
                for (int i = 0; i < orderedIds.size(); i++) {
                    dao.setIdeaPosition(orderedIds.get(i), i);
                }
            });
            post(after);
        });
    }

    public void deleteIdea(long id, Runnable after) {
        io.execute(() -> {
            dao.deleteIdea(id);
            post(after);
        });
    }

    public void createPage(PlannerPage page, LongCallback cb) {
        io.execute(() -> {
            long now = System.currentTimeMillis();
            page.createdAt = now;
            page.updatedAt = now;
            page.position = dao.minPagePosition() - 1;
            long id = dao.insertPage(page);
            main.post(() -> cb.onResult(id));
        });
    }

    public void updatePage(PlannerPage page, Runnable after) {
        io.execute(() -> {
            page.updatedAt = System.currentTimeMillis();
            dao.updatePage(page);
            post(after);
        });
    }

    public void deletePage(long id, Runnable after) {
        io.execute(() -> {
            dao.deletePage(id);
            post(after);
        });
    }

    public void reorderPages(List<Long> orderedIds, Runnable after) {
        if (orderedIds == null) return;
        io.execute(() -> {
            database.runInTransaction(() -> {
                for (int i = 0; i < orderedIds.size(); i++) {
                    dao.setPagePosition(orderedIds.get(i), i);
                }
            });
            post(after);
        });
    }

    public void exportBackup(Uri uri, String password, BackupCallback callback) {
        io.execute(() -> {
            String error = null;
            try {
                BackupManager.export(appContext, uri, password);
            } catch (BackupException e) {
                error = e.getMessage();
            } catch (Exception e) {
                error = "Не удалось сохранить файл";
            }
            String finalError = error;
            main.post(() -> callback.onFinished(finalError));
        });
    }

    public void importBackup(Uri uri, String password, BackupCallback callback) {
        io.execute(() -> {
            String error = null;
            try {
                BackupManager.importData(appContext, uri, password);
            } catch (BackupException e) {
                error = e.getMessage();
            } catch (Exception e) {
                error = "Не удалось импортировать данные";
            }
            String finalError = error;
            main.post(() -> callback.onFinished(finalError));
        });
    }
}
