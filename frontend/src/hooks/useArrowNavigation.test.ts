import { describe, expect, it } from '@jest/globals';
import { gridStep, pickNext } from './useArrowNavigation';

const box = (left: number, top: number, w = 10, h = 10) => ({
  left,
  top,
  right: left + w,
  bottom: top + h
});

//  a  b
//  c     d (lower, far right)
const a = box(0, 0);
const b = box(20, 0);
const c = box(0, 20);
const d = box(60, 25);

it('moves within the row or column first', () => {
  expect(pickNext(a, [a, b, c, d], 'ArrowRight')).toBe(1);
  expect(pickNext(a, [a, b, c, d], 'ArrowDown')).toBe(2);
  expect(pickNext(c, [a, b, c, d], 'ArrowUp')).toBe(0);
  expect(pickNext(c, [a, b, c, d], 'ArrowRight')).toBe(3);
});

it('returns -1 when nothing lies that way', () => {
  expect(pickNext(a, [a, b, c, d], 'ArrowLeft')).toBe(-1);
  expect(pickNext(a, [a, b, c, d], 'ArrowUp')).toBe(-1);
});

it('only counts boxes fully past the edge', () => {
  // A wide grid cell, a filter button above it that starts slightly further
  // left, and a sidebar link to the left: Left must reach the sidebar.
  const cell = box(100, 100, 100, 30);
  const filter = box(90, 50, 60, 30);
  const sidebar = box(0, 120, 60, 30);
  expect(pickNext(cell, [filter, sidebar], 'ArrowLeft')).toBe(1);
});

it('takes the nearest lined-up box even if it sits off to the side', () => {
  // Wide field, then a small checkbox at its left edge, then a wide box below
  const field = box(0, 0, 900, 50);
  const checkbox = box(0, 60, 40, 40);
  const wide = box(0, 120, 900, 50);
  expect(pickNext(field, [wide, checkbox], 'ArrowDown')).toBe(1);
  expect(pickNext(checkbox, [field, wide], 'ArrowDown')).toBe(1);
});

describe('gridStep (CustomDatagrid2 cells)', () => {
  // header row + 2 body rows, 3 columns
  const step = (row: number, col: number, key: string) =>
    gridStep(row, col, key, 3, 3);

  it('moves between cells and rows', () => {
    expect(step(0, 0, 'ArrowDown')).toEqual([1, 0]);
    expect(step(1, 0, 'ArrowRight')).toEqual([1, 1]);
    expect(step(2, 1, 'ArrowUp')).toEqual([1, 1]);
    expect(step(1, 2, 'ArrowLeft')).toEqual([1, 1]);
    expect(step(1, 1, 'Home')).toEqual([1, 0]);
    expect(step(1, 1, 'End')).toEqual([1, 2]);
  });

  it('returns null at the edges so focus can leave the grid', () => {
    expect(step(0, 1, 'ArrowUp')).toBeNull();
    expect(step(2, 1, 'ArrowDown')).toBeNull();
    expect(step(1, 0, 'ArrowLeft')).toBeNull();
    expect(step(1, 2, 'ArrowRight')).toBeNull();
    expect(step(1, 0, 'Home')).toBeNull();
    expect(step(1, 2, 'End')).toBeNull();
  });

  it('leaves the header of an empty grid on Down', () => {
    expect(gridStep(0, 0, 'ArrowDown', 1, 3)).toBeNull();
  });

  it('ignores other keys', () => {
    expect(step(1, 1, 'Enter')).toBeNull();
    expect(step(1, 1, 'a')).toBeNull();
  });
});
