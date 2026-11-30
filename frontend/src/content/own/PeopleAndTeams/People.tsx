import {
  Box,
  debounce,
  Dialog,
  DialogContent,
  DialogTitle,
  Drawer,
  IconButton,
  Stack,
  Switch,
  Tooltip,
  Typography,
  useTheme
} from '@mui/material';
import { useTranslation } from 'react-i18next';
import CustomDatagrid2, {
  CustomDatagridColumn2
} from '../components/CustomDatagrid2';
import { createColumnHelper } from '@tanstack/react-table';
import useTableState from '../../../hooks/useTableState';
import * as React from 'react';
import { useContext, useEffect, useMemo, useState } from 'react';
import UserDetailsDrawer from './UserDetailsDrawer';
import User from '../../../models/owns/user';
import { useParams } from 'react-router-dom';
import { isNumeric } from 'src/utils/validators';
import { useDispatch, useSelector } from '../../../store';
import { CustomSnackBarContext } from '../../../contexts/CustomSnackBarContext';
import {
  clearSingleUser,
  disableUser,
  editUser,
  editUserRole,
  getSingleUser,
  getUsers
} from '../../../slices/user';
import { OwnUser } from '../../../models/user';
import { PermissionEntity } from '../../../models/owns/role';
import EditTwoToneIcon from '@mui/icons-material/EditTwoTone';
import useAuth from '../../../hooks/useAuth';
import Form from '../components/form';
import * as Yup from 'yup';
import { IField } from '../type';
import { formatSelect } from '../../../utils/formatters';
import { CompanySettingsContext } from '../../../contexts/CompanySettingsContext';
import { SearchCriteria } from '../../../models/owns/page';
import { onSearchQueryChange } from '../../../utils/overall';
import SearchInput from '../components/SearchInput';
import CancelIcon from '@mui/icons-material/Cancel';
import ConfirmDialog from '../components/ConfirmDialog';
import InviteUserDialog from './components/InviteUserDialog';
import { isEmailVerificationEnabled } from '../../../config';

interface PropsType {
  values?: any;
  openModal: boolean;
  handleCloseModal: () => void;
}

const People = ({ openModal, handleCloseModal }: PropsType) => {
  const { t }: { t: any } = useTranslation();
  const theme = useTheme();
  const [currentUser, setCurrentUser] = useState<OwnUser>();
  const [detailDrawerOpen, setDetailDrawerOpen] = useState(false);
  const { peopleId } = useParams();
  const { hasEditPermission, user } = useAuth();
  const [enabledOnly, setEnabledOnly] = useState<boolean>(true);
  const { users, loadingGet, singleUser } = useSelector((state) => state.users);
  const [openDrawerFromUrl, setOpenDrawerFromUrl] = useState<boolean>(false);
  const [criteria, setCriteria] = useState<SearchCriteria>({
    filterFields: [],
    pageSize: 10,
    pageNum: 0,
    direction: 'DESC'
  });
  const dispatch = useDispatch();
  const { showSnackBar } = useContext(CustomSnackBarContext);
  const { getFormattedCurrency, getFormattedDate } = useContext(
    CompanySettingsContext
  );
  const [openUpdateModal, setOpenUpdateModal] = useState<boolean>(false);
  const [openDisableModal, setOpenDisableModal] = useState<boolean>(false);

  const onQueryChange = (event) => {
    onSearchQueryChange<User>(event, criteria, setCriteria, [
      'firstName',
      'lastName',
      'email',
      'phone',
      'jobTitle'
    ]);
  };
  const debouncedQueryChange = useMemo(() => debounce(onQueryChange, 1300), []);

  const onEditSuccess = () => {
    setOpenUpdateModal(false);
    showSnackBar(t('changes_saved_success'), 'success');
  };
  const onEditFailure = (err) =>
    showSnackBar(t("The User couldn't be edited"), 'error');

  const handleOpenDrawer = (user: OwnUser) => {
    setCurrentUser(user);
    window.history.replaceState(
      null,
      'User details',
      `/app/people-teams/people/${user.id}`
    );
    setDetailDrawerOpen(true);
  };
  const handleOpenDetails = (id: number) => {
    const foundUser = users.content.find((user) => user.id === id);
    if (foundUser) {
      handleOpenDrawer(foundUser);
    }
  };
  const handleOpenUpdate = (id: number) => {
    const foundUser = users.content.find((user) => user.id === id);
    if (foundUser) {
      setCurrentUser(foundUser);
      setOpenUpdateModal(true);
    }
  };
  const handleOpenDisable = (id: number) => {
    const foundUser = users.content.find((user) => user.id === id);
    if (foundUser) {
      setCurrentUser(foundUser);
      setOpenDisableModal(true);
    }
  };
  const handleCloseDetails = () => {
    window.history.replaceState(null, 'User', `/app/people-teams/people`);
    setDetailDrawerOpen(false);
  };
  const defautfields: Array<IField> = [
    {
      name: 'rate',
      type: 'number',
      label: t('hourly_rate')
    },
    {
      name: 'role',
      type: 'select',
      type2: 'role',
      label: t('role')
    },
    ...(isEmailVerificationEnabled
      ? []
      : [
          {
            name: 'password',
            type: 'text',
            label: t('password_leave_empty_if_you_dont_want_to_change')
          } as IField
        ])
  ];
  const getFields = () => {
    let fields = [...defautfields];
    if (currentUser?.ownsCompany || currentUser?.id === user?.id) {
      fields = fields.filter(
        (field) => !['role', 'password'].includes(field.name)
      );
    }
    return fields;
  };
  const renderEditUserModal = () => (
    <Dialog
      fullWidth
      maxWidth="md"
      open={openUpdateModal}
      onClose={() => setOpenUpdateModal(false)}
    >
      <DialogTitle
        sx={{
          p: 3
        }}
      >
        <Typography variant="h4" gutterBottom>
          {t('edit_user')}
        </Typography>
        <Typography variant="subtitle2">
          {t('edit_user_description')}
        </Typography>
      </DialogTitle>
      <DialogContent
        dividers
        sx={{
          p: 3
        }}
      >
        <Box>
          <Form
            fields={getFields()}
            validation={Yup.object().shape({
              password: Yup.string().min(8, t('invalid_password')).nullable()
            })}
            submitText={t('save')}
            values={{
              rate: currentUser?.rate,
              role: currentUser
                ? {
                    label:
                      currentUser.role.code === 'USER_CREATED'
                        ? currentUser.role.name
                        : t(`${currentUser.role.code}_name`),
                    value: currentUser.role.id
                  }
                : null,
              password: null
            }}
            onChange={({ field, e }) => {}}
            onSubmit={async (values) => {
              return dispatch(
                editUser(currentUser.id, {
                  ...currentUser,
                  rate: values.rate ?? currentUser.rate,
                  newPassword: values.password ?? null
                })
              )
                .then(
                  () =>
                    formatSelect(values.role).id !== currentUser.role.id &&
                    dispatch(
                      editUserRole(currentUser.id, formatSelect(values.role).id)
                    )
                )
                .then(onEditSuccess)
                .catch(onEditFailure);
            }}
          />
        </Box>
      </DialogContent>
    </Dialog>
  );
  // if reload with peopleId
  useEffect(() => {
    if (peopleId && isNumeric(peopleId)) {
      dispatch(getSingleUser(Number(peopleId)));
    }
  }, [peopleId]);

  useEffect(() => {
    dispatch(getUsers(criteria, enabledOnly));
  }, [criteria, enabledOnly]);

  //see changes in ui on edit
  useEffect(() => {
    if (singleUser || users.content.length) {
      const currentInContent = users.content.find(
        (user) => user.id === currentUser?.id
      );
      const updatedUser = currentInContent ?? singleUser;
      if (updatedUser) {
        if (openDrawerFromUrl) {
          setCurrentUser(updatedUser);
        } else {
          handleOpenDrawer(updatedUser);
          setOpenDrawerFromUrl(true);
        }
      }
    }
    return () => {
      dispatch(clearSingleUser());
    };
  }, [singleUser, users]);

  const tableState = useTableState({
    prefix: 'users',
    setCriteria,
    fieldMapping: {
      name: 'firstName',
      email: 'email',
      phone: 'phone',
      jobTitle: 'jobTitle',
      role: 'role.name',
      rate: 'rate',
      lastLogin: 'lastLogin'
    }
  });

  // let fields: Array<IField> = [];

  // const shape = {};

  const columnHelper = createColumnHelper<OwnUser>();
  const columns: CustomDatagridColumn2<OwnUser>[] = [
    columnHelper.accessor(
      (row) =>
        `${row.firstName} ${row.lastName}${
          row.enabled ? '' : ` (${t('disabled')})`
        }`,
      {
        id: 'name',
        header: t('name'),
        size: 180,
        cell: (info) => (
          <Box
            sx={{
              fontWeight: 'bold',
              color: info.row.original.enabled ? 'inherit' : 'gray'
            }}
          >
            {info.getValue()}
          </Box>
        )
      }
    ),
    columnHelper.accessor('email', { header: t('email'), size: 200 }),
    columnHelper.accessor('phone', { header: t('phone'), size: 150 }),
    columnHelper.accessor('jobTitle', { header: t('job_title'), size: 150 }),
    columnHelper.accessor(
      (row) =>
        row.role.code === 'USER_CREATED'
          ? row.role.name
          : t(`${row.role.code}_name`),
      { id: 'role', header: t('role'), size: 150 }
    ),
    columnHelper.accessor((row) => getFormattedCurrency(row.rate), {
      id: 'rate',
      header: t('hourly_rate'),
      size: 150
    }),
    columnHelper.accessor((row) => getFormattedDate(row.lastLogin), {
      id: 'lastLogin',
      header: t('last_login'),
      size: 150
    }),
    columnHelper.display({
      id: 'actions',
      header: t('actions'),
      size: 120,
      enableSorting: false,
      cell: ({ row }) =>
        hasEditPermission(PermissionEntity.PEOPLE_AND_TEAMS, row.original) && (
          <>
            <Tooltip title={t('edit')}>
              <IconButton
                size="small"
                aria-label={t('edit')}
                onClick={(event) => {
                  event.stopPropagation();
                  handleOpenUpdate(row.original.id);
                }}
              >
                <EditTwoToneIcon fontSize="small" color="primary" />
              </IconButton>
            </Tooltip>
            {row.original.enabled && !row.original.ownsCompany && (
              <Tooltip title={t('disable')}>
                <IconButton
                  size="small"
                  aria-label={t('disable')}
                  onClick={(event) => {
                    event.stopPropagation();
                    handleOpenDisable(row.original.id);
                  }}
                >
                  <CancelIcon fontSize="small" color="error" />
                </IconButton>
              </Tooltip>
            )}
          </>
        )
    })
  ];
  const RenderPeopleList = () => (
    <CustomDatagrid2
      columns={columns}
      data={users.content}
      tableState={tableState}
      totalRows={users.totalElements}
      pageSizeOptions={[10, 20, 50]}
      loading={loadingGet}
      onRowClick={(row) => handleOpenDetails(row.id)}
    />
  );

  return (
    <Box
      sx={{
        p: 2
      }}
    >
      <Stack direction="row" width="100%" justifyContent="space-between">
        <Box sx={{ my: 0.5 }}>
          <SearchInput onChange={debouncedQueryChange} />
        </Box>
        <Stack direction="row" spacing={1} alignItems="center">
          <Typography>Enabled Only</Typography>
          <Switch
            checked={enabledOnly}
            onChange={() => setEnabledOnly((prevState) => !prevState)}
          />
        </Stack>
      </Stack>
      {RenderPeopleList()}

      <Drawer
        variant="temporary"
        anchor={theme.direction === 'rtl' ? 'left' : 'right'}
        open={detailDrawerOpen}
        onClose={handleCloseDetails}
        elevation={9}
      >
        <UserDetailsDrawer user={currentUser} />
      </Drawer>

      <InviteUserDialog
        open={openModal}
        onClose={handleCloseModal}
        onRefreshUsers={() => {
          dispatch(getUsers(criteria));
        }}
      />
      <ConfirmDialog
        open={openDisableModal}
        onCancel={() => {
          setOpenDisableModal(false);
        }}
        onConfirm={() => {
          dispatch(disableUser(currentUser.id)).then(() => {
            setOpenDisableModal(false);
            showSnackBar(t('user_disabled_success'), 'success');
          });
        }}
        confirmText={t('disable')}
        question={t('confirm_disable_user', {
          user: `${currentUser?.firstName} ${currentUser?.lastName}`
        })}
      />
      {renderEditUserModal()}
    </Box>
  );
};

export default People;
