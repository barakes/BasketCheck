import { API_ON_RENDER, apiBase } from './api-base';

describe('where the API is', () => {
  it('is the page’s own address on your computer', () => {
    expect(apiBase('localhost')).toBe('');
    expect(apiBase('127.0.0.1')).toBe('');
  });

  it('is the API’s own address on Render', () => {
    expect(apiBase('basketcheck.onrender.com')).toBe(API_ON_RENDER);
  });
});
