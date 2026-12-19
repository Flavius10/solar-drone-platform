import { Component, OnInit, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { SystemService, SystemStatus } from '../../services/system.service';
import { TranslatePipe } from '../../pipes/translate.pipe';

@Component({
  selector: 'app-system-status',
  standalone: true,
  imports: [CommonModule, TranslatePipe],
  templateUrl: './system-status.html',
  styleUrl: './system-status.scss'
})
export class SystemStatusPage implements OnInit {
  status: SystemStatus | null = null;
  isLoading = false;
  errorMessage = '';

  constructor(private systemService: SystemService, private ngZone: NgZone, private cdr: ChangeDetectorRef) {}

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.isLoading = true;
    this.errorMessage = '';
    this.systemService.getStatus().subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.status = data;
          this.isLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.isLoading = false;
          this.errorMessage = typeof error.error === 'string' ? error.error : 'Failed to load the system status.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  get countEntries(): { key: string; value: number }[] {
    return this.status ? Object.entries(this.status.counts).map(([key, value]) => ({ key, value })) : [];
  }

  get failing(): number {
    return this.status ? this.status.checks.filter(c => !c.ok).length : 0;
  }
}
