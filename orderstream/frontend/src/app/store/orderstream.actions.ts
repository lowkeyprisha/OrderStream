import { createActionGroup, emptyProps, props } from '@ngrx/store';
import { InventorySummary, Order, PlatformMetrics, Product } from '../models/orderstream.models';

export const OrderStreamActions = createActionGroup({
  source: 'OrderStream',
  events: {
    'Load Initial Data': emptyProps(),
    'Orders Loaded': props<{ orders: Order[] }>(),
    'Inventory Loaded': props<{ inventory: InventorySummary[] }>(),
    'Products Loaded': props<{ products: Product[] }>(),
    'Metrics Loaded': props<{ metrics: PlatformMetrics }>(),
    'Live Order Received': props<{ order: Order }>(),
    'Live Inventory Received': props<{ summary: InventorySummary }>(),
    'WebSocket Status Changed': props<{ connected: boolean }>(),
    'Trigger Flash Sale': props<{ sku: string; count: number }>(),
    'Flash Sale Completed': props<{ succeeded: number; conflicts: number }>()
  }
});
