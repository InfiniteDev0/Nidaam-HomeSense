import Link from "next/link";
import { notFound } from "next/navigation";
import { AdminHead } from "@/components/admin/Bits";
import { OrderDetail } from "@/components/OrderDetail";
import { SubmitButton } from "@/components/SubmitButton";
import { changeOrderStatus } from "@/lib/actions/admin";
import { ApiError, api } from "@/lib/api";
import type { AdminOrder } from "@/lib/types";

type Props = { params: Promise<{ number: string }> };

export async function generateMetadata({ params }: Props) {
  return { title: `Order ${(await params).number}` };
}

export default async function AdminOrderPage({ params }: Props) {
  const { number } = await params;
  let data: AdminOrder;
  try {
    data = await api<AdminOrder>(`/admin/orders/${encodeURIComponent(number)}`);
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) notFound();
    throw error;
  }
  const { order } = data;

  return (
    <>
      <AdminHead
        title={`Order ${order.orderNumber}`}
        note={
          <>
            For <Link href={`/admin/customers/${data.customerId}`}>{data.customerName}</Link> ({data.customerEmail})
          </>
        }
      >
        <Link href="/admin/orders">Back to orders</Link>
      </AdminHead>
      <OrderDetail order={order} productLinks={false}>
        {order.status === "CONFIRMED" && (
          <div className="order-actions">
            <form action={changeOrderStatus}>
              <input type="hidden" name="orderNumber" value={order.orderNumber} />
              <input type="hidden" name="status" value="DELIVERED" />
              <SubmitButton className="btn small" busyText="Saving…">
                Mark delivered
              </SubmitButton>
            </form>
            <form action={changeOrderStatus}>
              <input type="hidden" name="orderNumber" value={order.orderNumber} />
              <input type="hidden" name="status" value="CANCELLED" />
              <SubmitButton className="btn small danger" busyText="Cancelling…">
                Cancel order
              </SubmitButton>
            </form>
          </div>
        )}
        {order.status === "CONFIRMED" && <p className="small muted">Cancelling returns the stock, refunds or voids the payment and gives back any offer code used.</p>}
      </OrderDetail>
    </>
  );
}
