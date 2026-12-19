import { Component, OnInit, OnDestroy, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ClarityModule } from '@clr/angular';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { QuoteService } from '../../services/quote.service';
import { FarmContextService } from '../../services/farm-context.service';
import { QuoteRequest } from '../../models/quote.model';
import { CostPipe } from '../../pipes/cost.pipe';
import { TranslatePipe } from '../../pipes/translate.pipe';

@Component({
  selector: 'app-quotes',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, ClarityModule, CostPipe, TranslatePipe],
  templateUrl: './quotes.html',
  styleUrl: './quotes.scss'
})
export class Quotes implements OnInit, OnDestroy {
  requests: QuoteRequest[] = [];
  isLoading = false;
  errorMessage = '';
  manual: { [requestId: number]: { name: string; email: string; amount: number | null; notes: string } } = {};
  private farmSub?: Subscription;

  constructor(
    private quoteService: QuoteService,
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

  private currentFarm: number | null = null;

  load(farmId: number | null): void {
    this.currentFarm = farmId;
    this.isLoading = true;
    this.errorMessage = '';
    this.quoteService.list(farmId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.requests = data;
          for (const r of data) {
            if (!this.manual[r.id]) this.manual[r.id] = { name: '', email: '', amount: null, notes: '' };
          }
          this.isLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.isLoading = false;
          this.errorMessage = typeof error.error === 'string' ? error.error : 'Failed to load quotes.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  addManual(r: QuoteRequest): void {
    const m = this.manual[r.id];
    if (!m || !m.name.trim() || !m.amount || m.amount <= 0) return;
    this.quoteService.addOffer(r.id, m.name, m.email, m.amount, m.notes).subscribe({
      next: () => {
        this.manual[r.id] = { name: '', email: '', amount: null, notes: '' };
        this.load(this.currentFarm);
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.errorMessage = typeof error.error === 'string' ? error.error : 'Failed to add the offer.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  removeOffer(offerId: number): void {
    this.quoteService.deleteOffer(offerId).subscribe({
      next: () => this.load(this.currentFarm)
    });
  }
}
