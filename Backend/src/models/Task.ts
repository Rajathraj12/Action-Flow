import mongoose, { Document, Schema, Types } from "mongoose";

export type TaskStatus = "TODO" | "IN_PROGRESS" | "IN_REVIEW" | "DONE";
export type TaskPriority = "LOW" | "MEDIUM" | "HIGH" | "URGENT";

export interface ITask extends Document {
  workspaceId: Types.ObjectId;
  title: string;
  description?: string;
  createdBy: Types.ObjectId;
  assigneeId: Types.ObjectId;
  priority: TaskPriority;
  status: TaskStatus;
  dueDate?: Date;
  completedAt?: Date;
  sourceMessageId?: Types.ObjectId;
  sourceConversationId?: Types.ObjectId;
  sourceSnippet?: string;
  dependencies?: Types.ObjectId[];
  remindersSent?: string[];
  createdAt: Date;
  updatedAt: Date;
}

const TaskSchema = new Schema<ITask>(
  {
    workspaceId: {
      type: Schema.Types.ObjectId,
      ref: "Workspace",
      required: true,
      index: true,
    },
    title: {
      type: String,
      required: true,
      trim: true,
      maxlength: 200,
    },
    description: {
      type: String,
      trim: true,
      maxlength: 5000,
      default: "",
    },
    createdBy: {
      type: Schema.Types.ObjectId,
      ref: "User",
      required: true,
      index: true,
    },
    assigneeId: {
      type: Schema.Types.ObjectId,
      ref: "User",
      required: true,
      index: true,
    },
    priority: {
      type: String,
      enum: ["LOW", "MEDIUM", "HIGH", "URGENT"],
      default: "MEDIUM",
      index: true,
    },
    status: {
      type: String,
      enum: ["TODO", "IN_PROGRESS", "IN_REVIEW", "DONE"],
      default: "TODO",
      index: true,
    },
    dueDate: {
      type: Date,
      index: true,
    },
    completedAt: {
      type: Date,
    },
    sourceMessageId: {
      type: Schema.Types.ObjectId,
      ref: "Message",
      index: true,
    },
    sourceConversationId: {
      type: Schema.Types.ObjectId,
      ref: "Conversation",
      index: true,
    },
    sourceSnippet: {
      type: String,
      maxlength: 500,
    },
    dependencies: [
      {
        type: Schema.Types.ObjectId,
        ref: "Task",
        default: [],
      },
    ],
    remindersSent: {
      type: [String],
      default: [],
    },
  },
  {
    timestamps: true,
  }
);

// Compound indexes for high performance workspace filtering
TaskSchema.index({ workspaceId: 1, status: 1 });
TaskSchema.index({ workspaceId: 1, assigneeId: 1, status: 1 });
TaskSchema.index({ workspaceId: 1, createdBy: 1 });
TaskSchema.index({ workspaceId: 1, dueDate: 1 });
TaskSchema.index({ workspaceId: 1, createdAt: -1 });

// Deadline reminders: after any save that creates a task, changes its assignee/deadline or completes it,
// post to the assignee's "Task Reminders" chat and sync their reminders. The service is imported lazily
// to avoid a circular import (the service imports this model).
TaskSchema.pre("save", function () {
  this.$locals.reminderFlags = {
    wasNew: this.isNew,
    assigneeChanged: this.isModified("assigneeId"),
    dueChanged: this.isModified("dueDate"),
    statusChanged: this.isModified("status"),
  };
});

TaskSchema.post("save", function (doc) {
  const flags = (doc as any).$locals?.reminderFlags;
  if (!flags || !(flags.wasNew || flags.assigneeChanged || flags.dueChanged || flags.statusChanged)) return;
  import("../services/taskReminderService.js")
    .then((m) => m.handleTaskSaved(doc, flags))
    .catch((err) => console.error("[Task] Reminder hook failed:", err));
});

export const Task = mongoose.model<ITask>("Task", TaskSchema);
