"use client";

import { useActionState } from "react";
import { SubmitButton } from "@/components/SubmitButton";
import { FieldError } from "@/components/store/AuthForms";
import { placeOrder } from "@/lib/actions/store";

const METHODS = [
  { value: "CASH_ON_DELIVERY", label: "Cash on delivery" },
  { value: "MOBILE_MONEY", label: "Mobile money" },
  { value: "CARD", label: "Card" },
];

type Props = {
  defaults: { shipFullName: string; shipPhone: string; shipAddress: string; shipCity: string };
  offerCode: string | null;
  totalLabel: string;
};

export function CheckoutForm({ defaults, offerCode, totalLabel }: Props) {
  const [state, action] = useActionState(placeOrder, undefined);
  const fields = state?.fields ?? {};
  const value = (name: keyof Props["defaults"]) => (state?.values?.[name] as string | undefined) ?? defaults[name];
  const method = (state?.values?.paymentMethod as string | undefined) ?? "CASH_ON_DELIVERY";

  return (
    <form className="panel" action={action}>
      <h2>Delivery details</h2>
      <br />
      {state?.error && Object.keys(fields).length === 0 && (
        <div className="flash error" role="alert">
          {state.error}
        </div>
      )}
      <div className="form-grid">
        <div className="field full">
          <label htmlFor="shipFullName">Recipient&apos;s name</label>
          <input id="shipFullName" name="shipFullName" type="text" autoComplete="name" defaultValue={value("shipFullName")} />
          <FieldError message={fields.shipFullName} />
        </div>
        <div className="field full">
          <label htmlFor="shipAddress">Delivery address</label>
          <input id="shipAddress" name="shipAddress" type="text" autoComplete="street-address" defaultValue={value("shipAddress")} />
          <FieldError message={fields.shipAddress} />
        </div>
        <div className="field">
          <label htmlFor="shipCity">City</label>
          <input id="shipCity" name="shipCity" type="text" autoComplete="address-level2" defaultValue={value("shipCity")} />
          <FieldError message={fields.shipCity} />
        </div>
        <div className="field">
          <label htmlFor="shipPhone">Phone</label>
          <input id="shipPhone" name="shipPhone" type="tel" autoComplete="tel" defaultValue={value("shipPhone")} />
          <FieldError message={fields.shipPhone} />
        </div>
      </div>
      <fieldset className="field">
        <legend className="field-label">Payment method</legend>
        {METHODS.map((m) => (
          <label className="check" key={m.value}>
            <input type="radio" name="paymentMethod" value={m.value} defaultChecked={m.value === method} /> <span>{m.label}</span>
          </label>
        ))}
        <FieldError message={fields.paymentMethod} />
      </fieldset>
      <p className="notice">This is a simulated checkout. No payment is taken and no card details are collected.</p>
      <input type="hidden" name="offerCode" value={offerCode ?? ""} />
      <SubmitButton className="btn block" busyText="Placing your order…">
        Place order, {totalLabel}
      </SubmitButton>
    </form>
  );
}
