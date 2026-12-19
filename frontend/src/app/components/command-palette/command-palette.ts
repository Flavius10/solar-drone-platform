import { Component, ElementRef, HostListener, NgZone, ChangeDetectorRef, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { PanelService } from '../../services/panel.service';
import { FarmContextService } from '../../services/farm-context.service';
import { ThemeService } from '../../services/theme.service';
import { TranslationService } from '../../services/translation.service';
import { TranslatePipe } from '../../pipes/translate.pipe';

interface PaletteItem {
  group: 'pages' | 'panels' | 'actions';
  label: string;
  hint?: string;
  run: () => void;
}

@Component({
  selector: 'app-command-palette',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe],
  templateUrl: './command-palette.html',
  styleUrl: './command-palette.scss'
})
export class CommandPalette {
  open = false;
  query = '';
  active = 0;
  items: PaletteItem[] = [];
  panels: { id: number; label: string }[] = [];

  @ViewChild('input') input?: ElementRef<HTMLInputElement>;

  constructor(
    private router: Router,
    private auth: AuthService,
    private panelService: PanelService,
    private farmContext: FarmContextService,
    private theme: ThemeService,
    private translation: TranslationService,
    private ngZone: NgZone,
    private cdr: ChangeDetectorRef
  ) {}

  @HostListener('document:keydown', ['$event'])
  onKey(e: KeyboardEvent): void {
    if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
      e.preventDefault();
      this.toggle();
      return;
    }
    if (!this.open) return;
    if (e.key === 'Escape') {
      this.close();
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      this.active = Math.min(this.active + 1, this.filtered.length - 1);
      this.scrollActive();
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      this.active = Math.max(this.active - 1, 0);
      this.scrollActive();
    } else if (e.key === 'Enter') {
      e.preventDefault();
      this.run(this.filtered[this.active]);
    }
  }

  toggle(): void {
    if (!this.auth.isLoggedIn()) return;
    this.open ? this.close() : this.show();
  }

  show(): void {
    this.query = '';
    this.active = 0;
    this.build();
    this.open = true;
    this.loadPanels();
    setTimeout(() => this.input?.nativeElement.focus(), 0);
  }

  close(): void {
    this.open = false;
  }

  private loadPanels(): void {
    this.farmContext.selectedFarmId$.subscribe().unsubscribe();
    let farmId: number | null = null;
    this.farmContext.selectedFarmId$.subscribe(v => (farmId = v)).unsubscribe();
    this.panelService.getGrid(farmId).subscribe({
      next: (list) => {
        this.ngZone.run(() => {
          this.panels = list.map(p => ({
            id: p.panelId,
            label: `R${p.rowNumber}-C${p.columnNumber}${p.label ? ' ' + p.label : ''}`
          }));
          this.build();
          this.cdr.detectChanges();
        });
      },
      error: () => {}
    });
  }

  private t(key: string): string {
    return this.translation.t(key);
  }

  private build(): void {
    const admin = this.auth.getRole() === 'ADMIN';
    const viewer = this.auth.getRole() === 'VIEWER';
    const go = (path: string) => () => this.router.navigateByUrl(path);
    const pages: PaletteItem[] = [
      { group: 'pages', label: this.t('nav.dashboard'), run: go('/dashboard') },
      { group: 'pages', label: this.t('nav.farmMap'), run: go('/farm-map') },
      ...(viewer ? [] : [
        { group: 'pages' as const, label: this.t('nav.newInspection'), run: go('/new-inspection') },
        { group: 'pages' as const, label: this.t('nav.videoInspection'), run: go('/video-inspection') }
      ]),
      { group: 'pages', label: this.t('nav.reports'), run: go('/reports') },
      { group: 'pages', label: this.t('nav.priorities'), run: go('/priorities') },
      { group: 'pages', label: this.t('nav.maintenance'), run: go('/maintenance') },
      { group: 'pages', label: this.t('nav.technicians'), run: go('/technicians') },
      { group: 'pages', label: this.t('nav.quotes'), run: go('/quotes') },
      { group: 'pages', label: this.t('nav.workOrders'), run: go('/work-orders') },
      { group: 'pages', label: this.t('palette.profile'), run: go('/profile') },
      ...(admin ? [
        { group: 'pages' as const, label: this.t('nav.auditLog'), run: go('/audit-log') },
        { group: 'pages' as const, label: this.t('nav.userManagement'), run: go('/user-management') },
        { group: 'pages' as const, label: this.t('nav.farmManagement'), run: go('/farm-management') },
        { group: 'pages' as const, label: this.t('nav.systemStatus'), run: go('/system-status') }
      ] : [])
    ];
    const panels: PaletteItem[] = this.panels.map(p => ({
      group: 'panels' as const,
      label: p.label,
      hint: this.t('palette.panelHistory'),
      run: () => this.router.navigate(['/panel-history'], { queryParams: { panelId: p.id } })
    }));
    const actions: PaletteItem[] = [
      { group: 'actions', label: this.t('palette.toggleTheme'), run: () => this.theme.toggle() },
      { group: 'actions', label: this.t('palette.switchLanguage'), run: () => this.translation.setLanguage(this.translation.lang === 'ro' ? 'en' : 'ro') },
      { group: 'actions', label: this.t('header.logout'), run: () => this.auth.logout() }
    ];
    this.items = [...pages, ...panels, ...actions];
  }

  get filtered(): PaletteItem[] {
    const q = this.query.trim().toLowerCase();
    const list = q ? this.items.filter(i => i.label.toLowerCase().includes(q)) : this.items.filter(i => i.group !== 'panels');
    return list.slice(0, 40);
  }

  get groups(): { name: string; items: { item: PaletteItem; index: number }[] }[] {
    const out: { name: string; items: { item: PaletteItem; index: number }[] }[] = [];
    this.filtered.forEach((item, index) => {
      let g = out.find(x => x.name === item.group);
      if (!g) {
        g = { name: item.group, items: [] };
        out.push(g);
      }
      g.items.push({ item, index });
    });
    return out;
  }

  onQueryChange(): void {
    this.active = 0;
  }

  run(item: PaletteItem | undefined): void {
    if (!item) return;
    this.close();
    item.run();
  }

  private scrollActive(): void {
    setTimeout(() => document.querySelector('.cp-item.active')?.scrollIntoView({ block: 'nearest' }), 0);
  }
}
