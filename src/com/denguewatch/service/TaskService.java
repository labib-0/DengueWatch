package com.denguewatch.service;

import com.denguewatch.model.Block;
import com.denguewatch.model.Cleaner;
import com.denguewatch.model.CleaningTask;
import com.denguewatch.model.Officer;
import com.denguewatch.model.User;
import com.denguewatch.storage.DataStore;
import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Manages block cleaning task assignment, cleaner checklist submission,
 * and officer approval or return-to-assigned actions.
 */
public class TaskService {

    private final DataStore store;
    private final BlockService blockService;

    public TaskService(DataStore store, BlockService blockService) {
        this.store = store;
        this.blockService = blockService;
    }

    public boolean hasOpenTaskForBlock(String blockId) {
        return findOpenTaskForBlock(blockId) != null;
    }

    public CleaningTask findOpenTaskForBlock(String blockId) {
        for (CleaningTask task : store.getTasks()) {
            if (task.getBlockId().equals(blockId) && task.isOpen()) {
                return task;
            }
        }
        return null;
    }

    /**
     * Assigns a cleaner to an area, enforcing at most one open cleaning task per area.
     */
    public CleaningTask assignTask(Officer officer, String blockId, String cleanerId) {
        if (officer == null) {
            throw new IllegalArgumentException("Officer is required to assign a cleaning task.");
        }
        Block block = blockService.requireBlock(blockId);
        if (hasOpenTaskForBlock(block.getId())) {
            throw new IllegalStateException(
                    block.getName() + " already has an open cleaning task.");
        }

        Cleaner cleaner = requireCleaner(cleanerId);
        CleaningTask task = new CleaningTask(
                store.nextTaskId(),
                block.getId(),
                cleaner.getId(),
                officer.getId(),
                store.getClock().now());
        store.getTasks().add(task);
        store.save();
        return task;
    }

    /**
     * Saves the cleaner's checklist progress on an ASSIGNED task.
     */
    public void updateChecklist(Cleaner cleaner,
                                String taskId,
                                boolean areaCleaned,
                                boolean antiMosquitoSprayDone,
                                boolean standingWaterRemoved) {
        CleaningTask task = requireCleanerTask(cleaner, taskId);
        task.updateChecklist(areaCleaned, antiMosquitoSprayDone, standingWaterRemoved);
        store.save();
    }

    /**
     * Marks the cleaner's task as DONE (requires all 3 checklist items ticked).
     */
    public void markTaskDone(Cleaner cleaner, String taskId) {
        CleaningTask task = requireCleanerTask(cleaner, taskId);
        task.markDone(store.getClock().now());
        store.save();
    }

    /**
     * Approves a DONE task and records its completion cut-off time without waiting 7 days
     * or changing the area's color automatically. Officers change area colors manually anytime.
     */
    public void approveTask(Officer officer, String taskId, String note) {
        if (officer == null) {
            throw new IllegalArgumentException("Officer is required to approve a task.");
        }
        CleaningTask task = requireTask(taskId);
        LocalDateTime now = store.getClock().now();
        task.approve(now, note);

        Block block = blockService.requireBlock(task.getBlockId());
        block.recordCleaningCutoff(task.getCompletedAt());
        store.save();
    }

    /**
     * Returns a DONE task back to ASSIGNED so the cleaner can redo the cleanup.
     */
    public void sendBackTask(Officer officer, String taskId, String note) {
        if (officer == null) {
            throw new IllegalArgumentException("Officer is required to send back a task.");
        }
        CleaningTask task = requireTask(taskId);
        task.sendBack(note);
        store.save();
    }

    public ArrayList<CleaningTask> getAllTasks() {
        return store.getTasks();
    }

    public ArrayList<CleaningTask> getTasksForCleaner(String cleanerId) {
        ArrayList<CleaningTask> result = new ArrayList<>();
        for (CleaningTask task : store.getTasks()) {
            if (task.getCleanerId().equals(cleanerId)) {
                result.add(task);
            }
        }
        return result;
    }

    public ArrayList<CleaningTask> getOpenTasks() {
        ArrayList<CleaningTask> result = new ArrayList<>();
        for (CleaningTask task : store.getTasks()) {
            if (task.isOpen()) {
                result.add(task);
            }
        }
        return result;
    }

    public CleaningTask findTaskById(String taskId) {
        if (taskId == null) {
            return null;
        }
        for (CleaningTask task : store.getTasks()) {
            if (task.getId().equals(taskId)) {
                return task;
            }
        }
        return null;
    }

    private CleaningTask requireTask(String taskId) {
        CleaningTask task = findTaskById(taskId);
        if (task == null) {
            throw new IllegalArgumentException("Cleaning task not found: " + taskId);
        }
        return task;
    }

    private CleaningTask requireCleanerTask(Cleaner cleaner, String taskId) {
        if (cleaner == null) {
            throw new IllegalArgumentException("Cleaner is required.");
        }
        CleaningTask task = requireTask(taskId);
        if (!task.getCleanerId().equals(cleaner.getId())) {
            throw new IllegalStateException("This task is assigned to another cleaner.");
        }
        return task;
    }

    private Cleaner requireCleaner(String cleanerId) {
        for (User user : store.getUsers()) {
            if (user.getId().equals(cleanerId) && user instanceof Cleaner cleaner) {
                return cleaner;
            }
        }
        throw new IllegalArgumentException("Cleaner not found: " + cleanerId);
    }
}
