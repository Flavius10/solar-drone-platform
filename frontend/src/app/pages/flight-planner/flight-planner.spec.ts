import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { FlightPlanner } from './flight-planner';
import { FarmContextService } from '../../services/farm-context.service';
import { FlightPlan } from '../../models/insights.model';

const PLAN: FlightPlan = {
  waypoints: [
    { lat: 45.0, lon: 25.0, altitude: 30, heading: 0, lane: 1 },
    { lat: 45.0005, lon: 25.0, altitude: 30, heading: 0, lane: 1 },
    { lat: 45.0005, lon: 25.0001, altitude: 30, heading: 180, lane: 2 },
    { lat: 45.0, lon: 25.0001, altitude: 30, heading: 180, lane: 2 },
  ],
  panels: [
    { lat: 45.0002, lon: 25.00005, row: 1, column: 1, state: 'DEFECT' },
    { lat: 45.0003, lon: 25.00005, row: 1, column: 2, state: 'OK' },
  ],
  lanes: 2, distanceM: 120, durationMin: 0.4, photos: 20, footprintM: 42, photoIntervalM: 6.3,
  batteriesNeeded: 1, focus: 'ALL', focusRows: null, altitude: 30, speed: 5,
};
const BASE = 'http://localhost:8080/api/farms/2/flight-plan';

describe('FlightPlanner', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    localStorage.clear();
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [FlightPlanner],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  function setup() {
    const fixture = TestBed.createComponent(FlightPlanner);
    TestBed.inject(FarmContextService).setSelectedFarmId(2);
    fixture.detectChanges();
    return fixture;
  }

  it('requests a plan for the selected farm with the current parameters', () => {
    setup();
    const req = http.expectOne(r => r.url === BASE);
    expect(req.request.params.get('altitude')).toBe('30');
    expect(req.request.params.get('sideOverlap')).toBe('0.7');
    expect(req.request.params.get('focus')).toBe('ALL');
    req.flush(PLAN);
  });

  it('projects waypoints and panels into the preview', () => {
    const fixture = setup();
    http.expectOne(r => r.url === BASE).flush(PLAN);
    fixture.detectChanges();
    const c = fixture.componentInstance;

    expect(c.path.startsWith('M')).toBe(true);
    expect(c.dots.length).toBe(2);
    expect(c.start).not.toBeNull();
    expect(c.lanesLabels.length).toBe(2);
    // north is up: the second waypoint (further north) has a smaller y than the first
    const [first, second] = c.path.split(/[ML]/).filter(Boolean).map(s => s.split(' ').map(Number));
    expect(second[1]).toBeLessThan(first[1]);
    for (const d of c.dots) {
      expect(d.x).toBeGreaterThanOrEqual(0);
      expect(d.x).toBeLessThanOrEqual(c.viewW);
      expect(d.y).toBeLessThanOrEqual(c.viewH);
    }
    expect(fixture.nativeElement.querySelectorAll('.stat').length).toBe(5);
  });

  it('shows the backend message when there is no plan (e.g. no georeference)', () => {
    const fixture = setup();
    http.expectOne(r => r.url === BASE).flush('Error: Set the farm georeference first.', { status: 400, statusText: 'Bad' });
    fixture.detectChanges();
    expect(fixture.componentInstance.plan).toBeNull();
    expect(fixture.componentInstance.error).toBe('Set the farm georeference first.');
  });

  it('percent setters clamp and convert to fractions', () => {
    const c = setup().componentInstance;
    http.expectOne(r => r.url === BASE).flush(PLAN);
    c.sidePercent = 120;
    expect(c.params.sideOverlap).toBe(0.95);
    c.frontPercent = 60;
    expect(c.params.frontOverlap).toBe(0.6);
    c.frontPercent = -5;
    expect(c.params.frontOverlap).toBe(0);
  });

  it('download asks the export endpoint for a blob in the chosen format', () => {
    const c = setup().componentInstance;
    http.expectOne(r => r.url === BASE).flush(PLAN);
    c.download('kml');
    const req = http.expectOne(r => r.url === BASE + '/export');
    expect(req.request.params.get('format')).toBe('kml');
    expect(req.request.responseType).toBe('blob');
  });

  it('preselects the focus from the query string', async () => {
    TestBed.resetTestingModule();
    await TestBed.configureTestingModule({
      imports: [FlightPlanner],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ focus: 'stale' }) } } }],
    }).compileComponents();
    const fixture = TestBed.createComponent(FlightPlanner);
    TestBed.inject(FarmContextService).setSelectedFarmId(2);
    fixture.detectChanges();
    const req = TestBed.inject(HttpTestingController).expectOne(r => r.url === BASE);
    expect(req.request.params.get('focus')).toBe('STALE');
  });
});
