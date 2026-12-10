export type Role = "CUSTOMER" | "ADMIN";
export type RiskLevel = "HIGH" | "MEDIUM" | "LOW";
export type OrderStatus = "CONFIRMED" | "DELIVERED" | "CANCELLED";
export type PaymentStatus = "PENDING" | "PAID" | "REFUNDED" | "VOIDED";
export type PaymentMethod = "CASH_ON_DELIVERY" | "MOBILE_MONEY" | "CARD";
export type StockStatus = "IN" | "LOW" | "OUT";

export type Page<T> = { items: T[]; page: number; totalPages: number; totalItems: number };

export type Me = { id: number; email: string; fullName: string; firstName: string; role: Role };
export type Session = { token: string; expiresInSeconds: number; user: Me };

export type Category = { id: string; name: string; blurb: string; sortOrder: number; types: { code: string; name: string }[] };

export type Product = {
  id: string;
  name: string;
  category: string;
  categoryName: string;
  type: string;
  typeName: string;
  style: string;
  collection: string;
  material: string;
  colorName: string;
  artMain: string;
  artAccent: string;
  description: string;
  tags: string[];
  /** Photo file names, cover first; empty means the store draws the product. */
  photos: string[];
  price: number;
  stock: number;
  lowStockThreshold: number;
  specs: Record<string, string>;
  ratingAvg: number;
  ratingCount: number;
  soldCount: number;
  active: boolean;
  stockStatus: StockStatus;
  stockLabel: string;
  starClass: number;
  createdAt: string | null;
};

export type Offer = {
  id: number;
  code: string;
  discountPercent: number;
  message: string;
  status: "ACTIVE" | "REDEEMED" | "EXPIRED";
  read: boolean;
  createdAt: string;
  expiresAt: string;
  redeemedAt: string | null;
};

export type Home = { bestSellers: Product[]; offer: Offer | null };
export type RatingBar = { stars: number; count: number; percent: number };
export type ProductPage = { product: Product; ratingBars: RatingBar[]; reviewEligibility: "CAN_REVIEW" | "ALREADY_REVIEWED" | "NOT_PURCHASED" | null; saved: boolean };
export type Review = { id: string; authorName: string; rating: number; title: string; body: string; verifiedPurchase: boolean; createdAt: string };
export type Feed = { title: string; personalised: boolean; serviceAvailable: boolean; items: { product: Product; becauseOf: string | null }[] };
export type Counts = { cartItems: number; wishlistItems: number; unreadOffers: number };

export type CartLine = { product: Product; quantity: number; lineTotal: number; available: boolean; maxQuantity: number };
export type Cart = { lines: CartLine[]; subtotal: number; itemCount: number; allAvailable: boolean; empty: boolean };
export type CheckoutSummary = {
  cart: Cart;
  offers: Offer[];
  appliedOffer: Offer | null;
  subtotal: number;
  discount: number;
  shipping: number;
  total: number;
};

export type Payment = { method: PaymentMethod; methodLabel: string; status: PaymentStatus; amount: number; reference: string; updatedAt: string };
export type OrderLine = { productId: string; productName: string; category: string; unitPrice: number; quantity: number; lineTotal: number };
export type Order = {
  orderNumber: string;
  status: OrderStatus;
  placedAt: string;
  deliveredAt: string | null;
  cancelledAt: string | null;
  subtotal: number;
  discountAmount: number;
  shippingFee: number;
  total: number;
  promoCode: string | null;
  shipFullName: string;
  shipPhone: string;
  shipAddress: string;
  shipCity: string;
  items: OrderLine[];
  payment: Payment | null;
};
export type OrderSummary = { orderNumber: string; status: OrderStatus; placedAt: string; total: number };

export type Device = { deviceType: string; browser: string; os: string; firstSeenAt: string; lastSeenAt: string };
export type Account = {
  id: number;
  fullName: string;
  email: string;
  memberSince: string;
  tenureLabel: string;
  tenureDays: number;
  age: number | null;
  gender: string | null;
  dateOfBirth: string | null;
  maritalStatus: string | null;
  phone: string | null;
  addressLine: string | null;
  city: string | null;
  preferredCategories: string[];
  totalOrders: number;
  totalSpent: number;
  averageOrderValue: number;
  lastOrderAt: string | null;
  devices: Device[];
  offers: Offer[];
};

// Admin
export type LabelledValue = { label: string; value: number };
export type RiskSegment = { label: string; cssClass: string; count: number; percent: number };
export type DashboardStats = {
  totalSales: number;
  totalOrders: number;
  averageOrderValue: number;
  totalCustomers: number;
  activeUsers: number;
  activeRate: number;
  churnRate: number;
  churnedCustomers: number;
  eligibleCustomers: number;
  monthlySales: LabelledValue[];
  topCategories: LabelledValue[];
  riskSegments: RiskSegment[];
  atRiskCustomers: number;
  lastScoredAt: string | null;
};

export type Factor = { label: string; impact: number };
export type RiskRow = {
  userId: number;
  fullName: string;
  email: string;
  memberSince: string;
  probability: number;
  probabilityPercent: number;
  riskLevel: RiskLevel;
  daysInactive: number;
  factors: Factor[];
  hasActiveOffer: boolean;
};
export type ScoringRun = {
  id: number;
  modelVersion: string | null;
  triggeredBy: "MANUAL" | "SCHEDULED" | "STARTUP";
  status: "RUNNING" | "COMPLETED" | "FAILED";
  startedAt: string;
  finishedAt: string | null;
  customersScored: number;
  highCount: number;
  mediumCount: number;
  lowCount: number;
  offersCreated: number;
  errorMessage: string | null;
};
export type RetentionSettings = { enabled: boolean; highDiscount: number; mediumDiscount: number; validDays: number; cooldownDays: number };
export type CampaignRow = {
  id: number;
  name: string;
  targetRisk: string;
  discountPercent: number;
  triggerType: "MANUAL" | "AUTOMATED";
  recipients: number;
  redeemed: number;
  redemptionPercent: number;
  createdAt: string;
};
export type ChurnScreen = {
  rows: Page<RiskRow>;
  run: ScoringRun | null;
  recentRuns: ScoringRun[];
  scoringRunning: boolean;
  settings: RetentionSettings;
  campaigns: CampaignRow[];
};

export type TypeOption = { code: string; label: string; categoryId: string; categoryName: string; typeName: string };
export type ProductForm = {
  name: string;
  typeCode: string;
  style: string;
  material: string;
  colorName: string;
  artMain: string;
  artAccent: string;
  description: string;
  tags: string;
  price: number | null;
  stock: number | null;
  lowStockThreshold: number;
  specs: string;
  active: boolean;
};

export type AdminOrderRow = {
  orderNumber: string;
  status: OrderStatus;
  placedAt: string;
  total: number;
  items: number;
  customerId: number;
  customerName: string;
  customerEmail: string;
  paymentMethod: PaymentMethod;
  paymentStatus: PaymentStatus | null;
};
export type AdminOrders = { orders: Page<AdminOrderRow>; counts: { all: number; confirmed: number; delivered: number; cancelled: number } };
export type AdminOrder = { order: Order; customerId: number; customerName: string; customerEmail: string };

export type AdminCustomerRow = {
  id: number;
  fullName: string;
  email: string;
  memberSince: string;
  lastLoginAt: string | null;
  totalOrders: number;
  totalSpent: number;
  lastOrderAt: string | null;
  riskLevel: RiskLevel | null;
  riskPercent: number | null;
};
export type AdminCustomer = {
  account: Account;
  risk: { level: RiskLevel; percent: number; daysInactive: number; factors: Factor[]; scoredAt: string } | null;
  recentOrders: OrderSummary[];
  wishlistItems: number;
  cartItems: number;
};

export type ServiceStatus = {
  reachable: boolean;
  modelsLoaded: boolean;
  uptimeSeconds: number;
  latencyMillis: number;
  churnModel: string | null;
  recommender: string | null;
};
export type RetrainStatus = { state: "idle" | "running" | "succeeded" | "failed"; started_at: string | null; finished_at: string | null; error: string | null };
