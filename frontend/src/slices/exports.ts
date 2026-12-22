import type { PayloadAction } from '@reduxjs/toolkit';
import { createSlice } from '@reduxjs/toolkit';
import type { AppThunk } from 'src/store';
import api from '../utils/api';
import { revertAll } from 'src/utils/redux';
import { runBackgroundJob } from '../utils/backgroundJob';

const basePath = 'export';
type EntityType =
  | 'work-orders'
  | 'assets'
  | 'locations'
  | 'parts'
  | 'meters'
  | 'preventive-maintenances'
  | 'costs-times';
interface ExportsState {
  loadingExport: Record<EntityType, boolean>;
}

const initialState: ExportsState = {
  loadingExport: {
    'work-orders': false,
    assets: false,
    locations: false,
    parts: false,
    meters: false,
    'preventive-maintenances': false,
    'costs-times': false
  }
};

const slice = createSlice({
  name: 'exports',
  initialState,
  extraReducers: (builder) => builder.addCase(revertAll, () => initialState),
  reducers: {
    setLoading(
      state: ExportsState,
      action: PayloadAction<{ entity: EntityType; loading: boolean }>
    ) {
      const { loading, entity } = action.payload;
      state.loadingExport[entity] = loading;
    }
  }
});

export const reducer = slice.reducer;

export const exportEntity =
  (entity: EntityType, userId: number): AppThunk =>
  async (dispatch) => {
    dispatch(slice.actions.setLoading({ entity, loading: true }));
    try {
      const { message: url } = await runBackgroundJob<{ message: string }>(
        userId,
        'exports',
        (uuid) => api.get(`${basePath}/${entity}?uuid=${uuid}`)
      );
      // The click may be long gone by now, and popup blockers then refuse a new tab.
      if (!window.open(url)) window.location.assign(url);
    } finally {
      dispatch(slice.actions.setLoading({ entity, loading: false }));
    }
  };

export default slice;
