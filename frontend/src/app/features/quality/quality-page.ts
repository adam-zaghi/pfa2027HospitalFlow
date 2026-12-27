import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { GATEWAY_URL } from '../../core/gateway';
import { ReceivedEvent, ReceivedEventPage } from '../events/received-event.model';

@Component({
  selector: 'app-quality-page',
  imports: [DatePipe, FormsModule],
  templateUrl: './quality-page.html',
})
export class QualityPage implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);

  protected serviceCode = '';
  protected accepted = 0;
  protected rejected = 0;
  protected rejectedEvents: ReceivedEvent[] = [];
  protected loaded = false;
  protected error = '';

  ngOnInit(): void { this.load(); }

  protected get total(): number { return this.accepted + this.rejected; }
  protected get rejectionRate(): string {
    return this.total ? `${(this.rejected * 100 / this.total).toFixed(1)} %` : '0 %';
  }

  protected load(): void {
    const base = this.serviceCode ? new HttpParams().set('serviceCode', this.serviceCode) : new HttpParams();
    const accepted = this.http.get<ReceivedEventPage>(`${GATEWAY_URL}/api/events`, {
      params: base.set('status', 'ACCEPTED').set('size', 1),
    });
    const rejected = this.http.get<ReceivedEventPage>(`${GATEWAY_URL}/api/events`, {
      params: base.set('status', 'REJECTED').set('size', 20),
    });
    this.error = '';
    forkJoin({ accepted, rejected }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (result) => {
        this.accepted = result.accepted.totalItems;
        this.rejected = result.rejected.totalItems;
        this.rejectedEvents = result.rejected.items;
        this.loaded = true;
        this.changeDetector.markForCheck();
      },
      error: (response: HttpErrorResponse) => {
        this.loaded = false;
        this.rejectedEvents = [];
        this.error = response.status === 404
          ? 'La consultation de la qualité n’est pas disponible dans quality-service.'
          : 'Impossible de charger les résultats du contrôle qualité.';
        this.changeDetector.markForCheck();
      },
    });
  }
}
