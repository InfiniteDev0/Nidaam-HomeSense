import type { Metadata } from "next";
import "@/styles/store.css";
import "@/styles/admin.css";

export const metadata: Metadata = {
  title: { default: "Nidaam HomeSense", template: "%s | Nidaam HomeSense" },
  description: "Considered furniture for every room, delivered to your door.",
  icons: { icon: "/favicon.svg" },
};

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body>{children}</body>
    </html>
  );
}
