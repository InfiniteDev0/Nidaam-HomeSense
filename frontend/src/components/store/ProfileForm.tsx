"use client";

import { useActionState } from "react";
import { SubmitButton } from "@/components/SubmitButton";
import { FieldError } from "@/components/store/AuthForms";
import { saveProfile } from "@/lib/actions/store";
import type { Account, Category } from "@/lib/types";

export function ProfileForm({ account, categories }: { account: Account; categories: Category[] }) {
  const [state, action] = useActionState(saveProfile, undefined);
  const fields = state?.fields ?? {};
  const value = (name: keyof Account) => (state?.values?.[name] as string | undefined) ?? (account[name] as string | null) ?? "";
  const chosen = (state?.values?.preferredCategories as string[] | undefined) ?? account.preferredCategories;

  return (
    <form className="panel" action={action}>
      <h2>About you</h2>
      <br />
      {state?.error && Object.keys(fields).length === 0 && (
        <div className="flash error" role="alert">
          {state.error}
        </div>
      )}
      <div className="form-grid">
        <div className="field full">
          <label htmlFor="fullName">Full name</label>
          <input id="fullName" name="fullName" type="text" autoComplete="name" defaultValue={value("fullName")} />
          <FieldError message={fields.fullName} />
        </div>
        <div className="field">
          <label htmlFor="gender">Gender</label>
          <select id="gender" name="gender" defaultValue={value("gender")}>
            <option value="">Prefer not to say</option>
            <option value="Female">Female</option>
            <option value="Male">Male</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="dateOfBirth">Date of birth</label>
          <input id="dateOfBirth" name="dateOfBirth" type="date" autoComplete="bday" defaultValue={value("dateOfBirth")} />
          <FieldError message={fields.dateOfBirth} />
        </div>
        <div className="field">
          <label htmlFor="maritalStatus">Marital status</label>
          <select id="maritalStatus" name="maritalStatus" defaultValue={value("maritalStatus")}>
            <option value="">Prefer not to say</option>
            <option value="Single">Single</option>
            <option value="Married">Married</option>
            <option value="Divorced">Divorced</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="phone">Phone</label>
          <input id="phone" name="phone" type="tel" autoComplete="tel" defaultValue={value("phone")} />
          <FieldError message={fields.phone} />
        </div>
        <div className="field full">
          <label htmlFor="addressLine">Delivery address</label>
          <input id="addressLine" name="addressLine" type="text" autoComplete="street-address" defaultValue={value("addressLine")} />
        </div>
        <div className="field">
          <label htmlFor="city">City</label>
          <input id="city" name="city" type="text" autoComplete="address-level2" defaultValue={value("city")} />
        </div>
      </div>
      <fieldset className="field">
        <legend className="field-label">Rooms you are shopping for</legend>
        <div className="check-grid">
          {categories.map((c) => (
            <label className="check" key={c.id}>
              <input type="checkbox" name="preferredCategories" value={c.id} defaultChecked={chosen.includes(c.id)} />
              <span>{c.name}</span>
            </label>
          ))}
        </div>
      </fieldset>
      <SubmitButton busyText="Saving…">Save changes</SubmitButton>
    </form>
  );
}
