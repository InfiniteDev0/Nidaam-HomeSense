import { notFound } from "next/navigation";
import { OrderDetail } from "@/components/OrderDetail";
import { ApiError, api } from "@/lib/api";
import { requireCustomer } from "@/lib/session";
import type { Order } from "@/lib/types";

type Props = { params: Promise<{ number: string }>; searchParams: Promise<{ placed?: string }> };

export async function generateMetadata({ params }: Props) {
  return { title: `Order ${(await params).number}` };
}

export default async function OrderPage({ params, searchParams }: Props) {
  const { number } = await params;
  await requireCustomer(`/orders/${number}`);
  const { placed } = await searchParams;

  let order: Order;
  try {
    order = await api<Order>(`/orders/${encodeURIComponent(number)}`);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) notFound();
    throw error;
  }

  return (
    <div className="wrap page">
      {placed && (
        <div className="flash success" role="status">
          Thank you. Your order is confirmed.
        </div>
      )}
      <h1>Order {order.orderNumber}</h1>
      <OrderDetail order={order} />
    </div>
  );
}
