import { Component, OnInit, inject } from '@angular/core';
import { CurrencyPipe, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { BankApi } from '../core/bank-api.service';
import { Statement, Txn } from '../core/models';
import { errorMessage } from '../core/auth.interceptor';
import { HumanizePipe } from '../core/humanize.pipe';

const iso = (d: Date) => d.toISOString().slice(0, 10);

// A sender writes the description on an incoming transfer. A cell starting with = + - @ tab or CR would run as a
// spreadsheet formula when the CSV is opened (quoting doesn't stop it), so prefix it with ' to keep it as text.
const textCell = (v: string | null) => (/^[=+\-@\t\r]/.test(v ?? '') ? `'${v}` : v ?? '');

@Component({
  standalone: true,
  imports: [FormsModule, CurrencyPipe, DatePipe, RouterLink, HumanizePipe],
  template: `
    <a class="back" routerLink="/dashboard">← My accounts</a>
    <div class="page-head">
      <div>
        <h1>Statement</h1>
        @if (st) { <p>{{ st.account.type | humanize }} account <span class="mono">{{ st.account.accountNumber }}</span>, {{ st.account.customerName }}</p> }
      </div>
    </div>
    <div class="card toolbar">
      <label>From <input type="date" name="f" [(ngModel)]="from" /></label>
      <label>To <input type="date" name="t" [(ngModel)]="to" /></label>
      <button class="primary" (click)="load()">View statement</button>
      <button (click)="exportCsv()" [disabled]="!st">Download CSV</button>
    </div>
    @if (error) { <p class="error" role="alert">{{ error }}</p> }
    @if (st) {
      <section class="card">
        <div class="balances">
          <div><span>Opening balance</span><strong>{{ st.openingBalance | currency:'INR' }}</strong></div>
          <div><span>Closing balance</span><strong>{{ st.closingBalance | currency:'INR' }}</strong></div>
        </div>
        <table>
          <thead><tr><th>Date</th><th>Reference</th><th>Type</th><th>Description</th><th>Other account</th>
            <th class="r">Debit</th><th class="r">Credit</th><th class="r">Balance</th></tr></thead>
          <tbody>
            @for (t of st.transactions; track t.id) {
              <tr>
                <td>{{ t.createdAt | date:'d MMM yyyy, HH:mm' }}</td><td class="mono">{{ t.reference }}</td>
                <td>{{ t.type | humanize }}</td><td>{{ t.description }}</td><td class="mono">{{ t.counterpartyAccount ?? '' }}</td>
                <td class="r neg">{{ debit(t) ? (t.amount | currency:'INR') : '' }}</td>
                <td class="r pos">{{ debit(t) ? '' : (t.amount | currency:'INR') }}</td>
                <td class="r">{{ t.balanceAfter | currency:'INR' }}</td>
              </tr>
            } @empty { <tr><td colspan="8" class="muted">No transactions in this period.</td></tr> }
          </tbody>
        </table>
      </section>
    }
  `,
})
export class StatementComponent implements OnInit {
  private api = inject(BankApi);
  private route = inject(ActivatedRoute);
  id = 0; st: Statement | null = null; error = '';
  to = iso(new Date());
  from = iso(new Date(Date.now() - 30 * 86400000));

  ngOnInit() { this.id = Number(this.route.snapshot.paramMap.get('id')); this.load(); }
  load() {
    this.error = '';
    this.api.statement(this.id, this.from, this.to).subscribe({ next: s => (this.st = s), error: e => (this.error = errorMessage(e)) });
  }
  debit(t: Txn) { return t.type === 'WITHDRAWAL' || t.type === 'TRANSFER_OUT'; }
  exportCsv() {
    if (!this.st) return;
    const rows = [['date', 'reference', 'type', 'description', 'counterparty', 'amount', 'balance_after'],
      ...this.st.transactions.map(t => [t.createdAt, t.reference, t.type, textCell(t.description), t.counterpartyAccount ?? '',
        (this.debit(t) ? -t.amount : t.amount).toString(), t.balanceAfter.toString()])];
    const csv = rows.map(r => r.map(c => `"${String(c).replace(/"/g, '""')}"`).join(',')).join('\n');
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    a.download = `statement-${this.st.account.accountNumber}-${this.from}-to-${this.to}.csv`;
    a.click();
    URL.revokeObjectURL(a.href);
  }
}
