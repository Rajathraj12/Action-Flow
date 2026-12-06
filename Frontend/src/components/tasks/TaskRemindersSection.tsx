import { useCallback, useEffect, useState } from "react";
import { Bell, Loader2, Plus, X } from "lucide-react";
import { api, type TaskReminderItem } from "../../lib/api";
import { cn } from "../../lib/utils";

const PRESETS: Array<{ label: string; minutes: number }> = [
  { label: "At deadline", minutes: 0 },
  { label: "15 min before", minutes: 15 },
  { label: "30 min before", minutes: 30 },
  { label: "1 hour before", minutes: 60 },
  { label: "3 hours before", minutes: 180 },
  { label: "1 day before", minutes: 1440 },
];

function describe(r: TaskReminderItem): string {
  if (r.minutesBefore === 0) return "At the deadline";
  if (r.minutesBefore !== null && r.minutesBefore % 1440 === 0) return `${r.minutesBefore / 1440} day(s) before`;
  if (r.minutesBefore !== null && r.minutesBefore % 60 === 0) return `${r.minutesBefore / 60} hour(s) before`;
  if (r.minutesBefore !== null) return `${r.minutesBefore} min before`;
  return "Custom time";
}

/** Personal deadline reminders for the assignee; fired into their "Task Reminders" chat. */
export function TaskRemindersSection({
  workspaceId,
  taskId,
  dueDate,
  disabled,
}: {
  workspaceId: string;
  taskId: string;
  dueDate: string | null;
  disabled?: boolean;
}) {
  const [reminders, setReminders] = useState<TaskReminderItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [custom, setCustom] = useState("");
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      const res = await api.getTaskReminders(workspaceId, taskId);
      setReminders(res.reminders);
    } catch {
      setReminders([]);
    } finally {
      setLoading(false);
    }
  }, [workspaceId, taskId]);

  useEffect(() => {
    setLoading(true);
    load();
  }, [load, dueDate]);

  async function add(body: { minutesBefore?: number; remindAt?: string }) {
    setBusy(true);
    setError(null);
    try {
      await api.createTaskReminder(workspaceId, taskId, body);
      await load();
    } catch (e: any) {
      setError(e?.message || "Could not add reminder");
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string) {
    setBusy(true);
    try {
      await api.deleteTaskReminder(workspaceId, taskId, id);
      await load();
    } finally {
      setBusy(false);
    }
  }

  const pending = reminders.filter((r) => !r.sent);
  const used = new Set(pending.map((r) => r.minutesBefore));

  return (
    <div className="p-3 rounded-xl border border-border/70 bg-card space-y-2.5">
      <div className="flex items-center justify-between text-xs">
        <span className="font-semibold text-foreground flex items-center gap-1.5">
          <Bell className="h-4 w-4 text-primary" />
          My reminders
        </span>
        <span className="text-[10px] text-muted-foreground">Delivered to your Task Reminders chat</span>
      </div>

      {loading ? (
        <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" />
      ) : pending.length === 0 ? (
        <p className="text-xs text-muted-foreground">No upcoming reminders.</p>
      ) : (
        <ul className="space-y-1">
          {pending.map((r) => (
            <li
              key={r.id}
              className="flex items-center justify-between rounded-lg bg-muted/30 border border-border/50 px-2.5 py-1.5 text-xs"
            >
              <span className="font-medium text-foreground">
                {describe(r)}
                <span className="ml-2 text-muted-foreground font-normal">
                  {new Date(r.remindAt).toLocaleString([], {
                    month: "short",
                    day: "numeric",
                    hour: "2-digit",
                    minute: "2-digit",
                  })}
                </span>
              </span>
              {!disabled && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => remove(r.id)}
                  className="grid h-5 w-5 place-items-center rounded-full text-muted-foreground hover:bg-muted hover:text-foreground cursor-pointer"
                  title="Remove reminder"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </li>
          ))}
        </ul>
      )}

      {!disabled && (
        <>
          {dueDate && (
            <div className="flex flex-wrap gap-1.5">
              {PRESETS.filter((p) => !used.has(p.minutes)).map((p) => (
                <button
                  key={p.minutes}
                  type="button"
                  disabled={busy || new Date(dueDate).getTime() - p.minutes * 60000 <= Date.now()}
                  onClick={() => add({ minutesBefore: p.minutes })}
                  className={cn(
                    "inline-flex items-center gap-1 rounded-full border border-border/70 px-2.5 py-1 text-[11px] font-medium",
                    "hover:bg-muted cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
                  )}
                >
                  <Plus className="h-3 w-3" />
                  {p.label}
                </button>
              ))}
            </div>
          )}
          <div className="flex items-center gap-2">
            <input
              type="datetime-local"
              value={custom}
              onChange={(e) => setCustom(e.target.value)}
              className="h-8 flex-1 rounded-lg border border-border/80 bg-muted/40 px-2 text-xs outline-none focus:border-primary/50"
            />
            <button
              type="button"
              disabled={busy || !custom}
              onClick={async () => {
                await add({ remindAt: new Date(custom).toISOString() });
                setCustom("");
              }}
              className="h-8 rounded-lg bg-primary px-3 text-xs font-semibold text-primary-foreground disabled:opacity-40 cursor-pointer"
            >
              Add custom
            </button>
          </div>
          {error && <p className="text-[11px] text-rose-500">{error}</p>}
        </>
      )}
    </div>
  );
}
