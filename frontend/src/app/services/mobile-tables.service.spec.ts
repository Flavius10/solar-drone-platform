import { TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { MobileTablesService } from './mobile-tables.service';

describe('MobileTablesService', () => {
  let host: HTMLElement;

  beforeEach(() => {
    TestBed.resetTestingModule();
    host = document.createElement('div');
    host.innerHTML = `
      <clr-datagrid>
        <clr-dg-column><span class="datagrid-column-title"> Panel </span></clr-dg-column>
        <clr-dg-column>Status</clr-dg-column>
        <clr-dg-row><clr-dg-cell>(1,2)</clr-dg-cell><clr-dg-cell>OPEN</clr-dg-cell><clr-dg-cell>extra</clr-dg-cell></clr-dg-row>
        <clr-dg-row><clr-dg-cell>(3,4)</clr-dg-cell><clr-dg-cell>DONE</clr-dg-cell></clr-dg-row>
      </clr-datagrid>`;
  });

  it('labels every cell with its column title', () => {
    TestBed.inject(MobileTablesService).apply(host);
    const cells = host.querySelectorAll('clr-dg-cell');
    expect(cells[0].getAttribute('data-label')).toBe('Panel');
    expect(cells[1].getAttribute('data-label')).toBe('Status');
    expect(cells[2].hasAttribute('data-label')).toBe(false);   // more cells than columns
    expect(cells[3].getAttribute('data-label')).toBe('Panel');
  });

  it('ignores grids without columns', () => {
    const empty = document.createElement('div');
    empty.innerHTML = '<clr-datagrid><clr-dg-row><clr-dg-cell>x</clr-dg-cell></clr-dg-row></clr-datagrid>';
    TestBed.inject(MobileTablesService).apply(empty);
    expect(empty.querySelector('clr-dg-cell')!.hasAttribute('data-label')).toBe(false);
  });

  it('labels cells of plain tables from the header row', () => {
    const t = document.createElement('div');
    t.innerHTML = '<table class="table"><thead><tr><th>ID</th><th> Date </th></tr></thead><tbody><tr><td>INS-1</td><td>2026-10-07</td></tr></tbody></table>';
    TestBed.inject(MobileTablesService).apply(t);
    const tds = t.querySelectorAll('td');
    expect(tds[0].getAttribute('data-label')).toBe('ID');
    expect(tds[1].getAttribute('data-label')).toBe('Date');
  });
});
