import { Injectable, computed, signal } from '@angular/core';
import { load, save } from './saved';

export const MAX_STORES = 10;
const KEY = 'basketcheck.stores';

const isIdList = (v: unknown): v is number[] => Array.isArray(v) && v.every((x) => Number.isInteger(x));

/** The branches the user shops at, kept in this browser. */
@Injectable({ providedIn: 'root' })
export class MyStores {
  private readonly chosen = signal<number[]>(load(KEY, [], isIdList).slice(0, MAX_STORES));

  readonly ids = this.chosen.asReadonly();
  readonly count = computed(() => this.chosen().length);
  readonly full = computed(() => this.chosen().length >= MAX_STORES);

  has(id: number): boolean {
    return this.chosen().includes(id);
  }

  toggle(id: number): void {
    const now = this.chosen();
    if (now.includes(id)) this.set(now.filter((x) => x !== id));
    else if (now.length < MAX_STORES) this.set([...now, id]);
  }

  /** Drops branches that no longer exist (a branch the chains stopped publishing). */
  keepOnly(existing: number[]): void {
    const kept = this.chosen().filter((id) => existing.includes(id));
    if (kept.length !== this.chosen().length) this.set(kept);
  }

  private set(ids: number[]): void {
    this.chosen.set(ids);
    save(KEY, ids);
  }
}
