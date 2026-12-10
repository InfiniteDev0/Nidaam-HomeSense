import { redirect } from "next/navigation";
import { SignInForm } from "@/components/store/AuthForms";
import { currentUser } from "@/lib/session";

export const metadata = { title: "Sign in" };

export default async function LoginPage({ searchParams }: { searchParams: Promise<{ next?: string }> }) {
  const user = await currentUser();
  if (user) redirect(user.role === "ADMIN" ? "/admin" : "/");
  const { next } = await searchParams;
  return (
    <div className="wrap">
      <div className="auth-card">
        <h1>Sign in</h1>
        <p>Welcome back to Nidaam HomeSense.</p>
        <SignInForm next={next} />
      </div>
    </div>
  );
}
