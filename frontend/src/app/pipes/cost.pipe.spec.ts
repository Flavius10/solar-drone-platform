import { describe, it, expect } from 'vitest';
import { CostPipe } from './cost.pipe';

describe('CostPipe', () => {
  const pipe = new CostPipe();

  it('formats USD and EUR with a prefix symbol', () => {
    expect(pipe.transform(12.5, 'USD')).toBe('$12.50');
    expect(pipe.transform(8, 'EUR')).toBe('€8.00');
  });

  it('formats RON with a suffix', () => {
    expect(pipe.transform(45.2, 'RON')).toBe('45.20 RON');
  });

  it('defaults to USD and is case-insensitive', () => {
    expect(pipe.transform(1)).toBe('$1.00');
    expect(pipe.transform(1, 'eur')).toBe('€1.00');
  });

  it('uses the code for unknown currencies', () => {
    expect(pipe.transform(3, 'GBP')).toBe('GBP3.00');
  });

  it('returns a dash for missing amounts but keeps zero', () => {
    expect(pipe.transform(null)).toBe('-');
    expect(pipe.transform(undefined)).toBe('-');
    expect(pipe.transform(0)).toBe('$0.00');
  });
});
