import { textCell } from './statement.component';

describe('textCell (CSV formula injection, issue #5)', () => {
  it('prefixes cells a spreadsheet would run as formulas', () => {
    for (const v of ['=HYPERLINK("https://evil.example","Claim")', '+1', '-2+3', '@SUM(A1)', '\tx', '\rx']) {
      expect(textCell(v)).toBe(`'${v}`);
    }
  });

  it('leaves ordinary descriptions alone', () => {
    expect(textCell('Rent for May')).toBe('Rent for May');
    expect(textCell('')).toBe('');
    expect(textCell(null)).toBe('');
  });
});
