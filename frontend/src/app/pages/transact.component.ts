import { Component, OnInit, inject } from '@angular/core';
import { CurrencyPipe, TitleCasePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Observable } from 'rxjs';
import { BankApi } from '../core/bank-api.service';
import { Account, Txn } from '../core/models';
import { errorMessage } from '../core/auth.interceptor';
import { HumanizePipe } from '../core/humanize.pipe';

type Mode = 'deposit' | 'withdraw' | 'transfer';
const PAST: Record<Mode, string> = { deposit: 'Deposited', withdraw: 'Withdrew', transfer: 'Transferred' };

@Component({
  standalone: true,
  imports: [FormsModule, CurrencyPipe, TitleCasePipe, HumanizePipe],
  template: `
    <div class="page-head">
      <div><h1>Move money</h1><p>Deposit into an account, withdraw from it, or transfer to any CoreBank account number.</p></div>
    </div>
    <div class="tabs">
      @for (m of modes; track m) { <button [class.active]="mode === m" [attr.aria-pressed]="mode === m" (click)="setMode(m)">{{ m | humanize }}</button> }
    </div>
    <div class="card narrow">
      @if (!active().length) {
        <p class="muted">You need an active account first. Open one from Accounts.</p>
      } @else {
        <form (ngSubmit)="submit()" #f="ngForm">
          <label>{{ mode === 'transfer' ? 'From account' : 'Account' }}
            <select name="acc" [(ngModel)]="accountId" required>
              @for (a of active(); track a.id) {
                <option [ngValue]="a.id">{{ a.type | humanize }} {{ a.accountNumber }} ({{ a.balance | currency:'INR' }})</option>
              }
            </select>
          </label>
          @if (mode === 'transfer') {
            <label>To account number <input class="mono" name="to" [(ngModel)]="toAccount" required placeholder="SB0123456789" autocomplete="off" /></label>
          }
          <label>Amount
            <span class="money"><span aria-hidden="true">₹</span><input name="amt" type="number" min="0.01" step="0.01" [(ngModel)]="amount" required inputmode="decimal" /></span>
          </label>
          <label><span>Description <span class="hint">(optional)</span></span><input name="d" [(ngModel)]="description" maxlength="200" /></label>
          @if (overdraft()) { <p class="error" role="alert">That's more than this account's balance of {{ balance() | currency:'INR' }}. Overdrafts aren't allowed.</p> }
          @if (error) { <p class="error" role="alert">{{ error }}</p> }
          @if (done) {
            <p class="ok" role="status">{{ doneVerb }} {{ done.amount | currency:'INR' }}@if (done.counterpartyAccount) { to <span class="mono">{{ done.counterpartyAccount }}</span>}.
              New balance {{ done.balanceAfter | currency:'INR' }}. Reference <span class="mono">{{ done.reference }}</span>.</p>
          }
          <button class="primary" [disabled]="f.invalid || busy || overdraft()">{{ mode | titlecase }}</button>
        </form>
      }
    </div>
  `,
})
export class TransactComponent implements OnInit {
  private api = inject(BankApi);
  modes: Mode[] = ['deposit', 'withdraw', 'transfer'];
  mode: Mode = 'deposit';
  accounts: Account[] = [];
  accountId: number | null = null; toAccount = ''; amount: number | null = null; description = '';
  error = ''; busy = false; done: Txn | null = null; doneVerb = '';

  ngOnInit() { this.reload(); }
  reload() {
    this.api.myAccounts().subscribe(a => {
      this.accounts = a;
      if (this.accountId == null && this.active().length) this.accountId = this.active()[0].id;
    });
  }
  active() { return this.accounts.filter(a => a.status === 'ACTIVE'); }
  setMode(m: Mode) { this.mode = m; this.error = ''; this.done = null; }
  balance() { return Number(this.accounts.find(x => x.id === this.accountId)?.balance ?? 0); }
  overdraft() {
    if (this.mode === 'deposit' || !this.amount) return false;
    return this.accounts.some(x => x.id === this.accountId) && this.amount > this.balance();
  }
  submit() {
    if (this.accountId == null || !this.amount) return;
    this.busy = true; this.error = ''; this.done = null;
    let call: Observable<Txn>;
    if (this.mode === 'deposit') call = this.api.deposit(this.accountId, this.amount, this.description);
    else if (this.mode === 'withdraw') call = this.api.withdraw(this.accountId, this.amount, this.description);
    else call = this.api.transfer(this.accountId, this.toAccount.trim(), this.amount, this.description);
    call.subscribe({
      next: t => { this.done = t; this.doneVerb = PAST[this.mode]; this.busy = false; this.amount = null; this.description = ''; this.reload(); },
      error: e => { this.error = errorMessage(e); this.busy = false; },
    });
  }
}
