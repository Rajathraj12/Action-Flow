import mongoose, { Document, Schema, Types } from "mongoose";

export interface IMessageAiTask {
  isTaskCandidate: boolean;
  category: string;
  confidence: number;
  detectedAt?: Date;
  tasks?: Array<{
    title: string;
    assigneeName?: string | null;
    priority?: string | null;
    deadlineText?: string | null;
    deadlineDate?: string | null;
  }>;
}

export interface IMessageReminder {
  kind: "ASSIGNED" | "REMINDER" | "DEADLINE" | "UPDATED" | "COMPLETED";
  taskId: string;
  /** ISO deadline; clients use it to render a live countdown. */
  dueDate?: string | null;
}

export interface IMessage extends Document {
  conversationId: Types.ObjectId;
  workspaceId?: Types.ObjectId;
  sender: Types.ObjectId;
  senderId?: Types.ObjectId;
  senderFirebaseUid: string;
  text: string;
  status: "sent" | "delivered" | "read";
  isEdited: boolean;
  editedAt?: Date;
  isDeletedForEveryone: boolean;
  deletedForUsers: Types.ObjectId[];
  deliveredAt?: Date;
  readAt?: Date;
  deletedAt?: Date;
  aiTaskDetection?: IMessageAiTask;
  reminder?: IMessageReminder;
  createdAt: Date;
  updatedAt: Date;
}

const MessageSchema = new Schema<IMessage>(
  {
    conversationId: {
      type: Schema.Types.ObjectId,
      ref: "Conversation",
      required: true,
      index: true,
    },
    workspaceId: {
      type: Schema.Types.ObjectId,
      ref: "Workspace",
      index: true,
    },
    sender: {
      type: Schema.Types.ObjectId,
      ref: "User",
      required: true,
      index: true,
    },
    senderFirebaseUid: {
      type: String,
      required: true,
      index: true,
    },
    text: {
      type: String,
      required: true,
      trim: true,
      minlength: 1,
      maxlength: 5000,
    },
    status: {
      type: String,
      enum: ["sent", "delivered", "read"],
      default: "sent",
    },
    isEdited: {
      type: Boolean,
      default: false,
    },
    editedAt: {
      type: Date,
    },
    isDeletedForEveryone: {
      type: Boolean,
      default: false,
    },
    deletedForUsers: [
      {
        type: Schema.Types.ObjectId,
        ref: "User",
        default: [],
      },
    ],
    deliveredAt: {
      type: Date,
    },
    readAt: {
      type: Date,
    },
    deletedAt: {
      type: Date,
    },
    reminder: {
      type: new Schema(
        {
          kind: { type: String, enum: ["ASSIGNED", "REMINDER", "DEADLINE", "UPDATED", "COMPLETED"] },
          taskId: String,
          dueDate: String,
        },
        { _id: false }
      ),
      default: undefined,
    },
    aiTaskDetection: {
      isTaskCandidate: { type: Boolean, default: false },
      category: { type: String, default: "not_task" },
      confidence: { type: Number, default: 0 },
      detectedAt: { type: Date },
      tasks: [
        {
          title: String,
          assigneeName: String,
          priority: String,
          deadlineText: String,
          deadlineDate: String,
        },
      ],
    },
  },
  {
    timestamps: true,
    toJSON: { virtuals: true },
    toObject: { virtuals: true },
  }
);

// Virtual alias senderId -> sender
MessageSchema.virtual("senderId").get(function (this: IMessage) {
  return this.sender;
});

// Indexes for chronologically ordered messages in a conversation and workspace queries
MessageSchema.index({ conversationId: 1, createdAt: 1 });
MessageSchema.index({ workspaceId: 1, conversationId: 1, createdAt: 1 });
MessageSchema.index({ conversationId: 1, deletedForUsers: 1 });

export const Message = mongoose.model<IMessage>("Message", MessageSchema);
