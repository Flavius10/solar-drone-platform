import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach, afterEach } from 'vitest';
import { WorkOrders } from './work-orders';

describe('WorkOrders', () => {
  let fixture: ComponentFixture<WorkOrders>;
  let http: HttpTestingController;

  beforeEach(() => {
    // jsdom has no ResizeObserver/IntersectionObserver (used by the Clarity datagrid)
    const Observer = class {
      observe() {}
      unobserve() {}
      disconnect() {}
      takeRecords() { return []; }
    };
    (globalThis as any).ResizeObserver ??= Observer;
    (globalThis as any).IntersectionObserver ??= Observer;
  });

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [WorkOrders],
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(WorkOrders);
  });

  afterEach(() => {
    http.match(() => true);
  });

  it('creates and renders without throwing', async () => {
    expect(fixture.componentInstance).toBeTruthy();
    fixture.detectChanges();
    await fixture.whenStable();
    expect(fixture.nativeElement).toBeTruthy();
  });
});
