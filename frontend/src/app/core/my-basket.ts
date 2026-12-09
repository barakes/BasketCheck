import { Injectable, computed, signal } from '@angular/core';
import { Product } from './api';
import { step } from './format';
import { load, save } from './saved';

export const MAX_ITEMS = 100;
const MAX_QUANTITY = 99;
const KEY = 'basketcheck.basket';

/** A product on the list, with what's needed to show it without asking the server. */
export interface ListItem {
  productId: number;
  name: string;
  size: string;
  weighted: boolean;
  quantity: number;
}

const isList = (v: unknown): v is ListItem[] =>
  Array.isArray(v) &&
  v.every(
    (x) =>
      typeof x === 'object' &&
      x !== null &&
      Number.isInteger((x as ListItem).productId) &&
      typeof (x as ListItem).name === 'string' &&
      typeof (x as ListItem).quantity === 'number' &&
      (x as ListItem).quantity > 0,
  );

/** The shopping list, kept in this browser (never on the server). */
@Injectable({ providedIn: 'root' })
export class MyBasket {
  private readonly list = signal<ListItem[]>(load(KEY, [], isList).slice(0, MAX_ITEMS));

  readonly items = this.list.asReadonly();
  readonly count = computed(() => this.list().length);
  readonly full = computed(() => this.list().length >= MAX_ITEMS);

  quantityOf(productId: number): number {
    return this.list().find((i) => i.productId === productId)?.quantity ?? 0;
  }

  /** Adds one more (or half a kilo more) of a product. */
  add(product: Product, size: string): void {
    const there = this.list().find((i) => i.productId === product.id);
    if (there) {
      this.change(product.id, step(there.weighted));
      return;
    }
    if (this.full()) return;
    this.set([
      ...this.list(),
      {
        productId: product.id,
        name: product.name,
        size,
        weighted: product.weighted,
        quantity: 1, // one unit, or one kilo
      },
    ]);
  }

  /** + or − on a line; at zero the product leaves the list. */
  change(productId: number, by: number): void {
    const next = this.list()
      .map((i) =>
        i.productId === productId
          ? { ...i, quantity: Math.min(MAX_QUANTITY, Math.round((i.quantity + by) * 1000) / 1000) }
          : i,
      )
      .filter((i) => i.quantity > 0);
    this.set(next);
  }

  remove(productId: number): void {
    this.set(this.list().filter((i) => i.productId !== productId));
  }

  clear(): void {
    this.set([]);
  }

  private set(items: ListItem[]): void {
    this.list.set(items);
    save(KEY, items);
  }
}
