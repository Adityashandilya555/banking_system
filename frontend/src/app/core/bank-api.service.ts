import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Account, AgentRun, AgentStats, AgentTurn, Customer, InterestRunResult, Overview, Statement, Txn } from './models';

@Injectable({ providedIn: 'root' })
export class BankApi {
  private http = inject(HttpClient);

  // customer
  myAccounts() { return this.http.get<Account[]>('/api/accounts'); }
  openAccount(type: 'SAVINGS' | 'CURRENT') { return this.http.post<Account>('/api/accounts', { type }); }
  miniStatement(id: number, limit = 10) { return this.http.get<Txn[]>(`/api/accounts/${id}/mini-statement`, { params: { limit } }); }
  statement(id: number, from: string, to: string) {
    return this.http.get<Statement>(`/api/accounts/${id}/statement`, { params: { from, to } });
  }
  withdraw(accountId: number, amount: number, description?: string) {
    return this.http.post<Txn>('/api/transactions/withdraw', { accountId, amount, description });
  }
  transfer(fromAccountId: number, toAccountNumber: string, amount: number, description?: string) {
    return this.http.post<Txn>('/api/transactions/transfer', { fromAccountId, toAccountNumber, amount, description });
  }

  // admin
  customers() { return this.http.get<Customer[]>('/api/admin/customers'); }
  onboard(body: { fullName: string; email: string; phone: string; username: string; password: string }) {
    return this.http.post<Customer>('/api/admin/customers', body);
  }
  openAccountFor(customerId: number, type: 'SAVINGS' | 'CURRENT') {
    return this.http.post<Account>(`/api/admin/customers/${customerId}/accounts`, { type });
  }
  allAccounts() { return this.http.get<Account[]>('/api/admin/accounts'); }
  deposit(accountId: number, amount: number, description?: string) {
    return this.http.post<Txn>('/api/admin/deposits', { accountId, amount, description });
  }
  setStatus(id: number, action: 'freeze' | 'unfreeze' | 'close') { return this.http.patch<Account>(`/api/admin/accounts/${id}/${action}`, {}); }
  runInterest(period?: string) {
    const params = period ? new HttpParams().set('period', period) : undefined;
    return this.http.post<InterestRunResult>('/api/admin/interest/run', {}, { params });
  }
  runningBalance(accountId: number) { return this.http.get<Record<string, unknown>[]>(`/api/admin/reports/running-balance/${accountId}`); }
  monthlyInterest(year: number) { return this.http.get<Record<string, unknown>[]>('/api/admin/reports/monthly-interest', { params: { year } }); }
  overview(days: number) { return this.http.get<Overview>('/api/admin/reports/overview', { params: { days } }); }
  topAccounts(n: number, days: number) { return this.http.get<Record<string, unknown>[]>('/api/admin/reports/top-accounts', { params: { n, days } }); }

  // Ask CoreBank agent service (agent/app.py, proxied at /agent)
  ask(question: string) { return this.http.post<AgentRun>('/agent/ask', { question }); }
  agentHistory() { return this.http.get<AgentTurn[]>('/agent/history'); }
  clearAgentHistory() { return this.http.delete<{ deleted: number }>('/agent/history'); }
  agentStats(days: number) { return this.http.get<AgentStats>('/agent/stats', { params: { days } }); }
}
