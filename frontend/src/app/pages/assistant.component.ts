import { Component, OnInit, inject } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankApi } from '../core/bank-api.service';
import { AgentTurn } from '../core/models';
import { errorMessage } from '../core/auth.interceptor';

/** Ask CoreBank: a read-only assistant backed by the five-agent crew in agent/. Model text is shown as text, never as HTML. */
@Component({
  standalone: true,
  imports: [FormsModule, DatePipe, DecimalPipe],
  template: `
    <div class="page-head">
      <div>
        <h1>Assistant</h1>
        <p>Ask about your accounts, transfers, interest or statements. Answers use your own account data and CoreBank's
          rules. The assistant can't move money for you. Your question and the account details needed to answer it are sent
          to an external AI provider to write the answer. Your conversation is saved for 90 days so you can come back to it.</p>
      </div>
      @if (turns.length && !busy) { <button class="small" (click)="clear()">Clear conversation</button> }
    </div>

    <div class="chat">
      @for (t of turns; track $index) {
        <p class="when">{{ t.at | date:'d MMM, HH:mm' }}</p>
        <p class="q">{{ t.question }}</p>
        <section class="card a">
          @if (t.run.reply.transfer_allowed !== null) {
            <span class="status" [class.ACTIVE]="t.run.reply.transfer_allowed" [class.no]="!t.run.reply.transfer_allowed">
              {{ t.run.reply.transfer_allowed ? 'Transfer allowed' : 'Not allowed' }}</span>
          }
          <p class="answer">{{ t.run.reply.answer }}</p>
          @if (t.run.reply.key_figures.length) {
            <ul class="figures">@for (f of t.run.reply.key_figures; track $index) { <li>{{ f }}</li> }</ul>
          }
          @if (t.run.reply.actions.length) {
            <h2>Next steps</h2>
            <ol class="next">
              @for (a of t.run.reply.actions; track $index) {
                <li><strong>{{ a.step }}</strong><span>{{ a.reason }}</span><span class="sub">Source: {{ a.source }}</span></li>
              }
            </ol>
          }
          <details>
            <summary>How this answer was made</summary>
            @for (s of t.run.steps; track $index) {
              <div class="agent-step">
                <p class="agent-name">{{ s.agent }} <span class="sub">{{ s.seconds }} s</span></p>
                <p class="agent-out">{{ s.output }}</p>
              </div>
            }
            <p class="sub">Reviewer: {{ t.run.reply.reviewer_notes }}</p>
          </details>
          <p class="meta">Answered in {{ t.run.seconds }} s using {{ t.run.model_calls }} model calls
            ({{ t.run.tokens | number }} tokens) with {{ t.run.model }} on {{ t.run.provider }}.</p>
        </section>
      }
      @if (busy) {
        <p class="q">{{ pending }}</p>
        <section class="card a" role="status">
          <div class="progress"></div>
          <p class="sub">Five agents are checking your accounts, the bank's rules and its policies. This usually takes under a minute.</p>
        </section>
      }
      @if (error) { <p class="error" role="alert">{{ error }}</p> }
    </div>

    <form class="ask" (ngSubmit)="send()">
      @if (!turns.length && !busy && !loading) {
        <div class="chips">
          @for (s of suggestions; track s) { <button type="button" class="small" (click)="send(s)">{{ s }}</button> }
        </div>
      }
      <div class="ask-row">
        <input name="q" [(ngModel)]="question" placeholder="Ask about your accounts" maxlength="500" [disabled]="busy" aria-label="Your question" />
        <button class="primary" [disabled]="busy || question.trim().length < 3">Ask</button>
      </div>
    </form>
  `,
  styles: `
    .chat, .ask { max-width: 760px; }
    .when { margin: 0 0 .35rem; color: var(--soft); font-size: .8125rem; }
    .q { display: inline-block; max-width: 100%; margin: 0 0 .75rem; padding: .75rem 1.1rem; border-radius: var(--r-md);
      background: var(--ink); color: var(--paper); }
    .a { margin-bottom: 2rem; }
    .answer { margin: .75rem 0 1rem; font-size: 1.125rem; }
    .status.no { background: var(--neg-soft); color: #8f0d1f; }
    .figures { display: flex; flex-wrap: wrap; gap: .5rem; margin: 0 0 1rem; padding: 0; list-style: none; }
    .figures li { padding: .35rem .75rem; border-radius: var(--pill); background: var(--mist); font-size: .875rem; font-variant-numeric: tabular-nums; }
    .a h2 { margin: 1.25rem 0 .6rem; font-size: 1.125rem; }
    .next { display: flex; flex-direction: column; gap: .75rem; margin: 0; padding-left: 1.25rem; }
    .next span { display: block; }
    details { margin-top: 1.25rem; padding-top: 1rem; border-top: 1px solid var(--lav); }
    summary { cursor: pointer; font-weight: 600; }
    .agent-step { padding: .75rem 0; border-bottom: 1px solid var(--lav); }
    .agent-name { margin: 0 0 .25rem; font-weight: 700; }
    .agent-out { max-height: 16rem; margin: 0; overflow: auto; color: var(--soft); font-size: .875rem; white-space: pre-wrap; }
    .meta { margin: 1rem 0 0; color: var(--soft); font-size: .8125rem; }
    .progress { position: relative; height: 4px; margin: .5rem 0 1rem; overflow: hidden; border-radius: var(--pill); background: var(--lav); }
    .progress::after { content: ''; position: absolute; inset: 0; width: 30%; border-radius: inherit; background: var(--ink);
      animation: slide 1.4s var(--ease) infinite; }
    @keyframes slide { from { translate: -100% 0; } to { translate: 340% 0; } }
    @media (prefers-reduced-motion: reduce) { .progress::after { width: 100%; opacity: .3; animation: none; } }
    .ask { position: sticky; bottom: 0; padding: 1rem 0; background: var(--mist); }
    .chips { display: flex; flex-wrap: wrap; gap: .5rem; }
    .chips button { height: auto; min-height: 34px; padding: .45rem .9rem; text-align: left; white-space: normal; }
    .ask-row { display: flex; gap: .5rem; }
    .ask-row input { flex: 1; min-width: 0; }
  `,
})
export class AssistantComponent implements OnInit {
  private api = inject(BankApi);
  suggestions = ['Can I send ₹5,000 from my savings account?', 'How much interest will I earn this month?',
                 'Why did my balance change in the last 30 days?', 'What happens if my account is frozen?'];
  turns: AgentTurn[] = [];
  question = ''; pending = ''; error = ''; busy = false; loading = true;

  ngOnInit() {
    this.api.agentHistory().subscribe({
      next: turns => { this.turns = turns; this.loading = false; setTimeout(() => window.scrollTo({ top: document.body.scrollHeight })); },
      error: e => { this.error = e?.error?.message ?? 'The assistant service is not reachable right now.'; this.loading = false; },
    });
  }

  send(q = this.question) {
    q = q.trim();
    if (q.length < 3 || this.busy) return;
    this.busy = true; this.error = ''; this.pending = q; this.question = '';
    this.api.ask(q).subscribe({  // the agent keeps the conversation and uses its recent turns as context
      next: run => { this.turns.push({ question: q, run, at: new Date().toISOString() }); this.busy = false; },
      error: e => { this.error = errorMessage(e); this.busy = false; this.question = q; },
    });
  }

  clear() {
    if (!confirm('Clear your saved conversation with the assistant? This cannot be undone.')) return;
    this.api.clearAgentHistory().subscribe({
      next: () => { this.turns = []; this.error = ''; },
      error: e => (this.error = errorMessage(e)),
    });
  }
}
