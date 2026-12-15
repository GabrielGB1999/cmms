import { useEffect } from 'react';
import {
  ColumnOrderState,
  ColumnSizingState,
  PaginationState,
  SortingState,
  VisibilityState
} from '@tanstack/react-table';

export interface PersistedTableState {
  sorting?: SortingState;
  columnOrder?: ColumnOrderState;
  columnSizing?: ColumnSizingState;
  columnVisibility?: VisibilityState;
  pagination?: PaginationState;
  pageSize?: number;
  pinnedColumns?: string[];
}

export const tableStateKey = (prefix: string) => `${prefix}TableState`;

export const readTableState = (prefix: string): PersistedTableState => {
  try {
    return JSON.parse(localStorage.getItem(tableStateKey(prefix))) ?? {};
  } catch (error) {
    // private mode, blocked storage or a corrupt value: start fresh
    return {};
  }
};

interface UseTableStatePersistProps {
  prefix: string;
  sorting: SortingState;
  columnOrder: ColumnOrderState;
  columnSizing: ColumnSizingState;
  columnVisibility: VisibilityState;
  pagination: PaginationState;
  pinnedColumns: string[];
  // Save the page number too, not only the page size
  persistPageIndex?: boolean;
}

// Saves a table's state to localStorage whenever it changes.
const useTableStatePersist = ({
  prefix,
  sorting,
  columnOrder,
  columnSizing,
  columnVisibility,
  pagination,
  pinnedColumns,
  persistPageIndex = false
}: UseTableStatePersistProps) => {
  useEffect(() => {
    const state: PersistedTableState = {
      sorting,
      columnOrder,
      columnSizing,
      columnVisibility,
      pinnedColumns,
      ...(persistPageIndex
        ? { pagination }
        : { pageSize: pagination.pageSize })
    };
    try {
      localStorage.setItem(tableStateKey(prefix), JSON.stringify(state));
    } catch (error) {
      // storage full or blocked: the table still works, it just won't remember
    }
  }, [
    prefix,
    sorting,
    columnOrder,
    columnSizing,
    columnVisibility,
    pagination,
    pinnedColumns,
    persistPageIndex
  ]);
};

export default useTableStatePersist;
