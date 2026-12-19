import { Component, OnInit, OnDestroy, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ClarityModule } from '@clr/angular';
import { PanelService } from '../../services/panel.service';
import { InspectionService } from '../../services/inspection.service';
import { AuthService } from '../../services/auth.service';
import { Panel } from '../../models/panel.model';
import { InspectionReport } from '../../models/inspection.model';
import { CostPipe } from '../../pipes/cost.pipe';
import { TranslatePipe } from '../../pipes/translate.pipe';

interface ChartPoint {
  x: number;
  statusY: number;
  costY: number;
  date: string;
  status: string;
  defectType: string;
  cost: number;
  cumulativeCost: number;
}

const CHART_WIDTH_PER_POINT = 90;
const CHART_LEFT_PADDING = 60;
const CHART_TOP = 30;
const STATUS_ROW_Y = 40;
const COST_CHART_TOP = 100;
const COST_CHART_BOTTOM = 300;
const CHART_HEIGHT = 340;

@Component({
  selector: 'app-panel-history',
  standalone: true,
  imports: [CommonModule, FormsModule, ClarityModule, RouterLink, CostPipe, TranslatePipe],
  templateUrl: './panel-history.html',
  styleUrl: './panel-history.scss'
})
export class PanelHistory implements OnInit, OnDestroy {
  panelId: number | null = null;
  history: InspectionReport[] = [];
  isLoading = false;
  errorMessage = '';

  points: ChartPoint[] = [];
  costPolyline = '';
  statusPolyline = '';
  chartWidth = 600;
  chartHeight = CHART_HEIGHT;
  maxCumulativeCost = 0;

  totalDefects = 0;
  totalInspections = 0;
  totalCost = 0;
  currency = 'USD';

  panel: Panel | null = null;
  editInstallDate = '';
  editWarrantyYears: number | null = null;
  savingWarranty = false;
  warrantyMessage = '';
  warrantyError = false;

  compareOptions: InspectionReport[] = [];
  beforeId: number | null = null;
  afterId: number | null = null;
  beforeUrl: string | null = null;
  afterUrl: string | null = null;
  sliderPos = 50;
  compareError = '';

  constructor(
    private panelService: PanelService,
    private inspectionService: InspectionService,
    private authService: AuthService,
    private route: ActivatedRoute,
    private ngZone: NgZone,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    const panelIdParam = this.route.snapshot.queryParamMap.get('panelId');
    this.panelId = panelIdParam ? Number(panelIdParam) : null;

    if (!this.panelId) {
      this.errorMessage = 'No panel selected.';
      return;
    }

    this.loadPanel();
    this.loadHistory();
  }

  ngOnDestroy(): void {
    this.revokeUrl(this.beforeUrl);
    this.revokeUrl(this.afterUrl);
  }

  get isAdmin(): boolean {
    return this.authService.getRole() === 'ADMIN';
  }

  loadPanel(): void {
    if (!this.panelId) return;
    this.panelService.getPanel(this.panelId).subscribe({
      next: (panel) => {
        this.ngZone.run(() => {
          this.panel = panel;
          this.editInstallDate = panel.installDate ?? '';
          this.editWarrantyYears = panel.warrantyYears ?? null;
          this.cdr.detectChanges();
        });
      },
      error: () => {}
    });
  }

  saveWarranty(): void {
    if (!this.panelId) return;
    this.savingWarranty = true;
    this.warrantyMessage = '';
    this.panelService.updateWarranty(this.panelId, {
      installDate: this.editInstallDate || null,
      warrantyYears: this.editWarrantyYears
    }).subscribe({
      next: (panel) => {
        this.ngZone.run(() => {
          this.panel = panel;
          this.savingWarranty = false;
          this.warrantyError = false;
          this.warrantyMessage = 'Saved.';
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.savingWarranty = false;
          this.warrantyError = true;
          this.warrantyMessage = typeof error.error === 'string' ? error.error : 'Failed to save warranty.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  onCompareChange(side: 'before' | 'after'): void {
    const id = side === 'before' ? this.beforeId : this.afterId;
    if (id == null) return;
    this.compareError = '';
    this.inspectionService.getImageBlob(id).subscribe({
      next: (blob) => {
        this.ngZone.run(() => {
          const url = URL.createObjectURL(blob);
          if (side === 'before') {
            this.revokeUrl(this.beforeUrl);
            this.beforeUrl = url;
          } else {
            this.revokeUrl(this.afterUrl);
            this.afterUrl = url;
          }
          this.cdr.detectChanges();
        });
      },
      error: () => {
        this.ngZone.run(() => {
          this.compareError = 'Image not available for the selected inspection.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  inspectionById(id: number | null): InspectionReport | undefined {
    return this.compareOptions.find(h => h.id === id);
  }

  private revokeUrl(url: string | null): void {
    if (url) URL.revokeObjectURL(url);
  }

  private setupCompare(): void {
    this.compareOptions = this.history.filter(h => h.id != null && !!h.fileName);
    if (this.compareOptions.length >= 2) {
      this.beforeId = this.compareOptions[0].id!;
      this.afterId = this.compareOptions[this.compareOptions.length - 1].id!;
      this.onCompareChange('before');
      this.onCompareChange('after');
    }
  }

  loadHistory(): void {
    if (!this.panelId) return;

    this.isLoading = true;
    this.panelService.getHistory(this.panelId).subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.history = data;
          this.buildChart();
          this.setupCompare();
          this.isLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: () => {
        this.ngZone.run(() => {
          this.isLoading = false;
          this.errorMessage = 'Failed to load inspection history for this panel.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  private buildChart(): void {
    this.totalInspections = this.history.length;
    this.totalDefects = this.history.filter(h => h.status === 'DEFECT').length;
    this.totalCost = this.history.reduce((sum, h) => sum + (h.estimatedRepairCost || 0), 0);
    this.currency = this.history.find(h => h.costCurrency)?.costCurrency || 'USD';

    if (this.history.length === 0) {
      this.points = [];
      this.chartWidth = 600;
      return;
    }

    let running = 0;
    const rawPoints = this.history.map((h) => {
      running += h.estimatedRepairCost || 0;
      return { date: h.inspectionDate, status: h.status, defectType: h.defectType, cost: h.estimatedRepairCost || 0, cumulativeCost: running };
    });

    this.maxCumulativeCost = Math.max(...rawPoints.map(p => p.cumulativeCost), 1);

    this.chartWidth = Math.max(600, CHART_LEFT_PADDING + rawPoints.length * CHART_WIDTH_PER_POINT + 40);

    this.points = rawPoints.map((p, i) => {
      const x = CHART_LEFT_PADDING + i * CHART_WIDTH_PER_POINT;
      const statusY = p.status === 'DEFECT' ? STATUS_ROW_Y + 20 : STATUS_ROW_Y;
      const costRatio = p.cumulativeCost / this.maxCumulativeCost;
      const costY = COST_CHART_BOTTOM - costRatio * (COST_CHART_BOTTOM - COST_CHART_TOP);
      return { x, statusY, costY, date: p.date, status: p.status, defectType: p.defectType, cost: p.cost, cumulativeCost: p.cumulativeCost };
    });

    this.statusPolyline = this.points.map(p => `${p.x},${p.statusY}`).join(' ');
    this.costPolyline = this.points.map(p => `${p.x},${p.costY}`).join(' ');
  }
}
