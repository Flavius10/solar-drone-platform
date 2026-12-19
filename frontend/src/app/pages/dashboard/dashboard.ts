import { Component, OnInit, OnDestroy, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Subscription } from 'rxjs';
import { DashboardStats, InspectionReport } from '../../models/inspection.model';
import { InspectionService } from '../../services/inspection.service';
import { ReportService } from '../../services/report.service';
import { PanelService } from '../../services/panel.service';
import { FarmContextService } from '../../services/farm-context.service';
import { LiveEventsService } from '../../services/live-events.service';
import { CostPipe } from '../../pipes/cost.pipe';
import { TranslatePipe } from '../../pipes/translate.pipe';
import { HealthCard } from '../../components/health-card/health-card';
import { MobileHome } from '../../components/mobile-home/mobile-home';

interface HealthBucket {
  key: string;
  label: string;
  count: number;
  pct: number;
  colorClass: string;
}

interface DayBucket {
  label: string;
  count: number;
}

interface CostBucket {
  defectType: string;
  label: string;
  cost: number;
  pct: number;
}

@Component({
  selector: 'app-dashboard',
  imports: [CommonModule, CostPipe, TranslatePipe, HealthCard, MobileHome],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.scss',
})
export class Dashboard implements OnInit, OnDestroy {
  stats: DashboardStats | null = null;
  loadError = '';
  showMobileDetails = false;
  healthBuckets: HealthBucket[] = [];
  recentInspections: InspectionReport[] = [];
  weeklyBuckets: DayBucket[] = [];
  maxWeeklyCount = 1;
  costBuckets: CostBucket[] = [];
  trendDays: string[] = [];
  trendTotal: number[] = [];
  trendDefects: number[] = [];
  trendOk: number[] = [];
  trendCost: number[] = [];
  readonly chartW = 720;
  readonly chartH = 220;
  readonly padL = 32;
  readonly padR = 12;
  readonly padT = 14;
  readonly padB = 26;

  private currentFarmId: number | null = null;
  private farmSub?: Subscription;
  private liveSub?: Subscription;

    constructor(
      private inspectionService: InspectionService,
      private ngZone: NgZone,
      private cdr: ChangeDetectorRef,
      private reportService: ReportService,
      private panelService: PanelService,
      private farmContext: FarmContextService,
      private liveEvents: LiveEventsService
    ) {}

    ngOnInit(): void {
    this.farmSub = this.farmContext.selectedFarmId$.subscribe(farmId => {
      this.currentFarmId = farmId;
      this.loadStats(farmId);
      this.loadHealthBreakdown(farmId);
      this.loadRecentAndWeekly(farmId);
    });

    
    
    this.liveSub = this.liveEvents.events$.subscribe(event => {
      if (event.type === 'INSPECTION_STATUS' || event.type === 'INSPECTION_COMPLETE' || event.type === 'INSPECTION_FAILED') {
        this.loadStats(this.currentFarmId);
        this.loadHealthBreakdown(this.currentFarmId);
        this.loadRecentAndWeekly(this.currentFarmId);
      }
    });
  }

  ngOnDestroy(): void {
    this.farmSub?.unsubscribe();
    this.liveSub?.unsubscribe();
  }

  loadStats(farmId: number | null): void {
    this.loadError = '';
    this.inspectionService.getDashboardStats(farmId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.stats = data;
          this.cdr.detectChanges();
        });
      },
      error: (err) => {
        this.ngZone.run(() => {
          console.error('Failed to load stats', err);
          this.loadError = err.status === 403
            ? "You don't have access to this farm."
            : 'Failed to load dashboard stats.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  
  
  
  loadHealthBreakdown(farmId: number | null): void {
    this.panelService.getGrid(farmId).subscribe({
      next: (panels) => {
        this.ngZone.run(() => {
          const total = panels.length || 1;
          const counts: Record<string, number> = { OK: 0, DEFECT: 0, PROCESSING: 0, NO_DATA: 0 };
          for (const p of panels) {
            const key = counts.hasOwnProperty(p.latestStatus) ? p.latestStatus : 'NO_DATA';
            counts[key]++;
          }
          this.healthBuckets = [
            { key: 'OK', label: 'Healthy (OK)', count: counts['OK'], pct: (counts['OK'] / total) * 100, colorClass: 'bucket-ok' },
            { key: 'DEFECT', label: 'Defect Detected', count: counts['DEFECT'], pct: (counts['DEFECT'] / total) * 100, colorClass: 'bucket-defect' },
            { key: 'PROCESSING', label: 'In Progress', count: counts['PROCESSING'], pct: (counts['PROCESSING'] / total) * 100, colorClass: 'bucket-processing' },
            { key: 'NO_DATA', label: 'No Data', count: counts['NO_DATA'], pct: (counts['NO_DATA'] / total) * 100, colorClass: 'bucket-nodata' },
          ];
          this.cdr.detectChanges();
        });
      },
      error: () => {}
    });
  }

  
  
  
  loadRecentAndWeekly(farmId: number | null): void {
    this.inspectionService.getReportsHistory(farmId).subscribe({
      next: (list) => {
        this.ngZone.run(() => {
          const sorted = [...list].sort((a, b) => {
            const dateDiff = new Date(b.inspectionDate).getTime() - new Date(a.inspectionDate).getTime();
            return dateDiff !== 0 ? dateDiff : (b.id || 0) - (a.id || 0);
          });
          this.recentInspections = sorted.slice(0, 6);

          const buckets: DayBucket[] = [];
          for (let i = 6; i >= 0; i--) {
            const d = new Date();
            d.setDate(d.getDate() - i);
            const key = d.toISOString().slice(0, 10);
            const label = d.toLocaleDateString(undefined, { weekday: 'short' });
            const count = list.filter(r => r.inspectionDate === key).length;
            buckets.push({ label, count });
          }
          this.weeklyBuckets = buckets;
          this.maxWeeklyCount = Math.max(1, ...buckets.map(b => b.count));
          this.costBuckets = this.buildCostBreakdown(list);
          this.buildTrend(list);
          this.cdr.detectChanges();
        });
      },
      error: () => {}
    });
  }

  
  
  
  
  
  
  private buildCostBreakdown(list: InspectionReport[]): CostBucket[] {
    const totals = new Map<string, number>();
    for (const r of list) {
      if (!r.defectType || r.defectType === 'NONE') continue;
      const cost = r.estimatedRepairCost || 0;
      totals.set(r.defectType, (totals.get(r.defectType) || 0) + cost);
    }

    const entries = Array.from(totals.entries()).sort((a, b) => b[1] - a[1]);
    const max = Math.max(1, ...entries.map(([, cost]) => cost));

    return entries.map(([defectType, cost]) => ({
      defectType,
      label: this.prettifyDefectType(defectType),
      cost,
      pct: (cost / max) * 100
    }));
  }

  private buildTrend(list: InspectionReport[]): void {
    const days: string[] = [];
    for (let i = 29; i >= 0; i--) {
      const d = new Date();
      d.setDate(d.getDate() - i);
      days.push(d.toISOString().slice(0, 10));
    }
    const total = new Array(30).fill(0);
    const defects = new Array(30).fill(0);
    const ok = new Array(30).fill(0);
    const cost = new Array(30).fill(0);
    for (const r of list) {
      const idx = days.indexOf(r.inspectionDate);
      if (idx < 0) continue;
      total[idx]++;
      if (r.status === 'DEFECT') {
        defects[idx]++;
        cost[idx] += r.estimatedRepairCost || 0;
      } else if (r.status === 'OK') {
        ok[idx]++;
      }
    }
    this.trendDays = days;
    this.trendTotal = total;
    this.trendDefects = defects;
    this.trendOk = ok;
    this.trendCost = cost;
  }

  get trendMax(): number {
    const peak = Math.max(1, ...this.trendTotal, ...this.trendDefects);
    return peak <= 4 ? 4 : Math.ceil(peak / 2) * 2;
  }

  get yTicks(): number[] {
    const max = this.trendMax;
    return [0, max / 4, max / 2, (max * 3) / 4, max];
  }

  xAt(i: number, n: number): number {
    const inner = this.chartW - this.padL - this.padR;
    return this.padL + (i * inner) / Math.max(1, n - 1);
  }

  yAt(v: number): number {
    const inner = this.chartH - this.padT - this.padB;
    return this.chartH - this.padB - (v / this.trendMax) * inner;
  }

  smoothPath(series: number[]): string {
    const n = series.length;
    if (n === 0) return '';
    const pts = series.map((v, i) => ({ x: this.xAt(i, n), y: this.yAt(v) }));
    const dx: number[] = [];
    const m: number[] = [];
    for (let i = 0; i < n - 1; i++) {
      dx.push(pts[i + 1].x - pts[i].x);
      m.push((pts[i + 1].y - pts[i].y) / dx[i]);
    }
    const tan: number[] = new Array(n).fill(0);
    for (let i = 1; i < n - 1; i++) {
      tan[i] = m[i - 1] * m[i] <= 0 ? 0 : (m[i - 1] + m[i]) / 2;
    }
    tan[0] = n > 1 ? m[0] : 0;
    tan[n - 1] = n > 1 ? m[n - 2] : 0;
    for (let i = 0; i < n - 1; i++) {
      if (m[i] === 0) {
        tan[i] = 0;
        tan[i + 1] = 0;
        continue;
      }
      const a = tan[i] / m[i];
      const b = tan[i + 1] / m[i];
      const s = a * a + b * b;
      if (s > 9) {
        const k = 3 / Math.sqrt(s);
        tan[i] = k * a * m[i];
        tan[i + 1] = k * b * m[i];
      }
    }
    let d = `M${pts[0].x.toFixed(1)} ${pts[0].y.toFixed(1)}`;
    for (let i = 0; i < n - 1; i++) {
      const c1x = pts[i].x + dx[i] / 3;
      const c1y = pts[i].y + (tan[i] * dx[i]) / 3;
      const c2x = pts[i + 1].x - dx[i] / 3;
      const c2y = pts[i + 1].y - (tan[i + 1] * dx[i]) / 3;
      d += ` C${c1x.toFixed(1)} ${c1y.toFixed(1)} ${c2x.toFixed(1)} ${c2y.toFixed(1)} ${pts[i + 1].x.toFixed(1)} ${pts[i + 1].y.toFixed(1)}`;
    }
    return d;
  }

  smoothArea(series: number[]): string {
    const line = this.smoothPath(series);
    if (!line) return '';
    const n = series.length;
    const base = this.chartH - this.padB;
    return `${line} L${this.xAt(n - 1, n).toFixed(1)} ${base} L${this.xAt(0, n).toFixed(1)} ${base} Z`;
  }

  get hasTrendData(): boolean {
    return this.trendTotal.some(v => v > 0);
  }

  linePath(series: number[], w: number, h: number, max: number, pad = 2): string {
    if (series.length === 0) return '';
    const step = w / Math.max(1, series.length - 1);
    return series
      .map((v, i) => {
        const x = i * step;
        const y = h - pad - (v / max) * (h - pad * 2);
        return (i === 0 ? 'M' : 'L') + x.toFixed(1) + ' ' + y.toFixed(1);
      })
      .join(' ');
  }

  areaPath(series: number[], w: number, h: number, max: number): string {
    const line = this.linePath(series, w, h, max);
    return line ? line + ` L${w} ${h} L0 ${h} Z` : '';
  }

  sparkMax(series: number[]): number {
    return Math.max(1, ...series);
  }

  private prettifyDefectType(defectType: string): string {
    return defectType
      .toLowerCase()
      .split('_')
      .map(word => word.charAt(0).toUpperCase() + word.slice(1))
      .join(' ');
  }

  downloadPdf(): void {
    this.reportService.exportPdf(this.currentFarmId).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = 'farm-health-report.pdf';
        a.click();
        window.URL.revokeObjectURL(url);
      },
      error: (err) => console.error('Failed to export PDF', err)
    });
  }

}
