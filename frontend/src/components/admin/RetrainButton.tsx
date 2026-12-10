"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { retrainStatus, startRetrain } from "@/lib/actions/admin";

/** Starts a background retrain on the ML service and refreshes the page when it finishes. */
export function RetrainButton({ disabled }: { disabled: boolean }) {
  const router = useRouter();
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState("");

  async function poll() {
    const job = await retrainStatus();
    if (job.state === "running") {
      setTimeout(poll, 3000);
      return;
    }
    setBusy(false);
    if (job.state === "succeeded") {
      setMessage("Done. The new results are below.");
      router.refresh();
    } else {
      setMessage(job.error ?? "Retraining failed.");
    }
  }

  async function start() {
    setBusy(true);
    setMessage("Retraining. This takes about a minute.");
    const job = await startRetrain();
    if (job.state === "failed") {
      setBusy(false);
      setMessage(job.error ?? "The ML service could not be reached.");
      return;
    }
    setTimeout(poll, 3000);
  }

  return (
    <div className="retrain">
      <span className="small muted" aria-live="polite">
        {message}
      </span>
      <button className="btn" type="button" onClick={start} disabled={disabled || busy}>
        {busy ? "Retraining…" : "Retrain models"}
      </button>
    </div>
  );
}
