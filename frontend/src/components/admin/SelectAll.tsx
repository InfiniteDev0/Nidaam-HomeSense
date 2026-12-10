"use client";

/** Ticks or clears every row checkbox in the same form. */
export function SelectAll() {
  return (
    <>
      <label className="sr-only" htmlFor="select-all">
        Select all on this page
      </label>
      <input
        id="select-all"
        type="checkbox"
        onChange={(event) => {
          const { checked, form } = event.currentTarget;
          form?.querySelectorAll<HTMLInputElement>("input[data-row-check]").forEach((box) => (box.checked = checked));
        }}
      />
    </>
  );
}
