import Link from "next/link";
import { notFound } from "next/navigation";
import { AdminHead } from "@/components/admin/Bits";
import { PhotoPanel } from "@/components/admin/PhotoPanel";
import { ProductEditor } from "@/components/admin/ProductEditor";
import { ApiError, api } from "@/lib/api";
import type { Product, ProductForm, TypeOption } from "@/lib/types";

export const metadata = { title: "Edit product" };

export default async function EditProductPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  let editable: { product: Product; form: ProductForm };
  try {
    editable = await api(`/admin/products/${encodeURIComponent(id)}`);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) notFound();
    throw error;
  }
  const types = await api<TypeOption[]>("/admin/products/types");

  return (
    <>
      <AdminHead title={editable.product.name} note={editable.product.id}>
        <Link href="/admin/products">Back to inventory</Link>
      </AdminHead>
      <PhotoPanel id={editable.product.id} photos={editable.product.photos ?? []} />
      <ProductEditor id={editable.product.id} form={editable.form} types={types} />
    </>
  );
}
