"use client";

import { useEffect } from "react";
import type { Flash } from "@/lib/flash";

export function FlashMessage({ flash, wrap = false }: { flash: Flash | null; wrap?: boolean }) {
  useEffect(() => {
    if (flash) document.cookie = "nhs_flash=; Max-Age=0; path=/";
  }, [flash]);

  if (!flash) return null;
  const message = (
    <div className={`flash ${flash.kind}`} role={flash.kind === "error" ? "alert" : "status"}>
      {flash.text}
    </div>
  );
  return wrap ? <div className="wrap">{message}</div> : message;
}
