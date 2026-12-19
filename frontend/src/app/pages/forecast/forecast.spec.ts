import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { ForecastPage } from './forecast';
import { FarmContextService } from '../../services/farm-context.service';
import { Forecast } from '../../models/insights.model';

const FORECAST: Forecast = {
  history: [
    { month: '2026-09', defectRate: 0.1, inspected: 40, defects: 4 },
    { month: '2026-10', defectRate: 0.15, inspected: 40, defects: 6 },
    { month: '2026-11', defectRate: 0.2, inspected: 40, defects: 8 },
  ],
  projection: [
    { month: '2026-12', defectRate: 0.25 }, { month: '2027-01', defectRate: 0.3 }, { month: '2027-02', defectRate: 0.35 },
  ],
  farmTrend: 'WORSENING', currentMonthlyLoss: 100, projectedMonthlyLoss: 150, currency: 'EUR', horizonDays: 90,
  panelsAnalyzed: 40, worsening: 2, stable: 30, improving: 3, insufficientData: 5,
  atRisk: [{ panelId: 7, rowNumber: 2, columnNumber: 3, label: 'R2C3', lastDefect: 'CRACK', currentSeverity: 0.15,
    projectedSeverity: 0.3, addedMonthlyLoss: 9.5, slopePer30Days: 0.05, inspections: 4 }],
};
const URL_ = 'http://localhost:8080/api/farms/3/forecast';

describe('ForecastPage', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    localStorage.clear();
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [ForecastPage],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  function load(data: Forecast | null = FORECAST) {
    const fixture = TestBed.createComponent(ForecastPage);
    TestBed.inject(FarmContextService).setSelectedFarmId(3);
    fixture.detectChanges();
    const req = http.expectOne(URL_);
    if (data) req.flush(data); else req.flush('x', { status: 500, statusText: 'Err' });
    fixture.detectChanges();
    return fixture;
  }

  it('draws one bar per measured and projected month, projected ones marked', () => {
    const c = load().componentInstance;
    expect(c.bars.length).toBe(6);
    expect(c.bars.filter(b => b.projected).length).toBe(3);
    expect(c.bars[0].label).toBe('09/26');
    expect(c.bars[5].value).toBe(35);
    // taller bar = higher rate
    expect(c.bars[5].h).toBeGreaterThan(c.bars[0].h);
    expect(c.ticks.length).toBe(5);
    expect(c.linePath.startsWith('M')).toBe(true);
  });

  it('computes the loss delta and percentage', () => {
    const c = load().componentInstance;
    expect(c.delta).toBe(50);
    expect(c.deltaPercent).toBe(50);
  });

  it('no percentage when nothing is lost today', () => {
    const c = load({ ...FORECAST, currentMonthlyLoss: 0 }).componentInstance;
    expect(c.deltaPercent).toBeNull();
  });

  it('renders the at-risk panels', () => {
    const fixture = load();
    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelectorAll('.risk').length).toBe(1);
    expect(el.textContent).toContain('CRACK');
    expect(el.querySelector('.risk-meta')?.textContent).toContain('15% → 30%');
  });

  it('handles a farm without history', () => {
    const fixture = load({ ...FORECAST, history: [], projection: [], farmTrend: 'INSUFFICIENT_DATA', atRisk: [] });
    expect(fixture.componentInstance.bars).toEqual([]);
    expect(fixture.nativeElement.querySelector('svg.chart')).toBeNull();
  });

  it('flags a load error', () => {
    const fixture = load(null);
    expect(fixture.componentInstance.error).toBe('forecast.error');
    expect(fixture.componentInstance.forecast).toBeNull();
  });
});
