import { Component, OnInit, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { ClarityModule } from '@clr/angular';
import { QuoteService } from '../../services/quote.service';
import { PublicQuoteInfo } from '../../models/quote.model';
import { TranslatePipe } from '../../pipes/translate.pipe';

@Component({
  selector: 'app-public-quote',
  standalone: true,
  imports: [CommonModule, FormsModule, ClarityModule, TranslatePipe],
  templateUrl: './public-quote.html',
  styleUrl: './public-quote.scss'
})
export class PublicQuote implements OnInit {
  token = '';
  info: PublicQuoteInfo | null = null;
  amount: number | null = null;
  notes = '';
  loading = true;
  submitting = false;
  submitted = false;
  invalid = false;
  errorMessage = '';

  constructor(
    private route: ActivatedRoute,
    private quoteService: QuoteService,
    private ngZone: NgZone,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.token = this.route.snapshot.paramMap.get('token') || '';
    this.quoteService.getPublic(this.token).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.info = data;
          if (data.amount != null) {
            this.amount = data.amount;
            this.notes = data.notes || '';
          }
          this.loading = false;
          this.cdr.detectChanges();
        });
      },
      error: () => {
        this.ngZone.run(() => {
          this.invalid = true;
          this.loading = false;
          this.cdr.detectChanges();
        });
      }
    });
  }

  submit(): void {
    if (!this.amount || this.amount <= 0) {
      this.errorMessage = 'Invalid amount';
      return;
    }
    this.submitting = true;
    this.errorMessage = '';
    this.quoteService.submitPublic(this.token, this.amount, this.notes).subscribe({
      next: () => {
        this.ngZone.run(() => {
          this.submitting = false;
          this.submitted = true;
          this.cdr.detectChanges();
        });
      },
      error: () => {
        this.ngZone.run(() => {
          this.submitting = false;
          this.errorMessage = 'Failed to submit the quote.';
          this.cdr.detectChanges();
        });
      }
    });
  }
}
