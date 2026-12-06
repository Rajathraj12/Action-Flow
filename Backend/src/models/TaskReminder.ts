import mongoose, { Document, Schema, Types } from "mongoose";

/**
 * A personal deadline reminder a user has set for a task.
 * When `remindAt` passes, a message (with live time-left) is posted to the user's
 * "Task Reminders" chat and a notification is created.
 */
export interface ITaskReminder extends Document {
  workspaceId: Types.ObjectId;
  taskId: Types.ObjectId;
  userId: Types.ObjectId;
  /** Minutes before the deadline (0 = at the deadline). Undefined for custom absolute times. */
  minutesBefore?: number;
  remindAt: Date;
  isDefault: boolean;
  sentAt?: Date;
  createdAt: Date;
  updatedAt: Date;
}

const TaskReminderSchema = new Schema<ITaskReminder>(
  {
    workspaceId: { type: Schema.Types.ObjectId, ref: "Workspace", required: true, index: true },
    taskId: { type: Schema.Types.ObjectId, ref: "Task", required: true, index: true },
    userId: { type: Schema.Types.ObjectId, ref: "User", required: true, index: true },
    minutesBefore: { type: Number, min: 0 },
    remindAt: { type: Date, required: true },
    isDefault: { type: Boolean, default: false },
    sentAt: { type: Date },
  },
  { timestamps: true }
);

// Scheduler lookup: unsent reminders that are due
TaskReminderSchema.index({ sentAt: 1, remindAt: 1 });
TaskReminderSchema.index({ taskId: 1, userId: 1 });

export const TaskReminder = mongoose.model<ITaskReminder>("TaskReminder", TaskReminderSchema);
