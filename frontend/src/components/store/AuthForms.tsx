"use client";

import { useActionState } from "react";
import Link from "next/link";
import { SubmitButton } from "@/components/SubmitButton";
import { register, signIn } from "@/lib/actions/auth";
import type { Category } from "@/lib/types";

export function FieldError({ message }: { message?: string }) {
  return message ? <span className="field-error">{message}</span> : null;
}

export function SignInForm({ next }: { next?: string }) {
  const [state, action] = useActionState(signIn, undefined);
  return (
    <form action={action}>
      <input type="hidden" name="next" value={next ?? "/"} />
      {state?.error && (
        <div className="flash error" role="alert">
          {state.error}
        </div>
      )}
      <div className="field">
        <label htmlFor="email">Email</label>
        <input id="email" name="email" type="email" required autoComplete="username" autoFocus defaultValue={state?.values?.email as string} />
      </div>
      <div className="field">
        <label htmlFor="password">Password</label>
        <input id="password" name="password" type="password" required autoComplete="current-password" />
      </div>
      <SubmitButton className="btn block" busyText="Signing in…">
        Sign in
      </SubmitButton>
      <p className="auth-alt">
        New here? <Link href={next ? `/register?next=${encodeURIComponent(next)}` : "/register"}>Create an account</Link>
      </p>
    </form>
  );
}

export function RegisterForm({ categories, next }: { categories: Category[]; next?: string }) {
  const [state, action] = useActionState(register, undefined);
  const fields = state?.fields ?? {};
  const value = (name: string) => (state?.values?.[name] as string | undefined) ?? "";
  const chosen = (state?.values?.preferredCategories as string[] | undefined) ?? [];

  return (
    <form action={action}>
      <input type="hidden" name="next" value={next ?? "/"} />
      {state?.error && Object.keys(fields).length === 0 && (
        <div className="flash error" role="alert">
          {state.error}
        </div>
      )}
      <div className="form-grid">
        <div className="field full">
          <label htmlFor="fullName">Full name</label>
          <input id="fullName" name="fullName" type="text" autoComplete="name" defaultValue={value("fullName")} required />
          <FieldError message={fields.fullName} />
        </div>
        <div className="field full">
          <label htmlFor="email">Email</label>
          <input id="email" name="email" type="email" autoComplete="username" defaultValue={value("email")} required />
          <FieldError message={fields.email} />
        </div>
        <div className="field">
          <label htmlFor="password">Password</label>
          <input id="password" name="password" type="password" autoComplete="new-password" minLength={8} required />
          {fields.password ? <FieldError message={fields.password} /> : <span className="small muted">At least 8 characters, with a letter and a number.</span>}
        </div>
        <div className="field">
          <label htmlFor="confirmPassword">Repeat password</label>
          <input id="confirmPassword" name="confirmPassword" type="password" autoComplete="new-password" required />
          <FieldError message={fields.confirmPassword} />
        </div>
        <div className="field">
          <label htmlFor="gender">Gender (optional)</label>
          <select id="gender" name="gender" defaultValue={value("gender")}>
            <option value="">Prefer not to say</option>
            <option value="Female">Female</option>
            <option value="Male">Male</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="dateOfBirth">Date of birth (optional)</label>
          <input id="dateOfBirth" name="dateOfBirth" type="date" autoComplete="bday" defaultValue={value("dateOfBirth")} />
          <FieldError message={fields.dateOfBirth} />
        </div>
        <div className="field">
          <label htmlFor="maritalStatus">Marital status (optional)</label>
          <select id="maritalStatus" name="maritalStatus" defaultValue={value("maritalStatus")}>
            <option value="">Prefer not to say</option>
            <option value="Single">Single</option>
            <option value="Married">Married</option>
            <option value="Divorced">Divorced</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="city">City (optional)</label>
          <input id="city" name="city" type="text" autoComplete="address-level2" defaultValue={value("city")} />
        </div>
      </div>
      <fieldset className="field">
        <legend className="field-label">Which rooms are you shopping for?</legend>
        <div className="check-grid">
          {categories.map((c) => (
            <label className="check" key={c.id}>
              <input type="checkbox" name="preferredCategories" value={c.id} defaultChecked={chosen.includes(c.id)} />
              <span>{c.name}</span>
            </label>
          ))}
        </div>
      </fieldset>
      <SubmitButton className="btn block" busyText="Creating your account…">
        Create account
      </SubmitButton>
      <p className="auth-alt">
        Already a member? <Link href="/login">Sign in</Link>
      </p>
    </form>
  );
}
