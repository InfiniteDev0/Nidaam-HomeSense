"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { signOut } from "@/lib/actions/auth";

const SECTIONS = [
  { href: "/admin", label: "Dashboard" },
  { href: "/admin/orders", label: "Orders" },
  { href: "/admin/customers", label: "Customers" },
  { href: "/admin/churn", label: "Customer churn" },
  { href: "/admin/products", label: "Inventory" },
  { href: "/admin/models", label: "Model health" },
];

export function Sidebar() {
  const pathname = usePathname();
  const isActive = (href: string) => (href === "/admin" ? pathname === "/admin" : pathname.startsWith(href));

  return (
    <aside className="sidebar">
      <Link className="brand" href="/admin">
        <b>Nidaam</b>
        <span>Admin portal</span>
      </Link>
      <nav aria-label="Admin sections">
        {SECTIONS.map((section) => (
          <Link
            key={section.href}
            href={section.href}
            className={isActive(section.href) ? "active" : undefined}
            aria-current={isActive(section.href) ? "page" : undefined}
          >
            {section.label}
          </Link>
        ))}
      </nav>
      <div className="sidebar-foot">
        <Link href="/">View store</Link>
        <form action={signOut}>
          <button className="link-btn" type="submit">
            Sign out
          </button>
        </form>
      </div>
    </aside>
  );
}
