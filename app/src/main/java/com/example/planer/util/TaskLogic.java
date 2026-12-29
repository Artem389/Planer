package com.example.planer.util;

import com.example.planer.data.Task;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TaskLogic {
    public static final int TONE_NEUTRAL = 0;
    public static final int TONE_PROGRESS = 1;
    public static final int TONE_OVERDUE = 2;
    public static final int TONE_SUCCESS = 3;
    public static final int TONE_LATE = 4;
    public static final int TONE_CANCELED = 5;

    private TaskLogic() {
    }

    public static final class Due {
        public final LocalDate date;
        public final LocalTime time;
        public final Task source;
        public final boolean fromSubtask;

        public Due(LocalDate date, LocalTime time, Task source, boolean fromSubtask) {
            this.date = date;
            this.time = time;
            this.source = source;
            this.fromSubtask = fromSubtask;
        }

        public LocalDateTime sortAt() {
            return date.atTime(time == null ? LocalTime.MAX : time);
        }
    }

    public static boolean isActive(Task task) {
        return task != null && task.isActive();
    }

    public static Due ownDue(Task task) {
        if (task == null) return null;
        LocalDate date = DateUtils.parseDate(task.dueDate);
        if (date == null) return null;
        LocalTime time = DateUtils.parseTime(task.dueTime);
        return new Due(date, time, task, false);
    }

    public static Due nearestDue(Task root, List<Task> all) {
        if (root == null || !root.isActive()) return null;
        Due best = ownDue(root);
        if (all == null) return best;
        for (Task task : all) {
            if (task == null || !task.isActive()) continue;
            if (task.parentId == null || !task.parentId.equals(root.id)) continue;
            Due candidate = ownDue(task);
            if (candidate == null) continue;
            candidate = new Due(candidate.date, candidate.time, task, true);
            if (best == null || candidate.sortAt().isBefore(best.sortAt())) {
                best = candidate;
            }
        }
        return best;
    }

    public static Due nearestDueIncludingClosed(Task root, List<Task> all) {
        if (root == null) return null;
        Due best = ownDue(root);
        if (all == null) return best;
        for (Task task : all) {
            if (task == null || task.parentId == null || !task.parentId.equals(root.id)) continue;
            Due candidate = ownDue(task);
            if (candidate == null) continue;
            candidate = new Due(candidate.date, candidate.time, task, true);
            if (best == null || candidate.sortAt().isBefore(best.sortAt())) {
                best = candidate;
            }
        }
        return best;
    }

    public static List<Task> roots(List<Task> all) {
        List<Task> result = new ArrayList<>();
        if (all == null) return result;
        for (Task task : all) {
            if (task.parentId == null) result.add(task);
        }
        return result;
    }

    public static List<Task> activeRoots(List<Task> all) {
        List<Task> result = new ArrayList<>();
        for (Task task : roots(all)) {
            if (task.isActive()) result.add(task);
        }
        return result;
    }

    public static List<Task> subtasks(Task root, List<Task> all) {
        List<Task> result = new ArrayList<>();
        if (root == null || all == null) return result;
        for (Task task : all) {
            if (task.parentId != null && task.parentId.equals(root.id)) result.add(task);
        }
        return result;
    }

    public static Map<Long, Task> mapById(List<Task> all) {
        Map<Long, Task> map = new HashMap<>();
        if (all != null) {
            for (Task task : all) map.put(task.id, task);
        }
        return map;
    }

    public static Task rootOf(Task task, List<Task> all) {
        if (task == null) return null;
        Map<Long, Task> map = mapById(all);
        Task current = task;
        int guard = 0;
        while (current.parentId != null && guard++ < 30) {
            Task parent = map.get(current.parentId);
            if (parent == null) break;
            current = parent;
        }
        return current;
    }

    public static Task nearestRoot(List<Task> all) {
        if (all == null) return null;
        Task bestRoot = null;
        Due bestDue = null;
        for (Task root : activeRoots(all)) {
            Due due = nearestDue(root, all);
            if (due == null) continue;
            if (bestDue == null || due.sortAt().isBefore(bestDue.sortAt())) {
                bestDue = due;
                bestRoot = root;
            }
        }
        return bestRoot;
    }

    public static Due nearestRootDue(List<Task> all) {
        Task root = nearestRoot(all);
        return root == null ? null : nearestDue(root, all);
    }

    public static final class Overview {
        public final Task nextRoot;
        public final Due nextDue;
        public final Task overdueRoot;
        public final Due overdueDue;
        public final int overdueCount;

        Overview(Task nextRoot, Due nextDue, Task overdueRoot, Due overdueDue, int overdueCount) {
            this.nextRoot = nextRoot;
            this.nextDue = nextDue;
            this.overdueRoot = overdueRoot;
            this.overdueDue = overdueDue;
            this.overdueCount = overdueCount;
        }

        public Task displayedRoot() {
            return nextRoot != null ? nextRoot : overdueRoot;
        }
    }

    public static Overview overview(List<Task> all) {
        return overview(all, LocalDateTime.now());
    }

    /**
     * Ближайшая не просроченная задача и число просроченных корневых задач.
     * Если не просроченных нет, возвращает первую просроченную как запасной вариант.
     */
    public static Overview overview(List<Task> all, LocalDateTime now) {
        Task nextRoot = null;
        Due nextDue = null;
        Task overdueRoot = null;
        Due overdueDue = null;
        int overdueCount = 0;
        if (all != null) {
            for (Task root : activeRoots(all)) {
                Due due = nearestDue(root, all);
                if (due == null) continue;
                if (isOverdue(due, now)) {
                    overdueCount++;
                    if (overdueDue == null || due.sortAt().isBefore(overdueDue.sortAt())) {
                        overdueRoot = root;
                        overdueDue = due;
                    }
                } else if (nextDue == null || due.sortAt().isBefore(nextDue.sortAt())) {
                    nextRoot = root;
                    nextDue = due;
                }
            }
        }
        return new Overview(nextRoot, nextDue, overdueRoot, overdueDue, overdueCount);
    }

    public static String overviewSummary(Overview overview) {
        if (overview == null) return "";
        if (overview.nextRoot != null) {
            StringBuilder meta = new StringBuilder();
            if (overview.overdueCount > 0) {
                meta.append("Просрочено: ").append(overview.overdueCount).append(" · ");
            }
            meta.append(dueLabel(overview.nextDue));
            if (overview.nextDue.fromSubtask) meta.append(" · подпункт");
            String state = stateLabel(overview.nextRoot, overview.nextDue);
            if (!"Открыта".equals(state)) meta.append(" · ").append(state);
            return meta.toString();
        }
        if (overview.overdueRoot != null) {
            StringBuilder meta = new StringBuilder("Просрочено: ").append(overview.overdueCount)
                    .append(" · ").append(dueLabel(overview.overdueDue));
            if (overview.overdueDue.fromSubtask) meta.append(" · подпункт");
            return meta.toString();
        }
        return "";
    }

    /**
     * Момент, когда одна из активных задач впервые станет просроченной.
     * Нужен, чтобы постоянная плашка сама переключилась на следующую задачу.
     */
    public static LocalDateTime nextOverdueMoment(List<Task> all, LocalDateTime now) {
        LocalDateTime best = null;
        if (all == null) return null;
        for (Task root : activeRoots(all)) {
            Due due = nearestDue(root, all);
            if (due == null || isOverdue(due, now)) continue;
            LocalDateTime at = due.sortAt().withNano(0).plusSeconds(1);
            if (!at.isAfter(now)) continue;
            if (best == null || at.isBefore(best)) best = at;
        }
        return best;
    }

    public static LocalDateTime deadlineOf(Task task) {
        if (task == null) return null;
        LocalDate date = DateUtils.parseDate(task.dueDate);
        if (date == null) return null;
        LocalTime time = DateUtils.parseTime(task.dueTime);
        return date.atTime(time == null ? LocalTime.MAX : time);
    }

    public static LocalDateTime reminderTimeOf(Task task) {
        if (task == null) return null;
        LocalDate date = DateUtils.parseDate(task.dueDate);
        if (date == null) return null;
        LocalTime time = DateUtils.parseTime(task.dueTime);
        return date.atTime(time == null ? LocalTime.of(9, 0) : time);
    }

    public static boolean isOverdue(Due due, LocalDateTime now) {
        return due != null && due.sortAt().isBefore(now);
    }

    public static int tone(Task root, Due due) {
        if (root == null) return TONE_NEUTRAL;
        if (root.status == Task.STATUS_CANCELED) return TONE_CANCELED;
        if (root.status == Task.STATUS_DONE) {
            LocalDateTime deadline = deadlineOf(root);
            if (deadline == null || root.completedAt == null) return TONE_SUCCESS;
            LocalDateTime completed = DateUtils.toLocalDateTime(root.completedAt);
            return completed.isAfter(deadline) ? TONE_LATE : TONE_SUCCESS;
        }
        if (due != null && isOverdue(due, LocalDateTime.now())) return TONE_OVERDUE;
        if (root.status == Task.STATUS_IN_PROGRESS) return TONE_PROGRESS;
        return TONE_NEUTRAL;
    }

    public static String stateLabel(Task root, Due due) {
        if (root == null) return "";
        if (root.status == Task.STATUS_CANCELED) return "Отменено";
        if (root.status == Task.STATUS_DONE) {
            LocalDateTime deadline = deadlineOf(root);
            if (deadline == null || root.completedAt == null) return "Выполнено";
            LocalDateTime completed = DateUtils.toLocalDateTime(root.completedAt);
            return completed.isAfter(deadline) ? "Выполнено с опозданием" : "Выполнено в срок";
        }
        if (due != null && isOverdue(due, LocalDateTime.now())) return "Просрочено";
        if (root.status == Task.STATUS_IN_PROGRESS) return "В работе";
        return "Открыта";
    }

    public static String dueLabel(Due due) {
        if (due == null) return "";
        return DateUtils.formatRelativeDateTime(due.date, due.time);
    }

    public static LocalDate dateOf(long epochMillis) {
        return java.time.Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
