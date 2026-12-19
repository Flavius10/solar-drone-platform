import { ChangeDetectorRef, Component, NgZone, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { FarmService } from '../../services/farm.service';
import { FarmContextService } from '../../services/farm-context.service';
import { Forecast, ForecastMonth } from '../../models/insights.model';
import { TranslatePipe } from '../../pipes/translate.pipe';
import { CostPipe } from '../../pipes/cost.pipe';

const W = 640;
const H = 260;
const PAD_L = 40;
const PAD_B = 28;
const PAD_T = 14;

export interface Bar { x: number; y: number; w: number; h: number; label: string; value: number; projected: boolean; }

/** Where the farm is heading: monthly defect rate with a projection, and the panels getting worse. */
@Component({
  selector: 'app-forecast',
  standalone: true,
  imports: [CommonModule, RouterLink, TranslatePipe, CostPipe],
  templateUrl: './forecast.html',
  styleUrl: './forecast.scss'
})
export class ForecastPage implements OnInit, OnDestroy {
  readonly viewW = W;
  readonly viewH = H;
  readonly padL = PAD_L;

  forecast: Forecast | null = null;
  bars: Bar[] = [];
  ticks: { y: number; label: string }[] = [];
  linePath = '';
  loading = false;
  error = '';
  private sub?: Subscription;

  constructor(private farmService: FarmService, private farmContext: FarmContextService,
              private ngZone: NgZone, private cdr: ChangeDetectorRef) {}

  ngOnInit(): void {
    this.sub = this.farmContext.selectedFarmId$.subscribe(id => this.load(id));
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
  }

  private load(farmId: number | null): void {
    this.forecast = null;
    this.error = '';
    if (farmId === null) return;
    this.loading = true;
    this.farmService.getForecast(farmId).subscribe({
      next: f => this.ngZone.run(() => {
        this.forecast = f;
        this.buildChart(f);
        this.loading = false;
        this.cdr.detectChanges();
      }),
      error: () => this.ngZone.run(() => {
        this.loading = false;
        this.error = 'forecast.error';
        this.cdr.detectChanges();
      })
    });
  }

  get delta(): number {
    return this.forecast ? this.forecast.projectedMonthlyLoss - this.forecast.currentMonthlyLoss : 0;
  }

  get deltaPercent(): number | null {
    const f = this.forecast;
    if (!f || f.currentMonthlyLoss <= 0) return null;
    return Math.round((this.delta / f.currentMonthlyLoss) * 100);
  }

  monthLabel(m: string): string {
    return m.length >= 7 ? `${m.slice(5, 7)}/${m.slice(2, 4)}` : m;
  }

  severityPercent(v: number): number {
    return Math.round(v * 100);
  }

  private buildChart(f: Forecast): void {
    const all: { m: ForecastMonth; projected: boolean }[] = [
      ...f.history.map(m => ({ m, projected: false })),
      ...f.projection.map(m => ({ m, projected: true })),
    ];
    if (all.length === 0) { this.bars = []; this.ticks = []; this.linePath = ''; return; }

    const max = Math.max(0.1, ...all.map(a => a.m.defectRate));
    const top = Math.ceil(max * 10) / 10;                       // y axis tops out at a round 10%
    const innerW = W - PAD_L - 8;
    const innerH = H - PAD_T - PAD_B;
    const slot = innerW / all.length;
    const bw = Math.min(46, slot * 0.62);

    this.bars = all.map((a, i) => {
      const h = (a.m.defectRate / top) * innerH;
      return {
        x: PAD_L + i * slot + (slot - bw) / 2,
        y: PAD_T + innerH - h,
        w: bw, h,
        label: this.monthLabel(a.m.month),
        value: Math.round(a.m.defectRate * 1000) / 10,
        projected: a.projected,
      };
    });
    this.ticks = [0, 0.25, 0.5, 0.75, 1].map(t => ({
      y: PAD_T + innerH - t * innerH,
      label: `${Math.round(top * t * 100)}%`,
    }));
    const pts = this.bars.map(b => `${(b.x + b.w / 2).toFixed(1)} ${b.y.toFixed(1)}`);
    this.linePath = pts.length > 1 ? 'M' + pts.join(' L') : '';
  }
}
