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
        <p class="auth-line">Good to see you again.</p>
      </aside>
      <div class="auth-main">
        <div class="auth-form">
          <h1>Sign in</h1>
          <form (ngSubmit)="submit()" #f="ngForm">
            <label>Username <input name="u" [(ngModel)]="username" required autocomplete="username" /></label>
            <label>Password <input name="p" type="password" [(ngModel)]="password" required autocomplete="current-password" /></label>
            @if (error) { <p class="error" role="alert">{{ error }}</p> }
            <button class="primary" [disabled]="f.invalid || busy">{{ busy ? 'Signing in…' : 'Sign in' }}</button>
          </form>
          <p>New to CoreBank? <a routerLink="/register">Open an account</a></p>
        </div>
      </div>
    </div>
  `,
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  username = ''; password = ''; error = ''; busy = false;

  constructor() {
    const s = this.auth.session();
    if (s) this.router.navigate([s.role === 'ADMIN' ? '/admin' : '/dashboard']);
  }

  submit() {
    this.busy = true; this.error = '';
    this.auth.login(this.username, this.password).subscribe({
      next: s => this.router.navigate([s.role === 'ADMIN' ? '/admin' : '/dashboard']),
      error: e => { this.error = errorMessage(e); this.busy = false; },
    });
  }
}
