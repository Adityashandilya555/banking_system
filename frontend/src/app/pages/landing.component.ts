import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';

// Visual language from the joinhandshake.com token extract: ink #14151c, lime #d3fb52,
// lavender/cyan accents, pill buttons, 40px cards, 150/200/600/1000ms motion.
@Component({
  standalone: true,
  imports: [RouterLink],
  template: `
    <header class="nav">
      <a class="logo" routerLink="/"><span class="mark" aria-hidden="true">◆</span>CoreBank</a>
      <nav class="links" aria-label="Sections">
        <a href="#features">Features</a>
        <a href="#how">How it works</a>
        <a href="#trust">Security</a>
      </nav>
      <div class="nav-cta">
        @if (auth.session(); as s) {
          <a class="btn lime" [routerLink]="s.role === 'ADMIN' ? '/admin' : '/dashboard'">
            Go to {{ s.role === 'ADMIN' ? 'admin console' : 'my accounts' }}</a>
        } @else {
          <a class="btn ghost" routerLink="/login">Sign in</a>
          <a class="btn lime" routerLink="/register">Open an account</a>
        }
      </div>
    </header>

    <section class="hero">
      <div class="hero-copy">
        <h1 class="display">
          <span class="line"><span>Money that </span></span>
          <span class="line"><span>moves <em>right.</em></span></span>
        </h1>
        <p class="lede">Instant transfers, 4% a year on savings, and a statement that tracks every rupee as it moves.
          No fees, and you can never spend more than you have.</p>
        <div class="actions">
          <a class="btn lime lg" routerLink="/register">Open an account</a>
          <a class="btn outline lg" routerLink="/login">Sign in</a>
        </div>
      </div>

      <div class="hero-art" aria-hidden="true">
        <div class="card-bal">
          <div class="row"><span class="acct">Savings <span class="mono">•••• 4821</span></span><span class="tag">Active</span></div>
          <p class="label">Available balance</p>
          <p class="amount">₹1,24,580<span>.00</span></p>
          <svg class="spark" viewBox="0 0 240 60" preserveAspectRatio="none">
            <path d="M0 50 L30 46 L60 48 L90 32 L120 36 L150 22 L180 26 L210 10 L240 14" />
          </svg>
          <p class="label">4% a year, paid monthly</p>
        </div>
        <div class="card-txn">
          <p class="label">Recent activity</p>
          <ul>
            <li><span>Deposit</span><b class="pos">+₹50,000.00</b></li>
            <li><span>Transfer to Ravi</span><b>−₹5,000.00</b></li>
            <li><span>Monthly interest</span><b class="pos">+₹412.50</b></li>
          </ul>
        </div>
        <div class="toast"><span class="check">✓</span>Transfer complete</div>
      </div>
    </section>

    <div class="marquee" aria-hidden="true">
      <div class="track">
        @for (copy of [0, 1]; track copy) {
          <div class="seq">
            @for (w of ticker; track w) { <span>{{ w }}</span><i>◆</i> }
          </div>
        }
      </div>
    </div>

    <section id="features" class="features">
      <div class="head reveal">
        <h2 class="display-2">Everything an account should do. Nothing it shouldn't.</h2>
      </div>
      <div class="bento">
        @for (f of features; track f.title) {
          <article class="feature reveal" [class]="f.tone"><h3>{{ f.title }}</h3><p>{{ f.body }}</p></article>
        }
      </div>
    </section>

    <section class="calc">
      <div class="calc-card reveal">
        <div>
          <h2 class="display-2">See what your savings earn.</h2>
          <p class="calc-note">Savings accounts earn {{ rate }}% a year, paid into your account on the 1st of every month.</p>
          <div class="calc-row"><label for="deposit">Balance you keep</label><span class="calc-deposit">{{ inr(deposit()) }}</span></div>
          <input id="deposit" class="range" type="range" [min]="min" [max]="max" step="5000" [value]="deposit()"
                 [style.--fill]="fill()" [attr.aria-valuetext]="inr(deposit())"
                 (input)="deposit.set(+$any($event.target).value)" />
          <div class="calc-scale" aria-hidden="true"><span>{{ inr(min) }}</span><span>{{ inr(max) }}</span></div>
        </div>
        <div class="calc-out">
          <p class="calc-big"><strong>{{ inr(monthly(), 2) }}</strong> a month</p>
          <p class="calc-year">About <b>{{ inr(yearly()) }}</b> in a year, because each month's interest earns interest too.</p>
        </div>
      </div>
    </section>

    <section id="how" class="how">
      <div class="head reveal">
        <h2 class="display-2">Three steps to your first transfer.</h2>
      </div>
      <ol class="steps">
        @for (s of steps; track s.title; let i = $index) {
          <li class="step reveal">
            <span class="step-n">0{{ i + 1 }}</span>
            <h3>{{ s.title }}</h3>
            <p>{{ s.body }}</p>
          </li>
        }
      </ol>
    </section>

    <section id="trust" class="trust">
      <div class="head reveal">
        <h2 class="display-2">Built like a ledger, not a spreadsheet.</h2>
      </div>
      <div class="facts">
        @for (s of facts; track s.big) {
          <div class="fact reveal"><strong>{{ s.big }}</strong><p>{{ s.body }}</p></div>
        }
      </div>
      <div class="guards reveal">
        <h3>How your money is protected</h3>
        <dl>
          @for (g of safeguards; track g.title) { <div><dt>{{ g.title }}</dt><dd>{{ g.body }}</dd></div> }
        </dl>
        <p class="stack">CoreBank is built with Spring Boot, PostgreSQL and Angular.</p>
      </div>
    </section>

    <section class="final">
      <div class="final-card reveal">
        <svg class="spin" viewBox="0 0 100 100" aria-hidden="true">
          <path d="M50 8v84M8 50h84M20 20l60 60M80 20 20 80" stroke="currentColor" stroke-width="12" stroke-linecap="round" />
        </svg>
        <h2 class="display-2">Your first account is one form away.</h2>
        <a class="btn ink lg" routerLink="/register">Open an account</a>
      </div>
    </section>

    <footer class="foot">
      <span class="logo"><span class="mark" aria-hidden="true">◆</span>CoreBank</span>
      <span class="foot-links"><a routerLink="/login">Sign in</a><a routerLink="/register">Open an account</a></span>
    </footer>
  `,
  styles: `
    /* tokens live in styles.css :root */
    :host { display: block; background: var(--paper); color: var(--ink); font-size: 1.125rem; line-height: 1.4; }
    a { color: inherit; text-decoration: none; }
    a:focus-visible { outline: 2px solid var(--cyan); outline-offset: 3px; border-radius: var(--pill); }
    .mono { font-family: 'Geist Mono', ui-monospace, monospace; font-size: .8125rem; letter-spacing: .02em; }
    .row { display: flex; justify-content: space-between; align-items: center; gap: 1rem; }

    /* type */
    .display, .display-2 { font-stretch: 75%; font-weight: 800; letter-spacing: -.03em; margin: 0; }
    .display { font-size: clamp(3.5rem, 9.5vw, 9rem); line-height: .85; }
    .display-2 { font-size: clamp(2.5rem, 6vw, 5.25rem); line-height: .9; max-width: 15ch; }
    .display em { font-style: normal; color: var(--lime); }
    .line { display: block; overflow: hidden; padding-bottom: .08em; margin-bottom: -.08em; }
    .line > span { display: inline-block; }

    /* buttons */
    .btn { display: inline-flex; align-items: center; gap: .5rem; padding: .75rem 1.25rem; border-radius: var(--pill);
      border: 1px solid transparent; font-weight: 600; font-size: 1rem; line-height: 1; white-space: nowrap;
      transition: background-color var(--fast) var(--ease), color var(--fast) var(--ease),
                  border-color var(--fast) var(--ease), transform var(--base) var(--ease); }
    .btn:hover { transform: translateY(-2px); }
    .btn:active { transform: translateY(0) scale(.97); }
    .btn.lg { padding: 1rem 1.6rem; font-size: 1.125rem; }
    .btn.lime { background: var(--lime); color: var(--ink); }
    .btn.lime:hover { background: #e3ff85; }
    .btn.ghost { color: #fff; }
    .btn.ghost:hover { background: rgba(255, 255, 255, .08); }
    .btn.outline { color: #fff; border-color: rgba(255, 255, 255, .3); }
    .btn.outline:hover { border-color: #fff; background: rgba(255, 255, 255, .06); }
    .btn.ink { background: var(--ink); color: var(--lime); }
    .btn.ink:hover { background: var(--ink-3); }

    /* nav */
    .nav { position: sticky; top: 0; z-index: 20; display: flex; align-items: center; gap: 2rem;
      padding: 1.25rem var(--gutter); background: rgba(20, 21, 28, .82); color: #fff;
      backdrop-filter: blur(14px); -webkit-backdrop-filter: blur(14px); border-bottom: 1px solid transparent; }
    .logo { display: inline-flex; align-items: center; gap: .5rem; font-weight: 800; font-stretch: 75%; font-size: 1.5rem; letter-spacing: -.02em; }
    .mark { color: var(--lime); display: inline-block; transition: transform var(--slow) var(--ease); }
    .logo:hover .mark { transform: rotate(180deg); }
    .links { display: flex; gap: 1.75rem; flex: 1; font-size: 1rem; }
    .links a { color: var(--soft-dk); background: linear-gradient(var(--lime), var(--lime)) 0 100% / 0 1px no-repeat;
      padding-bottom: 2px; transition: color var(--fast) var(--ease), background-size var(--base) var(--ease); }
    .links a:hover { color: #fff; background-size: 100% 1px; }
    .nav-cta { display: flex; gap: .5rem; margin-left: auto; }

    /* hero */
    .hero { position: relative; overflow: hidden; display: grid; grid-template-columns: 1.15fr .85fr; align-items: center;
      gap: 2rem; min-height: calc(100vh - 80px); padding: 4rem var(--gutter) 5rem; color: #fff;
      background: radial-gradient(55% 45% at 88% 18%, rgba(122, 243, 255, .16), transparent 70%),
                  radial-gradient(45% 40% at 70% 95%, rgba(211, 251, 82, .14), transparent 70%), var(--ink); }
    .lede { max-width: 34rem; margin: 2rem 0 2.5rem; font-size: 1.25rem; color: var(--soft-dk); }
    .actions { display: flex; gap: .75rem; flex-wrap: wrap; }
    .hero-art { position: relative; height: 520px; }
    .card-bal, .card-txn { position: absolute; border-radius: var(--r-md); padding: 1.5rem; }
    .card-bal { top: 4%; left: 0; width: min(360px, 88%); background: var(--lime); color: var(--ink); rotate: -4deg; }
    .label { font-size: .875rem; }
    .acct { font-weight: 700; }
    .card-bal .label { margin: 1.25rem 0 .25rem; opacity: .7; }
    .card-bal .label:last-child { margin: .5rem 0 0; }
    .amount { margin: 0; font-size: 3rem; font-weight: 800; font-stretch: 75%; letter-spacing: -.03em; line-height: 1; }
    .amount span { opacity: .45; }
    .tag { font-size: .75rem; font-weight: 600; padding: .2rem .65rem; border-radius: var(--pill); background: var(--ink); color: var(--paper); }
    .spark { display: block; width: 100%; height: 56px; margin-top: 1rem; }
    .spark path { fill: none; stroke: var(--ink); stroke-width: 2.5; stroke-linecap: round; stroke-linejoin: round;
      stroke-dasharray: 320; vector-effect: non-scaling-stroke; }
    .card-txn { top: 50%; right: 0; width: min(330px, 84%); background: var(--paper); color: var(--ink); rotate: 3deg; }
    .card-txn .label { margin: 0 0 .75rem; color: var(--soft); }
    .card-txn ul { list-style: none; margin: 0; padding: 0; }
    .card-txn li { display: flex; justify-content: space-between; gap: 1rem; padding: .7rem 0; border-top: 1px solid var(--lav); font-size: 1rem; }
    .card-txn b { font-weight: 600; font-size: .9375rem; font-variant-numeric: tabular-nums; }
    .card-txn b.pos { color: #0b7a3e; }
    .toast { position: absolute; left: 10%; bottom: 4%; display: inline-flex; align-items: center; gap: .6rem;
      padding: .7rem 1.1rem .7rem .7rem; border-radius: var(--pill); background: var(--cyan); color: var(--ink); font-weight: 600; font-size: 1rem; }
    .check { display: grid; place-items: center; width: 26px; height: 26px; border-radius: 50%; background: var(--ink); color: var(--cyan); font-size: .8125rem; }

    /* marquee */
    .marquee { overflow: hidden; background: var(--lime); border-block: 1px solid var(--ink); padding: 1.1rem 0; }
    .track { display: flex; width: max-content; }
    .seq { display: flex; align-items: center; gap: 2rem; padding-right: 2rem;
      font-size: clamp(1.5rem, 3vw, 2.25rem); font-weight: 800; font-stretch: 75%; letter-spacing: -.02em; }
    .seq i { font-style: normal; font-size: .6em; }

    /* sections */
    .features, .how, .trust { padding: clamp(80px, 10vw, 120px) var(--gutter); scroll-margin-top: 80px; }
    .head { margin-bottom: clamp(48px, 6vw, 80px); }
    .bento { display: grid; grid-template-columns: repeat(6, 1fr); gap: 16px; }
    .feature { grid-column: span 2; min-height: 340px; display: flex; flex-direction: column; justify-content: flex-end;
      padding: 2.5rem; border-radius: var(--r-lg); background: var(--lav);
      transition: transform 300ms var(--ease), border-radius 300ms var(--ease); }
    .feature:nth-child(1), .feature:nth-child(4) { grid-column: span 4; }
    .feature:hover { transform: translateY(-6px); border-radius: var(--r-md); }
    .feature.cyan { background: var(--cyan); }
    .feature.lime { background: var(--lime); }
    .feature.dark { background: var(--ink); color: #fff; }
    .feature h3 { margin: 0 0 .75rem; font-size: clamp(1.75rem, 3vw, 2.5rem); font-weight: 800; font-stretch: 75%; letter-spacing: -.02em; line-height: .95; max-width: 14ch; }
    .feature p { margin: 0; max-width: 34ch; opacity: .78; }

    .calc { padding: 0 var(--gutter) clamp(80px, 10vw, 120px); }
    .calc-card { display: grid; grid-template-columns: 1.2fr 1fr; align-items: center; gap: clamp(32px, 5vw, 80px);
      padding: clamp(32px, 5vw, 64px); border: 1px solid var(--lav); border-radius: var(--r-lg); background: var(--mist); }
    .calc-note { margin: 1.25rem 0 2.5rem; max-width: 40ch; color: var(--soft); }
    .calc-row { display: flex; justify-content: space-between; align-items: baseline; gap: 1rem; }
    .calc-deposit { font-size: 1.5rem; font-weight: 800; font-stretch: 87.5%; font-variant-numeric: tabular-nums; }
    .range { -webkit-appearance: none; appearance: none; display: block; width: 100%; height: 8px; margin: 1.25rem 0 .75rem; padding: 0; border: 0;
      border-radius: var(--pill); cursor: pointer;
      background: linear-gradient(var(--ink), var(--ink)) 0 0 / var(--fill, 20%) 100% no-repeat, var(--lav); }
    .range:focus { box-shadow: none; }
    .range:focus-visible { outline: 2px solid var(--ink); outline-offset: 8px; }
    .range::-webkit-slider-thumb { -webkit-appearance: none; width: 28px; height: 28px; border-radius: 50%;
      background: var(--lime); border: 2px solid var(--ink); transition: transform var(--fast) var(--ease); }
    .range::-moz-range-thumb { width: 24px; height: 24px; border-radius: 50%; background: var(--lime); border: 2px solid var(--ink);
      transition: transform var(--fast) var(--ease); }
    .range:active::-webkit-slider-thumb { transform: scale(1.15); }
    .range:active::-moz-range-thumb { transform: scale(1.15); }
    .calc-scale { display: flex; justify-content: space-between; color: var(--soft); font-size: .875rem; }
    .calc-big { margin: 0; font-size: 1.25rem; font-weight: 600; }
    .calc-big strong { display: block; font-size: clamp(3rem, 7vw, 5.5rem); font-weight: 800; font-stretch: 75%; letter-spacing: -.03em;
      line-height: .9; font-variant-numeric: tabular-nums; }
    .calc-year { margin: 1.25rem 0 0; max-width: 32ch; color: var(--soft); }
    .calc-year b { color: var(--ink); }

    .how { background: var(--mist); }
    .steps { list-style: none; margin: 0; padding: 0; display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; }
    .step { border-top: 1px solid var(--ink); padding-top: 1.5rem; }
    .step-n { display: block; font-size: clamp(4rem, 8vw, 7rem); font-weight: 800; font-stretch: 75%; line-height: .85;
      color: transparent; -webkit-text-stroke: 1.5px var(--ink); transition: color var(--slow) var(--ease); }
    .step:hover .step-n { color: var(--lime); }
    .step h3 { margin: 1.5rem 0 .5rem; font-size: 1.5rem; font-weight: 700; }
    .step p { margin: 0; color: var(--soft); max-width: 32ch; }

    .trust { background: var(--ink); color: #fff; }
    .facts { display: grid; grid-template-columns: repeat(4, 1fr); border-top: 1px solid var(--line-dk); }
    .fact { padding: 2rem 1.5rem 0 0; }
    .fact + .fact { padding-left: 1.5rem; border-left: 1px solid var(--line-dk); }
    .fact strong { display: block; font-size: clamp(3rem, 6vw, 5rem); font-weight: 800; font-stretch: 75%; line-height: .9; color: var(--lime); letter-spacing: -.03em; }
    .fact p { margin: 1rem 0 0; color: var(--soft-dk); font-size: 1rem; }
    .guards { margin-top: clamp(64px, 8vw, 96px); padding-top: 2.5rem; border-top: 1px solid var(--line-dk); }
    .guards h3 { margin: 0 0 2rem; font-size: clamp(1.75rem, 3vw, 2.5rem); font-weight: 800; font-stretch: 75%; letter-spacing: -.02em; line-height: 1; }
    .guards dl { display: grid; grid-template-columns: repeat(3, 1fr); gap: 2rem 2.5rem; margin: 0; }
    .guards dt { font-weight: 700; margin-bottom: .4rem; }
    .guards dd { margin: 0; color: var(--soft-dk); font-size: 1rem; }
    .stack { margin: 2.5rem 0 0; color: var(--soft-dk); font-size: .9375rem; }

    .final { padding: 0 var(--gutter) clamp(80px, 10vw, 120px); background: var(--ink); }
    .final-card { position: relative; overflow: hidden; display: flex; flex-direction: column; align-items: flex-start; gap: 2.5rem;
      padding: clamp(40px, 7vw, 96px); border-radius: var(--r-lg); background: var(--lime); }
    .final-card .display-2 { max-width: 12ch; }
    .spin { position: absolute; right: -4rem; bottom: -6rem; width: clamp(16rem, 30vw, 26rem); color: rgba(20, 21, 28, .08); }

    .foot { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 1rem;
      padding: 2rem var(--gutter); background: var(--ink); color: var(--soft-dk); font-size: .9375rem; border-top: 1px solid var(--line-dk); }
    .foot .logo { color: #fff; font-size: 1.25rem; }
    .foot-links { display: flex; gap: 1.5rem; }
    .foot a:hover { color: var(--lime); }

    /* layout breakpoints (extracted: 768 / 992) */
    @media (max-width: 991px) {
      .hero { grid-template-columns: 1fr; min-height: 0; padding-top: 3rem; }
      .hero-art { height: 480px; max-width: 520px; width: 100%; margin: 0 auto; }
      .facts { grid-template-columns: repeat(2, 1fr); }
      .fact:nth-child(3) { padding-left: 0; border-left: 0; }
      .calc-card { grid-template-columns: 1fr; }
      .guards dl { grid-template-columns: repeat(2, 1fr); }
    }
    @media (max-width: 767px) {
      .links { display: none; }
      .nav { gap: 1rem; padding-block: 1rem; }
      .nav-cta .ghost { display: none; }
      .hero-art { height: 500px; }
      .card-txn { top: 44%; }
      .toast { bottom: 0; left: 4%; }
      .amount { font-size: 2.5rem; }
      .bento, .steps { grid-template-columns: 1fr; }
      .feature, .feature:nth-child(1), .feature:nth-child(4) { grid-column: auto; min-height: 280px; padding: 2rem; }
      .facts, .guards dl { grid-template-columns: 1fr; }
      .fact, .fact + .fact { padding: 1.5rem 0; border-left: 0; border-bottom: 1px solid var(--line-dk); }
    }

    /* motion — only when the viewer hasn't asked for less */
    @media (prefers-reduced-motion: no-preference) {
      .lede, .actions { animation: fade-up var(--slow) var(--ease-out) both; }
      .lede { animation-delay: 350ms; }
      .actions { animation-delay: 450ms; }
      .line > span { animation: rise var(--slower) var(--ease-out) both; }
      .line:nth-child(2) > span { animation-delay: 120ms; }
      .card-bal { animation: pop-in 900ms var(--pop) 300ms both, float 6s ease-in-out 1.2s infinite alternate; }
      .card-txn { animation: pop-in 900ms var(--pop) 500ms both, float 7s ease-in-out 1.4s infinite alternate-reverse; }
      .card-txn li { animation: fade-up 500ms var(--ease-out) both; }
      .card-txn li:nth-child(1) { animation-delay: 900ms; }
      .card-txn li:nth-child(2) { animation-delay: 1050ms; }
      .card-txn li:nth-child(3) { animation-delay: 1200ms; }
      .spark path { animation: draw 1400ms var(--ease) 800ms both; }
      .toast { animation: pop-in 600ms var(--pop) 1600ms both; }
      .track { animation: marquee 32s linear infinite; }
      .marquee:hover .track { animation-play-state: paused; }
      .spin { animation: spin 24s linear infinite; }
      @supports (animation-timeline: view()) {
        .reveal { animation: fade-up linear both; animation-timeline: view(); animation-range: entry 0% entry 55%; }
        .nav { animation: nav-settle linear both; animation-timeline: scroll(root); animation-range: 0 160px; }
      }
    }
    @keyframes rise { from { transform: translateY(105%); } }
    @keyframes fade-up { from { opacity: 0; translate: 0 32px; } }
    @keyframes pop-in { from { opacity: 0; scale: .85; } }
    @keyframes float { to { translate: 0 -14px; } }
    @keyframes draw { from { stroke-dashoffset: 320; } to { stroke-dashoffset: 0; } }
    @keyframes marquee { to { transform: translateX(-50%); } }
    @keyframes spin { to { rotate: 360deg; } }
    @keyframes nav-settle { to { padding-block: .75rem; background-color: rgba(20, 21, 28, .94); border-bottom-color: var(--line-dk); } }
  `,
})
export class LandingComponent {
  auth = inject(AuthService);

  // Savings interest calculator. Same formula as the backend: balance × rate / 100 / 12 each month.
  rate = 4; // ponytail: mirrors the backend's default savings rate; read it from the API if it ever varies
  min = 5000; max = 500000;
  deposit = signal(100000);
  monthly = computed(() => this.deposit() * this.rate / 100 / 12);
  yearly = computed(() => this.deposit() * ((1 + this.rate / 100 / 12) ** 12 - 1));
  fill = computed(() => `${((this.deposit() - this.min) / (this.max - this.min)) * 100}%`);
  inr = (n: number, digits = 0) =>
    n.toLocaleString('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: digits, maximumFractionDigits: digits });

  ticker = ['Savings accounts', 'Current accounts', 'Instant transfers', 'No overdrafts', '4% a year on savings', 'Downloadable statements'];

  features = [
    { tone: 'lav', title: 'Two accounts, one login',
      body: 'A savings account that earns 4% a year, paid monthly, and a current account for everyday spending.' },
    { tone: 'cyan', title: 'Instant transfers',
      body: 'Send money to any CoreBank account number and it arrives straight away. If a transfer can’t finish, your money stays where it was.' },
    { tone: 'lime', title: 'No overdrafts, ever',
      body: 'You can’t spend more than you have. A payment that would take you below zero is stopped before it goes through.' },
    { tone: 'dark', title: 'Statements on demand',
      body: 'See recent activity at a glance, or get a statement for any dates with opening and closing balances, ready to download as a spreadsheet.' },
  ];

  steps = [
    { title: 'Create your profile', body: 'Sign up with your name, email and a username. No paperwork and no branch visit.' },
    { title: 'Open an account', body: 'Choose Savings or Current, or open both. They sit side by side on one dashboard.' },
    { title: 'Move money', body: 'Transfer or withdraw any time, and pay cash in at a branch. Each payment appears on your statement straight away, with your new balance.' },
  ];

  facts = [
    { big: '₹0', body: 'Overdraft. A payment that would take you below zero is blocked automatically.' },
    { big: '1st', body: 'Of every month, interest is paid into your savings account automatically.' },
    { big: '₹0.01', body: 'Balances are kept to the exact paisa, never approximated.' },
    { big: '100%', body: 'Of transactions show your balance right after them, so your statement always adds up.' },
  ];

  safeguards = [
    { title: 'Transfers finish completely or not at all',
      body: 'Both sides of a transfer are saved in one database transaction. If either side fails, neither account changes.' },
    { title: 'One payment at a time',
      body: 'An account is locked while a payment goes through, so two payments can never spend the same money.' },
    { title: 'Balance floor checked twice',
      body: 'The ₹0 limit is checked by the app and again by a database rule, so no payment can slip past it.' },
    { title: 'Interest paid exactly once',
      body: 'Each monthly credit carries a unique reference, so running the interest job again never pays an account twice.' },
    { title: 'Protected sign-in',
      body: 'Passwords are stored as BCrypt hashes, and every request carries a signed session token that is checked against your role.' },
  ];
}
