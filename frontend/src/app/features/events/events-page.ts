import { DatePipe } from '@angular/common';
import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { GATEWAY_URL } from '../../core/gateway';
import { ReceivedEvent, ReceivedEventPage } from './received-event.model';

@Component({
  selector: 'app-events-page',
  imports: [DatePipe, FormsModule],
  templateUrl: './events-page.html',
  styleUrl: './events-page.scss',
})
export class EventsPage implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);

  protected result: ReceivedEventPage = { items: [], page: 0, size: 10, totalItems: 0 };
  protected serviceCode = '';
  protected status = '';
  protected eventId = '';
  protected selectedIndex = 0;
  protected detailMode: 'readable' | 'json' = 'readable';
  protected loading = false;
  protected error = '';

  ngOnInit(): void { this.load(); }

  protected get selected(): ReceivedEvent | undefined { return this.result.items[this.selectedIndex]; }
  protected get hasNext(): boolean { return (this.result.page + 1) * this.result.size < this.result.totalItems; }

  protected get formattedRaw(): string {
    if (!this.selected) return '';
    try { return JSON.stringify(JSON.parse(this.selected.rawMessage), null, 2); }
    catch { return this.selected.rawMessage; }
  }

  protected load(page = 0): void {
    const id = this.eventId.trim();
    if (id && !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(id)) {
      this.error = 'Saisissez un identifiant d’événement complet (UUID).';
      return;
    }
    let params = new HttpParams().set('page', page).set('size', 10);
    if (this.serviceCode) params = params.set('serviceCode', this.serviceCode);
    if (this.status) params = params.set('status', this.status);
    if (id) params = params.set('eventId', id);
    this.loading = true;
    this.error = '';
    this.http.get<ReceivedEventPage>(`${GATEWAY_URL}/api/events`, { params })
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (result) => { this.result = result; this.selectedIndex = 0; this.loading = false; this.changeDetector.markForCheck(); },
        error: (response: HttpErrorResponse) => {
          this.loading = false;
          this.result = { items: [], page: 0, size: 10, totalItems: 0 };
          this.selectedIndex = 0;
          this.error = response.status === 404
            ? 'La consultation des événements n’est pas disponible dans quality-service.'
            : 'Impossible de charger les événements depuis la Gateway.';
          this.changeDetector.markForCheck();
        },
      });
  }
}
