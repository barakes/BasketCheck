import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Api } from './core/api';
import { MyBasket } from './core/my-basket';
import { MyStores } from './core/my-stores';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly basket = inject(MyBasket);
  protected readonly stores = inject(MyStores);

  constructor() {
    // The free server sleeps; start waking it while the user reads the page.
    inject(Api).wake();
  }
}
