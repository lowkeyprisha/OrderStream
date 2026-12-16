import { createEntityAdapter, EntityState } from '@ngrx/entity';
import { createFeature, createReducer, on } from '@ngrx/store';
import { InventorySummary, Order, PlatformMetrics, Product } from '../models/orderstream.models';
import { OrderStreamActions } from './orderstream.actions';

export const ordersAdapter = createEntityAdapter<Order>({
  selectId: (order) => order.id,
  sortComparer: (a, b) => b.createdAt.localeCompare(a.createdAt)
});

export interface OrderStreamState {
  orders: EntityState<Order>;
  inventory: Record<string, InventorySummary>;
  products: Product[];
  metrics: PlatformMetrics;
  wsConnected: boolean;
  lastFlashSaleResult: { succeeded: number; conflicts: number } | null;
}

const initialState: OrderStreamState = {
  orders: ordersAdapter.getInitialState(),
  inventory: {},
  products: [],
  metrics: { totalOrders: 0, pendingOutboxEvents: 0, negativeStockRows: 0, ordersPerSecond: 0 },
  wsConnected: false,
  lastFlashSaleResult: null
};

export const orderStreamFeature = createFeature({
  name: 'orderStream',
  reducer: createReducer(
    initialState,
    on(OrderStreamActions.ordersLoaded, (state, { orders }) => ({
      ...state,
      orders: ordersAdapter.setAll(orders, state.orders)
    })),
    on(OrderStreamActions.liveOrderReceived, (state, { order }) => ({
      ...state,
      orders: ordersAdapter.upsertOne(order, state.orders),
      metrics: { ...state.metrics, totalOrders: Math.max(state.metrics.totalOrders, state.orders.ids.length) }
    })),
    on(OrderStreamActions.inventoryLoaded, (state, { inventory }) => ({
      ...state,
      inventory: inventory.reduce((acc, item) => ({ ...acc, [item.sku]: item }), {} as Record<string, InventorySummary>)
    })),
    on(OrderStreamActions.liveInventoryReceived, (state, { summary }) => ({
      ...state,
      inventory: { ...state.inventory, [summary.sku]: summary }
    })),
    on(OrderStreamActions.productsLoaded, (state, { products }) => ({ ...state, products })),
    on(OrderStreamActions.metricsLoaded, (state, { metrics }) => ({ ...state, metrics })),
    on(OrderStreamActions.webSocketStatusChanged, (state, { connected }) => ({ ...state, wsConnected: connected })),
    on(OrderStreamActions.flashSaleCompleted, (state, result) => ({ ...state, lastFlashSaleResult: result }))
  )
});

export const { selectAll: selectAllOrders } = ordersAdapter.getSelectors(orderStreamFeature.selectOrders);
