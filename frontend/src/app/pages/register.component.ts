import { Component, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { errorMessage } from '../core/auth.interceptor';

@Component({
  standalone: true,
  imports: [FormsModule, RouterLink],
  template: `
    <div class="auth">
      <aside class="auth-side">
        <a class="brand" routerLink="/"><span aria-hidden="true">◆</span>CoreBank</a>
        <p class="auth-line">One form, then open your first account.</p>
      </aside>
      <div class="auth-main">
        <div class="auth-form">
          <h1>Create your profile</h1>
          <form (ngSubmit)="submit()" #f="ngForm">
            <label>Full name <input name="n" [(ngModel)]="m.fullName" required maxlength="120" autocomplete="name" /></label>
            <label>Email <input name="e" type="email" [(ngModel)]="m.email" required email autocomplete="email" /></label>
            <label><span>Phone <span class="hint">(optional)</span></span>
              <input name="ph" type="tel" [(ngModel)]="m.phone" pattern="^[0-9+\\- ]{7,20}$" autocomplete="tel" /></label>
            <label><span>Username <span class="hint">(3+ characters)</span></span>
              <input name="u" [(ngModel)]="m.username" required minlength="3" autocomplete="username" /></label>
            <label><span>Password <span class="hint">(12+ characters)</span></span>
              <input name="p" type="password" [(ngModel)]="m.password" required minlength="12" autocomplete="new-password" /></label>
            @if (error) { <p class="error" role="alert">{{ error }}</p> }
            <button class="primary" [disabled]="f.invalid || busy">{{ busy ? 'Creating profile…' : 'Create profile' }}</button>
          </form>
          <p>Already have a profile? <a routerLink="/login">Sign in</a></p>
        </div>
      </div>
    </div>
  `,
})
export class RegisterComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  m = { fullName: '', email: '', phone: '', username: '', password: '' };
  error = ''; busy = false;

  submit() {
    this.busy = true; this.error = '';
    this.auth.register(this.m).subscribe({
      next: () => this.router.navigate(['/dashboard']),
      error: e => { this.error = errorMessage(e); this.busy = false; },
    });
  }
}
