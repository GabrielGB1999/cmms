import { useRef, useState } from 'react';
import {
  GridColumnVisibilityModel,
  GridInitialState,
  GridState
} from '@mui/x-data-grid';

// Remembers which columns of an MUI DataGrid are hidden, per screen. The
// free grid can't resize or reorder columns, and sorting and paging live in
// the screen's search criteria, so visibility is all there is to keep.
// Spread the result on the grid: <CustomDataGrid {...gridState} />
const useGridStatePersist = (prefix: string) => {
  const stateItem = `${prefix}DataGridState`;
  const [initialState] = useState<GridInitialState>(() => {
    try {
      const saved = JSON.parse(localStorage.getItem(stateItem));
      return {
        columns: {
          columnVisibilityModel: saved?.columns?.columnVisibilityModel ?? {}
        }
      };
    } catch (error) {
      return { columns: { columnVisibilityModel: {} } };
    }
  });
  const lastSaved = useRef<string>(
    JSON.stringify(initialState.columns.columnVisibilityModel)
  );

  const onStateChange = (state: GridState) => {
    const model: GridColumnVisibilityModel =
      state.columns?.columnVisibilityModel ?? {};
    const json = JSON.stringify(model);
    if (json === lastSaved.current) return;
    lastSaved.current = json;
    try {
      localStorage.setItem(
        stateItem,
        JSON.stringify({ columns: { columnVisibilityModel: model } })
      );
    } catch (error) {
      // storage blocked or full: the grid still works, it just won't remember
    }
  };

  return { initialState, onStateChange };
};

export default useGridStatePersist;
