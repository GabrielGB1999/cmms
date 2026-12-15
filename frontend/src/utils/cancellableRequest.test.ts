import { expect, it } from '@jest/globals';
import { cancellableFetch } from './cancellableRequest';

// grashjs/cmms e3b504d2 36f3e8ab: a newer request with the same key cancels the older one.
const slow = (signal: AbortSignal, value: string, ms: number) =>
  new Promise<string>((resolve, reject) => {
    const t = setTimeout(() => resolve(value), ms);
    signal.addEventListener('abort', () => {
      clearTimeout(t);
      reject(Object.assign(new Error('aborted'), { name: 'AbortError' }));
    });
  });

it('drops the stale response and leaves loading to the newer request', async () => {
  const results: string[] = [];
  const loading: boolean[] = [];
  const run = (v: string, ms: number) =>
    cancellableFetch(
      'k1',
      (s) => slow(s, v, ms),
      (d) => results.push(d),
      (l) => loading.push(l)
    );
  await Promise.all([run('old', 50), run('new', 5)]);
  expect(results).toEqual(['new']);
  expect(loading).toEqual([true, true, false]);
});

it('does not cancel requests under a different key', async () => {
  const results: string[] = [];
  await Promise.all([
    cancellableFetch('a', (s) => slow(s, 'a', 10), (d) => results.push(d)),
    cancellableFetch('b', (s) => slow(s, 'b', 5), (d) => results.push(d))
  ]);
  expect(results.sort()).toEqual(['a', 'b']);
});

it('rethrows real errors', async () => {
  await expect(
    cancellableFetch('e', () => Promise.reject(new Error('boom')), () => {})
  ).rejects.toThrow('boom');
});
