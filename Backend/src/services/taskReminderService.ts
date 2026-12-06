import { Types } from "mongoose";
import { User, IUser } from "../models/User.js";
import { Conversation, getDirectDmKey, IConversation } from "../models/Conversation.js";
import { ConversationMembership } from "../models/ConversationMembership.js";
import { Message, IMessageReminder } from "../models/Message.js";
import { Task, ITask } from "../models/Task.js";
import { TaskReminder } from "../models/TaskReminder.js";
import { Workspace } from "../models/Workspace.js";
import { WorkspaceMember } from "../models/WorkspaceMember.js";
import { getIO, isUserInRoom } from "../socket/socketHandler.js";
import { createNotification } from "./notificationService.js";

/**
 * Task Reminders
 * --------------
 * Every user gets a read-only system chat ("Task Reminders") per workspace. It is an ordinary
 * DIRECT conversation between the user and a system bot user, so every existing client
 * (web, desktop, Android) lists, loads and receives it through the normal chat APIs/sockets.
 *
 * Messages are posted there when:
 *  - a task is assigned to the user (with a live-countdown deadline),
 *  - the deadline is changed / the task is completed,
 *  - one of the user's personal reminders for a task fires (default: 1h before + at deadline;
 *    users can add/remove their own via the reminder routes).
 */

export const REMINDER_CHAT_NAME = "Task Reminders";
const BOT_FIREBASE_UID = "system:task-reminders-bot";
const BOT_EMAIL = "task-reminders@system.actionflow.invalid";

/** Default reminders created for an assignee when a task has a deadline (minutes before). */
export const DEFAULT_REMINDER_MINUTES = [60, 0];
export const MAX_REMINDERS_PER_TASK = 20;

let botCache: IUser | null = null;

export function isReminderBotEmail(email?: string): boolean {
  return (email || "").toLowerCase() === BOT_EMAIL;
}

export const REMINDER_BOT_EXCLUDE_FILTER = { email: { $ne: BOT_EMAIL } };

export async function getReminderBot(): Promise<IUser> {
  if (botCache) return botCache;
  let bot = await User.findOne({ firebaseUid: BOT_FIREBASE_UID });
  if (!bot) {
    try {
      bot = await User.create({
        firebaseUid: BOT_FIREBASE_UID,
        email: BOT_EMAIL,
        displayName: REMINDER_CHAT_NAME,
        initials: "TR",
        role: "System",
        online: true,
      });
    } catch (err: any) {
      if (err?.code === 11000) bot = await User.findOne({ firebaseUid: BOT_FIREBASE_UID });
      else throw err;
    }
  }
  botCache = bot!;
  return botCache;
}

/** "2d 3h 10m", "1h 5m", "12m 30s", "0s" */
export function formatTimeLeft(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000));
  const d = Math.floor(total / 86400);
  const h = Math.floor((total % 86400) / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (d > 0) return `${d}d ${h}h ${m}m`;
  if (h > 0) return `${h}h ${m}m`;
  if (m > 0) return `${m}m ${s}s`;
  return `${s}s`;
}

function formatDeadline(date: Date): string {
  return date.toLocaleString("en-US", {
    weekday: "short",
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
    timeZoneName: "short",
  });
}

function formatLeadTime(minutes: number): string {
  if (minutes % 1440 === 0) {
    const d = minutes / 1440;
    return `${d} day${d === 1 ? "" : "s"}`;
  }
  if (minutes % 60 === 0) {
    const h = minutes / 60;
    return `${h} hour${h === 1 ? "" : "s"}`;
  }
  return `${minutes} minute${minutes === 1 ? "" : "s"}`;
}

/**
 * Finds or creates the user's "Task Reminders" chat in a workspace.
 * Idempotent and safe under concurrent calls.
 */
export async function ensureReminderConversation(
  userId: string | Types.ObjectId,
  workspaceId: string | Types.ObjectId
): Promise<IConversation> {
  const uid = new Types.ObjectId(userId.toString());
  const wid = new Types.ObjectId(workspaceId.toString());
  const bot = await getReminderBot();

  let conv: any = await Conversation.findOne({
    workspaceId: wid,
    systemType: "TASK_REMINDERS",
    participants: uid,
  });
  let created = false;

  if (!conv) {
    const dmKey = getDirectDmKey(wid, uid, bot._id as Types.ObjectId);
    try {
      conv = await Conversation.create({
        workspaceId: wid,
        type: "DIRECT",
        participants: [uid, bot._id],
        createdBy: bot._id,
        dmKey,
        systemType: "TASK_REMINDERS",
        lastMessageAt: new Date(),
      });
      created = true;
    } catch (err: any) {
      if (err?.code !== 11000) throw err;
      conv = await Conversation.findOne({ dmKey });
      if (!conv) throw err;
      if (!conv.systemType) {
        conv.systemType = "TASK_REMINDERS";
        await conv.save();
      }
    }
  }

  const user = await User.findById(uid).select("firebaseUid");
  await ConversationMembership.updateOne(
    { conversationId: conv._id, userId: uid },
    {
      $setOnInsert: {
        workspaceId: wid,
        firebaseUid: user?.firebaseUid || uid.toString(),
        role: "MEMBER",
        status: "ACTIVE",
        unreadCount: 0,
      },
    },
    { upsert: true }
  );
  await ConversationMembership.updateOne(
    { conversationId: conv._id, userId: bot._id },
    {
      $setOnInsert: {
        workspaceId: wid,
        firebaseUid: bot.firebaseUid,
        role: "MEMBER",
        status: "ACTIVE",
        unreadCount: 0,
      },
    },
    { upsert: true }
  );

  if (created) {
    await postReminderMessage({
      userId: uid,
      workspaceId: wid,
      text:
        "👋 Welcome to Task Reminders!\n" +
        "I'll message you here when a task is assigned to you and as your deadlines approach, " +
        "with a live countdown of the time left. You can add your own reminders on any task.",
      // Created while the client is already fetching its list: broadcasting would only make every
      // open page reload its conversation list once per workspace.
      silent: true,
    });
  }

  return conv;
}

interface PostParams {
  userId: string | Types.ObjectId;
  workspaceId: string | Types.ObjectId;
  text: string;
  reminder?: IMessageReminder;
  /** Persist only; skip socket broadcasts. */
  silent?: boolean;
}

/** Posts a message from the Task Reminders bot into the user's reminder chat (real-time + persisted). */
export async function postReminderMessage(params: PostParams) {
  const uid = new Types.ObjectId(params.userId.toString());
  const wid = new Types.ObjectId(params.workspaceId.toString());
  const bot = await getReminderBot();

  // Avoid recursion: ensureReminderConversation posts the welcome message through this function
  let conv: any = await Conversation.findOne({
    workspaceId: wid,
    systemType: "TASK_REMINDERS",
    participants: uid,
  });
  if (!conv) {
    conv = await ensureReminderConversation(uid, wid);
    // The welcome message was just posted; continue to post the requested message too.
  }

  const text = params.text.slice(0, 5000);
  const room = `conversation:${conv._id.toString()}`;

  let inRoom = false;
  try {
    const io = getIO();
    if (io) inRoom = isUserInRoom(io, room, uid.toString());
  } catch {
    // socket not initialised
  }

  const now = new Date();
  const saved = await Message.create({
    conversationId: conv._id,
    workspaceId: wid,
    sender: bot._id,
    senderFirebaseUid: bot.firebaseUid,
    text,
    status: inRoom ? "read" : "delivered",
    deliveredAt: now,
    readAt: inRoom ? now : undefined,
    reminder: params.reminder,
  });

  await Conversation.updateOne(
    { _id: conv._id },
    {
      $set: {
        lastMessage: saved._id,
        lastMessageId: saved._id,
        lastMessageText: text,
        lastMessageAt: saved.createdAt,
      },
    }
  );

  if (!inRoom) {
    await ConversationMembership.updateOne(
      { conversationId: conv._id, userId: uid },
      { $inc: { unreadCount: 1 } }
    );
  }

  const payload = {
    id: saved._id.toString(),
    conversationId: conv._id.toString(),
    workspaceId: wid.toString(),
    senderId: bot._id.toString(),
    senderName: bot.displayName,
    senderInitials: bot.initials,
    text,
    time: saved.createdAt.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }),
    createdAt: saved.createdAt,
    status: saved.status,
    isEdited: false,
    isDeletedForEveryone: false,
    deliveredAt: saved.deliveredAt,
    readAt: saved.readAt,
    reminder: params.reminder,
  };

  try {
    const io = params.silent ? null : getIO();
    if (io) {
      const update = {
        conversationId: conv._id.toString(),
        workspaceId: wid.toString(),
        lastMessageId: saved._id.toString(),
        lastMessageText: text,
        lastMessageTime: saved.createdAt,
        lastMessageAt: saved.createdAt,
      };
      // Only the conversation room and the recipient's personal room — never the workspace room.
      io.to(room).emit("message:new", payload);
      io.to(room).emit("message_received", payload);
      io.to(room).emit("conversation:updated", update);
      io.to(room).emit("conversation_updated", update);
      io.to(`user:${uid.toString()}`).emit("message:new", payload);
      io.to(`user:${uid.toString()}`).emit("message_received", payload);
      io.to(`user:${uid.toString()}`).emit("conversation:updated", update);
      io.to(`user:${uid.toString()}`).emit("conversation_updated", update);
    }
  } catch {
    // Socket.IO not initialised (headless) — the message is persisted and shows on next load
  }

  return { message: saved, conversationId: conv._id.toString() };
}

async function isActiveMember(workspaceId: Types.ObjectId, userId: Types.ObjectId) {
  return !!(await WorkspaceMember.findOne({ workspaceId, userId, status: "ACTIVE" }).select("_id"));
}

/** Creates the default reminders for the assignee (only times still in the future). */
async function createDefaultReminders(task: ITask) {
  if (!task.dueDate || task.status === "DONE") return;
  const due = new Date(task.dueDate).getTime();
  const now = Date.now();
  for (const minutes of DEFAULT_REMINDER_MINUTES) {
    const remindAt = new Date(due - minutes * 60000);
    if (remindAt.getTime() <= now) continue;
    await TaskReminder.create({
      workspaceId: task.workspaceId,
      taskId: task._id,
      userId: task.assigneeId,
      minutesBefore: minutes,
      remindAt,
      isDefault: true,
    });
  }
}

function deadlineLines(due?: Date | null): string[] {
  if (!due) return ["📅 Deadline: not set"];
  const left = due.getTime() - Date.now();
  return [
    `📅 Deadline: ${formatDeadline(due)}`,
    left > 0 ? `⏳ Time left: ${formatTimeLeft(left)}` : `⚠️ Overdue by ${formatTimeLeft(-left)}`,
  ];
}

export interface TaskSaveFlags {
  wasNew: boolean;
  assigneeChanged: boolean;
  dueChanged: boolean;
  statusChanged: boolean;
}

/**
 * Called after a Task is saved (wired in the Task model). Posts the right chat message and keeps
 * the assignee's reminders in sync. Never throws into the caller.
 */
export async function handleTaskSaved(task: ITask, flags: TaskSaveFlags): Promise<void> {
  try {
    if (!task.assigneeId) return;
    const assigneeId = new Types.ObjectId(task.assigneeId.toString());
    if (!(await isActiveMember(task.workspaceId, assigneeId))) return;

    const due = task.dueDate ? new Date(task.dueDate) : null;
    const meta = (kind: IMessageReminder["kind"]): IMessageReminder => ({
      kind,
      taskId: task._id.toString(),
      dueDate: due ? due.toISOString() : null,
    });

    // 1. New task or new assignee -> "task assigned" message + default reminders
    if (flags.wasNew || flags.assigneeChanged) {
      if (flags.assigneeChanged && !flags.wasNew) {
        await TaskReminder.deleteMany({
          taskId: task._id,
          userId: { $ne: assigneeId },
          sentAt: { $exists: false },
        });
      }
      if (task.status === "DONE") return;

      const assigner = task.createdBy
        ? await User.findById(task.createdBy).select("displayName")
        : null;
      const byMe = assigner && assigner._id.toString() === assigneeId.toString();
      const lines = [
        `📌 New task assigned: "${task.title}"`,
        byMe ? "👤 Created by you" : `👤 Assigned by ${assigner?.displayName || "a colleague"}`,
        `🔺 Priority: ${task.priority}`,
        ...deadlineLines(due),
      ];
      if (due) lines.push("🔔 I'll remind you 1 hour before and at the deadline.");
      await postReminderMessage({
        userId: assigneeId,
        workspaceId: task.workspaceId,
        text: lines.join("\n"),
        reminder: meta("ASSIGNED"),
      });

      const existing = await TaskReminder.countDocuments({ taskId: task._id, userId: assigneeId });
      if (existing === 0) await createDefaultReminders(task);
      return;
    }

    // 2. Task completed -> drop pending reminders, tell the assignee
    if (flags.statusChanged && task.status === "DONE") {
      await TaskReminder.deleteMany({ taskId: task._id, sentAt: { $exists: false } });
      await postReminderMessage({
        userId: assigneeId,
        workspaceId: task.workspaceId,
        text: `✅ Task completed: "${task.title}". No more reminders for this task.`,
        reminder: { kind: "COMPLETED", taskId: task._id.toString(), dueDate: null },
      });
      return;
    }

    // 3. Reopened -> restore default reminders
    if (flags.statusChanged && task.status !== "DONE" && due) {
      const existing = await TaskReminder.countDocuments({ taskId: task._id, userId: assigneeId });
      if (existing === 0) await createDefaultReminders(task);
    }

    // 4. Deadline changed -> re-sync reminders and notify
    if (flags.dueChanged) {
      if (!due) {
        await TaskReminder.deleteMany({ taskId: task._id, sentAt: { $exists: false } });
        await postReminderMessage({
          userId: assigneeId,
          workspaceId: task.workspaceId,
          text: `📅 Deadline removed for "${task.title}".`,
          reminder: meta("UPDATED"),
        });
        return;
      }

      const pending = await TaskReminder.find({ taskId: task._id, sentAt: { $exists: false } });
      for (const r of pending) {
        if (r.minutesBefore === undefined || r.minutesBefore === null) continue; // custom absolute time
        const remindAt = new Date(due.getTime() - r.minutesBefore * 60000);
        if (remindAt.getTime() <= Date.now()) await r.deleteOne();
        else {
          r.remindAt = remindAt;
          await r.save();
        }
      }
      // Fired reminders belong to the old deadline: let default ones fire again for the new one
      await TaskReminder.deleteMany({ taskId: task._id, isDefault: true, sentAt: { $exists: true } });
      const have = new Set(
        (await TaskReminder.find({ taskId: task._id, userId: assigneeId })).map((r) => r.minutesBefore)
      );
      for (const minutes of DEFAULT_REMINDER_MINUTES) {
        const remindAt = new Date(due.getTime() - minutes * 60000);
        if (have.has(minutes) || remindAt.getTime() <= Date.now()) continue;
        await TaskReminder.create({
          workspaceId: task.workspaceId,
          taskId: task._id,
          userId: assigneeId,
          minutesBefore: minutes,
          remindAt,
          isDefault: true,
        });
      }

      await postReminderMessage({
        userId: assigneeId,
        workspaceId: task.workspaceId,
        text: [`🔄 Deadline updated for "${task.title}"`, ...deadlineLines(due)].join("\n"),
        reminder: meta("UPDATED"),
      });
    }
  } catch (err) {
    console.error("[TaskReminder] Failed to handle task save:", err);
  }
}

/** Fires every personal reminder whose time has come. */
export async function processDueReminders(): Promise<number> {
  const now = new Date();
  const due = await TaskReminder.find({ sentAt: { $exists: false }, remindAt: { $lte: now } })
    .sort({ remindAt: 1 })
    .limit(200);
  let sent = 0;

  for (const r of due) {
    // Claim atomically so concurrent ticks/instances never double-send
    const claimed = await TaskReminder.findOneAndUpdate(
      { _id: r._id, sentAt: { $exists: false } },
      { $set: { sentAt: new Date() } }
    );
    if (!claimed) continue;

    try {
      const task = await Task.findById(r.taskId);
      if (
        !task ||
        task.status === "DONE" ||
        !task.dueDate ||
        task.assigneeId.toString() !== r.userId.toString()
      ) {
        await TaskReminder.deleteOne({ _id: r._id });
        continue;
      }

      const dueDate = new Date(task.dueDate);
      const left = dueDate.getTime() - Date.now();
      const atDeadline = left <= 0 || r.minutesBefore === 0;

      const lines = atDeadline
        ? [
            left <= 0
              ? `🚨 Deadline passed: "${task.title}"`
              : `🚨 Deadline reached: "${task.title}" is due now!`,
            ...deadlineLines(dueDate),
          ]
        : [
            `⏰ Reminder: "${task.title}" is due in ${
              r.isDefault && r.minutesBefore !== undefined && r.minutesBefore !== null
                ? formatLeadTime(r.minutesBefore)
                : formatTimeLeft(left)
            }`,
            ...deadlineLines(dueDate),
          ];

      await postReminderMessage({
        userId: r.userId,
        workspaceId: task.workspaceId,
        text: lines.join("\n"),
        reminder: {
          kind: atDeadline ? "DEADLINE" : "REMINDER",
          taskId: task._id.toString(),
          dueDate: dueDate.toISOString(),
        },
      });

      createNotification({
        recipientId: r.userId,
        workspaceId: task.workspaceId,
        taskId: task._id,
        type: atDeadline ? "TASK_OVERDUE" : "TASK_DUE_SOON",
        title: atDeadline ? "Deadline reached" : "Task reminder",
        description: atDeadline
          ? `Task "${task.title}" has reached its deadline.`
          : `Task "${task.title}" is due in ${formatTimeLeft(left)}.`,
        destination: { type: "task", id: task._id.toString() },
      }).catch(() => {});
      sent++;
    } catch (err) {
      console.error("[TaskReminder] Failed to send reminder:", err);
      // Release the claim so the next tick retries
      await TaskReminder.updateOne({ _id: r._id }, { $unset: { sentAt: 1 } }).catch(() => {});
    }
  }
  return sent;
}

let ticker: NodeJS.Timeout | null = null;
let running = false;

export function startTaskReminderTicker(intervalMs = 30 * 1000) {
  if (ticker) clearInterval(ticker);
  const tick = async () => {
    if (running) return;
    running = true;
    try {
      await processDueReminders();
    } catch (err) {
      console.error("[TaskReminder] Tick failed:", err);
    } finally {
      running = false;
    }
  };
  setTimeout(tick, 3000);
  ticker = setInterval(tick, intervalMs);
  console.log(`[TaskReminder] Started personal reminder ticker (interval: ${intervalMs / 1000}s)`);
}

export function stopTaskReminderTicker() {
  if (ticker) clearInterval(ticker);
  ticker = null;
}

/** Ensures the reminder chat exists for every active workspace of a user (used on login/list). */
export async function ensureReminderChatsForUser(userId: string | Types.ObjectId) {
  // The legacy (workspace-less) chat list spans every workspace, so a single Task Reminders chat is enough
  // there: prefer the Soul Business Solutions workspace, else the user's first active one.
  const memberships = await WorkspaceMember.find({ userId, status: "ACTIVE" })
    .sort({ joinedAt: 1 })
    .select("workspaceId");
  if (memberships.length === 0) return;
  const ids = memberships.map((m) => m.workspaceId);
  const sbs = await Workspace.findOne({ _id: { $in: ids }, name: /^Soul Business Solutions$/i }).select("_id");
  await ensureReminderConversation(userId, sbs ? sbs._id : ids[0]);
}
