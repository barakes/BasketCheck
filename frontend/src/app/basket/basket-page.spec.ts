import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Comparison, Product } from '../core/api';
import { toApi } from '../core/http';
import { MyBasket } from '../core/my-basket';
import { BasketPage } from './basket-page';

const milk: Product = {
  id: 10,
  code: '7290004131074',
  barcode: true,
  name: 'חלב תנובה 3%',
  manufacturer: 'תנובה',
  quantity: 1,
  unit: 'ליטר',
  weighted: false,
  minPrice: 6.5,
  maxPrice: 7.1,
  storeCount: 2,
  promotions: [],
};

const answer: Comparison = {
  stores: [
    {
      storeId: 3,
      chainId: 'ramilevy',
      chainName: 'רמי לוי',
      storeName: "צ'ק פוסט",
      city: 'חיפה',
      total: 13,
      saving: 0,
      lines: [
        { productId: 10, name: 'חלב תנובה 3%', quantity: 2, price: 6.5, total: 13, regularTotal: 13, promotion: null },
      ],
      missing: [],
    },
    {
      storeId: 1,
      chainId: 'shufersal',
      chainName: 'שופרסל',
      storeName: 'שלי חורב',
      city: 'חיפה',
      total: 14.2,
      saving: 0,
      lines: [],
      missing: [],
    },
  ],
  split: {
    total: 13,
    picks: [{ productId: 10, name: '', storeId: 3, quantity: 2, price: 6.5, total: 13, promotion: null }],
    missing: [],
  },
};

describe('the basket page', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [BasketPage],
      providers: [provideRouter([]), provideHttpClient(withInterceptors([toApi])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  async function open() {
    const fixture = TestBed.createComponent(BasketPage);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  async function search(fixture: { whenStable(): Promise<unknown>; detectChanges(): void }, page: HTMLElement, q: string) {
    const input = page.querySelector<HTMLInputElement>('#q')!;
    input.value = q;
    input.dispatchEvent(new Event('input'));
    page.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('first asks to choose branches', async () => {
    const { page } = await open();
    expect(page.textContent).toContain('קודם, בוחרים סניפים');
    expect(page.querySelector('#q')).toBeNull();
  });

  it('searches in my branches and adds what I pick', async () => {
    localStorage.setItem('basketcheck.stores', '[3,1]');
    const { fixture, page } = await open();

    await search(fixture, page, 'חלב תנו');
    const request = http.expectOne((r) => r.url === '/api/products');
    expect(request.request.params.get('q')).toBe('חלב תנו');
    expect(request.request.params.get('stores')).toBe('3,1');
    request.flush([milk]);
    await fixture.whenStable();
    fixture.detectChanges();

    const found = page.querySelector('.found')!.textContent!.replace(/\s+/g, ' ');
    expect(found).toContain('חלב תנובה 3%');
    expect(found).toContain('1 ליטר, תנובה');
    expect(found).toContain('6.50 עד 7.10 ₪');
    expect(found).toContain('ב־2 סניפים שלכם');

    page.querySelector<HTMLButtonElement>('button.add')!.click();
    page.querySelector<HTMLButtonElement>('button.add')!.click();
    await fixture.whenStable();
    fixture.detectChanges();
    expect(TestBed.inject(MyBasket).quantityOf(10)).toBe(2);
    expect(page.querySelector('.list')!.textContent).toContain('הרשימה (1)');
  });

  it('shows a product’s promotions in my branches', async () => {
    localStorage.setItem('basketcheck.stores', '[3,1]');
    const { fixture, page } = await open();
    await search(fixture, page, 'חלב');
    http.expectOne((r) => r.url === '/api/products').flush([
      { ...milk, promotions: [{ description: 'חלב 2 ב-12', chainName: 'שופרסל', branches: 2 }] },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();
    const deal = page.querySelector('.found .deal')!.textContent!.replace(/\s+/g, ' ').trim();
    expect(deal).toBe('במבצע בשופרסל: חלב 2 ב-12 (2 סניפים)');
  });

  it('says when nothing was found', async () => {
    localStorage.setItem('basketcheck.stores', '[3]');
    const { fixture, page } = await open();
    await search(fixture, page, 'משהו שאין');
    http.expectOne((r) => r.url === '/api/products').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.textContent).toContain('לא מצאנו מוצר כזה');
  });

  it('doesn’t search for a single letter', async () => {
    localStorage.setItem('basketcheck.stores', '[3]');
    const { fixture, page } = await open();
    await search(fixture, page, 'ח');
    http.expectNone((r) => r.url === '/api/products');
  });

  it('compares the list and shows the cheapest branch as a price label', async () => {
    localStorage.setItem('basketcheck.stores', '[3,1]');
    TestBed.inject(MyBasket).add(milk, '1 ליטר');
    TestBed.inject(MyBasket).add(milk, '1 ליטר');
    const { fixture, page } = await open();

    page.querySelector<HTMLButtonElement>('button.compare')!.click();
    const request = http.expectOne('/api/basket');
    expect(request.request.body).toEqual({ stores: [3, 1], items: [{ productId: 10, quantity: 2 }] });
    request.flush(answer);
    await fixture.whenStable();
    fixture.detectChanges();

    const winner = page.querySelector('.winner')!.textContent!.replace(/\s+/g, ' ');
    expect(winner).toContain('רמי לוי');
    expect(winner).toContain('13.00');
    expect(winner).toContain('1.20 ₪ פחות מהסניף היקר');
    expect(page.querySelector('.others')!.textContent).toContain('יקר ב־1.20 ₪');
  });

  it('says “same price” for a branch that ties with the cheapest', async () => {
    localStorage.setItem('basketcheck.stores', '[3,1]');
    TestBed.inject(MyBasket).add(milk, '1 ליטר');
    const { fixture, page } = await open();
    page.querySelector<HTMLButtonElement>('button.compare')!.click();
    const tie: Comparison = {
      ...answer,
      stores: [answer.stores[0], { ...answer.stores[1], total: answer.stores[0].total }],
    };
    http.expectOne('/api/basket').flush(tie);
    await fixture.whenStable();
    fixture.detectChanges();
    const others = page.querySelector('.others')!.textContent!;
    expect(others).toContain('אותו מחיר');
    expect(others).not.toContain('0.00');
  });

  it('shows the promotions used, and what they save', async () => {
    localStorage.setItem('basketcheck.stores', '[3,1]');
    TestBed.inject(MyBasket).add(milk, '1 ליטר');
    const { fixture, page } = await open();
    page.querySelector<HTMLButtonElement>('button.compare')!.click();
    const withDeal: Comparison = {
      ...answer,
      stores: [
        {
          ...answer.stores[0],
          total: 12,
          saving: 1,
          lines: [{ ...answer.stores[0].lines[0], total: 12, promotion: 'חלב 2 ב-12' }],
        },
        answer.stores[1],
      ],
    };
    http.expectOne('/api/basket').flush(withDeal);
    await fixture.whenStable();
    fixture.detectChanges();

    const winner = page.querySelector('.winner')!.textContent!.replace(/\s+/g, ' ');
    expect(winner).toContain('כולל מבצעים שחוסכים 1.00 ₪');
    expect(winner).toContain('במבצע: חלב 2 ב-12');
    expect(page.querySelector('.lines s')!.textContent).toBe('13.00');
  });

  it('marks the answer as out of date when the list changes', async () => {
    localStorage.setItem('basketcheck.stores', '[3,1]');
    TestBed.inject(MyBasket).add(milk, '1 ליטר');
    const { fixture, page } = await open();
    page.querySelector<HTMLButtonElement>('button.compare')!.click();
    http.expectOne('/api/basket').flush(answer);
    await fixture.whenStable();
    fixture.detectChanges();

    TestBed.inject(MyBasket).change(10, 1);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.textContent).toContain('הרשימה או הסניפים השתנו מאז ההשוואה');
  });
});
