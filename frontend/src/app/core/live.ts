import { Injectable, signal } from '@angular/core';
import { Client } from '@stomp/stompjs';
import { Subject } from 'rxjs';
import { Alert } from './models';

export type LiveStatus = 'off' | 'connecting' | 'live' | 'reconnecting';

@Injectable({ providedIn: 'root' })
export class Live {
  private readonly state = signal<LiveStatus>('off');
  readonly status = this.state.asReadonly();

  /** Emits when lists may be out of date; `ticketId` is null after a reconnect. */
  readonly changes = new Subject<{ ticketId: number | null }>();
  readonly alerts = new Subject<Alert>();

  private client: Client | null = null;

  connect(token: string): void {
    this.disconnect();
    let connectedBefore = false;
    const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
    const client = new Client({
      brokerURL: `${scheme}://${location.host}/ws`,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 3000,
      heartbeatIncoming: 10_000,
      heartbeatOutgoing: 10_000,
    });
    client.onConnect = () => {
      this.state.set('live');
      client.subscribe('/topic/tickets', (m) => this.changes.next(JSON.parse(m.body)));
      client.subscribe('/topic/alerts', (m) => {
        const alert: Alert = JSON.parse(m.body);
        this.alerts.next(alert);
        this.changes.next({ ticketId: alert.ticketId });
      });
      // Anything sent while we were away is gone, so reload.
      if (connectedBefore) this.changes.next({ ticketId: null });
      connectedBefore = true;
    };
    client.onWebSocketClose = () => {
      if (this.client === client) this.state.set('reconnecting');
    };
    this.client = client;
    this.state.set('connecting');
    client.activate();
  }

  disconnect(): void {
    const client = this.client;
    this.client = null;
    void client?.deactivate();
    this.state.set('off');
  }
}
