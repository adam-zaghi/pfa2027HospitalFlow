import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectorRef, Component, DestroyRef, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { GATEWAY_URL } from '../../core/gateway';

interface HospitalService {
  code: string;
  name: string;
  physicalBeds: number;
  active: boolean;
  version: number;
}

interface DataSource {
  sourceCode: string;
  hospitalServiceCode: string;
  active: boolean;
  hospitalServiceVersion: number;
}

@Component({
  selector: 'app-administration-page',
  imports: [FormsModule],
  templateUrl: './administration-page.html',
  styleUrl: './administration-page.scss',
})
export class AdministrationPage implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly destroyRef = inject(DestroyRef);
  private readonly changeDetector = inject(ChangeDetectorRef);

  protected services: HospitalService[] = [];
  protected sources: DataSource[] = [];
  protected names: Record<string, string> = {};
  protected saving = '';
  protected error = '';
  protected message = '';

  ngOnInit(): void { this.load(); }

  protected load(): void {
    this.error = '';
    forkJoin({
      services: this.http.get<HospitalService[]>(`${GATEWAY_URL}/api/reference/services`),
      sources: this.http.get<DataSource[]>(`${GATEWAY_URL}/api/reference/sources`),
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: ({ services, sources }) => {
        this.services = services;
        this.sources = sources;
        this.names = Object.fromEntries(services.map((service) => [service.code, service.name]));
        this.changeDetector.markForCheck();
      },
      error: () => {
        this.services = [];
        this.sources = [];
        this.error = 'Impossible de charger le référentiel depuis la Gateway.';
        this.changeDetector.markForCheck();
      },
    });
  }

  protected saveName(service: HospitalService): void {
    const name = this.names[service.code]?.trim();
    if (!name) { this.error = 'Le nom du service ne peut pas être vide.'; return; }
    if (name === service.name) return;
    this.saving = service.code;
    this.error = '';
    this.message = '';
    this.http.put<HospitalService>(`${GATEWAY_URL}/api/reference/services/${service.code}`, {
      name, version: service.version,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => { this.saving = ''; this.message = `Nom du service ${service.code} enregistré.`; this.load(); },
      error: (response: HttpErrorResponse) => this.writeError(response),
    });
  }

  protected toggleSource(source: DataSource): void {
    this.saving = source.sourceCode;
    this.error = '';
    this.message = '';
    this.http.patch<DataSource>(`${GATEWAY_URL}/api/reference/sources/${source.sourceCode}`, {
      active: !source.active, version: source.hospitalServiceVersion,
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => { this.saving = ''; this.message = `Source ${source.sourceCode} mise à jour.`; this.load(); },
      error: (response: HttpErrorResponse) => this.writeError(response),
    });
  }

  private writeError(response: HttpErrorResponse): void {
    this.saving = '';
    this.error = response.status === 409
      ? 'Le référentiel a changé depuis son affichage. Actualisez la page puis réessayez.'
      : 'Modification impossible. Vérifiez que reference-service est disponible.';
    this.changeDetector.markForCheck();
  }
}
