import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { HealthCard } from './health-card';
import { FarmContextService } from '../../services/farm-context.service';
import { FarmHealth } from '../../models/insights.model';

const HEALTH: FarmHealth = {
  score: 72.3, grade: 'C', totalPanels: 100, defectivePanels: 10, neverInspected: 5, stalePanels: 15,
  coveragePercent: 80, monthlyLoss: 50, currency: 'EUR', staleDays: 30,
  parts: [
    { key: 'defects', score: 75, weight: 35 }, { key: 'loss', score: 80, weight: 25 },
    { key: 'coverage', score: 80, weight: 20 }, { key: 'followUp', score: 50, weight: 20 },
  ],
  recommendations: [{ key: 'INSPECT_STALE', count: 20 }],
};

describe('HealthCard', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    localStorage.clear();
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [HealthCard],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  it('loads the health of the selected farm and renders score, grade and recommendations', () => {
    const fixture = TestBed.createComponent(HealthCard);
    TestBed.inject(FarmContextService).setSelectedFarmId(4);
    fixture.detectChanges();
    http.expectOne('http://localhost:8080/api/farms/4/health').flush(HEALTH);
    fixture.detectChanges();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.gauge-score')?.textContent?.trim()).toBe('72');
    expect(el.querySelector('.grade-badge')?.textContent?.trim()).toBe('C');
    expect(el.querySelectorAll('.part').length).toBe(4);
    expect(el.querySelectorAll('.rec').length).toBe(1);
  });

  it('shows an unavailable message when the request fails', () => {
    const fixture = TestBed.createComponent(HealthCard);
    TestBed.inject(FarmContextService).setSelectedFarmId(4);
    fixture.detectChanges();
    http.expectOne('http://localhost:8080/api/farms/4/health').flush('x', { status: 500, statusText: 'Err' });
    fixture.detectChanges();
    expect(fixture.componentInstance.error).toBe(true);
  });

  it('gauge arc grows with the score and colours follow thresholds', () => {
    const c = TestBed.createComponent(HealthCard).componentInstance;
    c.health = { ...HEALTH, score: 50 };
    expect(c.dash).toBe(`${c.arcLength / 2} ${c.arcLength}`);
    c.health = { ...HEALTH, score: 0 };
    expect(c.dash.startsWith('0 ')).toBe(true);
    expect(c.colorFor(95)).toBe('#10b981');
    expect(c.colorFor(70)).toBe('#84cc16');
    expect(c.colorFor(55)).toBe('#f59e0b');
    expect(c.colorFor(10)).toBe('#ef4444');
  });

  it('recommendations link to the right pages', () => {
    const c = TestBed.createComponent(HealthCard).componentInstance;
    expect(c.link({ key: 'INSPECT_STALE', count: 3 })).toEqual({ path: '/flight-planner', query: { focus: 'STALE' } });
    expect(c.link({ key: 'CREATE_WORK_ORDERS', count: 3 }).path).toBe('/priorities');
    expect(c.link({ key: 'ALL_GOOD', count: 0 }).path).toBe('/dashboard');
  });
});
