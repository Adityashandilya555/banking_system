import { Component, OnInit, inject } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { BankApi } from '../core/bank-api.service';
import { Account, Txn } from '../core/models';
import { errorMessage } from '../core/auth.interceptor';
import { HumanizePipe } from '../core/humanize.pipe';

@Component({
  standalone: true,
  imports: [CurrencyPipe, DatePipe, FormsModule, RouterLink, HumanizePipe],
  template: `
    <div class="page-head">
      <div>
        <h1>My accounts</h1>
        @if (accounts.length) {
          <p>Total balance <strong>{{ total() | currency:'INR' }}</strong> across {{ openCount() }} open
            {{ openCount() === 1 ? 'account' : 'accounts' }}.</p>
        }
      </div>
      <div class="inline">
        <select [(ngModel)]="newType" name="t" aria-label="Account type"><option value="SAVINGS">Savings</option><option value="CURRENT">Current</option></select>
        <button class="primary" (click)="open()" [disabled]="busy">Open account</button>
      </div>
    </div>
    @if (error) { <p class="error" role="alert">{{ error }}</p> }

    <div class="grid">
      @for (a of accounts; track a.id) {
        <button type="button" class="account {{ a.type }} {{ a.status }}" [class.selected]="a.id === selected?.id"
                [attr.aria-pressed]="a.id === selected?.id" (click)="select(a)">
          <span class="account-top">{{ a.type | humanize }} <span class="status">{{ a.status | humanize }}</span></span>
          <span class="acno">{{ a.accountNumber }}</span>
          <span class="bal">{{ a.balance | currency:'INR' }}</span>
          <span class="account-note">{{ a.type === 'SAVINGS' ? a.interestRate + '% a year, paid monthly' : 'For everyday spending' }}</span>
        </button>
      } @empty {
        <p class="empty">You don't have an account yet. Choose Savings or Current, then select Open account.</p>
      }
    </div>

    @if (selected) {
      <section class="card">
        <div class="card-head">
          <div><h2>Recent activity</h2><p class="sub">{{ selected.type | humanize }} account <span class="mono">{{ selected.accountNumber }}</span></p></div>
          <a [routerLink]="['/statement', selected.id]">Full statement</a>
        </div>
        <table>
          <thead><tr><th>Date</th><th>Type</th><th>Description</th><th class="r">Amount</th><th class="r">Balance</th></tr></thead>
          <tbody>
            @for (t of mini; track t.id) {
              <tr>
                <td>{{ t.createdAt | date:'d MMM, HH:mm' }}</td><td>{{ t.type | humanize }}</td><td>{{ t.description }}</td>
                <td class="r" [class.neg]="isDebit(t)" [class.pos]="!isDebit(t)">{{ isDebit(t) ? '−' : '+' }}{{ t.amount | currency:'INR' }}</td>
                <td class="r">{{ t.balanceAfter | currency:'INR' }}</td>
              </tr>
            } @empty { <tr><td colspan="5" class="muted">No transactions yet. Money paid in at a branch or sent to you appears here.</td></tr> }
          </tbody>
        </table>
      </section>
    }
  `,
})
export class DashboardComponent implements OnInit {
  private api = inject(BankApi);
  accounts: Account[] = []; mini: Txn[] = []; selected: Account | null = null;
  newType: 'SAVINGS' | 'CURRENT' = 'SAVINGS'; error = ''; busy = false;

  ngOnInit() { this.load(); }
  load() {
    this.api.myAccounts().subscribe({
      next: a => { this.accounts = a; if (!this.selected && a.length) this.select(a[0]); },
      error: e => (this.error = errorMessage(e)),
    });
  }
  select(a: Account) { this.selected = a; this.api.miniStatement(a.id).subscribe(t => (this.mini = t)); }
  open() {
    this.busy = true; this.error = '';
    this.api.openAccount(this.newType).subscribe({
      next: () => { this.busy = false; this.selected = null; this.load(); },
      error: e => { this.busy = false; this.error = errorMessage(e); },
    });
  }
  notClosed() { return this.accounts.filter(a => a.status !== 'CLOSED'); }
  openCount() { return this.notClosed().length; }
  total() { return this.notClosed().reduce((s, a) => s + Number(a.balance), 0); }
  isDebit(t: Txn) { return t.type === 'WITHDRAWAL' || t.type === 'TRANSFER_OUT'; }
}
