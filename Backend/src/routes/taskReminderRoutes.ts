import { Router, Response } from "express";
import mongoose from "mongoose";
import { requireAuth } from "../middleware/auth.js";
import { requireWorkspaceMember, WorkspaceAuthenticatedRequest } from "../middleware/rbac.js";
import { Task } from "../models/Task.js";
import { TaskReminder, ITaskReminder } from "../models/TaskReminder.js";
import {
  ensureReminderConversation,
  formatTimeLeft,
  MAX_REMINDERS_PER_TASK,
} from "../services/taskReminderService.js";

const router = Router();

function formatReminder(r: ITaskReminder, dueDate?: Date | null) {
  return {
    id: r._id.toString(),
    taskId: r.taskId.toString(),
    minutesBefore: r.minutesBefore ?? null,
    remindAt: r.remindAt.toISOString(),
    isDefault: !!r.isDefault,
    sent: !!r.sentAt,
    sentAt: r.sentAt ? r.sentAt.toISOString() : null,
    timeUntilReminder: r.sentAt ? null : formatTimeLeft(r.remindAt.getTime() - Date.now()),
    dueDate: dueDate ? dueDate.toISOString() : null,
  };
}

// Only the assignee or creator can manage reminders on a task; reminders are always personal.
async function loadTask(req: WorkspaceAuthenticatedRequest, res: Response) {
  const taskId = String(req.params.taskId || "");
  if (!mongoose.Types.ObjectId.isValid(taskId)) {
    res.status(400).json({ error: "Invalid task ID" });
    return null;
  }
  const task = await Task.findOne({ _id: taskId, workspaceId: req.workspace!._id });
  if (!task) {
    res.status(404).json({ error: "Task not found in this workspace" });
    return null;
  }
  const me = req.user!._id.toString();
  if (task.assigneeId.toString() !== me && task.createdBy.toString() !== me) {
    res.status(403).json({ error: "Only the task assignee or creator can manage reminders" });
    return null;
  }
  return task;
}

// ==========================================
// GET /api/workspaces/:workspaceId/task-reminders/conversation
// Returns (creating if needed) the caller's "Task Reminders" chat id.
// ==========================================
router.get(
  "/:workspaceId/task-reminders/conversation",
  requireAuth,
  requireWorkspaceMember,
  async (req: WorkspaceAuthenticatedRequest, res: Response): Promise<void> => {
    try {
      const conv = await ensureReminderConversation(req.user!._id, req.workspace!._id);
      res.json({ conversationId: conv._id.toString(), workspaceId: req.workspace!._id.toString() });
    } catch (error: any) {
      res.status(500).json({ error: error?.message || "Failed to load Task Reminders chat" });
    }
  }
);

// ==========================================
// GET /api/workspaces/:workspaceId/tasks/:taskId/reminders
// ==========================================
router.get(
  "/:workspaceId/tasks/:taskId/reminders",
  requireAuth,
  requireWorkspaceMember,
  async (req: WorkspaceAuthenticatedRequest, res: Response): Promise<void> => {
    try {
      const task = await loadTask(req, res);
      if (!task) return;
      const reminders = await TaskReminder.find({ taskId: task._id, userId: req.user!._id }).sort({
        remindAt: 1,
      });
      res.json({
        reminders: reminders.map((r) => formatReminder(r, task.dueDate)),
        dueDate: task.dueDate ? task.dueDate.toISOString() : null,
      });
    } catch (error: any) {
      res.status(500).json({ error: error?.message || "Failed to list reminders" });
    }
  }
);

// ==========================================
// POST /api/workspaces/:workspaceId/tasks/:taskId/reminders
// Body: { minutesBefore: number }  -- relative to the deadline (0 = at the deadline)
//   or  { remindAt: ISO string }   -- any absolute time
// ==========================================
router.post(
  "/:workspaceId/tasks/:taskId/reminders",
  requireAuth,
  requireWorkspaceMember,
  async (req: WorkspaceAuthenticatedRequest, res: Response): Promise<void> => {
    try {
      const task = await loadTask(req, res);
      if (!task) return;

      if (task.status === "DONE") {
        res.status(400).json({ error: "Cannot set reminders on a completed task" });
        return;
      }
      if (task.assigneeId.toString() !== req.user!._id.toString()) {
        res.status(403).json({ error: "Reminders are delivered to the assignee; only they can set them" });
        return;
      }

      const { minutesBefore, remindAt } = req.body || {};
      let resolvedRemindAt: Date;
      let resolvedMinutes: number | undefined;

      if (minutesBefore !== undefined && minutesBefore !== null && minutesBefore !== "") {
        const minutes = Number(minutesBefore);
        if (!Number.isFinite(minutes) || minutes < 0 || minutes > 60 * 24 * 365) {
          res.status(400).json({ error: "minutesBefore must be a number between 0 and 525600" });
          return;
        }
        if (!task.dueDate) {
          res.status(400).json({ error: "This task has no deadline; use remindAt for a custom time" });
          return;
        }
        resolvedMinutes = Math.round(minutes);
        resolvedRemindAt = new Date(task.dueDate.getTime() - resolvedMinutes * 60000);
      } else if (remindAt) {
        resolvedRemindAt = new Date(remindAt);
        if (isNaN(resolvedRemindAt.getTime())) {
          res.status(400).json({ error: "Invalid remindAt date" });
          return;
        }
        if (task.dueDate) {
          resolvedMinutes = Math.round((task.dueDate.getTime() - resolvedRemindAt.getTime()) / 60000);
          if (resolvedMinutes < 0) resolvedMinutes = undefined; // after the deadline: keep as a custom absolute time
        }
      } else {
        res.status(400).json({ error: "Provide minutesBefore or remindAt" });
        return;
      }

      if (resolvedRemindAt.getTime() <= Date.now()) {
        res.status(400).json({ error: "Reminder time must be in the future" });
        return;
      }

      const count = await TaskReminder.countDocuments({ taskId: task._id, userId: req.user!._id });
      if (count >= MAX_REMINDERS_PER_TASK) {
        res.status(400).json({ error: `You can set at most ${MAX_REMINDERS_PER_TASK} reminders per task` });
        return;
      }

      const duplicate = await TaskReminder.findOne({
        taskId: task._id,
        userId: req.user!._id,
        remindAt: resolvedRemindAt,
        sentAt: { $exists: false },
      });
      if (duplicate) {
        res.status(200).json({ reminder: formatReminder(duplicate, task.dueDate) });
        return;
      }

      const reminder = await TaskReminder.create({
        workspaceId: task.workspaceId,
        taskId: task._id,
        userId: req.user!._id,
        minutesBefore: resolvedMinutes,
        remindAt: resolvedRemindAt,
        isDefault: false,
      });

      res.status(201).json({ reminder: formatReminder(reminder, task.dueDate) });
    } catch (error: any) {
      console.error("[TaskReminder] Failed to create reminder:", error);
      res.status(500).json({ error: error?.message || "Failed to create reminder" });
    }
  }
);

// ==========================================
// DELETE /api/workspaces/:workspaceId/tasks/:taskId/reminders/:reminderId
// ==========================================
router.delete(
  "/:workspaceId/tasks/:taskId/reminders/:reminderId",
  requireAuth,
  requireWorkspaceMember,
  async (req: WorkspaceAuthenticatedRequest, res: Response): Promise<void> => {
    try {
      const reminderId = String(req.params.reminderId || "");
      const taskId = String(req.params.taskId || "");
      if (!mongoose.Types.ObjectId.isValid(reminderId) || !mongoose.Types.ObjectId.isValid(taskId)) {
        res.status(400).json({ error: "Invalid ID" });
        return;
      }
      const result = await TaskReminder.deleteOne({
        _id: reminderId,
        taskId,
        userId: req.user!._id,
        workspaceId: req.workspace!._id,
      });
      if (result.deletedCount === 0) {
        res.status(404).json({ error: "Reminder not found" });
        return;
      }
      res.json({ success: true });
    } catch (error: any) {
      res.status(500).json({ error: error?.message || "Failed to delete reminder" });
    }
  }
);

export default router;
