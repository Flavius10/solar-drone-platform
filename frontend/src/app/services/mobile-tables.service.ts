import { Injectable, NgZone } from '@angular/core';

/**
 * On phones the Clarity datagrids are shown as stacked cards (see styles.scss). The header row is hidden,
 * so each cell gets a data-label with its column title, shown above the value.
 */
@Injectable({ providedIn: 'root' })
export class MobileTablesService {
  private observer: MutationObserver | null = null;
  private timer: ReturnType<typeof setTimeout> | null = null;

  constructor(private zone: NgZone) {}

  start(): void {
    if (this.observer || typeof MutationObserver === 'undefined') return;
    this.zone.runOutsideAngular(() => {
      this.observer = new MutationObserver(() => this.schedule());
      this.observer.observe(document.body, { childList: true, subtree: true });
      window.addEventListener('resize', () => this.schedule());
      this.schedule();
    });
  }

  private schedule(): void {
    if (this.timer) clearTimeout(this.timer);
    this.timer = setTimeout(() => this.apply(document), 120);
  }

  /** Public for tests. Handles Clarity datagrids and plain <table class="table"> tables. */
  apply(root: ParentNode): void {
    this.applyTables(root);
    this.applyDatagrids(root);
  }

  private applyTables(root: ParentNode): void {
    root.querySelectorAll('table.table').forEach(table => {
      const titles = Array.from(table.querySelectorAll('thead th')).map(th => (th.textContent ?? '').replace(/\s+/g, ' ').trim());
      if (titles.length === 0) return;
      table.querySelectorAll('tbody tr').forEach(row => {
        Array.from(row.children).forEach((cell, i) => {
          const label = titles[i];
          if (label && cell.getAttribute('data-label') !== label) {
            cell.setAttribute('data-label', label);
          }
        });
      });
    });
  }

  private applyDatagrids(root: ParentNode): void {
    root.querySelectorAll('clr-datagrid').forEach(grid => {
      const titles = Array.from(grid.querySelectorAll('clr-dg-column')).map(col => {
        const title = col.querySelector('.datagrid-column-title') ?? col;
        return (title.textContent ?? '').replace(/\s+/g, ' ').trim();
      });
      if (titles.length === 0) return;
      grid.querySelectorAll('clr-dg-row').forEach(row => {
        const cells = Array.from(row.querySelectorAll('clr-dg-cell'));
        cells.forEach((cell, i) => {
          const label = titles[i];
          if (label && cell.getAttribute('data-label') !== label) {
            cell.setAttribute('data-label', label);
          }
        });
      });
    });
  }
}
