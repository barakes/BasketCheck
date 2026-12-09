import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { Api, Comparison, Product } from '../core/api';
import { amount, branches, inBranches, priceRange, shekels, size, step } from '../core/format';
import { MAX_ITEMS, MyBasket } from '../core/my-basket';
import { MyStores } from '../core/my-stores';
import { WAKING, slowAfter } from '../core/slow';
import { ComparisonView } from './comparison';

const SEARCH_DELAY_MS = 300;

@Component({
  selector: 'app-basket-page',
  imports: [RouterLink, ComparisonView],
  templateUrl: './basket-page.html',
  styleUrl: './basket-page.css',
})
export class BasketPage {
  protected readonly basket = inject(MyBasket);
  protected readonly stores = inject(MyStores);
  private readonly api = inject(Api);

  protected readonly maxItems = MAX_ITEMS;
  protected readonly waking = WAKING;
  protected readonly priceRange = priceRange;
  protected readonly size = size;
  protected readonly amount = amount;
  protected readonly step = step;
  protected readonly shekels = shekels;
  protected readonly branches = branches;
  protected readonly inBranches = inBranches;

  // ---- search ----
  protected readonly query = signal('');
  protected readonly results = signal<Product[] | null>(null);
  protected readonly searching = signal(false);
  protected readonly searchFailed = signal(false);
  private timer: ReturnType<typeof setTimeout> | undefined;
  private running: Subscription | undefined;

  // ---- comparison ----
  protected readonly answer = signal<Comparison | null>(null);
  protected readonly comparing = signal(false);
  protected readonly compareFailed = signal(false);
  /** What the shown answer was for; when the list or branches change, it's out of date. */
  private readonly comparedFor = signal('');
  private readonly current = computed(() =>
    JSON.stringify([this.stores.ids(), this.basket.items().map((i) => [i.productId, i.quantity])]),
  );
  protected readonly stale = computed(() => this.answer() !== null && this.comparedFor() !== this.current());

  protected readonly waiting = computed(() => this.searching() || this.comparing());
  protected readonly slow = slowAfter(this.waiting);

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      clearTimeout(this.timer);
      this.running?.unsubscribe();
    });
  }

  /** Typing searches by itself after a short pause. */
  protected typed(value: string): void {
    this.query.set(value);
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.search(), SEARCH_DELAY_MS);
  }

  /** Enter searches right away. */
  protected search(): void {
    clearTimeout(this.timer);
    this.running?.unsubscribe();
    const q = this.query().trim();
    if (q.length < 2) {
      this.results.set(null);
      this.searching.set(false);
      return;
    }
    this.searching.set(true);
    this.searchFailed.set(false);
    this.running = this.api.search(q, this.stores.ids()).subscribe({
      next: (found) => {
        this.results.set(found);
        this.searching.set(false);
      },
      error: () => {
        this.searchFailed.set(true);
        this.searching.set(false);
      },
    });
  }

  /** "1 ליטר, תנובה": whatever the chain told about it. */
  protected details(product: Product): string {
    return [size(product.quantity, product.unit), product.manufacturer].filter((x) => !!x).join(', ');
  }

  protected add(product: Product): void {
    this.basket.add(product, size(product.quantity, product.unit));
  }

  protected compare(): void {
    const items = this.basket.items().map((i) => ({ productId: i.productId, quantity: i.quantity }));
    const forWhat = this.current();
    this.comparing.set(true);
    this.compareFailed.set(false);
    this.api.compare(this.stores.ids(), items).subscribe({
      next: (answer) => {
        this.answer.set(answer);
        this.comparedFor.set(forWhat);
        this.comparing.set(false);
      },
      error: () => {
        this.compareFailed.set(true);
        this.comparing.set(false);
      },
    });
  }

  protected clear(): void {
    this.basket.clear();
    this.answer.set(null);
  }
}
