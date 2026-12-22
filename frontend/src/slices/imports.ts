import { createSlice } from '@reduxjs/toolkit';
import type { AppThunk } from 'src/store';
import api from '../utils/api';
import { ImportDTO, ImportResponse } from '../models/owns/imports';
import { EntityType } from 'src/content/own/Imports';
import { runBackgroundJob } from '../utils/backgroundJob';

const basePath = 'import';

interface ImportsState {
}

const initialState: ImportsState = {};

const slice = createSlice({
  name: 'parts',
  initialState,
  reducers: {}
});

export const reducer = slice.reducer;

export const importEntity =
  (values: ImportDTO[], entity: EntityType, userId: number): AppThunk =>
    async () =>
      runBackgroundJob<ImportResponse>(userId, 'imports', (uuid) =>
        api.post(`${basePath}/${entity}?uuid=${uuid}`, values)
      );

export default slice;
