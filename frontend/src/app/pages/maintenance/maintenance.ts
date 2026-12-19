import { Component, OnInit, OnDestroy, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { FarmService } from '../../services/farm.service';
import { FarmContextService } from '../../services/farm-context.service';
import { MaintenancePlan, PlanDay, PlanTask } from '../../models/insights.model';
import { TranslatePipe } from '../../pipes/translate.pipe';

@Component({
  selector: 'app-maintenance',
  standalone: true,
  imports: [CommonModule, RouterLink, TranslatePipe],
  templateUrl: './maintenance.html',
  styleUrl: './maintenance.scss'
})
export class Maintenance implements OnInit, OnDestroy {
  plan: MaintenancePlan | null = null;
  isLoading = false;
  errorMessage = '';
  private farmSub?: Subscription;

  constructor(
    private farmService: FarmService,
    private farmContext: FarmContextService,
    private ngZone: NgZone,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.farmSub = this.farmContext.selectedFarmId$.subscribe(farmId => this.load(farmId));
  }

  ngOnDestroy(): void {
    this.farmSub?.unsubscribe();
  }

  load(farmId: number | null): void {
    this.plan = null;
    this.errorMessage = '';
    if (farmId === null) return;
    this.isLoading = true;
    this.farmService.getMaintenancePlan(farmId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.plan = data;
          this.isLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.isLoading = false;
          this.errorMessage = typeof error.error === 'string' ? error.error : 'Failed to load the plan.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  count(day: PlanDay, type: string): number {
    return day.tasks.filter(t => t.type === type).length;
  }

  tasksOf(day: PlanDay, type: string): PlanTask[] {
    return day.tasks.filter(t => t.type === type);
  }

  get totalTasks(): number {
    return this.plan ? this.plan.days.reduce((s, d) => s + d.tasks.filter(t => t.type !== 'INSPECT').length, 0) : 0;
  }
}
