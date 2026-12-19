import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import { MobileHome } from './mobile-home';
import { FarmContextService } from '../../services/farm-context.service';

describe('MobileHome', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    localStorage.clear();
    localStorage.setItem('auth_role', 'ADMIN');
    await TestBed.configureTestingModule({
      imports: [MobileHome],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.match(() => true));

  function item(rank: number, type = 'HOTSPOT'): any {
    return { rank, defectType: type, rowNumber: 1, columnNumber: rank, currency: 'EUR', monthlyLossMoney: 2.5 * rank };
  }

  it('shows the three highest-ranked repairs', async () => {
    TestBed.inject(FarmContextService).setSelectedFarmId(7);
    const fixture = TestBed.createComponent(MobileHome);
    fixture.detectChanges();
    http.expectOne(r => r.url.includes('/api/priorities')).flush([item(4), item(2, 'SOILING_MODERATE'), item(1), item(3)]);
    fixture.detectChanges();
    const rows = fixture.nativeElement.querySelectorAll('.mh-item');
    expect(rows.length).toBe(3);
    expect(rows[0].textContent).toContain('(1, 1)');
    expect(rows[1].textContent).toContain('Soiling moderate');
  });

  it('shows the all-clear message when nothing needs repair', () => {
    TestBed.inject(FarmContextService).setSelectedFarmId(7);
    const fixture = TestBed.createComponent(MobileHome);
    fixture.detectChanges();
    http.expectOne(r => r.url.includes('/api/priorities')).flush([]);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.mh-empty-title')).toBeTruthy();
  });

  it('does not request priorities for technicians', () => {
    localStorage.setItem('auth_role', 'TECHNICIAN');
    TestBed.inject(FarmContextService).setSelectedFarmId(7);
    const fixture = TestBed.createComponent(MobileHome);
    fixture.detectChanges();
    http.expectNone(r => r.url.includes('/api/priorities'));
    expect(fixture.componentInstance.actions[3].link).toBe('/reports');
  });

  it('formats defect names', () => {
    const fixture = TestBed.createComponent(MobileHome);
    expect(fixture.componentInstance.defectName('DIODE_FAILURE')).toBe('Diode failure');
  });
});
