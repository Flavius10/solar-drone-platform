import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { TranslationService } from './translation.service';

describe('TranslationService', () => {
  let http: HttpTestingController;
  let service: TranslationService;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
    service = TestBed.inject(TranslationService);
  });

  it('defaults to Romanian and parses the properties file', () => {
    expect(service.lang).toBe('ro');
    http.expectOne('assets/i18n/ro.properties').flush('# comment\nnav.home=Acasă\nnav.eq=a=b\n\n! other\n');
    expect(service.t('nav.home')).toBe('Acasă');
    expect(service.t('nav.eq')).toBe('a=b');
  });

  it('later duplicate keys win', () => {
    http.expectOne('assets/i18n/ro.properties').flush('k=first\nk=second\n');
    expect(service.t('k')).toBe('second');
  });

  it('returns fallback or key for unknown keys', () => {
    http.expectOne('assets/i18n/ro.properties').flush('a=b');
    expect(service.t('missing')).toBe('missing');
    expect(service.t('missing', 'Fallback')).toBe('Fallback');
  });

  it('switching language reloads, stores choice and notifies listeners', () => {
    http.expectOne('assets/i18n/ro.properties').flush('a=ro');
    let calls = 0;
    service.onChange(() => calls++);
    service.setLanguage('en');
    http.expectOne('assets/i18n/en.properties').flush('a=en');
    expect(service.t('a')).toBe('en');
    expect(localStorage.getItem('axela-lang')).toBe('en');
    expect(calls).toBe(1);
  });
});
