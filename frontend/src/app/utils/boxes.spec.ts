import { describe, it, expect } from 'vitest';
import { parseBoxes, boxStyle } from './boxes';

describe('parseBoxes', () => {
  it('parses several boxes with confidence', () => {
    expect(parseBoxes('10,20,110,220,0.9;1,2,3,4,0.5')).toEqual([
      { x1: 10, y1: 20, x2: 110, y2: 220, confidence: 0.9 },
      { x1: 1, y1: 2, x2: 3, y2: 4, confidence: 0.5 },
    ]);
  });

  it('accepts boxes without confidence', () => {
    expect(parseBoxes('1,2,3,4')[0].confidence).toBeNull();
  });

  it('skips malformed entries and handles empty input', () => {
    expect(parseBoxes('a,b,c,d;1,2,3;5,6,7,8,0.1')).toHaveLength(1);
    expect(parseBoxes('')).toEqual([]);
    expect(parseBoxes(null)).toEqual([]);
    expect(parseBoxes(undefined)).toEqual([]);
  });
});

describe('boxStyle', () => {
  it('converts pixels to percentages of the image', () => {
    expect(boxStyle({ x1: 100, y1: 50, x2: 300, y2: 150, confidence: null }, 400, 200))
      .toEqual({ left: 25, top: 25, width: 50, height: 50 });
  });

  it('clamps boxes that stick out and tolerates flipped corners', () => {
    const s = boxStyle({ x1: 500, y1: 250, x2: -20, y2: -10, confidence: null }, 400, 200);
    expect(s).toEqual({ left: 0, top: 0, width: 100, height: 100 });
  });

  it('returns an empty box while the image size is unknown', () => {
    expect(boxStyle({ x1: 1, y1: 1, x2: 2, y2: 2, confidence: null }, 0, 0)).toEqual({ left: 0, top: 0, width: 0, height: 0 });
  });
});
