import Link from "next/link";
import { AdminHead } from "@/components/admin/Bits";
import { ProductEditor } from "@/components/admin/ProductEditor";
import { api } from "@/lib/api";
import type { TypeOption } from "@/lib/types";

export const metadata = { title: "Add product" };

const BLANK = {
  name: "",
  typeCode: "",
  style: "",
  material: "",
  colorName: "",
  artMain: "#C8A06E",
  artAccent: "#8F6B42",
  description: "",
  tags: "",
  price: null,
  stock: null,
  lowStockThreshold: 5,
  specs: "",
  active: true,
};

export default async function NewProductPage() {
  const types = await api<TypeOption[]>("/admin/products/types");
  return (
    <>
      <AdminHead title="Add product">
        <Link href="/admin/products">Back to inventory</Link>
      </AdminHead>
      <ProductEditor form={BLANK} types={types} />
    </>
  );
}
