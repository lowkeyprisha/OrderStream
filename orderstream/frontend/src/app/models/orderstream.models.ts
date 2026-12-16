export type OrderStatus = 'RESERVED' | 'CONFIRMED' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED' | 'OUT_OF_STOCK';

export interface Order {
  id: string;
  idempotencyKey: string;
  customerId: string;
  sku: string;
  quantity: number;
  unitPrice: number;
  totalAmount: number;
  status: OrderStatus;
  createdAt: string;
  updatedAt: string;
  idempotentReplay: boolean;
}

export interface InventorySummary {
  sku: string;
  productName: string;
  availableQty: number;
  reservedQty: number;
  bucketCount: number;
}

export interface Product {
  id?: string;
  sku: string;
  name: string;
  category: string;
  description: string;
  price: number;
  tags: string[];
  attributes: Record<string, unknown>;
}

export interface PlatformMetrics {
  totalOrders: number;
  pendingOutboxEvents: number;
  negativeStockRows: number;
  ordersPerSecond: number;
}
