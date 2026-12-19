import { ChangeDetectorRef, Component, NgZone, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { FarmService } from '../../services/farm.service';
import { FarmContextService } from '../../services/farm-context.service';
import { FarmHealth, HealthRecommendation } from '../../models/insights.model';
import { TranslatePipe } from '../../pipes/translate.pipe';
import { CostPipe } from '../../pipes/cost.pipe';

const ARC_LENGTH = 188.5;   // length of the half circle with r = 60

/** Farm health index: gauge, the four parts behind it and what to do next. */
@Component({
  selector: 'app-health-card',
  standalone: true,
  imports: [CommonModule, RouterLink, TranslatePipe, CostPipe],
  templateUrl: './health-card.html',
  styleUrl: './health-card.scss'
})
export class HealthCard implements OnInit, OnDestroy {
  health: FarmHealth | null = null;
  error = false;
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
    this.health = null;
    this.error = false;
    if (farmId === null) return;
    this.farmService.getHealth(farmId).subscribe({
      next: h => this.ngZone.run(() => { this.health = h; this.cdr.detectChanges(); }),
      error: () => this.ngZone.run(() => { this.error = true; this.cdr.detectChanges(); })
    });
  }

  /** Stroke dash for the gauge arc. */
  get dash(): string {
    const filled = ARC_LENGTH * Math.max(0, Math.min(100, this.health?.score ?? 0)) / 100;
    return `${filled} ${ARC_LENGTH}`;
  }

  get arcLength(): number {
    return ARC_LENGTH;
  }

  colorFor(score: number): string {
    if (score >= 80) return '#10b981';
    if (score >= 65) return '#84cc16';
    if (score >= 50) return '#f59e0b';
    return '#ef4444';
  }

  link(rec: HealthRecommendation): { path: string; query?: Record<string, string> } {
    switch (rec.key) {
      case 'CREATE_WORK_ORDERS': return { path: '/priorities' };
      case 'INSPECT_STALE': return { path: '/flight-planner', query: { focus: 'STALE' } };
      case 'FIX_TOP_LOSSES': return { path: '/priorities' };
      default: return { path: '/dashboard' };
    }
  }
}
