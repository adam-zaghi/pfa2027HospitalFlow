import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, forkJoin, map, of, switchMap } from 'rxjs';
import { GATEWAY_URL } from '../../../core/gateway';
import { DashboardResponse, HistoryEntry, OccupancySeries, ServiceCode } from '../models/dashboard.models';

const SERVICE_CODES: ServiceCode[] = ['MED', 'SUR', 'PED'];

interface HistoryPage {
  items: HistoryEntry[];
  page: number;
  size: number;
  totalItems: number;
}

export interface DashboardSnapshot {
  dashboard: DashboardResponse;
  events: HistoryEntry[];
  series: OccupancySeries;
}

@Injectable({ providedIn: 'root' })
export class DashboardDataService {
  private readonly http = inject(HttpClient);

  load(): Observable<DashboardSnapshot> {
    const now = new Date();
    const start = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    const end = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1);
    const params = new HttpParams().set('from', start.toISOString()).set('to', end.toISOString());

    return this.http.get<DashboardResponse>(`${GATEWAY_URL}/api/dashboard`, { params }).pipe(
      switchMap((dashboard) => {
        dashboard.services.sort((a, b) => SERVICE_CODES.indexOf(a.serviceCode) - SERVICE_CODES.indexOf(b.serviceCode));
        const codes = SERVICE_CODES.filter((code) =>
          dashboard.services.some((service) => service.serviceCode === code),
        );
        const histories = codes.map((code) =>
          this.http.get<HistoryPage>(`${GATEWAY_URL}/api/history/services/${code}`, {
            params: new HttpParams().set('size', '20'),
          }),
        );

        return (histories.length ? forkJoin(histories) : of([])).pipe(
          map((pages) => {
            const events = pages.flatMap((page) => page.items).filter((event) => {
              const state = dashboard.services.find((service) => service.serviceCode === event.serviceCode);
              return state && event.stateVersion <= state.stateVersion &&
                (event.eventType === 'ADMISSION' || event.eventType === 'DISCHARGE');
            });
            events.sort((a, b) => b.appliedAt.localeCompare(a.appliedAt));
            const todayEvents = events.filter((event) =>
              event.appliedAt >= dashboard.from && event.appliedAt < dashboard.to,
            );
            return { dashboard, events, series: this.buildSeries(dashboard, todayEvents) };
          }),
        );
      }),
    );
  }

  private buildSeries(dashboard: DashboardResponse, events: HistoryEntry[]): OccupancySeries {
    const recent = events.slice(0, 8);
    const occupied: Record<ServiceCode, number> = { MED: 0, SUR: 0, PED: 0 };
    for (const service of dashboard.services) {
      occupied[service.serviceCode] = service.occupiedBeds ?? 0;
    }

    for (const event of recent) {
      occupied[event.serviceCode] += event.eventType === 'ADMISSION' ? -1 : 1;
    }

    const series: OccupancySeries = {
      labels: [recent.length ? 'Avant' : 'Actuel'],
      services: { MED: [occupied.MED], SUR: [occupied.SUR], PED: [occupied.PED] },
    };
    for (const event of [...recent].reverse()) {
      occupied[event.serviceCode] += event.eventType === 'ADMISSION' ? 1 : -1;
      series.labels.push(new Intl.DateTimeFormat('fr-FR', {
        hour: '2-digit', minute: '2-digit', second: '2-digit',
      }).format(new Date(event.appliedAt)));
      for (const code of SERVICE_CODES) {
        series.services[code].push(occupied[code]);
      }
    }
    return series;
  }
}
