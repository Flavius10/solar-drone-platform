export interface DetectionBox {
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  confidence: number | null;
}

/** Parses "x1,y1,x2,y2,conf;x1,..." (pixels) as stored by the backend. Malformed entries are skipped. */
export function parseBoxes(raw: string | null | undefined): DetectionBox[] {
  if (!raw) return [];
  const out: DetectionBox[] = [];
  for (const part of raw.split(';')) {
    const n = part.trim().split(',').map(Number);
    if (n.length < 4 || n.slice(0, 4).some(v => !Number.isFinite(v))) continue;
    out.push({ x1: n[0], y1: n[1], x2: n[2], y2: n[3], confidence: n.length > 4 && Number.isFinite(n[4]) ? n[4] : null });
  }
  return out;
}

/** CSS percentages of a box inside an image of the given natural size. */
export function boxStyle(b: DetectionBox, width: number, height: number): { left: number; top: number; width: number; height: number } {
  if (width <= 0 || height <= 0) return { left: 0, top: 0, width: 0, height: 0 };
  const clamp = (v: number) => Math.max(0, Math.min(100, v));
  const left = clamp((Math.min(b.x1, b.x2) / width) * 100);
  const top = clamp((Math.min(b.y1, b.y2) / height) * 100);
  const right = clamp((Math.max(b.x1, b.x2) / width) * 100);
  const bottom = clamp((Math.max(b.y1, b.y2) / height) * 100);
  return { left, top, width: right - left, height: bottom - top };
}
