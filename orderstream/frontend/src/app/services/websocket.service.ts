import { Injectable } from '@angular/core';
import { Store } from '@ngrx/store';
import { Client } from '@stomp/stompjs';
import { OrderStreamActions } from '../store/orderstream.actions';

@Injectable({ providedIn: 'root' })
export class WebSocketService {
  private client: Client;

  constructor(private store: Store) {
    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const brokerURL = `${protocol}://${window.location.host}/ws-native`;

    this.client = new Client({
      brokerURL,
      reconnectDelay: 2000,
      onConnect: () => {
        this.store.dispatch(OrderStreamActions.webSocketStatusChanged({ connected: true }));
        this.client.subscribe('/topic/orders', (msg) => {
          this.store.dispatch(OrderStreamActions.liveOrderReceived({ order: JSON.parse(msg.body) }));
        });
        this.client.subscribe('/topic/inventory', (msg) => {
          this.store.dispatch(OrderStreamActions.liveInventoryReceived({ summary: JSON.parse(msg.body) }));
        });
      },
      onWebSocketClose: () => {
        this.store.dispatch(OrderStreamActions.webSocketStatusChanged({ connected: false }));
      }
    });
  }

  connect(): void {
    this.client.activate();
  }
}
