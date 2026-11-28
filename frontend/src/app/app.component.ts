import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';

const BARE = ['/', '/login', '/register']; // pages that bring their own layout

@Component({
    selector: 'app-root',
    imports: [RouterOutlet, RouterLink],
    template: `
    @if (!bare()) {
      <header class="topbar">
        <a class="brand" routerLink="/"><span aria-hidden="true">◆</span>CoreBank</a>
        @if (auth.session(); as s) {
          <nav aria-label="Main">
            @if (s.role === 'CUSTOMER') {
              <a routerLink="/dashboard" [class.active]="on('/dashboard', '/statement')">Accounts</a>
              <a routerLink="/transact" [class.active]="on('/transact')">Move money</a>
              <a routerLink="/assistant" [class.active]="on('/assistant')">Assistant</a>
            } @else {
              <a routerLink="/admin" [class.active]="on('/admin')">Admin console</a>
            }
          </nav>
          <div class="who">
            <span class="name">{{ s.username }}</span>
            @if (s.role === 'ADMIN') { <span class="role">Admin</span> }
            <button class="ghost small" (click)="logout()">Log out</button>
          </div>
        }
      </header>
    }
    <main [class.container]="!bare()"><router-outlet /></main>
    <p class="demo-note">Demo project, not a real bank. Please don't enter real personal or financial details.</p>
  `
})
export class AppComponent {
  auth = inject(AuthService);
  private router = inject(Router);
  bare = () => BARE.includes(this.router.url.split(/[?#]/)[0]);
  on = (...prefixes: string[]) => prefixes.some(p => this.router.url.startsWith(p));
  logout() { this.auth.logout(); this.router.navigate(['/login']); }
}
