import { TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { FarmContextService } from './farm-context.service';
import { Farm } from '../models/farm.model';

const farm = (id: number) => ({ id, name: 'F' + id } as Farm);

describe('FarmContextService', () => {
  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
  });

  it('selects the first farm when nothing valid is selected', () => {
    const s = TestBed.inject(FarmContextService);
    s.setFarms([farm(5), farm(6)]);
    expect(s.getSelectedFarmId()).toBe(5);
    expect(localStorage.getItem('selected_farm_id')).toBe('5');
  });

  it('keeps a still-valid stored selection', () => {
    localStorage.setItem('selected_farm_id', '6');
    const s = TestBed.inject(FarmContextService);
    s.setFarms([farm(5), farm(6)]);
    expect(s.getSelectedFarmId()).toBe(6);
  });

  it('replaces a selection that no longer exists', () => {
    localStorage.setItem('selected_farm_id', '99');
    const s = TestBed.inject(FarmContextService);
    s.setFarms([farm(1)]);
    expect(s.getSelectedFarmId()).toBe(1);
  });

  it('emits selection changes', () => {
    const s = TestBed.inject(FarmContextService);
    const seen: (number | null)[] = [];
    s.selectedFarmId$.subscribe(v => seen.push(v));
    s.setSelectedFarmId(3);
    s.setSelectedFarmId(null);
    expect(seen).toEqual([null, 3, null]);
    expect(localStorage.getItem('selected_farm_id')).toBeNull();
  });

  it('clear resets farms and selection', () => {
    const s = TestBed.inject(FarmContextService);
    s.setFarms([farm(1)]);
    s.clear();
    expect(s.getFarms()).toEqual([]);
    expect(s.getSelectedFarmId()).toBeNull();
  });
});
