import { Component, OnInit, OnDestroy, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink } from '@angular/router';
import { ClarityModule } from '@clr/angular';
import { Subscription } from 'rxjs';
import { PriorityService } from '../../services/priority.service';
import { FarmService } from '../../services/farm.service';
import { WeatherOutlook } from '../../models/weather.model';
import { Contractor } from '../../models/contractor.model';
import { FormsModule } from '@angular/forms';
import { FarmContextService } from '../../services/farm-context.service';
import { RepairPriority } from '../../models/priority.model';
import { CostPipe } from '../../pipes/cost.pipe';
import { TechnicianService } from '../../services/technician.service';
import { Technician } from '../../models/technician.model';
import { RowAlert } from '../../models/insights.model';
import { QuoteService } from '../../services/quote.service';
import { QuoteCompany } from '../../models/quote.model';
import { TranslatePipe } from '../../pipes/translate.pipe';

@Component({
  selector: 'app-priorities',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, ClarityModule, CostPipe, TranslatePipe],
  templateUrl: './priorities.html',
  styleUrl: './priorities.scss'
})
export class Priorities implements OnInit, OnDestroy {
  items: RepairPriority[] = [];
  isLoading = false;
  errorMessage = '';
  currency = 'USD';
  weather: WeatherOutlook | null = null;
  weatherError = '';
  contractors: Contractor[] = [];
  contractorsLoading = false;
  contractorsSearched = false;
  contractorsError = '';
  radiusKm = 30;
  rowAlerts: RowAlert[] = [];
  ownTechnicians: Technician[] = [];
  ownSelected: { [index: number]: boolean } = {};
  quoteTarget: RepairPriority | null = null;
  quoteSelected: { [index: number]: boolean } = {};
  quoteManualEmails = '';
  quoteDescription = '';
  quoteSending = false;
  quoteMessage = '';
  quoteError = '';
  private currentFarmId: number | null = null;
  private farmSub?: Subscription;

  constructor(
    private priorityService: PriorityService,
    private farmService: FarmService,
    private quoteService: QuoteService,
    private technicianService: TechnicianService,
    private farmContext: FarmContextService,
    private ngZone: NgZone,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.farmSub = this.farmContext.selectedFarmId$.subscribe(farmId => {
      this.currentFarmId = farmId;
      this.contractors = [];
      this.contractorsSearched = false;
      this.contractorsError = '';
      this.load(farmId);
      this.loadWeather(farmId);
      this.loadRowAlerts(farmId);
    });
  }

  ngOnDestroy(): void {
    this.farmSub?.unsubscribe();
  }

  load(farmId: number | null): void {
    this.isLoading = true;
    this.errorMessage = '';
    this.priorityService.getPriorities(farmId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.items = data;
          this.currency = data.length > 0 ? data[0].currency : 'USD';
          this.isLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.isLoading = false;
          this.errorMessage = typeof error.error === 'string' ? error.error : 'Failed to load priorities.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  loadRowAlerts(farmId: number | null): void {
    this.rowAlerts = [];
    if (farmId === null) return;
    this.farmService.getRowAlerts(farmId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.rowAlerts = data;
          this.cdr.detectChanges();
        });
      },
      error: () => {}
    });
  }

  loadWeather(farmId: number | null): void {
    this.weather = null;
    this.weatherError = '';
    if (farmId === null) return;
    this.farmService.getWeather(farmId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.weather = data;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.weatherError = typeof error.error === 'string' ? error.error.replace(/^Error:\s*/, '') : '';
          this.cdr.detectChanges();
        });
      }
    });
  }

  findContractors(): void {
    if (this.currentFarmId === null) return;
    this.contractorsLoading = true;
    this.contractorsError = '';
    this.farmService.getContractors(this.currentFarmId, Number(this.radiusKm)).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.contractors = data;
          this.contractorsSearched = true;
          this.contractorsLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.contractorsLoading = false;
          this.contractorsError = typeof error.error === 'string' ? error.error.replace(/^Error:\s*/, '') : 'Search failed.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  contractorsWithEmail(): { c: Contractor; index: number }[] {
    return this.contractors.map((c, index) => ({ c, index })).filter(x => !!x.c.email);
  }

  openQuote(item: RepairPriority): void {
    this.quoteTarget = item;
    this.ownSelected = {};
    this.technicianService.list().subscribe({
      next: (data) => this.ngZone.run(() => {
        this.ownTechnicians = data.filter(t => t.active !== false && !!t.email);
        this.cdr.detectChanges();
      })
    });
    this.quoteSelected = {};
    this.quoteManualEmails = '';
    this.quoteDescription = '';
    this.quoteMessage = '';
    this.quoteError = '';
  }

  closeQuote(): void {
    this.quoteTarget = null;
  }

  sendQuote(): void {
    if (!this.quoteTarget) return;
    const companies: QuoteCompany[] = this.contractorsWithEmail()
      .filter(x => this.quoteSelected[x.index])
      .map(x => ({ name: x.c.name, email: x.c.email as string }));
    this.ownTechnicians.forEach((t, i) => {
      if (this.ownSelected[i]) companies.push({ name: t.company ? t.name + ' (' + t.company + ')' : t.name, email: t.email as string });
    });
    for (const part of this.quoteManualEmails.split(/[\s,;]+/)) {
      const email = part.trim();
      if (email.includes('@')) companies.push({ name: email, email });
    }
    if (companies.length === 0) {
      this.quoteError = 'noRecipients';
      return;
    }
    this.quoteSending = true;
    this.quoteError = '';
    this.quoteService.create(this.quoteTarget.panelId, this.quoteDescription, companies).subscribe({
      next: () => {
        this.ngZone.run(() => {
          this.quoteSending = false;
          this.quoteMessage = 'sent';
          this.quoteTarget = null;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.quoteSending = false;
          this.quoteError = typeof error.error === 'string' ? error.error : 'failed';
          this.cdr.detectChanges();
        });
      }
    });
  }

  get totalMonthlyLoss(): number {
    return this.items.reduce((sum, i) => sum + i.monthlyLossMoney, 0);
  }

  get totalRepairCost(): number {
    return this.items.reduce((sum, i) => sum + i.repairCost, 0);
  }

  get totalMonthlyKwh(): number {
    return this.items.reduce((sum, i) => sum + i.monthlyLossKwh, 0);
  }

  urgency(item: RepairPriority): 'high' | 'medium' | 'low' {
    if (item.paybackDays == null) return 'low';
    if (item.paybackDays <= 30) return 'high';
    if (item.paybackDays <= 180) return 'medium';
    return 'low';
  }
}
