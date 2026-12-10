import { label } from "@/lib/format";
import type { RiskLevel } from "@/lib/types";

const RISK_MARK: Record<RiskLevel, string> = { HIGH: "▲", MEDIUM: "◆", LOW: "▼" };

export function RiskBadge({ level }: { level: RiskLevel }) {
  return (
    <span className={`risk-badge ${level}`}>
      <i aria-hidden="true">{RISK_MARK[level]}</i>
      <span>{label(level)}</span>
    </span>
  );
}

export function AdminHead({ title, note, children }: { title: string; note?: React.ReactNode; children?: React.ReactNode }) {
  return (
    <div className="admin-head">
      <div>
        <h1>{title}</h1>
        {note && <p className="muted">{note}</p>}
      </div>
      {children}
    </div>
  );
}

/** "Show the numbers" companion for a chart. */
export function TableView({ head, rows }: { head: { text: string; num?: boolean }[]; rows: (string | number)[][] }) {
  return (
    <details className="table-view">
      <summary>View as table</summary>
      <table className="data">
        <thead>
          <tr>
            {head.map((h) => (
              <th key={h.text} className={h.num ? "num" : undefined}>
                {h.text}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row, i) => (
            <tr key={i}>
              {row.map((cell, j) => (
                <td key={j} className={head[j]?.num ? "num" : undefined}>
                  {cell}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </details>
  );
}
