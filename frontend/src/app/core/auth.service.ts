import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { tap } from 'rxjs';
import { Session } from './models';

const KEY = 'corebank.session';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  readonly session = signal<Session | null>(this.restore());

  login(username: string, password: string) {
    return this.http.post<Session>('/api/auth/login', { username, password }).pipe(tap(s => this.store(s)));
  }
  register(body: { fullName: string; email: string; phone: string; username: string; password: string }) {
    return this.http.post<Session>('/api/auth/register', body).pipe(tap(s => this.store(s)));
  }
  /** Ends the session on the server too, so a copied token stops working; signs out locally whatever the reply. */
  logout() {
    const token = this.token();
    if (token) this.http.post('/api/auth/logout', {}, { headers: { Authorization: `Bearer ${token}` } }).subscribe({ error: () => {} });
    sessionStorage.removeItem(KEY); this.session.set(null);
  }
  token() { return this.session()?.token ?? null; }

  private store(s: Session) { sessionStorage.setItem(KEY, JSON.stringify(s)); this.session.set(s); }
  private restore(): Session | null {
    try { const raw = sessionStorage.getItem(KEY); return raw ? JSON.parse(raw) : null; } catch { return null; }
  }
}
