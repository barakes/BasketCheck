import { Comparison, StoreBasket } from '../core/api';
import { verdict } from './comparison';

const store = (storeId: number, total: number, missing: number[] = []): StoreBasket => ({
  storeId,
  chainId: 'c' + storeId,
  chainName: 'רשת ' + storeId,
  storeName: 'סניף ' + storeId,
  city: 'חיפה',
  total,
  saving: 0,
  lines: [],
  missing,
});

const pick = (productId: number, storeId: number, total: number) => ({
  productId,
  name: '',
  storeId,
  quantity: 1,
  price: total,
  total,
  promotion: null,
});

describe('what the comparison says', () => {
  it('names the cheapest complete basket, and the saving against the dearest', () => {
    const answer: Comparison = {
      stores: [store(1, 40), store(2, 45.5), store(3, 30, [9])],
      split: { total: 40, picks: [pick(8, 1, 40)], missing: [] },
    };
    const v = verdict(answer);
    expect(v.best?.storeId).toBe(1);
    expect(v.others.map((s) => s.storeId)).toEqual([2, 3]);
    expect(v.saving).toBe(5.5);
    expect(v.splitWorthIt).toBe(false); // all from one branch anyway
  });

  it('suggests several branches only when it is really cheaper', () => {
    const answer: Comparison = {
      stores: [store(1, 40), store(2, 41)],
      split: { total: 37.2, picks: [pick(8, 1, 20), pick(9, 2, 17.2)], missing: [] },
    };
    const v = verdict(answer);
    expect(v.splitWorthIt).toBe(true);
    expect(v.splitSaving).toBe(2.8);
  });

  it('names the branches that are just as cheap', () => {
    const answer: Comparison = {
      stores: [store(1, 5.9), store(2, 5.9), store(3, 5.9), store(4, 6.1), store(5, 5.9, [9])],
      split: { total: 5.9, picks: [pick(8, 1, 5.9)], missing: [] },
    };
    const v = verdict(answer);
    expect(v.best?.storeId).toBe(1);
    expect(v.ties.map((s) => s.storeId)).toEqual([2, 3]); // not 5: it lacks something
  });

  it('has no best when no branch has the whole list', () => {
    const answer: Comparison = {
      stores: [store(1, 20, [9]), store(2, 18, [8])],
      split: { total: 38, picks: [pick(8, 1, 20), pick(9, 2, 18)], missing: [] },
    };
    const v = verdict(answer);
    expect(v.best).toBeNull();
    expect(v.others.length).toBe(2);
    expect(v.splitWorthIt).toBe(true);
  });
});
