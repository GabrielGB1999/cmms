import {
  ColumnDef,
  flexRender,
  getCoreRowModel,
  getSortedRowModel,
  Header,
  Row,
  RowData,
  RowSelectionState,
  OnChangeFn,
  useReactTable
} from '@tanstack/react-table';
import {
  alpha,
  Box,
  Checkbox,
  CircularProgress,
  Divider,
  IconButton,
  Menu,
  MenuItem,
  Paper,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  Typography,
  useTheme
} from '@mui/material';
import { useTranslation } from 'react-i18next';
import {
  DragEvent,
  KeyboardEvent,
  MouseEvent,
  useEffect,
  useMemo,
  useRef,
  useState
} from 'react';
import ArrowDownwardIcon from '@mui/icons-material/ArrowDownward';
import MoreVertIcon from '@mui/icons-material/MoreVert';
import PushPinIcon from '@mui/icons-material/PushPin';
import VisibilityOffIcon from '@mui/icons-material/VisibilityOff';
import ViewColumnIcon from '@mui/icons-material/ViewColumn';
import useWindowDimensions from '../../../../hooks/useWindowDimensions';
import useAuth from '../../../../hooks/useAuth';
import { gridStep } from '../../../../hooks/useArrowNavigation';
import { TableStateReturn } from '../../../../hooks/useTableState';
import { UiConfiguration } from '../../../../models/owns/uiConfiguration';
import NoRowsMessageWrapper from '../NoRowsMessageWrapper';

declare module '@tanstack/react-table' {
  interface ColumnMeta<TData extends RowData, TValue> {
    // Hidden when the user's UI configuration turns this key off
    uiConfigKey?: keyof Omit<UiConfiguration, 'id'>;
    // false keeps the column out of drag-and-drop reordering
    enableReordering?: boolean;
  }
}

export type CustomDatagridColumn2<TData extends RowData = any> =
  ColumnDef<TData, any>;

interface CustomDatagrid2Props<TData extends RowData> {
  columns: CustomDatagridColumn2<TData>[];
  data: TData[];
  // From useTableState; sorting and pagination are server-side
  tableState: TableStateReturn;
  // All rows are in `data`: sort them here and show no pager
  clientSide?: boolean;
  totalRows?: number;
  pageSizeOptions?: number[];
  hidePagination?: boolean;
  loading?: boolean;
  notClickable?: boolean;
  onRowClick?: (row: TData) => void;
  noRowsMessage?: string;
  noRowsAction?: string;
  enableColumnReordering?: boolean;
  enableColumnResizing?: boolean;
  enableRowSelection?: boolean | ((row: Row<TData>) => boolean);
  rowSelection?: RowSelectionState;
  onRowSelectionChange?: OnChangeFn<RowSelectionState>;
  getRowId?: (row: TData) => string;
  // Fixed height; by default the grid fills the window below its top edge
  height?: number | string;
}

const PINNED_BG = '#F2F5F9';
const CHECKBOX_WIDTH = 42;

const headerLabel = (header: unknown) =>
  typeof header === 'function' ? header({}) : String(header ?? '');

// Rows may carry a `depth` (hierarchical views): nested rows are shaded.
function CustomDatagrid2<TData extends RowData>({
  columns,
  data,
  tableState,
  clientSide,
  totalRows = 0,
  pageSizeOptions = [10, 25, 50, 100],
  hidePagination,
  loading,
  notClickable,
  onRowClick,
  noRowsMessage,
  noRowsAction,
  enableColumnReordering = true,
  enableColumnResizing = true,
  enableRowSelection,
  rowSelection,
  onRowSelectionChange,
  getRowId,
  height
}: CustomDatagrid2Props<TData>) {
  const { t }: { t: any } = useTranslation();
  const theme = useTheme();
  const { user } = useAuth();
  const { height: windowHeight } = useWindowDimensions();
  const paperRef = useRef<HTMLDivElement>(null);
  const [fillHeight, setFillHeight] = useState<number>(500);
  const {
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
  } = tableState;

  const [draggedColumnId, setDraggedColumnId] = useState<string | null>(null);
  const [menuAnchor, setMenuAnchor] = useState<null | HTMLElement>(null);
  const [columnsMenuAnchor, setColumnsMenuAnchor] =
    useState<null | HTMLElement>(null);
  const [menuColumnId, setMenuColumnId] = useState<string | null>(null);
  // Roving tabindex: the one cell Tab lands on, as [row, col]; row 0 = header
  const [focusCell, setFocusCell] = useState<[number, number]>([0, 0]);

  useEffect(() => {
    if (height === undefined && paperRef.current)
      setFillHeight(
        windowHeight - paperRef.current.getBoundingClientRect().top - 15
      );
  }, [paperRef.current, windowHeight, height]);

  const visibleColumns = useMemo(
    () =>
      columns.filter((col) => {
        const key = col.meta?.uiConfigKey;
        return !key || !user || user.uiConfiguration?.[key];
      }),
    [columns, user?.uiConfiguration]
  );

  const table = useReactTable({
    columns: visibleColumns,
    data,
    state: {
      pagination,
      sorting,
      columnOrder,
      columnSizing,
      columnVisibility,
      rowSelection: rowSelection ?? {}
    },
    getRowId,
    onPaginationChange: setPagination,
    onSortingChange: setSorting,
    onColumnOrderChange: setColumnOrder,
    onColumnSizingChange: setColumnSizing,
    onColumnVisibilityChange: setColumnVisibility,
    onRowSelectionChange,
    getCoreRowModel: getCoreRowModel(),
    getSortedRowModel: clientSide ? getSortedRowModel() : undefined,
    manualPagination: true,
    manualSorting: !clientSide,
    rowCount: totalRows,
    enableRowSelection: enableRowSelection ?? false,
    enableColumnResizing,
    columnResizeMode: 'onChange'
  });

  const isPinned = (columnId: string) => pinnedColumns.includes(columnId);
  const headers = table.getHeaderGroups()[0]?.headers ?? [];
  const stickyLeft = (columnId: string): number => {
    let left = enableRowSelection ? CHECKBOX_WIDTH : 0;
    for (const header of headers) {
      if (header.id === columnId) break;
      if (isPinned(header.id)) left += header.getSize();
    }
    return left;
  };
  const pinnedSx = (columnId: string) =>
    isPinned(columnId)
      ? {
          position: 'sticky',
          left: stickyLeft(columnId),
          backgroundColor: PINNED_BG,
          borderRight: `2px solid ${theme.palette.divider}`,
          boxShadow: `2px 0 4px ${alpha(theme.palette.common.black, 0.08)}`
        }
      : {};

  const currentOrder = () => {
    const ids = table.getAllLeafColumns().map((col) => col.id);
    const kept = columnOrder.filter((id) => ids.includes(id));
    return [...kept, ...ids.filter((id) => !kept.includes(id))];
  };
  // Moves `columnId` right after the pinned columns (other than itself)
  const moveAfterPinned = (columnId: string, pinned: string[]) => {
    const order = currentOrder().filter((id) => id !== columnId);
    const lastPinned = Math.max(-1, ...pinned.map((id) => order.indexOf(id)));
    order.splice(lastPinned + 1, 0, columnId);
    setColumnOrder(order);
  };

  const closeMenu = () => {
    setMenuAnchor(null);
    setMenuColumnId(null);
  };
  const openMenu = (anchor: HTMLElement, columnId: string) => {
    setMenuAnchor(anchor);
    setMenuColumnId(columnId);
  };
  const handlePinColumn = () => {
    const pinned = isPinned(menuColumnId)
      ? pinnedColumns.filter((id) => id !== menuColumnId)
      : [...pinnedColumns, menuColumnId];
    moveAfterPinned(menuColumnId, isPinned(menuColumnId) ? pinned : pinnedColumns);
    setPinnedColumns(pinned);
    closeMenu();
  };
  const handleHideColumn = () => {
    setColumnVisibility((prev) => ({ ...prev, [menuColumnId]: false }));
    closeMenu();
  };

  const handleDrop = (event: DragEvent, targetId: string) => {
    event.preventDefault();
    if (draggedColumnId && draggedColumnId !== targetId) {
      const order = currentOrder().filter((id) => id !== draggedColumnId);
      order.splice(order.indexOf(targetId), 0, draggedColumnId);
      setColumnOrder(order);
    }
    setDraggedColumnId(null);
  };

  const rows = table.getRowModel().rows;
  const colCount = headers.length + (enableRowSelection ? 1 : 0);
  const rowCount = 1 + rows.length;
  // Rows can disappear (new page, collapsed subtree): fall back to the first cell
  const [focusRow, focusCol] =
    focusCell[0] < rowCount && focusCell[1] < colCount ? focusCell : [0, 0];
  const tabIndexOf = (row: number, col: number) =>
    row === focusRow && col === focusCol ? 0 : -1;

  // Buttons and links inside cells (row actions, expanders) stay out of the
  // Tab order, like the cells: they are reached from their cell.
  useEffect(() => {
    paperRef.current
      ?.querySelectorAll<HTMLElement>(
        'tbody [data-grid-cell] button, tbody [data-grid-cell] a[href]'
      )
      .forEach((control) => (control.tabIndex = -1));
  });

  // Enter on a cell runs its action (open the row), or moves into the cell's
  // buttons; Space presses the cell's first button (expand, load more).
  // Left/Right go from button to button, Escape back to the cell.
  const onCellKeyDown = (
    event: KeyboardEvent<HTMLElement>,
    rowIndex: number,
    colIndex: number,
    action: (key: 'Enter' | ' ') => void
  ) => {
    if (event.altKey || event.ctrlKey || event.metaKey || event.shiftKey)
      return;
    const cell = event.currentTarget;
    const { key } = event;
    const controls =
      rowIndex > 0
        ? Array.from(
            cell.querySelectorAll<HTMLElement>(
              'button:not([disabled]), a[href]'
            )
          )
        : [];
    if (event.target !== cell) {
      const index = controls.indexOf(event.target as HTMLElement);
      // Anything else inside a cell (a header's menu button, a checkbox) owns
      // its keys, apart from the arrows below
      if (index !== -1 && key === 'Escape') {
        event.preventDefault();
        cell.focus();
        return;
      }
      const sibling =
        index === -1
          ? undefined
          : key === 'ArrowLeft'
          ? controls[index - 1]
          : key === 'ArrowRight'
          ? controls[index + 1]
          : undefined;
      if (sibling) {
        event.preventDefault();
        sibling.focus();
        return;
      }
      if (!key.startsWith('Arrow')) return;
    }
    const next = gridStep(rowIndex, colIndex, key, rowCount, colCount);
    if (next) {
      event.preventDefault();
      const target = paperRef.current
        ?.querySelectorAll('tr')
        [next[0]]?.querySelectorAll<HTMLElement>('[data-grid-cell]')[next[1]];
      target?.focus();
      target?.scrollIntoView({ block: 'nearest', inline: 'nearest' });
    } else if (event.target === cell && (key === 'Enter' || key === ' ')) {
      event.preventDefault();
      if (!controls.length) action(key);
      else if (key === 'Enter') controls[0].focus();
      else controls[0].click();
    }
  };

  const focusRing = {
    '&:focus-visible': {
      outline: '2px solid currentColor',
      outlineOffset: -2
    }
  };

  const renderHeader = (header: Header<TData, unknown>, colIndex: number) => {
    const column = header.column;
    const sortDirection = column.getIsSorted();
    const canDrag =
      enableColumnReordering && column.columnDef.meta?.enableReordering !== false;
    const menuButton = (
      <IconButton
        className="more-vert-icon"
        size="small"
        tabIndex={-1}
        aria-label={t('show_columns')}
        onClick={(event) => {
          event.stopPropagation();
          openMenu(event.currentTarget, header.id);
        }}
        sx={{ padding: 0.5, opacity: 0, transition: 'opacity 0.2s' }}
      >
        <MoreVertIcon fontSize="small" />
      </IconButton>
    );
    return (
      <TableCell
        key={header.id}
        className="CustomDatagrid2-columnHeader"
        data-grid-cell=""
        tabIndex={tabIndexOf(0, colIndex)}
        aria-sort={
          sortDirection === 'asc'
            ? 'ascending'
            : sortDirection === 'desc'
            ? 'descending'
            : undefined
        }
        onFocus={() => setFocusCell([0, colIndex])}
        onKeyDown={(event) => {
          // Alt+Down opens the column menu, like a closed select
          if (event.altKey && event.key === 'ArrowDown') {
            event.preventDefault();
            openMenu(
              event.currentTarget.querySelector('.more-vert-icon'),
              header.id
            );
            return;
          }
          onCellKeyDown(event, 0, colIndex, () =>
            column.getCanSort() ? column.toggleSorting() : undefined
          );
        }}
        draggable={canDrag}
        onDragStart={(event) => {
          setDraggedColumnId(header.id);
          event.dataTransfer.effectAllowed = 'move';
        }}
        onDragOver={(event) => canDrag && event.preventDefault()}
        onDrop={(event) => canDrag && handleDrop(event, header.id)}
        onDragEnd={() => setDraggedColumnId(null)}
        onClick={() => column.getCanSort() && column.toggleSorting()}
        style={{ width: header.getSize(), zIndex: isPinned(header.id) ? 5 : 3 }}
        sx={{
          whiteSpace: 'nowrap',
          position: 'relative',
          backgroundColor: PINNED_BG,
          cursor: column.getCanSort() ? 'pointer' : 'default',
          borderRight: '1px solid #F2F5F9',
          ...pinnedSx(header.id),
          ...focusRing,
          '&:hover .sort-icon, &:hover .more-vert-icon, &:focus-within .more-vert-icon':
            { opacity: 1 }
        }}
      >
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.5 }}>
          <Box
            sx={{
              display: 'flex',
              alignItems: 'center',
              gap: 0.5,
              flexGrow: 1,
              overflow: 'hidden'
            }}
          >
            {flexRender(column.columnDef.header, header.getContext())}
            {column.getCanSort() && (
              <ArrowDownwardIcon
                className="sort-icon"
                sx={{
                  fontSize: 16,
                  opacity: sortDirection ? 1 : 0,
                  transform:
                    sortDirection === 'asc' ? 'rotate(180deg)' : 'none',
                  transition: 'all 0.2s'
                }}
              />
            )}
          </Box>
          {menuButton}
        </Box>
        {enableColumnResizing && column.getCanResize() && (
          <Box
            onClick={(event) => event.stopPropagation()}
            onMouseDown={(event) => {
              event.preventDefault();
              event.stopPropagation();
              header.getResizeHandler()(event);
            }}
            onTouchStart={(event) => {
              event.stopPropagation();
              header.getResizeHandler()(event);
            }}
            sx={{
              position: 'absolute',
              right: 0,
              top: 0,
              bottom: 0,
              width: 5,
              cursor: 'col-resize',
              userSelect: 'none',
              backgroundColor: column.getIsResizing()
                ? alpha(theme.palette.primary.main, 0.5)
                : undefined,
              '&:hover': {
                backgroundColor: alpha(theme.palette.primary.main, 0.3)
              }
            }}
          />
        )}
      </TableCell>
    );
  };

  return (
    <Paper
      ref={paperRef}
      variant="outlined"
      sx={{
        height: height ?? fillHeight,
        width: '100%',
        display: 'flex',
        flexDirection: 'column',
        overflow: 'hidden',
        boxShadow: 'none',
        position: 'relative'
      }}
    >
      <Box className="CustomDatagrid2-main" sx={{ overflow: 'auto', flex: 1 }}>
        <Table
          stickyHeader
          aria-busy={!!loading}
          aria-rowcount={totalRows || rows.length}
          style={{ width: table.getTotalSize() }}
          sx={{
            tableLayout: 'fixed',
            minWidth: '100%',
            borderCollapse: 'separate',
            '& .MuiTableCell-head': {
              fontWeight: 'bold',
              textTransform: 'uppercase',
              borderBottom: `1px solid ${theme.palette.divider}`
            }
          }}
        >
          <TableHead>
            <TableRow>
              {enableRowSelection && (
                <TableCell
                  padding="checkbox"
                  data-grid-cell=""
                  tabIndex={tabIndexOf(0, 0)}
                  onFocus={() => setFocusCell([0, 0])}
                  onKeyDown={(event) =>
                    onCellKeyDown(event, 0, 0, () => undefined)
                  }
                  style={{ width: CHECKBOX_WIDTH, zIndex: 5 }}
                  sx={{ backgroundColor: PINNED_BG, left: 0, ...focusRing }}
                />
              )}
              {headers.map((header, index) =>
                renderHeader(header, index + (enableRowSelection ? 1 : 0))
              )}
            </TableRow>
          </TableHead>
          <TableBody
            sx={{ opacity: loading ? 0.3 : 1, transition: 'opacity 0.2s' }}
          >
            {rows.length === 0 ? (
              <TableRow>
                <TableCell colSpan={colCount} sx={{ border: 0, pt: 15 }}>
                  {!loading && (
                    <Box sx={{ position: 'sticky', left: 0, maxWidth: '80vw' }}>
                      {noRowsMessage ? (
                        <NoRowsMessageWrapper
                          message={noRowsMessage}
                          action={noRowsAction}
                        />
                      ) : (
                        <Typography variant="h3" align="center">
                          {t('no_content')}
                        </Typography>
                      )}
                    </Box>
                  )}
                </TableCell>
              </TableRow>
            ) : (
              rows.map((row, index) => {
                const rowIndex = index + 1;
                const depth = (row.original as { depth?: number })?.depth ?? 0;
                const open = () => onRowClick?.(row.original);
                const cellProps = (
                  colIndex: number,
                  action = (key: string) => key === 'Enter' && open()
                ) => ({
                  'data-grid-cell': '',
                  tabIndex: tabIndexOf(rowIndex, colIndex),
                  onFocus: () => setFocusCell([rowIndex, colIndex]),
                  onKeyDown: (event: KeyboardEvent<HTMLElement>) =>
                    onCellKeyDown(event, rowIndex, colIndex, action)
                });
                return (
                  <TableRow
                    key={row.id}
                    hover
                    selected={row.getIsSelected()}
                    onClick={open}
                    sx={{
                      cursor: notClickable ? 'auto' : 'pointer',
                      '&:last-child td': { border: 0 },
                      ...(depth > 0 && {
                        backgroundColor:
                          depth % 2 === 0
                            ? theme.colors.primary.light
                            : theme.palette.primary.main,
                        '&.MuiTableRow-hover:hover': {
                          backgroundColor: theme.palette.primary.dark
                        },
                        '& td': { color: 'white' }
                      })
                    }}
                  >
                    {enableRowSelection && (
                      <TableCell
                        padding="checkbox"
                        {...cellProps(0, () => row.toggleSelected())}
                        onClick={(event: MouseEvent) => event.stopPropagation()}
                        sx={{ ...focusRing }}
                      >
                        <Checkbox
                          tabIndex={-1}
                          checked={row.getIsSelected()}
                          disabled={!row.getCanSelect()}
                          onChange={row.getToggleSelectedHandler()}
                        />
                      </TableCell>
                    )}
                    {row.getVisibleCells().map((cell, cellIndex) => {
                      const colIndex = cellIndex + (enableRowSelection ? 1 : 0);
                      return (
                        <TableCell
                          key={cell.id}
                          className="CustomDatagrid2-cell"
                          {...cellProps(colIndex)}
                          style={{
                            width: cell.column.getSize(),
                            zIndex: isPinned(cell.column.id) ? 2 : undefined
                          }}
                          sx={{
                            whiteSpace: 'nowrap',
                            overflow: 'hidden',
                            textOverflow: 'ellipsis',
                            // keep cells reached by keyboard clear of the sticky header
                            scrollMarginTop: 56,
                            ...pinnedSx(cell.column.id),
                            ...focusRing
                          }}
                        >
                          {flexRender(
                            cell.column.columnDef.cell,
                            cell.getContext()
                          )}
                        </TableCell>
                      );
                    })}
                  </TableRow>
                );
              })
            )}
          </TableBody>
        </Table>
      </Box>
      {loading && (
        <Box
          sx={{
            position: 'absolute',
            inset: 0,
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: alpha(theme.palette.common.white, 0.5),
            zIndex: 10,
            pointerEvents: 'none'
          }}
        >
          <CircularProgress />
        </Box>
      )}

      <Menu
        anchorEl={menuAnchor}
        open={Boolean(menuAnchor)}
        onClose={closeMenu}
        onClick={(event) => event.stopPropagation()}
      >
        <MenuItem
          onClick={() => {
            setColumnsMenuAnchor(menuAnchor);
            setMenuAnchor(null);
          }}
        >
          <ViewColumnIcon sx={{ mr: 1, fontSize: 20 }} />
          {t('show_columns')}
        </MenuItem>
        <Divider sx={{ my: 0.5 }} />
        <MenuItem onClick={handlePinColumn}>
          <PushPinIcon
            sx={{
              mr: 1,
              fontSize: 20,
              color:
                menuColumnId && isPinned(menuColumnId)
                  ? theme.palette.primary.main
                  : 'inherit'
            }}
          />
          {menuColumnId && isPinned(menuColumnId) ? t('unpin') : t('pin')}
        </MenuItem>
        <MenuItem onClick={handleHideColumn}>
          <VisibilityOffIcon sx={{ mr: 1, fontSize: 20 }} />
          {t('hide')}
        </MenuItem>
      </Menu>

      <Menu
        anchorEl={columnsMenuAnchor}
        open={Boolean(columnsMenuAnchor)}
        onClose={() => {
          setColumnsMenuAnchor(null);
          setMenuColumnId(null);
        }}
        onClick={(event) => event.stopPropagation()}
        PaperProps={{ sx: { maxHeight: 400, minWidth: 250 } }}
      >
        <Typography variant="subtitle2" sx={{ px: 2, py: 0.5 }}>
          {t('toggle_columns')}
        </Typography>
        <Divider sx={{ mb: 1 }} />
        {table
          .getAllLeafColumns()
          .filter((column) => headerLabel(column.columnDef.header))
          .map((column) => (
            <MenuItem
              key={column.id}
              onClick={() => column.toggleVisibility()}
              sx={{ py: 0.5, gap: 1 }}
            >
              <Switch
                size="small"
                tabIndex={-1}
                checked={column.getIsVisible()}
                onChange={() => {}} // the menu item toggles it
              />
              <Typography variant="body2">
                {headerLabel(column.columnDef.header)}
              </Typography>
            </MenuItem>
          ))}
      </Menu>

      {!hidePagination && !clientSide && (
        <TablePagination
          component="div"
          count={totalRows}
          page={pagination.pageIndex}
          onPageChange={(_, pageIndex) =>
            setPagination({ ...pagination, pageIndex })
          }
          rowsPerPage={pagination.pageSize}
          onRowsPerPageChange={(event) =>
            setPagination({ pageIndex: 0, pageSize: Number(event.target.value) })
          }
          rowsPerPageOptions={pageSizeOptions}
          showFirstButton
          showLastButton
          sx={{
            borderTop: `1px solid ${theme.palette.divider}`,
            // phones: the page buttons go on a second line instead of past the edge
            '& .MuiTablePagination-toolbar': {
              flexWrap: 'wrap',
              justifyContent: 'flex-end'
            }
          }}
        />
      )}
    </Paper>
  );
}

export default CustomDatagrid2;
