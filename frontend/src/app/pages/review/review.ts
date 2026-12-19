import { ChangeDetectorRef, Component, HostListener, NgZone, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Subscription } from 'rxjs';
import { InspectionService } from '../../services/inspection.service';
import { FarmContextService } from '../../services/farm-context.service';
import { InspectionReport, ReviewStats } from '../../models/inspection.model';
import { TranslatePipe } from '../../pipes/translate.pipe';
import { DetectionBox, boxStyle, parseBoxes } from '../../utils/boxes';

/** Classes a human can pick when the model was wrong. Same order as the training classes. */
export const REVIEW_TYPES = ['CRACK', 'HOTSPOT', 'DIODE_FAILURE', 'PID_EFFECT', 'OBSTRUCTION', 'BIRD_DROPPINGS'] as const;
const REFILL_BELOW = 3;

/**
 * Review queue (active learning): the least certain detections first, one keystroke per decision.
 * Every answer becomes training data (Reports -> export dataset) and a precision estimate.
 */
@Component({
  selector: 'app-review',
  standalone: true,
  imports: [CommonModule, TranslatePipe],
  templateUrl: './review.html',
  styleUrl: './review.scss'
})
export class Review implements OnInit, OnDestroy {
  readonly types = REVIEW_TYPES;

  queue: InspectionReport[] = [];
  stats: ReviewStats | null = null;
  mode: 'UNCERTAIN' | 'NEWEST' = 'UNCERTAIN';
  choosingType = false;
  loading = false;
  saving = false;
  doneThisSession = 0;
  error = '';

  imageUrl: string | null = null;
  imageW = 0;
  imageH = 0;

  private farmId: number | null = null;
  private farmSub?: Subscription;
  private shownId: number | null = null;

  constructor(private inspections: InspectionService, private farmContext: FarmContextService,
              private ngZone: NgZone, private cdr: ChangeDetectorRef) {}

  ngOnInit(): void {
    this.farmSub = this.farmContext.selectedFarmId$.subscribe(id => {
      this.farmId = id;
      this.queue = [];
      this.loadQueue();
      this.loadStats();
    });
  }

  ngOnDestroy(): void {
    this.farmSub?.unsubscribe();
    this.revokeImage();
  }

  get current(): InspectionReport | null {
    return this.queue[0] ?? null;
  }

  get boxes(): { style: ReturnType<typeof boxStyle>; box: DetectionBox }[] {
    const c = this.current;
    if (!c) return [];
    return parseBoxes(c.detectionBoxes).map(box => ({ box, style: boxStyle(box, this.imageW, this.imageH) }));
  }

  setMode(mode: 'UNCERTAIN' | 'NEWEST'): void {
    if (mode === this.mode) return;
    this.mode = mode;
    this.queue = [];
    this.loadQueue();
  }

  loadQueue(): void {
    this.loading = true;
    this.error = '';
    this.inspections.getReviewQueue(this.farmId, this.mode, 30).subscribe({
      next: items => this.ngZone.run(() => {
        // keep what the person already sees at the front, add the rest without duplicates
        const known = new Set(this.queue.map(q => q.id));
        this.queue = [...this.queue, ...items.filter(i => !known.has(i.id))];
        this.loading = false;
        this.showCurrentImage();
        this.cdr.detectChanges();
      }),
      error: () => this.ngZone.run(() => {
        this.loading = false;
        this.error = 'review.error';
        this.cdr.detectChanges();
      })
    });
  }

  loadStats(): void {
    this.inspections.getReviewStats(this.farmId).subscribe({
      next: s => this.ngZone.run(() => { this.stats = s; this.cdr.detectChanges(); }),
      error: () => {}
    });
  }

  private showCurrentImage(): void {
    const c = this.current;
    if (!c || c.id == null) {
      this.revokeImage();
      this.shownId = null;
      return;
    }
    if (this.shownId === c.id) return;
    this.shownId = c.id;
    this.revokeImage();
    this.imageW = 0;
    this.imageH = 0;
    this.inspections.getImageBlob(c.id).subscribe({
      next: blob => this.ngZone.run(() => {
        if (this.shownId !== c.id) return;   // moved on while it was loading
        this.imageUrl = URL.createObjectURL(blob);
        this.cdr.detectChanges();
      }),
      error: () => {}
    });
  }

  onImageLoad(event: Event): void {
    const img = event.target as HTMLImageElement;
    this.imageW = img.naturalWidth;
    this.imageH = img.naturalHeight;
    this.cdr.detectChanges();
  }

  private revokeImage(): void {
    if (this.imageUrl) URL.revokeObjectURL(this.imageUrl);
    this.imageUrl = null;
  }

  correct(): void {
    this.answer('CORRECT', null);
  }

  wrong(): void {
    if (!this.current) return;
    this.choosingType = true;
  }

  pickType(type: string): void {
    this.answer('WRONG', type);
  }

  skip(): void {
    if (this.queue.length < 2) return;
    this.queue = [...this.queue.slice(1), this.queue[0]];
    this.choosingType = false;
    this.showCurrentImage();
  }

  private answer(status: 'CORRECT' | 'WRONG', type: string | null): void {
    const c = this.current;
    if (!c || c.id == null || this.saving) return;
    this.saving = true;
    this.inspections.sendFeedback(c.id, status, type).subscribe({
      next: () => this.ngZone.run(() => {
        this.saving = false;
        this.choosingType = false;
        this.doneThisSession++;
        this.queue = this.queue.slice(1);
        this.showCurrentImage();
        this.loadStats();
        if (this.queue.length < REFILL_BELOW) this.loadQueue();
        this.cdr.detectChanges();
      }),
      error: () => this.ngZone.run(() => {
        this.saving = false;
        this.error = 'review.saveError';
        this.cdr.detectChanges();
      })
    });
  }

  /** Keyboard: C = correct, W = wrong, 1-6 = pick the real type, 0 = no defect, S = skip, Esc = back. */
  @HostListener('window:keydown', ['$event'])
  onKey(e: KeyboardEvent): void {
    const target = e.target as HTMLElement | null;
    if (target && ['INPUT', 'TEXTAREA', 'SELECT'].includes(target.tagName)) return;
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const k = e.key.toLowerCase();
    if (this.choosingType) {
      if (k === 'escape') { this.choosingType = false; return; }
      if (k === '0') { this.pickType('NONE'); return; }
      const n = Number(k);
      if (n >= 1 && n <= this.types.length) this.pickType(this.types[n - 1]);
      return;
    }
    if (k === 'c' || k === 'arrowright') this.correct();
    else if (k === 'w' || k === 'x') this.wrong();
    else if (k === 's' || k === 'arrowleft') this.skip();
  }
}
