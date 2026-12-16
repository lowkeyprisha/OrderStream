import { Injectable, inject } from '@angular/core';
import { Actions, createEffect, ofType } from '@ngrx/effects';
import { catchError, forkJoin, map, mergeMap, of } from 'rxjs';
import { OrderStreamApiService } from '../services/orderstream-api.service';
import { OrderStreamActions } from './orderstream.actions';

@Injectable()
export class OrderStreamEffects {
  private actions$ = inject(Actions);
  private api = inject(OrderStreamApiService);

  loadInitial$ = createEffect(() =>
    this.actions$.pipe(
      ofType(OrderStreamActions.loadInitialData),
      mergeMap(() =>
        forkJoin({
          orders: this.api.getOrders(),
          inventory: this.api.getInventory(),
          products: this.api.getProducts(),
          metrics: this.api.getMetrics()
        }).pipe(
          mergeMap(({ orders, inventory, products, metrics }) => [
            OrderStreamActions.ordersLoaded({ orders }),
            OrderStreamActions.inventoryLoaded({ inventory }),
            OrderStreamActions.productsLoaded({ products }),
            OrderStreamActions.metricsLoaded({ metrics })
          ])
        )
      )
    )
  );

  flashSale$ = createEffect(() =>
    this.actions$.pipe(
      ofType(OrderStreamActions.triggerFlashSale),
      mergeMap(({ sku, count }) => {
        const calls = Array.from({ length: count }, (_, idx) =>
          this.api.placeOrder(sku, 1, `flash-user-${idx}`, `flash-${Date.now()}-${idx}`).pipe(
            map(() => true),
            catchError(() => of(false))
          )
        );
        return forkJoin(calls).pipe(
          map((results) => {
            const succeeded = results.filter(Boolean).length;
            return OrderStreamActions.flashSaleCompleted({ succeeded, conflicts: count - succeeded });
          })
        );
      })
    )
  );
}
