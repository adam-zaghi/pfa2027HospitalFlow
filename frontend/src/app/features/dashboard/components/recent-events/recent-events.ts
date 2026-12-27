import { Component, Input } from '@angular/core';
import { DatePipe } from '@angular/common';
import { ArrowRight } from '@primeicons/angular/arrow-right';
import { List } from '@primeicons/angular/list';
import { HistoryEntry, SERVICE_LABELS } from '../../models/dashboard.models';

@Component({
  selector: 'app-recent-events',
  imports: [ArrowRight, DatePipe, List],
  templateUrl: './recent-events.html',
  styleUrl: './recent-events.scss',
})
export class RecentEventsComponent {
  @Input({ required: true }) events: HistoryEntry[] = [];
  protected readonly labels = SERVICE_LABELS;
}
