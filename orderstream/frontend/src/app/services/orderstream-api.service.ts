import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { InventorySummary, Order, PlatformMetrics, Product } from '../models/orderstream.models';

@Injectable({ providedIn: 'root' })
export class OrderStreamApiService {
  constructor(private http: HttpClient) {}

  getOrders(): Observable<Order[]> {
    return this.http.get<Order[]>('/api/v1/orders');
  }

  getInventory(): Observable<InventorySummary[]> {
    return this.http.get<InventorySummary[]>('/api/v1/catalogue/inventory');
  }

  getProducts(): Observable<Product[]> {
    return this.http.get<Product[]>('/api/v1/catalogue/products');
  }

  getMetrics(): Observable<PlatformMetrics> {
    return this.http.get<PlatformMetrics>('/api/v1/orders/metrics');
  }

  placeOrder(sku: string, quantity: number, customerId: string, idempotencyKey: string): Observable<Order> {
    const headers = new HttpHeaders({ 'Idempotency-Key': idempotencyKey });
    return this.http.post<Order>('/api/v1/orders', { customerId, sku, quantity }, { headers });
  }
}
