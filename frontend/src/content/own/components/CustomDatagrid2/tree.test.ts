import { expect, it } from '@jest/globals';
import { flattenTree } from './tree';

// 1 ─ 2 ─ 4
//   └ 3
// 5
const rows = [
  { id: 1, hierarchy: [1] },
  { id: 5, hierarchy: [5] },
  { id: 2, hierarchy: [1, 2] },
  { id: 3, hierarchy: [1, 3] },
  { id: 4, hierarchy: [1, 2, 4] }
];
const ids = (expanded: Record<number, boolean>) =>
  flattenTree(rows, expanded).map((row) => `${row.id}@${row.depth}`);

it('shows only roots when nothing is expanded', () => {
  expect(ids({})).toEqual(['1@0', '5@0']);
});

it('puts children right under their expanded parent', () => {
  expect(ids({ 1: true })).toEqual(['1@0', '2@1', '3@1', '5@0']);
  expect(ids({ 1: true, 2: true })).toEqual(['1@0', '2@1', '4@2', '3@1', '5@0']);
});

it('hides grandchildren of a collapsed parent', () => {
  expect(ids({ 2: true })).toEqual(['1@0', '5@0']);
});
