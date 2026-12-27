import { AfterViewInit, Component, ElementRef, Input, OnChanges, OnDestroy, ViewChild } from '@angular/core';
import { Chart, CategoryScale, Filler, Legend, LineController, LineElement, LinearScale, PointElement, Tooltip } from 'chart.js';
import { OccupancySeries, SERVICE_LABELS, ServiceCode } from '../../models/dashboard.models';

Chart.register(CategoryScale, Filler, Legend, LineController, LineElement, LinearScale, PointElement, Tooltip);

@Component({
  selector: 'app-occupancy-chart',
  templateUrl: './occupancy-chart.html',
  styleUrl: './occupancy-chart.scss',
})
export class OccupancyChartComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input({ required: true }) series!: OccupancySeries;
  @Input() selectedService: ServiceCode | 'ALL' = 'ALL';
  @ViewChild('chartCanvas') private canvas?: ElementRef<HTMLCanvasElement>;

  protected readonly codes: ServiceCode[] = ['MED', 'SUR', 'PED'];
  protected readonly labels = SERVICE_LABELS;
  private chart?: Chart<'line'>;

  ngAfterViewInit(): void { this.renderChart(); }
  ngOnChanges(): void { if (this.chart) this.renderChart(); }
  ngOnDestroy(): void { this.chart?.destroy(); }

  protected visible(code: ServiceCode): boolean {
    return this.selectedService === 'ALL' || this.selectedService === code;
  }

  private renderChart(): void {
    if (!this.canvas || !this.series) return;
    this.chart?.destroy();
    const palette: Record<ServiceCode, string> = { MED: '#00a98f', SUR: '#328ab5', PED: '#7775c3' };
    const codes = this.codes.filter((code) => this.visible(code));
    this.chart = new Chart(this.canvas.nativeElement, {
      type: 'line',
      data: {
        labels: this.series.labels,
        datasets: codes.map((code) => ({
          label: this.labels[code],
          data: this.series.services[code],
          borderColor: palette[code],
          backgroundColor: palette[code],
          borderWidth: 3,
          tension: 0.35,
          pointRadius: 3,
          pointHoverRadius: 6,
          fill: false,
        })),
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        interaction: { mode: 'index', intersect: false },
        plugins: { legend: { display: false }, tooltip: { backgroundColor: '#0a1535', padding: 12 } },
        scales: {
          x: { grid: { display: false }, ticks: { color: '#62718c', font: { size: 12 } }, border: { display: false } },
          y: { beginAtZero: true, suggestedMax: 35, grid: { color: '#eaf0f5' }, ticks: { stepSize: 10, color: '#62718c', font: { size: 12 } }, border: { display: false } },
        },
      },
    });
  }
}
