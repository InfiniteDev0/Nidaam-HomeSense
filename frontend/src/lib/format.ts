const UTC_DATE = new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
const UTC_DATE_TIME = new Intl.DateTimeFormat("en-GB", {
  day: "numeric",
  month: "short",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  hour12: false,
  timeZone: "UTC",
});

export function money(value: number | null | undefined) {
  if (value == null) return "";
  return "$" + value.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/** Compact amounts for headline tiles: $842, $12.9K, $4.2M. */
export function moneyShort(value: number) {
  if (value >= 1_000_000) return `$${(value / 1_000_000).toFixed(1)}M`;
  if (value >= 10_000) return `$${(value / 1_000).toFixed(1)}K`;
  return "$" + Math.round(value).toLocaleString("en-US");
}

export function number(value: number | null | undefined) {
  return value == null ? "" : value.toLocaleString("en-US");
}

export function percent(value: number) {
  return `${value.toFixed(1)}%`;
}

/** A 0-to-1 fraction as a percentage. */
export function fraction(value: number | null | undefined) {
  return value == null ? "n/a" : `${(value * 100).toFixed(1)}%`;
}

export function decimal(value: number | null | undefined, places = 3) {
  return value == null ? "n/a" : value.toFixed(places);
}

export function date(value: string | null | undefined) {
  return value ? UTC_DATE.format(new Date(value)) : "";
}

export function dateTime(value: string | null | undefined) {
  return value ? `${UTC_DATE_TIME.format(new Date(value))} UTC` : "";
}

export function duration(seconds: number) {
  if (seconds >= 86_400) return `${Math.floor(seconds / 86_400)}d ${Math.floor((seconds % 86_400) / 3_600)}h`;
  if (seconds >= 3_600) return `${Math.floor(seconds / 3_600)}h ${Math.floor((seconds % 3_600) / 60)}m`;
  return `${Math.floor(seconds / 60)}m`;
}

/** "CASH_ON_DELIVERY" becomes "Cash on delivery". */
export function label(value: string | null | undefined) {
  if (!value) return "";
  const words = value.toLowerCase().replaceAll("_", " ");
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export function plural(count: number, one: string, many = `${one}s`) {
  return `${number(count)} ${count === 1 ? one : many}`;
}
