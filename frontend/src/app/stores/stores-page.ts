import { Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, Store } from '../core/api';
import { MAX_STORES, MyStores } from '../core/my-stores';
import { WAKING, slowAfter } from '../core/slow';

/** The cities in the order people around Haifa think of them. */
const CITY_ORDER = ['חיפה', 'קריית אתא', 'קריית ביאליק', 'קריית מוצקין', 'קריית ים', 'עין המפרץ', 'טירת כרמל', 'נשר'];

export interface CityGroup {
  city: string;
  stores: Store[];
}

/** Branches grouped by city, each city's branches by chain then name. */
export function byCity(stores: Store[]): CityGroup[] {
  const groups = new Map<string, Store[]>();
  for (const s of stores) groups.set(s.city, [...(groups.get(s.city) ?? []), s]);
  const rank = (city: string) => {
    const i = CITY_ORDER.indexOf(city);
    return i < 0 ? CITY_ORDER.length : i;
  };
  return [...groups.entries()]
    .sort(([a], [b]) => rank(a) - rank(b) || a.localeCompare(b, 'he'))
    .map(([city, list]) => ({
      city,
      stores: [...list].sort(
        (a, b) => a.chainName.localeCompare(b.chainName, 'he') || a.name.localeCompare(b.name, 'he'),
      ),
    }));
}

@Component({
  selector: 'app-stores-page',
  imports: [RouterLink],
  templateUrl: './stores-page.html',
  styleUrl: './stores-page.css',
})
export class StoresPage {
  protected readonly mine = inject(MyStores);
  protected readonly max = MAX_STORES;
  protected readonly waking = WAKING;

  protected readonly all = signal<Store[] | null>(null);
  protected readonly failed = signal(false);
  protected readonly loading = computed(() => this.all() === null && !this.failed());
  protected readonly slow = slowAfter(this.loading);
  protected readonly groups = computed(() => byCity(this.all() ?? []));

  private readonly api = inject(Api);

  constructor() {
    this.load();
  }

  protected load(): void {
    this.failed.set(false);
    this.all.set(null);
    this.api.stores().subscribe({
      next: (stores) => {
        this.all.set(stores);
        this.mine.keepOnly(stores.map((s) => s.id));
      },
      error: () => this.failed.set(true),
    });
  }
}
