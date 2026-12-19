import { ChangeDetectorRef, Component, NgZone, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { Subscription } from 'rxjs';
import { FarmService } from '../../services/farm.service';
import { FarmContextService } from '../../services/farm-context.service';
import { FlightFocus, FlightParams, FlightPlan } from '../../models/insights.model';
import { TranslatePipe } from '../../pipes/translate.pipe';

const W = 640;
const H = 420;
const PAD = 28;

interface Projected { x: number; y: number; }

/** Survey flight planner: lawnmower path over the georeferenced farm, preview and export for the drone app. */
@Component({
  selector: 'app-flight-planner',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe],
  templateUrl: './flight-planner.html',
  styleUrl: './flight-planner.scss'
})
export class FlightPlanner implements OnInit, OnDestroy {
  readonly viewW = W;
  readonly viewH = H;

  params: FlightParams = { altitude: 30, sideOverlap: 0.7, frontOverlap: 0.8, fov: 70, speed: 5, focus: 'ALL' };
  plan: FlightPlan | null = null;
  loading = false;
  error = '';

  path = '';
  dots: { x: number; y: number; state: string; title: string }[] = [];
  lanesLabels: { x: number; y: number; n: number }[] = [];
  start: Projected | null = null;
  end: Projected | null = null;

  private farmId: number | null = null;
  private sub?: Subscription;

  constructor(private farmService: FarmService, private farmContext: FarmContextService,
              private route: ActivatedRoute, private ngZone: NgZone, private cdr: ChangeDetectorRef) {}

  ngOnInit(): void {
    const focus = this.route.snapshot.queryParamMap.get('focus');
    if (focus && ['ALL', 'DEFECTS', 'STALE', 'ATTENTION'].includes(focus.toUpperCase())) {
      this.params.focus = focus.toUpperCase() as FlightFocus;
    }
    this.sub = this.farmContext.selectedFarmId$.subscribe(id => {
      this.farmId = id;
      this.plan = null;
      this.error = '';
      if (id !== null) this.generate();
    });
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
  }

  get sidePercent(): number { return Math.round(this.params.sideOverlap * 100); }
  set sidePercent(v: number) { this.params.sideOverlap = Math.max(0, Math.min(95, v)) / 100; }
  get frontPercent(): number { return Math.round(this.params.frontOverlap * 100); }
  set frontPercent(v: number) { this.params.frontOverlap = Math.max(0, Math.min(95, v)) / 100; }

  generate(): void {
    if (this.farmId === null) return;
    this.loading = true;
    this.error = '';
    this.farmService.getFlightPlan(this.farmId, this.params).subscribe({
      next: plan => this.ngZone.run(() => {
        this.plan = plan;
        this.project(plan);
        this.loading = false;
        this.cdr.detectChanges();
      }),
      error: err => this.ngZone.run(() => {
        this.plan = null;
        this.loading = false;
        this.error = typeof err.error === 'string' ? err.error.replace(/^Error:\s*/, '') : 'Could not build the flight plan.';
        this.cdr.detectChanges();
      })
    });
  }

  download(format: 'kml' | 'geojson' | 'litchi'): void {
    if (this.farmId === null) return;
    this.farmService.downloadFlightPlan(this.farmId, this.params, format).subscribe({
      next: blob => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = 'axela-flight-plan.' + (format === 'litchi' ? 'csv' : format);
        a.click();
        window.URL.revokeObjectURL(url);
      },
      error: () => {}
    });
  }

  /** Local equirectangular projection fitted into the preview box (north up). */
  private project(plan: FlightPlan): void {
    const pts = [...plan.waypoints.map(w => ({ lat: w.lat, lon: w.lon })), ...plan.panels.map(p => ({ lat: p.lat, lon: p.lon }))];
    if (pts.length === 0) return;
    const lat0 = pts.reduce((s, p) => s + p.lat, 0) / pts.length;
    const k = Math.cos(lat0 * Math.PI / 180);
    const xs = pts.map(p => p.lon * k);
    const ys = pts.map(p => p.lat);
    const minX = Math.min(...xs), maxX = Math.max(...xs), minY = Math.min(...ys), maxY = Math.max(...ys);
    const spanX = Math.max(maxX - minX, 1e-9), spanY = Math.max(maxY - minY, 1e-9);
    const scale = Math.min((W - 2 * PAD) / spanX, (H - 2 * PAD) / spanY);
    const offX = (W - spanX * scale) / 2, offY = (H - spanY * scale) / 2;
    const proj = (lat: number, lon: number): Projected => ({
      x: offX + (lon * k - minX) * scale,
      y: H - (offY + (lat - minY) * scale),
    });

    const wp = plan.waypoints.map(w => proj(w.lat, w.lon));
    this.path = wp.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)} ${p.y.toFixed(1)}`).join(' ');
    this.start = wp[0] ?? null;
    this.end = wp[wp.length - 1] ?? null;
    this.lanesLabels = plan.waypoints
      .map((w, i) => ({ w, p: wp[i] }))
      .filter((_, i) => i % 2 === 0)
      .map(({ w, p }) => ({ x: p.x, y: p.y, n: w.lane }));
    this.dots = plan.panels.map(p => {
      const q = proj(p.lat, p.lon);
      return { x: q.x, y: q.y, state: p.state, title: `(${p.row}, ${p.column}) ${p.state}` };
    });
  }
}
