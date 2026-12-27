import { ChangeDetectorRef, Component, DestroyRef, OnDestroy, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { DatePipe, DecimalPipe } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Client } from '@stomp/stompjs';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { EMPTY, Subject, catchError, forkJoin, of, startWith, switchMap } from 'rxjs';
import { GATEWAY_URL } from '../../core/gateway';
import { SelectModule } from 'primeng/select';
import { TopbarComponent } from '../../layout/topbar/topbar';
import { KpiCardComponent } from './components/kpi-card/kpi-card';
import { OccupancyChartComponent } from './components/occupancy-chart/occupancy-chart';
import { RecentEventsComponent } from './components/recent-events/recent-events';
import { ServiceStatusComponent } from './components/service-status/service-status';
import { DashboardResponse, Forecast, HistoryEntry, OccupancySeries, ServiceCode, ServiceState, SERVICE_LABELS } from './models/dashboard.models';
import { DashboardDataService } from './services/dashboard-data.service';

@Component({
  selector: 'app-dashboard-page',
  imports: [DatePipe, DecimalPipe, FormsModule, SelectModule, TopbarComponent, KpiCardComponent, OccupancyChartComponent, ServiceStatusComponent, RecentEventsComponent],
  templateUrl: './dashboard-page.html',
  styleUrl: './dashboard-page.scss',
})
export class DashboardPage implements OnInit, OnDestroy {
  private readonly data = inject(DashboardDataService);
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);
  private readonly refreshRequests = new Subject<void>();
  private client?: Client;

  protected dashboard: DashboardResponse | null = null;
  protected events: HistoryEntry[] = [];
  protected series: OccupancySeries = { labels: ['Actuel'], services: { MED: [0], SUR: [0], PED: [0] } };
  protected connectionStatus: 'connecting' | 'connected' | 'disconnected' = 'connecting';
  protected loadError = '';
  protected forecasts: Partial<Record<ServiceCode, Forecast | null>> = {};
  protected readonly serviceLabels = SERVICE_LABELS;
  protected readonly todayLabel = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long' }).format(new Date());
  protected readonly serviceOptions = [
    { label: 'Tous les services', value: 'ALL' },
    ...(['MED', 'SUR', 'PED'] as ServiceCode[]).map((code) => ({ label: SERVICE_LABELS[code], value: code })),
  ];
  protected selectedService: ServiceCode | 'ALL' = 'ALL';

  ngOnInit(): void {
    this.refreshRequests.pipe(
      startWith(undefined),
      switchMap(() => this.data.load().pipe(
        catchError(() => {
          this.loadError = 'Impossible de charger les données depuis la Gateway.';
          this.changeDetector.markForCheck();
          return EMPTY;
        }),
      )),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((snapshot) => {
      this.dashboard = snapshot.dashboard;
      this.events = snapshot.events;
      this.series = snapshot.series;
      this.loadForecasts();
      this.loadError = '';
      this.changeDetector.markForCheck();
    });

    this.client = new Client({
      brokerURL: 'ws://localhost:8080/ws',
      reconnectDelay: 5000,
      onConnect: () => {
        this.connectionStatus = 'connected';
        this.client?.subscribe('/topic/activity', () => this.refresh());
        this.refresh();
        this.changeDetector.markForCheck();
      },
      onWebSocketClose: () => {
        this.connectionStatus = 'disconnected';
        this.changeDetector.markForCheck();
      },
    });
    this.client.activate();
  }

  ngOnDestroy(): void {
    void this.client?.deactivate();
  }

  protected refresh(): void {
    this.refreshRequests.next();
  }

  private loadForecasts(): void {
    forkJoin((['MED', 'SUR', 'PED'] as ServiceCode[]).map((code) =>
      this.http.get<Forecast>(`${GATEWAY_URL}/api/services/${code}/forecasts/latest`).pipe(
        catchError((error: HttpErrorResponse) => {
          if (error.status !== 404) this.loadError = 'Impossible de charger les prévisions.';
          return of(null);
        }),
      ),
    )).pipe(takeUntilDestroyed(this.destroyRef)).subscribe((values) => {
      this.forecasts = { MED: values[0], SUR: values[1], PED: values[2] };
      this.changeDetector.markForCheck();
    });
  }

  protected get visibleServices(): ServiceState[] {
    return this.selectedService === 'ALL'
      ? (this.dashboard?.services ?? [])
      : (this.dashboard?.services ?? []).filter((service) => service.serviceCode === this.selectedService);
  }

  protected get visibleEvents() {
    return this.selectedService === 'ALL'
      ? this.events.slice(0, 5)
      : this.events.filter((event) => event.serviceCode === this.selectedService).slice(0, 5);
  }

  protected get occupiedBeds(): number | string {
    if (!this.dashboard) return '—';
    return this.visibleServices.reduce((total, service) => total + (service.occupiedBeds ?? 0), 0);
  }

  protected get openedBeds(): number {
    return this.visibleServices.reduce((total, service) => total + (service.openedBeds ?? 0), 0);
  }

  protected get availableBeds(): number | string {
    return this.dashboard ? this.openedBeds - Number(this.occupiedBeds) : '—';
  }

  protected get occupancyRate(): string {
    if (!this.dashboard || this.openedBeds === 0) return '—';
    return `${Math.round(Number(this.occupiedBeds) * 100 / this.openedBeds)} %`;
  }
}
