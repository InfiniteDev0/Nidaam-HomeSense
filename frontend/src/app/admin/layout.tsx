import type { Metadata } from "next";
import { ChartTooltips } from "@/components/admin/Charts";
import { Sidebar } from "@/components/admin/Sidebar";
import { FlashMessage } from "@/components/FlashMessage";
import { readFlash } from "@/lib/flash";
import { requireAdmin } from "@/lib/session";

export const metadata: Metadata = { title: { default: "Admin", template: "%s | Nidaam Admin" } };

export default async function AdminLayout({ children }: { children: React.ReactNode }) {
  await requireAdmin();
  return (
    <div className="admin-shell">
      <Sidebar />
      <main className="admin-main">
        <FlashMessage flash={await readFlash()} />
        <ChartTooltips>{children}</ChartTooltips>
      </main>
    </div>
  );
}
