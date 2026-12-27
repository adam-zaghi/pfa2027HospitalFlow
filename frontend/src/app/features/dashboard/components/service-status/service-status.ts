import { Component, Input } from '@angular/core';
import { CheckCircle } from '@primeicons/angular/check-circle';
import { ServiceState, SERVICE_LABELS } from '../../models/dashboard.models';

@Component({
  selector: 'app-service-status',
  imports: [CheckCircle],
  templateUrl: './service-status.html',
  styleUrl: './service-status.scss',
})
export class ServiceStatusComponent {
  @Input({ required: true }) services: ServiceState[] = [];
  protected readonly labels = SERVICE_LABELS;
}
