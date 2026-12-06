import { useEffect, useState } from "react";
import { Timer } from "lucide-react";
import { cn } from "@/lib/utils";

function format(ms: number): string {
  const total = Math.max(0, Math.floor(ms / 1000));
  const d = Math.floor(total / 86400);
  const h = Math.floor((total % 86400) / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  const pad = (n: number) => String(n).padStart(2, "0");
  if (d > 0) return `${d}d ${pad(h)}h ${pad(m)}m ${pad(s)}s`;
  if (h > 0) return `${h}h ${pad(m)}m ${pad(s)}s`;
  return `${pad(m)}m ${pad(s)}s`;
}

/** Live (per-second) countdown to a task deadline, shown inside Task Reminders chat messages. */
export function ReminderCountdown({ dueDate }: { dueDate: string }) {
  const due = new Date(dueDate).getTime();
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (Number.isNaN(due) || due <= Date.now()) return;
    const id = setInterval(() => {
      setNow(Date.now());
      if (Date.now() >= due) clearInterval(id);
    }, 1000);
    return () => clearInterval(id);
  }, [due]);

  if (Number.isNaN(due)) return null;
  const left = due - now;
  const overdue = left <= 0;
  const urgent = !overdue && left < 3600_000;

  return (
    <div
      className={cn(
        "mt-2 inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-semibold tabular-nums",
        overdue
          ? "border-destructive/40 bg-destructive/10 text-destructive"
          : urgent
            ? "border-amber-500/40 bg-amber-500/10 text-amber-600"
            : "border-primary/30 bg-primary/10 text-primary"
      )}
    >
      <Timer className="h-3.5 w-3.5" />
      {overdue ? `Overdue by ${format(-left)}` : `${format(left)} left`}
    </div>
  );
}
