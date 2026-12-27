import { Component, Input } from '@angular/core';
import { ArrowUpRight } from '@primeicons/angular/arrow-up-right';
import { Building } from '@primeicons/angular/building';
import { ChartPie } from '@primeicons/angular/chart-pie';
import { Users } from '@primeicons/angular/users';

@Component({
  selector: 'app-kpi-card',
  imports: [ArrowUpRight, Building, ChartPie, Users],
  templateUrl: './kpi-card.html',
  styleUrl: './kpi-card.scss',
})
export class KpiCardComponent {
  @Input({ required: true }) label = '';
  @Input({ required: true }) value: number | string = 0;
  @Input({ required: true }) detail = '';
  @Input({ required: true }) icon: 'occupied' | 'available' | 'rate' | 'admissions' = 'occupied';
  @Input() tone: 'teal' | 'blue' | 'violet' | 'green' = 'teal';
}
