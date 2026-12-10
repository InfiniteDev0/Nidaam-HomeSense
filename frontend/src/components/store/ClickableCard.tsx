"use client";

import { useRouter } from "next/navigation";
import type { MouseEvent, ReactNode } from "react";

/**
 * A product card that opens its product when clicked anywhere, while its text stays selectable.
 * Browsers will not start a text selection inside a link, so the card is not one big link: the
 * photo is the real link (for keyboards and screen readers) and a click elsewhere navigates here,
 * unless the shopper has just selected some text.
 */
export function ClickableCard({ href, className, children }: { href: string; className?: string; children: ReactNode }) {
  const router = useRouter();
  function onClick(event: MouseEvent<HTMLDivElement>) {
    if ((event.target as HTMLElement).closest("a, button, form")) return;
    const selection = window.getSelection();
    if (selection && !selection.isCollapsed && event.currentTarget.contains(selection.anchorNode)) return;
    if (event.ctrlKey || event.metaKey) {
      window.open(href, "_blank", "noopener");
    } else {
      router.push(href);
    }
  }
  return (
    <div className={className} onClick={onClick}>
      {children}
    </div>
  );
}
