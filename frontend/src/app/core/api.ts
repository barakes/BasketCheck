import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** A branch in the area. */
export interface Store {
  id: number;
  chainId: string;
  chainName: string;
  name: string;
  address: string | null;
  city: string;
}

/** A product that matched a search: its cheapest and dearest price, and in how many branches. */
export interface Product {
  id: number;
  code: string;
  barcode: boolean;
  name: string;
  manufacturer: string | null;
  quantity: number | null;
  unit: string | null;
  weighted: boolean;
  minPrice: number;
  maxPrice: number;
  storeCount: number;
  /** Promotions on it now in my branches, at most two: so it's clear before adding it that four are worth it. */
  promotions: Deal[];
}

export interface Deal {
  description: string;
  chainName: string;
  /** In how many of my branches of that chain. */
  branches: number;
}

/** One product in one branch: price is the shelf price, total is after a promotion when one applies. */
export interface Line {
  productId: number;
  name: string;
  quantity: number;
  price: number;
  total: number;
  regularTotal: number;
  promotion: string | null;
}

/** The basket in one branch; its total doesn't include what's missing there. */
export interface StoreBasket {
  storeId: number;
  chainId: string;
  chainName: string;
  storeName: string;
  city: string;
  total: number;
  /** What this branch's promotions take off the list. */
  saving: number;
  lines: Line[];
  missing: number[];
}

export interface Pick {
  productId: number;
  name: string;
  storeId: number;
  quantity: number;
  price: number;
  total: number;
  promotion: string | null;
}

/** Every branch's basket (best first), and the cheapest way when buying in several. */
export interface Comparison {
  stores: StoreBasket[];
  split: { total: number; picks: Pick[]; missing: number[] };
}

export interface BasketItem {
  productId: number;
  quantity: number;
}

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  stores(): Observable<Store[]> {
    return this.http.get<Store[]>('/api/stores');
  }

  /** By name ("חלב תנו") or barcode; only my branches' prices count. */
  search(q: string, stores: number[]): Observable<Product[]> {
    const params: Record<string, string> = { q };
    if (stores.length) params['stores'] = stores.join(',');
    return this.http.get<Product[]>('/api/products', { params });
  }

  compare(stores: number[], items: BasketItem[]): Observable<Comparison> {
    return this.http.post<Comparison>('/api/basket', { stores, items });
  }

  /** Wakes the free server while the user is still looking at the page. */
  wake(): void {
    this.http.get('/api/health').subscribe({ error: () => {} });
  }
}
