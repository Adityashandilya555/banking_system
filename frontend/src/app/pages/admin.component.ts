import { Component, OnInit, inject } from '@angular/core';
import { CurrencyPipe, DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankApi } from '../core/bank-api.service';
import { Account, AgentStats, Customer, InterestRunResult, Overview } from '../core/models';
import { errorMessage } from '../core/auth.interceptor';
import { HumanizePipe } from '../core/humanize.pipe';

type Tab = 'overview' | 'accounts' | 'customers' | 'interest' | 'reports';
type Status = 'ACTIVE' | 'FROZEN' | 'CLOSED';
interface DayBar { day: string; deposit: number; transfer: number; withdrawal: number; total: number; }
const FAILURE: Record<string, string> = {
  missing: 'no key set', key_rejected: 'key rejected', no_credits: 'out of credits', busy: 'rate limited', timeout: 'timed out', error: 'other errors',
};

@Component({
    imports: [FormsModule, CurrencyPipe, DatePipe, DecimalPipe, HumanizePipe],
    template: `
    <div class="page-head">
      <div><h1>Admin console</h1><p>Manage customer accounts, run monthly interest and view reports.</p></div>
    </div>
    <div class="tabs">
      @for (t of tabs; track t) { <button [class.active]="tab === t" [attr.aria-pressed]="tab === t" (click)="tab = t">{{ t | humanize }}</button> }
    </div>
    @if (error) { <p class="error" role="alert">{{ error }}</p> }
    @if (msg) { <p class="ok" role="status">{{ msg }}</p> }

    @if (tab === 'overview') {
      <div class="tabs period">
        @for (d of periods; track d) { <button [class.active]="ovDays === d" [attr.aria-pressed]="ovDays === d" (click)="setPeriod(d)">Last {{ d }} days</button> }
      </div>
      @if (ov) {
        <div class="kpis">
          <div class="kpi"><span>Money held</span><strong>{{ ov.moneyHeld | currency:'INR' }}</strong>
            <small>across {{ ov.accountsByStatus.ACTIVE + ov.accountsByStatus.FROZEN }} open accounts</small></div>
          <div class="kpi"><span>Customers</span><strong>{{ ov.customers }}</strong><small>{{ ov.newCustomers }} joined in the last {{ ov.days }} days</small></div>
          <div class="kpi"><span>Money in</span><strong>{{ ov.moneyIn | currency:'INR' }}</strong><small>deposits in the last {{ ov.days }} days</small></div>
          <div class="kpi"><span>Money out</span><strong>{{ ov.moneyOut | currency:'INR' }}</strong><small>withdrawals in the last {{ ov.days }} days</small></div>
          <div class="kpi"><span>Transactions</span><strong>{{ ov.txnCount }}</strong>
            <small>{{ ov.txnVolume | currency:'INR' }} moved, {{ ov.transfers | currency:'INR' }} of it in transfers</small></div>
          <div class="kpi"><span>Interest paid</span><strong>{{ ov.interestThisYear | currency:'INR' }}</strong><small>so far in {{ thisYear }}</small></div>
        </div>
        <div class="overview-grid">
          <section class="card chart">
            <div class="card-head"><h2>Daily activity</h2>
              <ul class="legend"><li class="dep">Deposits</li><li class="tr">Transfers</li><li class="wd">Withdrawals</li></ul></div>
            <div class="bars" role="img" [attr.aria-label]="'Deposits, transfers and withdrawals per day over the last ' + ov.days + ' days'">
              @for (d of dayBars; track d.day) {
                <div class="bar" [title]="(d.day | date:'d MMM') + ': ' + (d.total | currency:'INR')">
                  <i class="dep" [style.height.%]="pct(d.deposit)"></i><i class="tr" [style.height.%]="pct(d.transfer)"></i><i class="wd" [style.height.%]="pct(d.withdrawal)"></i>
                </div>
              }
            </div>
            <div class="axis"><span>{{ dayBars[0].day | date:'d MMM' }}</span><span>Today</span></div>
          </section>
          <div class="side">
            <section class="card">
              <h2>Accounts</h2>
              <div class="stack">@for (s of statuses; track s) { <i class="{{ s }}" [style.width.%]="share(s)"></i> }</div>
              <ul class="stack-legend">
                @for (s of statuses; track s) { <li><span class="status {{ s }}">{{ s | humanize }}</span> {{ ov.accountsByStatus[s] }}</li> }
              </ul>
              <p class="sub">{{ ov.accountsByType.SAVINGS }} savings and {{ ov.accountsByType.CURRENT }} current accounts.</p>
              @if (ov.accountsByStatus.FROZEN) { <button class="link" (click)="tab = 'accounts'">Review frozen accounts</button> }
            </section>
            <section class="card">
              <h2>Assistant</h2>
              @if (agent) {
                <dl class="mini">
                  <div><dt>Questions answered</dt><dd>{{ agent.answered }} of {{ agent.questions }}</dd></div>
                  <div><dt>Typical answer time</dt><dd>{{ agent.median_seconds === null ? 'No answers yet' : agent.median_seconds + ' s' }}</dd></div>
                  <div><dt>Tokens per answer</dt><dd>{{ agent.avg_tokens === null ? '–' : (agent.avg_tokens | number) }}</dd></div>
                </dl>
                @if (failures(); as f) { <p class="sub">Failed: {{ f }}.</p> }
                <p class="sub">{{ agent.key_message }} Model: {{ agent.model }} on {{ agent.provider }}.</p>
              } @else if (agentDown) {
                <p class="sub">The assistant service is not running. Start it from <span class="mono">agent/</span> with
                  <span class="mono">.venv/bin/uvicorn app:app --port 8095</span>.</p>
              } @else { <p class="sub">Loading…</p> }
            </section>
          </div>
        </div>
      }
    }

    @if (tab === 'accounts') {
      @if (depositFor; as d) {
        <section class="card narrow">
          <div class="card-head"><h2>Cash deposit into <span class="mono">{{ d.accountNumber }}</span></h2>
            <button type="button" class="link" (click)="depositFor = null">Cancel</button></div>
          <p class="muted">For cash {{ d.customerName }} paid in at a branch. It shows on their statement as a deposit.</p>
          <form (ngSubmit)="deposit()" #df="ngForm">
            <label>Amount
              <span class="money"><span aria-hidden="true">₹</span><input name="damt" type="number" min="0.01" step="0.01" [(ngModel)]="depAmount" required inputmode="decimal" /></span>
            </label>
            <label><span>Note <span class="hint">(optional)</span></span><input name="ddesc" [(ngModel)]="depNote" maxlength="200" /></label>
            <button class="primary" [disabled]="df.invalid || busyDeposit">Record deposit</button>
          </form>
        </section>
      }
      <section class="card">
        <input class="search" type="search" placeholder="Filter by account number or customer name" aria-label="Filter accounts" [(ngModel)]="filter" />
        <table>
          <thead><tr><th>Account</th><th>Customer</th><th>Type</th><th class="r">Balance</th><th>Status</th><th>Opened</th><th><span class="muted">Actions</span></th></tr></thead>
          <tbody>
            @for (a of filtered(); track a.id) {
              <tr>
                <td class="mono">{{ a.accountNumber }}</td><td>{{ a.customerName }}</td><td>{{ a.type | humanize }}</td>
                <td class="r">{{ a.balance | currency:'INR' }}</td>
                <td><span class="status {{ a.status }}">{{ a.status | humanize }}</span></td>
                <td>{{ a.openedAt | date:'d MMM yyyy' }}</td>
                <td><div class="row-actions">
                  @if (a.status === 'ACTIVE') { <button class="small" (click)="startDeposit(a)">Deposit</button><button class="small" (click)="act(a, 'freeze')">Freeze</button> }
                  @if (a.status === 'FROZEN') { <button class="small" (click)="act(a, 'unfreeze')">Unfreeze</button> }
                  @if (a.status !== 'CLOSED') { <button class="small danger" (click)="act(a, 'close')">Close</button> }
                  <button class="link" (click)="showRunning(a)">Ledger</button>
                </div></td>
              </tr>
            } @empty { <tr><td colspan="7" class="muted">{{ filter ? 'No accounts match that filter.' : 'No accounts yet. They appear here once customers open them.' }}</td></tr> }
          </tbody>
        </table>
      </section>
      @if (running) {
        <section class="card">
          <div class="card-head"><div><h2>Ledger for <span class="mono">{{ runningFor }}</span></h2>
            <p class="sub">Running balance from the SQL window function, beside the balance stored on each entry. The two should always match.</p></div></div>
          <table>
            <thead><tr><th>Date</th><th>Type</th><th class="r">Amount</th><th class="r">Running balance (SQL)</th><th class="r">Stored balance</th></tr></thead>
            <tbody>
              @for (r of running; track $index) {
                <tr><td>{{ $any(r)['created_at'] | date:'d MMM, HH:mm' }}</td><td>{{ r['txn_type'] | humanize }}</td>
                  <td class="r">{{ $any(r)['amount'] | currency:'INR' }}</td>
                  <td class="r">{{ $any(r)['running_balance'] | currency:'INR' }}</td>
                  <td class="r">{{ $any(r)['balance_after'] | currency:'INR' }}</td></tr>
              } @empty { <tr><td colspan="5" class="muted">No transactions on this account yet.</td></tr> }
            </tbody>
          </table>
        </section>
      }
    }

    @if (tab === 'customers') {
      @if (onboarding) {
        <section class="card narrow">
          <div class="card-head"><h2>New customer</h2>
            <button type="button" class="link" (click)="onboarding = false">Cancel</button></div>
          <p class="muted">For a customer onboarded at a branch. Give them the username and temporary password to sign in.</p>
          <form (ngSubmit)="onboard()" #of="ngForm">
            <label>Full name <input name="on" [(ngModel)]="nc.fullName" required maxlength="120" /></label>
            <label>Email <input name="oe" type="email" [(ngModel)]="nc.email" required email /></label>
            <label><span>Phone <span class="hint">(optional)</span></span>
              <input name="oph" type="tel" [(ngModel)]="nc.phone" pattern="^[0-9+\\- ]{7,20}$" /></label>
            <label><span>Username <span class="hint">(3+ characters)</span></span>
              <input name="ou" [(ngModel)]="nc.username" required minlength="3" autocomplete="off" /></label>
            <label><span>Temporary password <span class="hint">(12+ characters)</span></span>
              <input name="op" type="password" [(ngModel)]="nc.password" required minlength="12" autocomplete="new-password" /></label>
            <button class="primary" [disabled]="of.invalid || busyOnboard">{{ busyOnboard ? 'Creating customer…' : 'Create customer' }}</button>
          </form>
        </section>
      }
      <section class="card">
        <div class="card-head"><h2>Customers</h2>
          @if (!onboarding) { <button class="small" (click)="startOnboard()">New customer</button> }</div>
        <table>
          <thead><tr><th>ID</th><th>Name</th><th>Email</th><th>Phone</th><th>Customer since</th><th class="r">Accounts</th><th><span class="muted">Open account</span></th></tr></thead>
          <tbody>
            @for (c of customers; track c.id) {
              <tr><td>{{ c.id }}</td><td>{{ c.fullName }}</td><td>{{ c.email }}</td><td>{{ c.phone }}</td>
                <td>{{ c.createdAt | date:'d MMM yyyy' }}</td><td class="r">{{ countFor(c.id) }}</td>
                <td><div class="row-actions">
                  <button class="small" (click)="openFor(c, 'SAVINGS')">Savings</button><button class="small" (click)="openFor(c, 'CURRENT')">Current</button>
                </div></td></tr>
            } @empty { <tr><td colspan="7" class="muted">No customers yet. Create one here, or they appear after signing up.</td></tr> }
          </tbody>
        </table>
      </section>
    }

    @if (tab === 'interest') {
      <section class="card narrow">
        <div><h2>Run monthly interest</h2>
          <p class="sub">Interest runs automatically at 00:05 on the 1st of each month for the month before.
            Running it again is safe: each account is credited at most once per month.</p></div>
        <label><span>Month <span class="hint">(leave empty for last month)</span></span>
          <input type="month" [(ngModel)]="period" [max]="thisMonth" placeholder="YYYY-MM" /></label>
        <button class="primary" (click)="runInterest()">Run interest</button>
        @if (interestResult) {
          <p class="ok" role="status">
            @if (interestResult.accountsCredited) {
              Credited {{ interestResult.totalInterest | currency:'INR' }} to {{ interestResult.accountsCredited }}
              {{ interestResult.accountsCredited === 1 ? 'account' : 'accounts' }} for {{ interestResult.period }}.
            } @else {
              No accounts were due interest for {{ interestResult.period }}. Each account is credited once per month.
            }
          </p>
        }
      </section>
    }

    @if (tab === 'reports') {
      <section class="card">
        <div class="card-head"><h2>Top accounts by transaction volume</h2>
          <div class="inline">Top <input type="number" [(ngModel)]="topN" min="1" class="tiny" aria-label="Number of accounts" />
            over the last <input type="number" [(ngModel)]="days" min="1" class="tiny" aria-label="Number of days" /> days
            <button class="small" (click)="loadTop()">Update</button></div></div>
        <table>
          <thead><tr><th>Rank</th><th>Account</th><th>Customer</th><th>Type</th><th class="r">Transactions</th><th class="r">Volume</th></tr></thead>
          <tbody>
            @for (r of top; track $index) {
              <tr><td>{{ r['rnk'] }}</td><td class="mono">{{ r['account_number'] }}</td><td>{{ r['full_name'] }}</td>
                <td>{{ r['account_type'] | humanize }}</td><td class="r">{{ r['txn_count'] }}</td>
                <td class="r">{{ $any(r)['volume'] | currency:'INR' }}</td></tr>
            } @empty { <tr><td colspan="6" class="muted">No transactions in this period.</td></tr> }
          </tbody>
        </table>
      </section>
      <section class="card">
        <div class="card-head"><h2>Monthly interest</h2>
          <div class="inline">Year <input type="number" [(ngModel)]="year" class="tiny" aria-label="Year" />
            <button class="small" (click)="loadInterest()">Update</button></div></div>
        <table>
          <thead><tr><th>Month</th><th>Account</th><th>Customer</th><th class="r">Interest</th><th class="r">Month total</th></tr></thead>
          <tbody>
            @for (r of interestRows; track $index) {
              <tr><td>{{ r['txn_month'] }}</td><td class="mono">{{ r['account_number'] }}</td><td>{{ r['full_name'] }}</td>
                <td class="r">{{ $any(r)['interest'] | currency:'INR' }}</td><td class="r">{{ $any(r)['month_total'] | currency:'INR' }}</td></tr>
            } @empty { <tr><td colspan="5" class="muted">No interest credited in {{ year }}.</td></tr> }
          </tbody>
        </table>
      </section>
    }
  `
})
export class AdminComponent implements OnInit {
  private api = inject(BankApi);
  tabs: Tab[] = ['overview', 'accounts', 'customers', 'interest', 'reports'];
  tab: Tab = 'overview';
  periods = [7, 30, 90]; ovDays = 30; thisYear = new Date().getFullYear();
  statuses: Status[] = ['ACTIVE', 'FROZEN', 'CLOSED'];
  ov: Overview | null = null; dayBars: DayBar[] = []; maxDay = 1;
  agent: AgentStats | null = null; agentDown = false;
  accounts: Account[] = []; customers: Customer[] = []; filter = '';
  running: Record<string, unknown>[] | null = null; runningFor = '';
  thisMonth = `${new Date().getFullYear()}-${String(new Date().getMonth() + 1).padStart(2, '0')}`; // no future months
  period = ''; interestResult: InterestRunResult | null = null;
  top: Record<string, unknown>[] = []; topN = 5; days = 30;
  interestRows: Record<string, unknown>[] = []; year = new Date().getFullYear();
  error = ''; msg = '';
  onboarding = false; busyOnboard = false; nc = { fullName: '', email: '', phone: '', username: '', password: '' };
  depositFor: Account | null = null; depAmount: number | null = null; depNote = ''; busyDeposit = false;

  ngOnInit() { this.loadAll(); this.loadTop(); this.loadInterest(); this.loadOverview(); }

  setPeriod(days: number) { this.ovDays = days; this.loadOverview(); }
  loadOverview() {
    this.api.overview(this.ovDays).subscribe({ next: o => { this.ov = o; this.buildDays(o); }, error: e => (this.error = errorMessage(e)) });
    this.api.agentStats(this.ovDays).subscribe({ next: s => { this.agent = s; this.agentDown = false; },
                                                 error: () => { this.agent = null; this.agentDown = true; } });
  }
  /** One bar per day, oldest first; days with no activity stay at zero. Days are the database's (UTC) dates. */
  private buildDays(o: Overview) {
    const bars = new Map<string, DayBar>();
    for (let i = o.days - 1; i >= 0; i--) {
      const day = new Date(Date.now() - i * 86400000).toISOString().slice(0, 10);
      bars.set(day, { day, deposit: 0, transfer: 0, withdrawal: 0, total: 0 });
    }
    for (const r of o.daily) {
      const b = bars.get(r.day);
      const key = r.txnType === 'DEPOSIT' ? 'deposit' : r.txnType === 'WITHDRAWAL' ? 'withdrawal' : r.txnType === 'TRANSFER_OUT' ? 'transfer' : null;
      if (b && key) { b[key] += Number(r.amount); b.total += Number(r.amount); }
    }
    this.dayBars = [...bars.values()];
    this.maxDay = Math.max(1, ...this.dayBars.map(b => b.total));
  }
  pct(amount: number) { return (amount / this.maxDay) * 100; }
  share(s: Status) {
    const total = this.statuses.reduce((n, k) => n + (this.ov?.accountsByStatus[k] ?? 0), 0);
    return total ? ((this.ov?.accountsByStatus[s] ?? 0) / total) * 100 : 0;
  }
  failures() {
    return Object.entries(this.agent?.errors ?? {}).map(([k, n]) => `${n} ${FAILURE[k] ?? k}`).join(', ');
  }
  loadAll() {
    this.api.allAccounts().subscribe({ next: a => (this.accounts = a), error: e => (this.error = errorMessage(e)) });
    this.api.customers().subscribe(c => (this.customers = c));
  }
  filtered() {
    const f = this.filter.trim().toLowerCase();
    return f ? this.accounts.filter(a => a.accountNumber.toLowerCase().includes(f) || a.customerName.toLowerCase().includes(f)) : this.accounts;
  }
  countFor(cid: number) { return this.accounts.filter(a => a.customerId === cid).length; }
  act(a: Account, action: 'freeze' | 'unfreeze' | 'close') {
    if (action === 'close' && !confirm(`Close ${a.accountNumber}? This cannot be undone.`)) return;
    this.error = ''; this.msg = '';
    this.api.setStatus(a.id, action).subscribe({
      next: u => { this.msg = `${u.accountNumber} is now ${u.status.toLowerCase()}.`; this.loadAll(); this.loadOverview(); },
      error: e => (this.error = errorMessage(e)),
    });
  }
  startOnboard() { this.onboarding = true; this.nc = { fullName: '', email: '', phone: '', username: '', password: '' }; this.error = ''; this.msg = ''; }
  onboard() {
    this.busyOnboard = true; this.error = ''; this.msg = '';
    this.api.onboard(this.nc).subscribe({
      next: c => { this.msg = `Created customer ${c.fullName}. They sign in as ${this.nc.username}.`; this.onboarding = false; this.busyOnboard = false; this.loadAll(); this.loadOverview(); },
      error: e => { this.error = errorMessage(e); this.busyOnboard = false; },
    });
  }
  openFor(c: Customer, type: 'SAVINGS' | 'CURRENT') {
    this.error = ''; this.msg = '';
    this.api.openAccountFor(c.id, type).subscribe({
      next: a => { this.msg = `Opened ${type === 'SAVINGS' ? 'savings' : 'current'} account ${a.accountNumber} for ${c.fullName}.`; this.loadAll(); this.loadOverview(); },
      error: e => (this.error = errorMessage(e)),
    });
  }
  startDeposit(a: Account) { this.depositFor = a; this.depAmount = null; this.depNote = ''; this.error = ''; this.msg = ''; }
  deposit() {
    const a = this.depositFor;
    if (!a || !this.depAmount) return;
    this.busyDeposit = true; this.error = '';
    this.api.deposit(a.id, this.depAmount, this.depNote || undefined).subscribe({
      next: t => { this.msg = `Deposited ${new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' }).format(t.amount)} into ${a.accountNumber}. Reference ${t.reference}.`; this.depositFor = null; this.busyDeposit = false; this.loadAll(); this.loadOverview(); },
      error: e => { this.error = errorMessage(e); this.busyDeposit = false; },
    });
  }
  showRunning(a: Account) { this.runningFor = a.accountNumber; this.api.runningBalance(a.id).subscribe(r => (this.running = r)); }
  runInterest() {
    this.error = '';
    this.api.runInterest(this.period.trim() || undefined).subscribe({
      next: r => { this.interestResult = r; this.loadAll(); this.loadInterest(); this.loadOverview(); },
      error: e => (this.error = errorMessage(e)),
    });
  }
  loadTop() { this.api.topAccounts(this.topN, this.days).subscribe(r => (this.top = r)); }
  loadInterest() { this.api.monthlyInterest(this.year).subscribe(r => (this.interestRows = r)); }
}
