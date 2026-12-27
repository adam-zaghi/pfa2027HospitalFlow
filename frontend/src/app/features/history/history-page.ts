import { DatePipe } from '@angular/common';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { GATEWAY_URL } from '../../core/gateway';
import { HistoryEntry, ServiceCode, SERVICE_LABELS } from '../dashboard/models/dashboard.models';

interface HistoryPageResponse {
  items: HistoryEntry[];
  page: number;
  size: number;
  totalItems: number;
}

@Component({
  selector: 'app-history-page',
  imports: [DatePipe, FormsModule],
  templateUrl: './history-page.html',
})
export class HistoryPage implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);

  protected readonly labels = SERVICE_LABELS;
  protected serviceCode: ServiceCode = 'MED';
  protected fromDate = '';
  protected toDate = '';
  protected result: HistoryPageResponse = { items: [], page: 0, size: 20, totalItems: 0 };
  protected loading = false;
  protected error = '';

  ngOnInit(): void { this.load(); }

  protected get hasNext(): boolean { return (this.result.page + 1) * this.result.size < this.result.totalItems; }

  protected label(type: string): string {
    return { ADMISSION: 'Admission', DISCHARGE: 'Sortie', INITIAL_STATE: 'Initialisation' }[type] ?? type;
  }

  protected load(page = 0): void {
    if (this.fromDate && this.toDate && this.fromDate > this.toDate) {
      this.error = 'La date de début doit précéder la date de fin.';
      return;
    }
    let params = new HttpParams().set('page', page).set('size', 20);
    if (this.fromDate) params = params.set('from', new Date(`${this.fromDate}T00:00:00`).toISOString());
    if (this.toDate) {
      const end = new Date(`${this.toDate}T00:00:00`);
      end.setDate(end.getDate() + 1);
      params = params.set('to', end.toISOString());
    }
    this.loading = true;
    this.error = '';
    this.http.get<HistoryPageResponse>(`${GATEWAY_URL}/api/history/services/${this.serviceCode}`, { params })
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (result) => { this.result = result; this.loading = false; this.changeDetector.markForCheck(); },
        error: (response: HttpErrorResponse) => {
          this.loading = false;
          this.result = { items: [], page: 0, size: 20, totalItems: 0 };
          this.error = response.status === 404 ? 'Ce service n’est pas encore initialisé.' : 'Impossible de charger l’historique.';
          this.changeDetector.markForCheck();
        },
      });
  }
}
