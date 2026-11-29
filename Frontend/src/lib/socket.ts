import { io, Socket } from "socket.io-client";
import { getBackendUrl } from "./config";

let socket: Socket | null = null;
let currentToken: string | null = null;
let activeConversationId: string | null = null;
let activeWorkspaceId: string | null = null;
const statusListeners = new Set<(status: SocketConnectionStatus) => void>();

export type SocketConnectionStatus = "connected" | "connecting" | "disconnected" | "error";

function notifyStatus(status: SocketConnectionStatus) {
  for (const listener of statusListeners) {
    try {
      listener(status);
    } catch {}
  }
}

export function getSocket(): Socket | null {
  return socket;
}

export function initSocketClient(
  token: string,
  onStatusChange?: (status: SocketConnectionStatus) => void
): Socket {
  if (onStatusChange) {
    statusListeners.add(onStatusChange);
  }

  // Reuse existing socket for same token even while connecting or reconnecting
  if (socket && currentToken === token) {
    if (socket.connected) {
      onStatusChange?.("connected");
    } else {
      onStatusChange?.("connecting");
    }
    return socket;
  }

  if (socket) {
    socket.disconnect();
    socket = null;
  }

  currentToken = token;
  notifyStatus("connecting");

  socket = io(getBackendUrl(), {
    auth: { token },
    transports: ["websocket", "polling"],
    reconnection: true,
    reconnectionAttempts: 30,
    reconnectionDelay: 1000,
    reconnectionDelayMax: 5000,
    timeout: 10000,
  });

  socket.on("connect", () => {
    console.log("[Socket.IO Client] Connected to backend, socket ID:", socket?.id);
    notifyStatus("connected");

    // Automatically re-join rooms on connect and reconnect
    if (activeWorkspaceId && socket) {
      socket.emit("workspace:join", { workspaceId: activeWorkspaceId });
    }
    if (activeConversationId && socket) {
      socket.emit("conversation:join", {
        conversationId: activeConversationId,
        workspaceId: activeWorkspaceId || undefined,
      });
    }
  });

  socket.on("disconnect", (reason) => {
    console.log("[Socket.IO Client] Disconnected:", reason);
    notifyStatus("disconnected");
  });

  socket.on("connect_error", (error) => {
    console.warn("[Socket.IO Client] Connection error:", error.message);
    notifyStatus("error");
  });

  return socket;
}

export function disconnectSocketClient(): void {
  if (socket) {
    socket.disconnect();
    socket = null;
    currentToken = null;
    activeConversationId = null;
    activeWorkspaceId = null;
    statusListeners.clear();
  }
}

export function joinConversationRoom(conversationId: string, workspaceId?: string): void {
  activeConversationId = conversationId;
  if (workspaceId) {
    activeWorkspaceId = workspaceId;
  }
  if (socket) {
    socket.emit("conversation:join", { conversationId, workspaceId });
  }
}

export function leaveConversationRoom(conversationId: string): void {
  if (activeConversationId === conversationId) {
    activeConversationId = null;
  }
  if (socket) {
    socket.emit("conversation:leave", { conversationId });
  }
}

export function joinWorkspaceRoom(workspaceId: string): void {
  activeWorkspaceId = workspaceId;
  if (socket) {
    socket.emit("workspace:join", { workspaceId });
  }
}

export function leaveWorkspaceRoom(workspaceId: string): void {
  if (activeWorkspaceId === workspaceId) {
    activeWorkspaceId = null;
  }
  if (socket) {
    socket.emit("workspace:leave", { workspaceId });
  }
}

