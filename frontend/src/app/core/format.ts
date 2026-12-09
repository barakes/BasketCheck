const money = new Intl.NumberFormat('he-IL', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** 6.5 → "6.50" (the ₪ sign is set apart in the page, so the number can be big). */
export function shekels(amount: number): string {
  return money.format(amount);
}

/** A range of prices: "6.50" when they're all the same, "6.50 עד 7.10" when not. */
export function priceRange(min: number, max: number): string {
  return min === max ? shekels(min) : `${shekels(min)} עד ${shekels(max)}`;
}

/** 1.000 + "ליטר" → "1 ליטר"; nothing when the chain didn't say. */
export function size(quantity: number | null, unit: string | null): string {
  if (!unit) return '';
  if (quantity === null || quantity === undefined) return unit;
  const amount = Number.isInteger(quantity) ? String(quantity) : String(Number(quantity.toFixed(3)));
  return `${amount} ${unit}`;
}

/** How much one tap on + or − changes: half a kilo for products sold by weight, one unit otherwise. */
export function step(weighted: boolean): number {
  return weighted ? 0.5 : 1;
}

/** "2", or "1.5 ק״ג" for products sold by weight. */
export function amount(quantity: number, weighted: boolean): string {
  const n = String(Number(quantity.toFixed(3)));
  return weighted ? `${n} ק״ג` : n;
}

/** "סניף אחד", "2 סניפים". */
export function branches(count: number): string {
  return count === 1 ? 'סניף אחד' : `${count} סניפים`;
}

/** Where a product is sold: "בסניף אחד שלכם", "ב־3 סניפים שלכם". */
export function inBranches(count: number): string {
  return count === 1 ? 'בסניף אחד שלכם' : `ב־${count} סניפים שלכם`;
}
