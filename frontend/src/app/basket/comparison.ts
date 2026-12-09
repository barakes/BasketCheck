import { Component, computed, input } from '@angular/core';
import { Comparison, StoreBasket } from '../core/api';
import { ListItem } from '../core/my-basket';
import { amount, shekels } from '../core/format';

/** What the comparison says, worked out from the server's answer (no arithmetic on prices here). */
export interface Verdict {
  /** The cheapest branch that has the whole list, if any has. */
  best: StoreBasket | null;
  /** The rest, best first: complete ones, then the ones missing something. */
  others: StoreBasket[];
  /** Other complete baskets at exactly the best's price: as cheap, so the label says so. */
  ties: StoreBasket[];
  /** How much the best saves against the dearest complete basket. */
  saving: number;
  /** Buying in several branches is cheaper than the best one alone. */
  splitWorthIt: boolean;
  splitSaving: number;
}

export function verdict(answer: Comparison): Verdict {
  const complete = answer.stores.filter((s) => s.missing.length === 0);
  const best = complete[0] ?? null;
  const others = answer.stores.filter((s) => s !== best);
  const ties = best ? complete.filter((s) => s !== best && s.total === best.total) : [];
  const dearest = complete.at(-1);
  const saving = best && dearest ? round(dearest.total - best.total) : 0;
  const branchesInSplit = new Set(answer.split.picks.map((p) => p.storeId)).size;
  const splitSaving = best ? round(best.total - answer.split.total) : 0;
  const splitWorthIt =
    branchesInSplit > 1 && answer.split.missing.length === 0 && (best === null || splitSaving > 0);
  return { best, others, ties, saving, splitWorthIt, splitSaving };
}

function round(n: number): number {
  return Math.round(n * 100) / 100;
}

@Component({
  selector: 'app-comparison',
  templateUrl: './comparison.html',
  styleUrl: './comparison.css',
})
export class ComparisonView {
  readonly answer = input.required<Comparison>();
  readonly items = input.required<ListItem[]>();

  protected readonly v = computed(() => verdict(this.answer()));
  protected readonly shekels = shekels;
  protected readonly amount = amount;

  private readonly byId = computed(() => new Map(this.items().map((i) => [i.productId, i])));

  protected nameOf(productId: number): string {
    return this.byId().get(productId)?.name ?? 'מוצר';
  }

  protected weighted(productId: number): boolean {
    return this.byId().get(productId)?.weighted ?? false;
  }

  protected storeOf(storeId: number): StoreBasket | undefined {
    return this.answer().stores.find((s) => s.storeId === storeId);
  }

  /** The split's picks, grouped by branch: what to buy where. */
  protected readonly splitByStore = computed(() => {
    const groups = new Map<
      number,
      { store: StoreBasket | undefined; names: string[]; promotions: string[]; total: number }
    >();
    for (const p of this.answer().split.picks) {
      const g = groups.get(p.storeId) ?? { store: this.storeOf(p.storeId), names: [], promotions: [], total: 0 };
      g.names.push(this.nameOf(p.productId));
      if (p.promotion && !g.promotions.includes(p.promotion)) g.promotions.push(p.promotion);
      g.total = Math.round((g.total + p.total) * 100) / 100;
      groups.set(p.storeId, g);
    }
    return [...groups.values()];
  });
}
