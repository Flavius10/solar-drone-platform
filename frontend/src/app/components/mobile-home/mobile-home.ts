import { ChangeDetectorRef, Component, NgZone, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { PriorityService } from '../../services/priority.service';
import { FarmContextService } from '../../services/farm-context.service';
import { AuthService } from '../../services/auth.service';
import { RepairPriority } from '../../models/priority.model';
import { TranslatePipe } from '../../pipes/translate.pipe';
import { CostPipe } from '../../pipes/cost.pipe';

interface QuickAction {
  link: string;
  labelKey: string;
  icon: string;
}

/** Phone home: what to do first (top 3 repairs) and one-tap shortcuts. Shown only on small screens. */
@Component({
  selector: 'app-mobile-home',
  standalone: true,
  imports: [CommonModule, RouterLink, TranslatePipe, CostPipe],
  templateUrl: './mobile-home.html',
  styleUrl: './mobile-home.scss'
})
export class MobileHome implements OnInit, OnDestroy {
  items: RepairPriority[] = [];
  loading = true;
  failed = false;
  readonly canSeePriorities: boolean;
  readonly actions: QuickAction[];
  private sub?: Subscription;

  constructor(private priorityService: PriorityService, private farmContext: FarmContextService,
              auth: AuthService, private ngZone: NgZone, private cdr: ChangeDetectorRef) {
    this.canSeePriorities = auth.getRole() !== 'TECHNICIAN';
    this.actions = [
      { link: '/new-inspection', labelKey: 'mobileHome.newInspection', icon: 'camera' },
      { link: '/farm-map', labelKey: 'mobileHome.map', icon: 'grid' },
      { link: '/work-orders', labelKey: 'mobileHome.workOrders', icon: 'wrench' },
      this.canSeePriorities
        ? { link: '/priorities', labelKey: 'mobileHome.priorities', icon: 'list' }
        : { link: '/reports', labelKey: 'mobileHome.reports', icon: 'list' },
    ];
  }

  ngOnInit(): void {
    this.sub = this.farmContext.selectedFarmId$.subscribe(id => this.load(id));
  }

  ngOnDestroy(): void {
    this.sub?.unsubscribe();
  }

  /** "SOILING_MODERATE" -> "Soiling moderate" */
  defectName(type: string): string {
    const text = (type || '').replace(/_/g, ' ').toLowerCase();
    return text.charAt(0).toUpperCase() + text.slice(1);
  }

  panelName(item: RepairPriority): string {
    const position = `(${item.rowNumber}, ${item.columnNumber})`;
    return item.panelLabel ? `${item.panelLabel} ${position}` : position;
  }

  private load(farmId: number | null): void {
    this.items = [];
    this.failed = false;
    if (!this.canSeePriorities || farmId === null) {
      this.loading = false;
      return;
    }
    this.loading = true;
    this.priorityService.getPriorities(farmId).subscribe({
      next: list => this.ngZone.run(() => {
        this.items = [...list].sort((a, b) => a.rank - b.rank).slice(0, 3);
        this.loading = false;
        this.cdr.detectChanges();
      }),
      error: () => this.ngZone.run(() => {
        this.failed = true;
        this.loading = false;
        this.cdr.detectChanges();
      })
    });
  }
}
