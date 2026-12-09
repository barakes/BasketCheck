import { TestBed } from '@angular/core/testing';
import { Product } from './api';
import { MAX_ITEMS, MyBasket } from './my-basket';
import { MAX_STORES, MyStores } from './my-stores';

const product = (id: number, weighted = false): Product => ({
  id,
  code: String(7290000000000 + id),
  barcode: true,
  name: `מוצר ${id}`,
  manufacturer: null,
  quantity: 1,
  unit: 'יחידה',
  weighted,
  minPrice: 5,
  maxPrice: 6,
  storeCount: 2,
  promotions: [],
});

describe('my branches', () => {
  afterEach(() => localStorage.clear());

  it('are chosen and unchosen, and kept in the browser', () => {
    const mine = TestBed.inject(MyStores);
    mine.toggle(3);
    mine.toggle(7);
    mine.toggle(3);
    expect(mine.ids()).toEqual([7]);
    expect(JSON.parse(localStorage.getItem('basketcheck.stores')!)).toEqual([7]);
  });

  it('come back on the next visit', () => {
    localStorage.setItem('basketcheck.stores', '[4,9]');
    expect(TestBed.inject(MyStores).ids()).toEqual([4, 9]);
  });

  it('are at most ten', () => {
    const mine = TestBed.inject(MyStores);
    for (let id = 1; id <= MAX_STORES + 2; id++) mine.toggle(id);
    expect(mine.count()).toBe(MAX_STORES);
    expect(mine.full()).toBe(true);
  });

  it('forget a branch that no longer exists', () => {
    localStorage.setItem('basketcheck.stores', '[4,9]');
    const mine = TestBed.inject(MyStores);
    mine.keepOnly([1, 2, 9]);
    expect(mine.ids()).toEqual([9]);
  });

  it('survive something broken in the browser’s storage', () => {
    localStorage.setItem('basketcheck.stores', '{not json');
    expect(TestBed.inject(MyStores).ids()).toEqual([]);
    localStorage.setItem('basketcheck.stores', '["a"]');
    TestBed.resetTestingModule();
    expect(TestBed.inject(MyStores).ids()).toEqual([]);
  });
});

describe('my list', () => {
  afterEach(() => localStorage.clear());

  it('adds a product, and one more of it on the next tap', () => {
    const list = TestBed.inject(MyBasket);
    list.add(product(1), '1 ליטר');
    list.add(product(1), '1 ליטר');
    expect(list.items()).toEqual([
      { productId: 1, name: 'מוצר 1', size: '1 ליטר', weighted: false, quantity: 2 },
    ]);
  });

  it('goes up and down by half a kilo for products sold by weight', () => {
    const list = TestBed.inject(MyBasket);
    list.add(product(2, true), '');
    list.add(product(2, true), '');
    expect(list.quantityOf(2)).toBe(1.5);
    list.change(2, -0.5);
    expect(list.quantityOf(2)).toBe(1);
  });

  it('drops a product when its quantity reaches zero', () => {
    const list = TestBed.inject(MyBasket);
    list.add(product(1), '');
    list.change(1, -1);
    expect(list.count()).toBe(0);
  });

  it('is kept in the browser, and cleared on request', () => {
    TestBed.inject(MyBasket).add(product(1), '');
    TestBed.resetTestingModule();
    const again = TestBed.inject(MyBasket);
    expect(again.quantityOf(1)).toBe(1);
    again.clear();
    expect(JSON.parse(localStorage.getItem('basketcheck.basket')!)).toEqual([]);
  });

  it('holds at most a hundred products', () => {
    const list = TestBed.inject(MyBasket);
    for (let id = 1; id <= MAX_ITEMS + 1; id++) list.add(product(id), '');
    expect(list.count()).toBe(MAX_ITEMS);
  });
});
