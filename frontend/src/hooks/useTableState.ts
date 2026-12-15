import { Dispatch, SetStateAction, useEffect, useState } from 'react';
import {
  ColumnOrderState,
  ColumnSizingState,
  OnChangeFn,
  PaginationState,
  SortingState,
  VisibilityState
} from '@tanstack/react-table';
import useTableStatePersist, { readTableState } from './useTableStatePersist';
import { SearchCriteria, SortDirection } from '../models/owns/page';

export interface TableStateReturn {
  sorting: SortingState;
  setSorting: OnChangeFn<SortingState>;
  pagination: PaginationState;
  setPagination: OnChangeFn<PaginationState>;
  columnOrder: ColumnOrderState;
  setColumnOrder: OnChangeFn<ColumnOrderState>;
  columnSizing: ColumnSizingState;
  setColumnSizing: OnChangeFn<ColumnSizingState>;
  columnVisibility: VisibilityState;
  setColumnVisibility: OnChangeFn<VisibilityState>;
  pinnedColumns: string[];
  setPinnedColumns: (pinnedColumns: string[]) => void;
}

interface UseTableStateProps {
  // localStorage key prefix: `${prefix}TableState`
  prefix: string;
  initialSorting?: SortingState;
  initialPagination?: PaginationState;
  // Remember the page number across visits, not only the page size
  persistPageIndex?: boolean;
  // Server-side tables: pagination and sorting are written into the criteria
  setCriteria?: Dispatch<SetStateAction<SearchCriteria>>;
  // column id -> API sort field; columns missing here don't sort server-side
  fieldMapping?: Record<string, string>;
}

// TanStack Table state for CustomDatagrid2, restored from and saved to
// localStorage, and mirrored into a SearchCriteria for server-side tables.
const useTableState = ({
  prefix,
  initialSorting = [],
  initialPagination = { pageIndex: 0, pageSize: 10 },
  persistPageIndex = false,
  setCriteria,
  fieldMapping = {}
}: UseTableStateProps): TableStateReturn => {
  // Read once, synchronously, so the first render (and fetch) uses it
  const [saved] = useState(() => readTableState(prefix));
  const [sorting, setSorting] = useState<SortingState>(
    saved.sorting?.length ? saved.sorting : initialSorting
  );
  const [pagination, setPagination] = useState<PaginationState>({
    pageIndex:
      (persistPageIndex && saved.pagination?.pageIndex) ||
      initialPagination.pageIndex,
    pageSize:
      saved.pagination?.pageSize ??
      saved.pageSize ??
      initialPagination.pageSize
  });
  const [columnOrder, setColumnOrder] = useState<ColumnOrderState>(
    saved.columnOrder ?? []
  );
  const [columnSizing, setColumnSizing] = useState<ColumnSizingState>(
    saved.columnSizing ?? {}
  );
  const [columnVisibility, setColumnVisibility] = useState<VisibilityState>(
    saved.columnVisibility ?? {}
  );
  const [pinnedColumns, setPinnedColumns] = useState<string[]>(
    Array.isArray(saved.pinnedColumns) ? saved.pinnedColumns : []
  );

  useEffect(() => {
    setCriteria?.((prev) =>
      prev.pageSize === pagination.pageSize &&
      prev.pageNum === pagination.pageIndex
        ? prev
        : {
            ...prev,
            pageSize: pagination.pageSize,
            pageNum: pagination.pageIndex
          }
    );
  }, [pagination]);

  useEffect(() => {
    setCriteria?.((prev) => {
      if (!sorting.length) {
        if (!prev.sortField && !prev.direction) return prev;
        return { ...prev, sortField: undefined, direction: undefined };
      }
      const sortField = fieldMapping[sorting[0].id];
      if (!sortField) return prev;
      const direction: SortDirection = sorting[0].desc ? 'DESC' : 'ASC';
      if (prev.sortField === sortField && prev.direction === direction)
        return prev;
      return { ...prev, sortField, direction };
    });
  }, [sorting]);

  useTableStatePersist({
    prefix,
    sorting,
    columnOrder,
    columnSizing,
    columnVisibility,
    pagination,
    pinnedColumns,
    persistPageIndex
  });

  return {
    sorting,
    setSorting,
    pagination,
    setPagination,
    columnOrder,
    setColumnOrder,
    columnSizing,
    setColumnSizing,
    columnVisibility,
    setColumnVisibility,
    pinnedColumns,
    setPinnedColumns
  };
};

export default useTableState;
