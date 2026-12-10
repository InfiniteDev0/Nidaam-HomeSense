"use client";

import { useActionState, useState } from "react";
import { SubmitButton } from "@/components/SubmitButton";
import { FieldError } from "@/components/store/AuthForms";
import { saveProduct } from "@/lib/actions/admin";
import { artUrl } from "@/lib/art";
import type { ProductForm, TypeOption } from "@/lib/types";

export function ProductEditor({ id, form, types }: { id?: string; form: ProductForm; types: TypeOption[] }) {
  const [state, action] = useActionState(saveProduct, undefined);
  const fields = state?.fields ?? {};
  const value = (name: keyof ProductForm) => (state?.values?.[name] as string | undefined) ?? String(form[name] ?? "");
  const [typeCode, setTypeCode] = useState(value("typeCode"));
  const [main, setMain] = useState(value("artMain") || "#C8A06E");
  const [accent, setAccent] = useState(value("artAccent") || "#8F6B42");
  const active = state?.values ? state.values.active === "true" : form.active;

  return (
    <form className="product-form" action={action}>
      {id && <input type="hidden" name="id" value={id} />}
      <section className="panel">
        {state?.error && Object.keys(fields).length === 0 && (
          <div className="flash error" role="alert">
            {state.error}
          </div>
        )}
        <div className="form-grid">
          <div className="field full">
            <label htmlFor="name">Product name</label>
            <input id="name" name="name" type="text" defaultValue={value("name")} />
            <FieldError message={fields.name} />
          </div>
          <div className="field full">
            <label htmlFor="typeCode">Category and type</label>
            <select id="typeCode" name="typeCode" value={typeCode} onChange={(e) => setTypeCode(e.target.value)}>
              <option value="">Choose one</option>
              {types.map((t) => (
                <option key={t.code} value={t.code}>
                  {t.label}
                </option>
              ))}
            </select>
            <FieldError message={fields.typeCode} />
          </div>
          <div className="field">
            <label htmlFor="price">Price ($)</label>
            <input id="price" name="price" type="number" step="0.01" min="0.01" defaultValue={value("price")} />
            <FieldError message={fields.price} />
          </div>
          <div className="field">
            <label htmlFor="stock">Stock quantity</label>
            <input id="stock" name="stock" type="number" min={0} defaultValue={value("stock")} />
            <FieldError message={fields.stock} />
          </div>
          <div className="field">
            <label htmlFor="lowStockThreshold">Low-stock level</label>
            <input id="lowStockThreshold" name="lowStockThreshold" type="number" min={0} defaultValue={value("lowStockThreshold")} />
            <FieldError message={fields.lowStockThreshold} />
          </div>
          <div className="field">
            <label htmlFor="style">Style</label>
            <input id="style" name="style" type="text" placeholder="Modern" defaultValue={value("style")} />
          </div>
          <div className="field">
            <label htmlFor="material">Material</label>
            <input id="material" name="material" type="text" placeholder="Solid oak" defaultValue={value("material")} />
          </div>
          <div className="field">
            <label htmlFor="colorName">Finish name</label>
            <input id="colorName" name="colorName" type="text" placeholder="Natural Oak" defaultValue={value("colorName")} />
          </div>
          <div className="field full">
            <label htmlFor="description">Description</label>
            <textarea id="description" name="description" defaultValue={value("description")} />
          </div>
          <div className="field full">
            <label htmlFor="tags">Tags, separated by commas</label>
            <input id="tags" name="tags" type="text" placeholder="solid-wood, small-spaces" defaultValue={value("tags")} />
          </div>
          <div className="field full">
            <label htmlFor="specs">Specifications, one &quot;Name: value&quot; per line</label>
            <textarea id="specs" name="specs" rows={6} placeholder="Width: 180 cm" defaultValue={value("specs")} />
          </div>
        </div>
        <label className="check">
          <input type="checkbox" name="active" defaultChecked={active} /> Visible in the store
        </label>
      </section>

      <aside className="panel">
        <h2>Illustration</h2>
        <img className="art-preview" alt="Preview of the product illustration" width={400} height={300} src={artUrl(typeCode, main, accent)} />
        <div className="form-grid">
          <div className="field">
            <label htmlFor="artMain">Main colour</label>
            <input id="artMain" name="artMain" className="color-input" type="color" value={main} onChange={(e) => setMain(e.target.value)} />
          </div>
          <div className="field">
            <label htmlFor="artAccent">Accent colour</label>
            <input id="artAccent" name="artAccent" className="color-input" type="color" value={accent} onChange={(e) => setAccent(e.target.value)} />
          </div>
        </div>
        <SubmitButton className="btn block" busyText="Saving…">
          {id ? "Save changes" : "Add to catalogue"}
        </SubmitButton>
        {!id && <p className="small muted">New products appear in the store right away. They join personalised recommendations after the next model retrain.</p>}
      </aside>
    </form>
  );
}
