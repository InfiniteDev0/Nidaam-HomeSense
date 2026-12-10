"use client";

import { createContext, useContext, useRef, useState } from "react";

/* Plain SVG charts, so the portal has no chart library. Every chart has a table beside it,
   so hovering is never the only way to read a value. */

type Tip = { x: number; y: number; value: string; label: string } | null;
const TipContext = createContext<(tip: Tip) => void>(() => {});

export function ChartTooltips({ children }: { children: React.ReactNode }) {
  const [tip, setTip] = useState<Tip>(null);
  return (
    <TipContext.Provider value={setTip}>
      {children}
      <div
        className={`viz-tooltip${tip ? " visible" : ""}`}
        role="status"
        style={tip ? { left: Math.min(tip.x + 14, (typeof window === "undefined" ? 9999 : window.innerWidth) - 250), top: Math.max(8, tip.y - 56) } : undefined}
      >
        {tip && (
          <>
            <b>{tip.value}</b>
            {tip.label}
          </>
        )}
      </div>
    </TipContext.Provider>
  );
}

const useTip = () => useContext(TipContext);

function niceMax(value: number) {
  if (value <= 0) return 1;
  const power = Math.pow(10, Math.floor(Math.log10(value)));
  const ratio = value / power;
  return (ratio <= 1 ? 1 : ratio <= 2 ? 2 : ratio <= 5 ? 5 : 10) * power;
}

export const compactMoney = (v: number) =>
  v >= 1e6 ? `$${(v / 1e6).toFixed(1).replace(/\.0$/, "")}M` : v >= 1e4 ? `$${Math.round(v / 1e3)}K` : `$${Math.round(v).toLocaleString("en-US")}`;
const wholeMoney = (v: number) => `$${Math.round(v).toLocaleString("en-US")}`;

export function SalesLine({ points }: { points: { label: string; value: number }[] }) {
  const setTip = useTip();
  const svg = useRef<SVGSVGElement>(null);
  const [focus, setFocus] = useState<number | null>(null);
  if (points.length === 0) return null;

  const W = 900, H = 280, left = 58, right = 62, top = 16, bottom = 28;
  const plotW = W - left - right, plotH = H - top - bottom;
  const max = niceMax(Math.max(...points.map((p) => p.value)));
  const px = (i: number) => left + (points.length === 1 ? plotW / 2 : (i * plotW) / (points.length - 1));
  const py = (v: number) => top + plotH - (v / max) * plotH;
  const line = points.map((p, i) => `${i ? "L" : "M"}${px(i).toFixed(1)} ${py(p.value).toFixed(1)}`).join(" ");
  const area = `${line} L${px(points.length - 1).toFixed(1)} ${py(0)} L${px(0).toFixed(1)} ${py(0)} Z`;
  const last = points.length - 1;

  function show(index: number, x: number, y: number) {
    setFocus(index);
    setTip({ x, y, value: wholeMoney(points[index].value), label: points[index].label });
  }

  return (
    <div className="chart">
      <svg ref={svg} viewBox={`0 0 ${W} ${H}`} role="img" aria-label="Line chart of monthly sales">
        {[0, 1, 2, 3, 4].map((t) => {
          const value = (max * t) / 4;
          return (
            <g key={t}>
              <line x1={left} x2={W - right} y1={py(value)} y2={py(value)} stroke={t === 0 ? "var(--axis)" : "var(--grid)"} strokeWidth={1} />
              <text x={left - 8} y={py(value) + 4} textAnchor="end">
                {compactMoney(value)}
              </text>
            </g>
          );
        })}
        {points.map((p, i) =>
          points.length > 8 && i % 2 === 1 && i !== last ? null : (
            <text key={p.label} x={px(i)} y={H - 8} textAnchor="middle">
              {p.label}
            </text>
          ),
        )}
        <path d={area} fill="var(--series)" opacity={0.1} />
        <path d={line} fill="none" stroke="var(--series)" strokeWidth={2} strokeLinejoin="round" strokeLinecap="round" />
        <circle cx={px(last)} cy={py(points[last].value)} r={4} fill="var(--series)" stroke="var(--card)" strokeWidth={2} />
        <text x={px(last) + 9} y={py(points[last].value) + 4} className="value-label">
          {compactMoney(points[last].value)}
        </text>
        {focus !== null && (
          <>
            <line x1={px(focus)} x2={px(focus)} y1={top} y2={top + plotH} stroke="var(--axis)" strokeWidth={1} />
            <circle cx={px(focus)} cy={py(points[focus].value)} r={4} fill="var(--series)" stroke="var(--card)" strokeWidth={2} />
          </>
        )}
        <rect
          x={left}
          y={top}
          width={plotW}
          height={plotH}
          fill="transparent"
          tabIndex={0}
          aria-label="Chart data; use the table below to read every value"
          onPointerMove={(event) => {
            const box = svg.current!.getBoundingClientRect();
            const ratio = (((event.clientX - box.left) / box.width) * W - left) / plotW;
            show(Math.max(0, Math.min(last, Math.round(ratio * last))), event.clientX, event.clientY);
          }}
          onFocus={() => {
            const box = svg.current!.getBoundingClientRect();
            show(last, box.right - 80, box.top + 30);
          }}
          onPointerLeave={() => {
            setFocus(null);
            setTip(null);
          }}
          onBlur={() => {
            setFocus(null);
            setTip(null);
          }}
        />
      </svg>
    </div>
  );
}

export function RocCurve({ curve, auc }: { curve: [number, number][]; auc: number }) {
  const setTip = useTip();
  const svg = useRef<SVGSVGElement>(null);
  const [point, setPoint] = useState<[number, number] | null>(null);
  const S = 340, left = 40, right = 12, top = 12, bottom = 36;
  const plotW = S - left - right, plotH = S - top - bottom;
  const px = (v: number) => left + v * plotW;
  const py = (v: number) => top + plotH - v * plotH;
  const d = curve.map((p, i) => `${i ? "L" : "M"}${px(p[0]).toFixed(1)} ${py(p[1]).toFixed(1)}`).join(" ");

  return (
    <div className="chart square">
      <svg ref={svg} viewBox={`0 0 ${S} ${S}`} role="img" aria-label={`ROC curve with area under the curve ${auc.toFixed(3)}`}>
        {[0, 0.25, 0.5, 0.75, 1].map((v) => (
          <g key={v}>
            <line x1={px(0)} x2={px(1)} y1={py(v)} y2={py(v)} stroke={v === 0 ? "var(--axis)" : "var(--grid)"} strokeWidth={1} />
            <line y1={py(0)} y2={py(1)} x1={px(v)} x2={px(v)} stroke={v === 0 ? "var(--axis)" : "var(--grid)"} strokeWidth={1} />
            <text x={left - 6} y={py(v) + 4} textAnchor="end">
              {v}
            </text>
            <text x={px(v)} y={top + plotH + 15} textAnchor="middle">
              {v}
            </text>
          </g>
        ))}
        <text x={px(0.5)} y={S - 3} textAnchor="middle">
          False positive rate
        </text>
        <text transform={`translate(10 ${py(0.5)}) rotate(-90)`} textAnchor="middle">
          True positive rate
        </text>
        <line x1={px(0)} y1={py(0)} x2={px(1)} y2={py(1)} stroke="var(--axis)" strokeWidth={1} />
        <path d={`${d} L${px(1)} ${py(0)} L${px(0)} ${py(0)} Z`} fill="var(--series)" opacity={0.1} />
        <path d={d} fill="none" stroke="var(--series)" strokeWidth={2} strokeLinejoin="round" />
        <text x={px(0.97)} y={py(0.1)} textAnchor="end" className="value-label">
          AUC {auc.toFixed(3)}
        </text>
        {point && <circle cx={px(point[0])} cy={py(point[1])} r={4} fill="var(--series)" stroke="var(--card)" strokeWidth={2} />}
        <rect
          x={left}
          y={top}
          width={plotW}
          height={plotH}
          fill="transparent"
          onPointerMove={(event) => {
            const box = svg.current!.getBoundingClientRect();
            const fpr = (((event.clientX - box.left) / box.width) * S - left) / plotW;
            const nearest = curve.reduce((best, p) => (Math.abs(p[0] - fpr) < Math.abs(best[0] - fpr) ? p : best), curve[0]);
            setPoint(nearest);
            setTip({
              x: event.clientX,
              y: event.clientY,
              value: `Catches ${Math.round(nearest[1] * 100)}% of churners`,
              label: `with ${Math.round(nearest[0] * 100)}% false alarms`,
            });
          }}
          onPointerLeave={() => {
            setPoint(null);
            setTip(null);
          }}
        />
      </svg>
    </div>
  );
}

/** Horizontal bars for one series; muted bars mark the options that were not chosen. */
export function BarList({ items, format }: { items: { label: string; value: number; muted?: boolean }[]; format: "money" | "decimal" | "percent" }) {
  const setTip = useTip();
  const max = Math.max(...items.map((i) => i.value), 1e-9);
  const show = (value: number) => (format === "money" ? compactMoney(value) : format === "percent" ? `${(value * 100).toFixed(1)}%` : value.toFixed(3));

  return (
    <div className="bars">
      {items.map((item) => (
        <div
          className="bar-row"
          key={item.label}
          tabIndex={0}
          onPointerMove={(event) => setTip({ x: event.clientX, y: event.clientY, value: show(item.value), label: item.label })}
          onFocus={(event) => {
            const box = event.currentTarget.getBoundingClientRect();
            setTip({ x: box.left + 160, y: box.top, value: show(item.value), label: item.label });
          }}
          onPointerLeave={() => setTip(null)}
          onBlur={() => setTip(null)}
        >
          <div className="bar-label">{item.label}</div>
          <div className="bar-track">
            <div className={`bar${item.muted ? " muted-bar" : ""}`} style={{ width: `${Math.max(0.5, (item.value / max) * 78)}%` }} />
            <div className="bar-value">{show(item.value)}</div>
          </div>
        </div>
      ))}
    </div>
  );
}

export function RiskBar({ segments }: { segments: { label: string; cssClass: string; count: number; percent: number }[] }) {
  const setTip = useTip();
  const text = (s: (typeof segments)[number]) => `${s.label}: ${s.count} customers, ${s.percent}%`;
  return (
    <>
      <div className="segmented" role="img" aria-label={segments.map((s) => `${s.label} ${s.percent} percent`).join(", ")}>
        {segments.map((s) => (
          <div
            key={s.label}
            className={`segment ${s.cssClass}`}
            style={{ flex: `${s.count} 1 0` }}
            tabIndex={0}
            onPointerMove={(event) => setTip({ x: event.clientX, y: event.clientY, value: text(s), label: "" })}
            onFocus={(event) => {
              const box = event.currentTarget.getBoundingClientRect();
              setTip({ x: box.left, y: box.top, value: text(s), label: "" });
            }}
            onPointerLeave={() => setTip(null)}
            onBlur={() => setTip(null)}
          >
            {s.percent >= 9 && <span>{s.percent}%</span>}
          </div>
        ))}
      </div>
      <ul className="legend">
        {segments.map((s) => (
          <li key={s.label}>
            <i className={s.cssClass} aria-hidden="true" />
            <span>{s.label}</span>
          </li>
        ))}
      </ul>
    </>
  );
}
