import { HttpInterceptorFn } from '@angular/common/http';
import { apiBase } from './api-base';

/** Every call to the API goes to its address (its own on Render, the page's own on your computer). */
export const toApi: HttpInterceptorFn = (request, next) =>
  next(request.url.startsWith('/api/') ? request.clone({ url: apiBase() + request.url }) : request);
