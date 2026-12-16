import { CommonModule } from '@angular/common';
import { Component, OnInit, inject } from '@angular/core';
import { Store } from '@ngrx/store';
import { map } from 'rxjs';
import { WebSocketService } from './services/websocket.service';
import { OrderStreamActions } from './store/orderstream.actions';
import { orderStreamFeature, selectAllOrders } from './store/orderstream.reducer';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="shell">
      <header class="topbar">
        <div>
          <h1>OrderStream</h1>
          <p class="subtitle">Inventory-Safe Order Management · PostgreSQL SKIP LOCKED · Kafka Outbox · MongoDB</p>
        </div>
        <div class="badge" [class.live]="wsConnected$ | async">
          {{ (wsConnected$ | async) ? '● WebSocket Live' : '○ Reconnecting...' }}
        </div>
      </header>

      <section class="kpis" *ngIf="metrics$ | async as m">
        <div class="card"><span class="label">Total Orders</span><strong>{{ m.totalOrders }}</strong></div>
        <div class="card"><span class="label">Pending Outbox</span><strong>{{ m.pendingOutboxEvents }}</strong></div>
        <div class="card ok"><span class="label">Negative Stock Rows</span><strong>{{ m.negativeStockRows }}</strong></div>
      </section>

      <section class="grid">
        <div class="panel">
          <h2>Striped Inventory & Flash-Sale Simulator</h2>
          <div class="inv-row" *ngFor="let item of inventoryList$ | async">
            <div>
              <strong>{{ item.productName }}</strong>
              <div class="muted">{{ item.sku }} · {{ item.bucketCount }} PostgreSQL Buckets</div>
            </div>
            <div class="inv-stats">
              <span class="pill green">Avail: {{ item.availableQty }}</span>
              <span class="pill amber">Reserved: {{ item.reservedQty }}</span>
              <button (click)="runFlashSale(item.sku)">Fire 25 Concurrent</button>
            </div>
          </div>
          <div class="flash-result" *ngIf="flashResult$ | async as fr">
            Last Burst: <strong>{{ fr.succeeded }}</strong> reserved, <strong>{{ fr.conflicts }}</strong> safely rejected (409 Conflict)
          </div>
        </div>

        <div class="panel">
          <h2>Live Order Stream (NgRx Entity + STOMP)</h2>
          <table>
            <thead>
              <tr><th>Order ID</th><th>SKU</th><th>Qty</th><th>Total</th><th>Status</th></tr>
            </thead>
            <tbody>
              <tr *ngFor="let o of orders$ | async">
                <td class="mono">{{ o.id | slice:0:8 }}...</td>
                <td>{{ o.sku }}</td>
                <td>{{ o.quantity }}</td>
                <td>\${{ o.totalAmount }}</td>
                <td><span class="status" [attr.data-status]="o.status">{{ o.status }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  `,
  styles: [`
    .shell { max-width: 1280px; margin: 0 auto; padding: 24px; }
    .topbar { display: flex; justify-content: space-between; align-items: center; margin-bottom: 24px; }
    h1 { margin: 0; font-size: 26px; }
    .subtitle { margin: 4px 0 0; color: var(--muted); font-size: 13px; }
    .badge { padding: 6px 12px; border-radius: 999px; background: #1e293b; color: var(--amber); font-size: 12px; font-weight: 600; }
    .badge.live { color: var(--green); }
    .kpis { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 24px; }
    .card { background: var(--surface); border: 1px solid var(--border); border-radius: 12px; padding: 16px; }
    .card .label { display: block; color: var(--muted); font-size: 12px; margin-bottom: 6px; }
    .card strong { font-size: 28px; }
    .card.ok strong { color: var(--green); }
    .grid { display: grid; grid-template-columns: 1fr 1.3fr; gap: 20px; }
    .panel { background: var(--surface); border: 1px solid var(--border); border-radius: 12px; padding: 20px; }
    h2 { margin: 0 0 16px; font-size: 16px; }
    .inv-row { display: flex; justify-content: space-between; align-items: center; padding: 12px 0; border-bottom: 1px solid var(--border); gap: 12px; }
    .muted { color: var(--muted); font-size: 12px; }
    .inv-stats { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
    .pill { padding: 4px 8px; border-radius: 6px; font-size: 12px; font-weight: 600; }
    .pill.green { background: rgba(34,197,94,.15); color: var(--green); }
    .pill.amber { background: rgba(245,158,11,.15); color: var(--amber); }
    button { background: var(--accent); color: #06121f; border: none; border-radius: 6px; padding: 6px 10px; font-weight: 600; cursor: pointer; }
    .flash-result { margin-top: 12px; font-size: 13px; color: var(--accent); }
    table { width: 100%; border-collapse: collapse; font-size: 13px; }
    th, td { text-align: left; padding: 10px 8px; border-bottom: 1px solid var(--border); }
    th { color: var(--muted); font-weight: 600; }
    .mono { font-family: ui-monospace, monospace; }
    .status { padding: 3px 8px; border-radius: 6px; font-size: 11px; font-weight: 700; background: #1e293b; }
    .status[data-status="CONFIRMED"] { background: rgba(34,197,94,.15); color: var(--green); }
    .status[data-status="RESERVED"] { background: rgba(56,189,248,.15); color: var(--accent); }
  `]
})
export class AppComponent implements OnInit {
  private store = inject(Store);
  private ws = inject(WebSocketService);

  wsConnected$ = this.store.select(orderStreamFeature.selectWsConnected);
  metrics$ = this.store.select(orderStreamFeature.selectMetrics);
  orders$ = this.store.select(selectAllOrders);
  inventoryList$ = this.store.select(orderStreamFeature.selectInventory).pipe(map((rec) => Object.values(rec)));
  flashResult$ = this.store.select(orderStreamFeature.selectLastFlashSaleResult);

  ngOnInit(): void {
    this.store.dispatch(OrderStreamActions.loadInitialData());
    this.ws.connect();
  }

  runFlashSale(sku: string): void {
    this.store.dispatch(OrderStreamActions.triggerFlashSale({ sku, count: 25 }));
  }
}
