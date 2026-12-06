import path from "path";
import dotenv from "dotenv";
dotenv.config({ path: path.resolve(process.cwd(), "Backend/.env") });
dotenv.config();

import express from "express";
import http from "http";
import cors from "cors";
import { connectDB } from "./config/db.js";
import { initFirebase } from "./config/firebase.js";
import { initSocket } from "./socket/socketHandler.js";
import authRoutes from "./routes/authRoutes.js";
import conversationRoutes from "./routes/conversationRoutes.js";
import messageRoutes from "./routes/messageRoutes.js";
import workspaceRoutes from "./routes/workspaceRoutes.js";
import workspaceMessagingRoutes from "./routes/workspaceMessagingRoutes.js";
import workspaceTaskRoutes from "./routes/workspaceTaskRoutes.js";
import taskReminderRoutes from "./routes/taskReminderRoutes.js";
import notificationRoutes from "./routes/notificationRoutes.js";
import searchRoutes from "./routes/searchRoutes.js";
import aiRoutes from "./routes/aiRoutes.js";
import downloadRoutes from "./routes/downloadRoutes.js";
import { errorHandler } from "./middleware/errorHandler.js";
import { startReminderScheduler } from "./services/reminderScheduler.js";
import { startTaskReminderTicker } from "./services/taskReminderService.js";
import { seedDemoTeam } from "./services/seedDemoTeam.js";

const app = express();
const server = http.createServer(app);

const PORT = process.env.PORT || 5000;

// Enable CORS and JSON parsing
app.use(
  cors({
    origin: "*",
    methods: ["GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"],
    allowedHeaders: ["Content-Type", "Authorization", "x-workspace-id"],
  })
);
app.use(express.json());

// Health check endpoint
app.get("/api/health", (req, res) => {
  res.json({
    status: "ok",
    timestamp: new Date().toISOString(),
    service: "ActionFlow Backend",
  });
});

// Mount API routes
app.use("/api/auth", authRoutes);
app.use("/api/workspaces", workspaceRoutes);
app.use("/api/workspaces", workspaceMessagingRoutes);
app.use("/api/workspaces", workspaceTaskRoutes);
app.use("/api/workspaces", taskReminderRoutes);
app.use("/api/workspaces", searchRoutes);
app.use("/api/notifications", notificationRoutes);
app.use("/api/conversations", conversationRoutes);
app.use("/api/conversations", messageRoutes);
app.use("/api/ai", aiRoutes);
app.use("/api/workspaces", aiRoutes);
app.use("/api/downloads", downloadRoutes);

// Global Error Handler
app.use(errorHandler);

// Initialize Socket.IO
initSocket(server);

// Start server after connecting to database
async function startServer() {
  await connectDB();
  initFirebase();
  await seedDemoTeam();
  startReminderScheduler();
  startTaskReminderTicker();

  server.listen(PORT, () => {
    console.log(`[ActionFlow Backend] Server running on http://localhost:${PORT}`);
  });
}

startServer().catch((err) => {
  console.error("Failed to start server:", err);
});
