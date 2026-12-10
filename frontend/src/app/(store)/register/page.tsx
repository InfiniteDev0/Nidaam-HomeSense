import { redirect } from "next/navigation";
import { RegisterForm } from "@/components/store/AuthForms";
import { optional } from "@/lib/api";
import { currentUser } from "@/lib/session";
import type { Category } from "@/lib/types";

export const metadata = { title: "Create an account" };

export default async function RegisterPage({ searchParams }: { searchParams: Promise<{ next?: string }> }) {
  if (await currentUser()) redirect("/");
  const [{ next }, categories] = await Promise.all([searchParams, optional<Category[]>("/catalog/categories", { anonymous: true })]);
  return (
    <div className="wrap">
      <div className="auth-card wide">
        <h1>Create an account</h1>
        <p>Tell us a little about you and we will tailor what you see.</p>
        <RegisterForm categories={categories ?? []} next={next} />
      </div>
    </div>
  );
}
