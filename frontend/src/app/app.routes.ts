import { Routes } from '@angular/router';
import { BasketPage } from './basket/basket-page';
import { StoresPage } from './stores/stores-page';

export const routes: Routes = [
  { path: '', component: BasketPage, title: 'BasketCheck: הסל שלי' },
  { path: 'branches', component: StoresPage, title: 'BasketCheck: הסניפים שלי' },
  { path: '**', redirectTo: '' },
];
