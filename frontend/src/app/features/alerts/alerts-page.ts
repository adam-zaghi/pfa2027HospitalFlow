import { HttpClient } from '@angular/common/http';
import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { GATEWAY_URL } from '../../core/gateway';
import { DashboardResponse, ServiceState, SERVICE_LABELS } from '../dashboard/models/dashboard.models';

@Component({
  selector: 'app-alerts-page',
  imports: [RouterLink],
  templateUrl: './alerts-page.html',
})
export class AlertsPage implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);

  protected readonly labels = SERVICE_LABELS;
  protected services: ServiceState[] = [];
  protected error = '';

  ngOnInit(): void { this.load(); }

  protected load(): void {
    this.error = '';
    this.http.get<DashboardResponse>(`${GATEWAY_URL}/api/dashboard`)
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (dashboard) => {
          const order = ['MED', 'SUR', 'PED'];
          this.services = dashboard.services.sort((a, b) => order.indexOf(a.serviceCode) - order.indexOf(b.serviceCode));
          this.changeDetector.markForCheck();
        },
        error: () => { this.services = []; this.error = 'Impossible de consulter l’état des services.'; this.changeDetector.markForCheck(); },
      });
  }
}
