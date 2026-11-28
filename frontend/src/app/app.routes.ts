import { Routes } from '@angular/router';
import { adminGuard, customerGuard } from './core/guards';
import { LoginComponent } from './pages/login.component';
import { RegisterComponent } from './pages/register.component';
import { DashboardComponent } from './pages/dashboard.component';
import { TransactComponent } from './pages/transact.component';
import { StatementComponent } from './pages/statement.component';
import { AdminComponent } from './pages/admin.component';
import { LandingComponent } from './pages/landing.component';
import { AssistantComponent } from './pages/assistant.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { path: 'register', component: RegisterComponent },
  { path: 'dashboard', component: DashboardComponent, canActivate: [customerGuard] },
  { path: 'transact', component: TransactComponent, canActivate: [customerGuard] },
  { path: 'statement/:id', component: StatementComponent, canActivate: [customerGuard] },
  { path: 'assistant', component: AssistantComponent, canActivate: [customerGuard] },
  { path: 'admin', component: AdminComponent, canActivate: [adminGuard] },
  { path: '', pathMatch: 'full', component: LandingComponent },
  { path: '**', redirectTo: 'login' },
];
