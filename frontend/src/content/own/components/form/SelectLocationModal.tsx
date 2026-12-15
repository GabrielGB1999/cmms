import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  Typography
} from '@mui/material';
import { useTranslation } from 'react-i18next';
import useMobile from 'src/hooks/useMobile';
import { useDispatch, useSelector } from '../../../../store';
import {
  getLocationsMini,
  resetLocationsHierarchy
} from '../../../../slices/location';
import CustomDatagrid2, { CustomDatagridColumn2 } from '../CustomDatagrid2';
import { flattenTree, TreeToggle } from '../CustomDatagrid2/tree';
import {
  createColumnHelper,
  RowSelectionState,
  Updater
} from '@tanstack/react-table';
import useTableState from '../../../../hooks/useTableState';
import { LocationMiniDTO } from '../../../../models/owns/location';
import ReplayTwoToneIcon from '@mui/icons-material/ReplayTwoTone';
import { Pageable } from '../../../../models/owns/page';
import { usePrevious } from '../../../../hooks/usePrevious';

interface SelectLocationModalProps {
  open: boolean;
  onClose: () => void;
  onSelect: (locations: LocationMiniDTO[]) => void; // Changed to handle array of locations
  excludedLocationIds?: number[]; // Changed to array for multiple exclusions
  maxSelections?: number; // Optional limit for selections
  initialSelectedLocations?: LocationMiniDTO[]; // Optional pre-selected locations
}

const getLocationRows = (locations: LocationMiniDTO[]): IRow[] => {
  // Build a map of parent to children
  const locationsByParent: { [key: number]: number[] } = {};
  const locationMap: { [key: number]: LocationMiniDTO } = {};

  // Create location map for quick lookup
  locations.forEach((location) => {
    locationMap[location.id] = location;
  });

  // Build parent-children relationships
  locations.forEach((location) => {
    if (location.parentId) {
      if (!locationsByParent[location.parentId]) {
        locationsByParent[location.parentId] = [];
      }
      locationsByParent[location.parentId].push(location.id);
    }
  });

  // Helper function to build hierarchy path
  const buildHierarchy = (locationId: number): number[] => {
    const hierarchy: number[] = [];
    let currentLocation = locationMap[locationId];
    hierarchy.unshift(currentLocation.id);

    while (
      currentLocation.parentId &&
      !hierarchy.includes(currentLocation.parentId)
    ) {
      hierarchy.unshift(currentLocation.parentId);
      currentLocation = locationMap[currentLocation.parentId];
    }

    return hierarchy;
  };

  return locations.map((location) => {
    const hierarchy = buildHierarchy(location.id);
    return {
      ...location,
      hierarchy,
      hasChildren: !!locationsByParent[location.id]
    };
  });
};
type IRow = LocationMiniDTO & { hierarchy: number[]; hasChildren: boolean };
const SelectLocationModal: React.FC<SelectLocationModalProps> = ({
  open,
  onClose,
  onSelect,
  excludedLocationIds = [],
  maxSelections,
  initialSelectedLocations = []
}) => {
  const { t } = useTranslation();
  const isMobile = useMobile();
  const dispatch = useDispatch();
  const { loadingGet, locationsMini } = useSelector((state) => state.locations);
  const initialized = useRef<boolean>(false);
  const single = maxSelections === 1;

  const locationsHierarchy: IRow[] = useMemo(
    () => getLocationRows(locationsMini),
    [locationsMini.length]
  );

  // State for tracking selected locations
  const [selectedLocations, setSelectedLocations] = useState<LocationMiniDTO[]>(
    initialSelectedLocations
  );
  const [selectionModel, setSelectionModel] = useState<number[]>(
    initialSelectedLocations.map((location) => location.id)
  );
  const previousInitialSelectedLocations = usePrevious(
    initialSelectedLocations
  );

  const handleReset = (callApi: boolean) => {
    if (callApi) {
      dispatch(getLocationsMini());
    }
  };

  useEffect(() => {
    if (
      open &&
      (!initialized.current ||
        JSON.stringify(previousInitialSelectedLocations) !==
          JSON.stringify(initialSelectedLocations))
    ) {
      initialized.current = true;
      handleReset(true);
      if (initialSelectedLocations?.length) {
        setSelectedLocations(initialSelectedLocations);
        setSelectionModel(
          initialSelectedLocations.map((location) => location.id)
        );
      } else {
        setSelectedLocations([]);
        setSelectionModel([]);
      }
    }
  }, [open, initialSelectedLocations, previousInitialSelectedLocations]);

  useEffect(() => {
    if (single && open) {
      setSelectedLocations([]);
      setSelectionModel([]);
    }
  }, [open]);

  const rowsById = useMemo(
    () => new Map(locationsHierarchy.map((row) => [row.id, row])),
    [locationsHierarchy]
  );
  const [expanded, setExpanded] = useState<Record<number, boolean>>({});
  const tableState = useTableState({ prefix: 'selectLocation' });

  const columnHelper = createColumnHelper<IRow>();
  const columns: CustomDatagridColumn2<IRow>[] = [
    columnHelper.display({
      id: 'hierarchy',
      header: '',
      size: 90,
      enableSorting: false,
      enableResizing: false,
      enableHiding: false,
      meta: { enableReordering: false },
      cell: ({ row }) => (
        <TreeToggle
          row={row.original}
          expanded={!!expanded[row.original.id]}
          onToggle={() =>
            setExpanded((prev) => ({
              ...prev,
              [row.original.id]: !prev[row.original.id]
            }))
          }
        />
      )
    }),
    columnHelper.accessor('customId', { header: t('id'), size: 150 }),
    columnHelper.accessor('name', {
      header: t('name'),
      size: 300,
      cell: (info) => <Box sx={{ fontWeight: 'bold' }}>{info.getValue()}</Box>
    })
  ];

  const applySelection = (ids: number[]) => {
    // Respect the limit, except for single selection where a click replaces
    if (maxSelections && !single && ids.length > maxSelections) return;
    setSelectionModel(ids);
    const updatedSelectedLocations = ids.map((id) => rowsById.get(id));
    setSelectedLocations(updatedSelectedLocations);
    if (single && ids.length) {
      onSelect(updatedSelectedLocations);
      onClose();
    }
  };
  const rowSelection: RowSelectionState = Object.fromEntries(
    selectionModel.map((id) => [id, true])
  );
  const onRowSelectionChange = (updater: Updater<RowSelectionState>) => {
    if (loadingGet) return;
    const next =
      typeof updater === 'function' ? updater(rowSelection) : updater;
    applySelection(
      Object.keys(next)
        .filter((id) => next[id])
        .map(Number)
    );
  };
  const handleRowClick = (row: IRow) =>
    applySelection(
      selectionModel.includes(row.id)
        ? selectionModel.filter((id) => id !== row.id)
        : single
        ? [row.id]
        : [...selectionModel, row.id]
    );

  const handleConfirmSelection = () => {
    onSelect(selectedLocations);
    onClose();
  };

  const handleRemoveSelection = (locationId: number) => {
    const updatedSelectionModel = selectionModel.filter(
      (id) => id !== locationId
    );
    setSelectionModel(updatedSelectionModel);

    const updatedSelectedLocations = selectedLocations.filter(
      (location) => location.id !== locationId
    );
    setSelectedLocations(updatedSelectedLocations);
  };

  const filteredLocationsHierarchy = locationsHierarchy.filter(
    (location) => !excludedLocationIds.includes(location.id)
  );

  return (
    <Dialog fullWidth maxWidth="md" open={open} onClose={onClose} fullScreen={isMobile}>
      <DialogTitle
        sx={{
          p: 2,
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center'
        }}
      >
        <Typography variant="h4">{t('select_location')}</Typography>
        <IconButton
          onClick={() => handleReset(true)}
          color="primary"
          size="small"
        >
          <ReplayTwoToneIcon />
        </IconButton>
      </DialogTitle>

      {selectedLocations.length > 0 && (
        <Box sx={{ px: 2, py: 1, display: 'flex', flexWrap: 'wrap', gap: 1 }}>
          {selectedLocations.map((location) => (
            <Chip
              key={location.id}
              label={`${location.customId}: ${location.name}`}
              onDelete={() => handleRemoveSelection(location.id)}
              color="primary"
              variant="outlined"
            />
          ))}
        </Box>
      )}

      <DialogContent dividers sx={{ p: 1, height: '60vh' }}>
        <Box sx={{ height: '100%', width: '100%' }}>
          <CustomDatagrid2
            columns={columns}
            data={flattenTree(filteredLocationsHierarchy, expanded)}
            tableState={tableState}
            clientSide
            height="100%"
            loading={loadingGet}
            getRowId={(row) => String(row.id)}
            enableRowSelection={!single}
            rowSelection={rowSelection}
            onRowSelectionChange={onRowSelectionChange}
            onRowClick={handleRowClick}
            noRowsMessage={t('noRows.location.message')}
            noRowsAction={t('noRows.location.action')}
          />
        </Box>
      </DialogContent>
      {!single && (
        <DialogActions sx={{ p: 2 }}>
          <Button onClick={onClose} color="secondary">
            {t('cancel')}
          </Button>
          <Button
            onClick={handleConfirmSelection}
            color="primary"
            variant="contained"
            disabled={selectedLocations.length === 0}
          >
            {t('select')} ({selectedLocations.length})
          </Button>
        </DialogActions>
      )}
    </Dialog>
  );
};

export default SelectLocationModal;
