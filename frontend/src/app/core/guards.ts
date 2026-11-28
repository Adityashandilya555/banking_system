import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from './auth.service';

const roleGuard = (role: 'CUSTOMER' | 'ADMIN'): CanActivateFn => () => {
  const s = inject(AuthService).session();
  return s?.role === role ? true : inject(Router).parseUrl('/login');
};
export const customerGuard = roleGuard('CUSTOMER');
export const adminGuard = roleGuard('ADMIN');
