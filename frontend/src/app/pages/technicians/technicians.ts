import { Component, OnInit, NgZone, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ClarityModule } from '@clr/angular';
import { TechnicianService } from '../../services/technician.service';
import { AuthService } from '../../services/auth.service';
import { Technician } from '../../models/technician.model';
import { TranslatePipe } from '../../pipes/translate.pipe';

@Component({
  selector: 'app-technicians',
  standalone: true,
  imports: [CommonModule, FormsModule, ClarityModule, TranslatePipe],
  templateUrl: './technicians.html',
  styleUrl: './technicians.scss'
})
export class Technicians implements OnInit {
  items: Technician[] = [];
  isLoading = false;
  errorMessage = '';
  isAdmin = false;
  editingId: number | null = null;
  form: Technician = this.blank();

  constructor(
    private service: TechnicianService,
    private authService: AuthService,
    private ngZone: NgZone,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    this.isAdmin = this.authService.getRole() === 'ADMIN';
    this.load();
  }

  private blank(): Technician {
    return { name: '', company: '', email: '', phone: '', area: '', specialties: '', rating: null, notes: '', active: true };
  }

  load(): void {
    this.isLoading = true;
    this.service.list().subscribe({
      next: (data) => {
        this.ngZone.run(() => {
          this.items = data;
          this.isLoading = false;
          this.cdr.detectChanges();
        });
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.isLoading = false;
          this.errorMessage = typeof error.error === 'string' ? error.error : 'Failed to load technicians.';
          this.cdr.detectChanges();
        });
      }
    });
  }

  edit(t: Technician): void {
    this.editingId = t.id ?? null;
    this.form = { ...t };
  }

  reset(): void {
    this.editingId = null;
    this.form = this.blank();
  }

  save(): void {
    this.errorMessage = '';
    if (!this.form.name || !this.form.name.trim()) {
      this.errorMessage = 'Name is required';
      return;
    }
    const call = this.editingId !== null
      ? this.service.update(this.editingId, this.form)
      : this.service.create(this.form);
    call.subscribe({
      next: () => {
        this.reset();
        this.load();
      },
      error: (error) => {
        this.ngZone.run(() => {
          this.errorMessage = typeof error.error === 'string' ? error.error : (error.error?.message || 'Failed to save.');
          this.cdr.detectChanges();
        });
      }
    });
  }

  remove(t: Technician): void {
    if (t.id === undefined) return;
    this.service.delete(t.id).subscribe({ next: () => this.load() });
  }
}
