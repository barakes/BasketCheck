import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Store } from '../core/api';
import { toApi } from '../core/http';
import { MyStores } from '../core/my-stores';
import { StoresPage, byCity } from './stores-page';

const s = (id: number, chainName: string, name: string, city: string): Store => ({
  id,
  chainId: 'x',
  chainName,
  name,
  address: null,
  city,
});

const all = [
  s(1, 'שופרסל', 'דיל קריית ים', 'קריית ים'),
  s(2, 'רמי לוי', "צ'ק פוסט", 'חיפה'),
  s(3, 'אושר עד', 'חיפה', 'חיפה'),
  s(4, 'שופרסל', 'נשר', 'נשר'),
];

describe('choosing my branches', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [StoresPage],
      providers: [provideRouter([]), provideHttpClient(withInterceptors([toApi])), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
    localStorage.clear();
  });

  async function open(stores: Store[]) {
    const fixture = TestBed.createComponent(StoresPage);
    http.expectOne('/api/stores').flush(stores);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  it('groups the branches by city, Haifa first, then by chain', () => {
    const groups = byCity(all);
    expect(groups.map((g) => g.city)).toEqual(['חיפה', 'קריית ים', 'נשר']);
    expect(groups[0].stores.map((x) => x.chainName)).toEqual(['אושר עד', 'רמי לוי']);
  });

  it('shows every branch, and keeps the ones I tick', async () => {
    const { fixture, page } = await open(all);
    expect(page.querySelectorAll('input[type=checkbox]').length).toBe(4);
    expect(page.textContent).toContain('עוד לא נבחרו סניפים');

    const boxes = page.querySelectorAll<HTMLInputElement>('input[type=checkbox]');
    boxes[0].click();
    boxes[1].click();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(TestBed.inject(MyStores).ids()).toEqual([3, 2]);
    expect(page.textContent).toContain('נבחרו 2 סניפים');
  });

  it('says so when the branches can’t be loaded, and tries again', async () => {
    const fixture = TestBed.createComponent(StoresPage);
    http.expectOne('/api/stores').flush('down', { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
    fixture.detectChanges();
    const page = fixture.nativeElement as HTMLElement;
    expect(page.textContent).toContain('לא הצלחנו לטעון את הסניפים');

    page.querySelector<HTMLButtonElement>('.error button')!.click();
    http.expectOne('/api/stores').flush(all);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelectorAll('input[type=checkbox]').length).toBe(4);
  });
});
