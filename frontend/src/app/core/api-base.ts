/**
 * Where the API is. On your computer, the page and the API share one address (ng serve passes /api on to :8080);
 * on Render they're two services, so the page calls the API's own address (allowed there by FRONTEND_ORIGIN).
 * Render adds a random ending to the name: after the API's first deploy, copy its real address here.
 */
export const API_ON_RENDER = 'https://basketcheck-api.onrender.com';

export function apiBase(hostname = location.hostname): string {
  return hostname === 'localhost' || hostname === '127.0.0.1' ? '' : API_ON_RENDER;
}
