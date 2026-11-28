import { Pipe, PipeTransform } from '@angular/core';

/** API codes to sentence case: 'TRANSFER_OUT' → 'Transfer out'. */
@Pipe({ name: 'humanize', standalone: true })
export class HumanizePipe implements PipeTransform {
  transform(v: unknown): string {
    const s = String(v ?? '').replace(/_/g, ' ').toLowerCase();
    return s.charAt(0).toUpperCase() + s.slice(1);
  }
}
