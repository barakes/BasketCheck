import { amount, branches, inBranches, priceRange, shekels, size, step } from './format';

describe('how prices and amounts are written', () => {
  it('writes shekels with two decimals', () => {
    expect(shekels(6.5)).toBe('6.50');
    expect(shekels(1234)).toBe('1,234.00');
  });

  it('writes one price, or a range when the branches differ', () => {
    expect(priceRange(6.9, 6.9)).toBe('6.90');
    expect(priceRange(6.5, 7.1)).toBe('6.50 עד 7.10');
  });

  it('writes a size only when the chain gave one', () => {
    expect(size(1, 'ליטר')).toBe('1 ליטר');
    expect(size(1.5, 'ליטר')).toBe('1.5 ליטר');
    expect(size(null, 'יחידה')).toBe('יחידה');
    expect(size(500, null)).toBe('');
  });

  it('steps by half a kilo for products sold by weight', () => {
    expect(step(true)).toBe(0.5);
    expect(step(false)).toBe(1);
    expect(amount(1.5, true)).toBe('1.5 ק״ג');
    expect(amount(2, false)).toBe('2');
  });

  it('says how many branches in Hebrew', () => {
    expect(branches(1)).toBe('סניף אחד');
    expect(branches(4)).toBe('4 סניפים');
    expect(inBranches(1)).toBe('בסניף אחד שלכם');
    expect(inBranches(3)).toBe('ב־3 סניפים שלכם');
  });
});
