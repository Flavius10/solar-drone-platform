import { ChangeDetectorRef } from '@angular/core';
import { describe, it, expect, vi } from 'vitest';
import { TranslatePipe } from './translate.pipe';

describe('TranslatePipe', () => {
  function setup() {
    let listener: () => void = () => {};
    const unsubscribe = vi.fn();
    const translation = {
      t: vi.fn((k: string) => (k === 'a.b' ? 'Salut' : k)),
      onChange: vi.fn((cb: () => void) => { listener = cb; return unsubscribe; }),
    };
    const cdr = { markForCheck: vi.fn() } as unknown as ChangeDetectorRef;
    const pipe = new TranslatePipe(translation as any, cdr);
    return { pipe, translation, cdr, unsubscribe, fire: () => listener() };
  }

  it('translates keys and returns empty string for empty input', () => {
    const { pipe } = setup();
    expect(pipe.transform('a.b')).toBe('Salut');
    expect(pipe.transform('missing')).toBe('missing');
    expect(pipe.transform('')).toBe('');
    expect(pipe.transform(null)).toBe('');
  });

  it('marks the view dirty when the language changes and unsubscribes on destroy', () => {
    const { pipe, cdr, unsubscribe, fire } = setup();
    fire();
    expect((cdr as any).markForCheck).toHaveBeenCalled();
    pipe.ngOnDestroy();
    expect(unsubscribe).toHaveBeenCalled();
  });
});
