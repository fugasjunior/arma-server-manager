import {useState} from 'react';
import {
    Avatar,
    Button,
    Checkbox,
    Divider,
    FormControlLabel,
    IconButton,
    Stack,
    Tooltip,
    Typography,
} from '@mui/material';
import EditIcon from '@mui/icons-material/Edit';
import DeleteIcon from '@mui/icons-material/Delete';
import ArticleIcon from '@mui/icons-material/Article';
import {additionalServersApi} from '../api/client';
import {AdditionalServerDto, AdditionalServersDto, ServerStatus} from '../api/generated';
import PermissionGuard from '../components/auth/PermissionGuard';
import Paper from '@mui/material/Paper';
import config from '../config';
import TableSkeletons from '../UI/TableSkeletons';
import {useAdditionalServers} from '../hooks/queries/useAdditionalServers';
import {useQueryClient} from '@tanstack/react-query';
import {queryKeys} from '../api/queryKeys';
import {usePermission} from '../hooks/usePermission';
import ServerStatusIndicator from '../UI/ServerStatusIndicator.tsx';
import ConfirmationDialog from '../UI/ConfirmationDialog';
import AdditionalServerFormDialog from '../components/additionalServers/AdditionalServerFormDialog';
import AdditionalServerLogsDialog from '../components/additionalServers/AdditionalServerLogsDialog';

const updateServer = (id: number, changes: Partial<AdditionalServerDto>) => (old?: AdditionalServersDto) =>
    old && {...old, servers: old.servers?.map((s) => (s.id === id ? {...s, ...changes} : s))};

const AdditionalServersPage = () => {
    const queryClient = useQueryClient();
    const canView = usePermission('ADDITIONAL_SERVER_VIEW');
    const {data, isLoading} = useAdditionalServers({enabled: canView});
    const additionalServers = data?.servers ?? [];
    const launchSettingsEditable = !!data?.launchSettingsEditable;
    const [editedServer, setEditedServer] = useState<AdditionalServerDto | null>(null);
    const [creating, setCreating] = useState(false);
    const [logsServer, setLogsServer] = useState<AdditionalServerDto | null>(null);
    const [deletedServer, setDeletedServer] = useState<AdditionalServerDto | null>(null);

    // Refreshes even when the call fails, which undoes the optimistic update. The API client shows the error.
    const runAndRefresh = async (action: () => Promise<unknown>) => {
        try {
            await action();
        } catch {
            // already reported by the API client
        } finally {
            await queryClient.invalidateQueries({queryKey: queryKeys.additionalServers});
        }
    };

    const handleStart = async (id: number) => {
        queryClient.setQueryData(
            queryKeys.additionalServers,
            updateServer(id, {alive: true, status: ServerStatus.Starting}),
        );
        await runAndRefresh(() => additionalServersApi.startAdditionalServer({serverId: id}));
    };

    const handleStop = async (id: number) => {
        queryClient.setQueryData(
            queryKeys.additionalServers,
            updateServer(id, {alive: false, status: ServerStatus.Stopping}),
        );
        await runAndRefresh(() => additionalServersApi.stopAdditionalServer({serverId: id}));
    };

    const handleToggleAutoStart = async (id: number, enabled: boolean) => {
        queryClient.setQueryData(queryKeys.additionalServers, updateServer(id, {autoStart: enabled}));
        await runAndRefresh(() =>
            additionalServersApi.setAdditionalServerAutoStart({serverId: id, autoStartDto: {enabled}}),
        );
    };

    const handleDelete = async () => {
        const server = deletedServer!;
        setDeletedServer(null);
        await runAndRefresh(() => additionalServersApi.deleteAdditionalServer({serverId: server.id!}));
    };

    const isRunning = (server: AdditionalServerDto) => server.alive || server.status === ServerStatus.Stopping;

    return (
        <PermissionGuard permission="ADDITIONAL_SERVER_VIEW">
            <>
                <PermissionGuard permission="ADDITIONAL_SERVER_MANAGE">
                    <Stack direction="row" sx={{justifyContent: 'flex-end', mb: 2}}>
                        <Tooltip
                            title={
                                launchSettingsEditable
                                    ? ''
                                    : 'Set additional-servers.executable-base-path to add servers from the UI'
                            }
                        >
                            <span>
                                <Button
                                    variant="contained"
                                    disabled={!launchSettingsEditable}
                                    onClick={() => setCreating(true)}
                                >
                                    Add server
                                </Button>
                            </span>
                        </Tooltip>
                    </Stack>
                </PermissionGuard>
                {!isLoading && additionalServers.length === 0 && (
                    <Typography variant="h5" align="center">
                        No additional servers set up
                    </Typography>
                )}
                {!isLoading && additionalServers.length > 0 && (
                    <Paper>
                        <TableSkeletons count={8} spacing={6} display={isLoading} />
                        {!isLoading && (
                            <Stack spacing={2} divider={<Divider orientation="horizontal" flexItem />} sx={{p: 3}}>
                                {additionalServers.map((server) => (
                                    <Stack
                                        key={server.id}
                                        direction="row"
                                        sx={{alignItems: 'center', gap: 2, minWidth: 0}}
                                    >
                                        <Stack
                                            direction="row"
                                            spacing={3}
                                            sx={{alignItems: 'center', flex: 1, minWidth: 0}}
                                        >
                                            <Avatar src={server.imageUrl} alt={`${server.name} icon`} />
                                            <Typography variant="h6" noWrap>
                                                {server.name}
                                            </Typography>
                                        </Stack>
                                        <Stack direction="row" spacing={2} sx={{alignItems: 'center', ml: 'auto'}}>
                                            {server.startedAt && (
                                                <Typography variant="body2" color="text.secondary" noWrap>
                                                    Started at:{' '}
                                                    {new Date(server.startedAt).toLocaleString(
                                                        undefined,
                                                        config.dateFormat,
                                                    )}
                                                </Typography>
                                            )}
                                            {server.playersOnline != null && server.maxPlayers != null && (
                                                <Typography variant="body2" color="text.secondary" noWrap>
                                                    {server.playersOnline}/{server.maxPlayers} players
                                                </Typography>
                                            )}
                                            <ServerStatusIndicator status={server.status} />
                                            <PermissionGuard permission="ADDITIONAL_SERVER_LOGS_VIEW">
                                                <IconButton
                                                    aria-label={`logs of ${server.name}`}
                                                    onClick={() => setLogsServer(server)}
                                                >
                                                    <ArticleIcon />
                                                </IconButton>
                                            </PermissionGuard>
                                            <PermissionGuard permission="ADDITIONAL_SERVER_MANAGE">
                                                <IconButton
                                                    aria-label={`edit ${server.name}`}
                                                    onClick={() => setEditedServer(server)}
                                                >
                                                    <EditIcon />
                                                </IconButton>
                                                <Tooltip title={isRunning(server) ? 'Stop the server first' : ''}>
                                                    <span>
                                                        <IconButton
                                                            aria-label={`delete ${server.name}`}
                                                            disabled={isRunning(server)}
                                                            onClick={() => setDeletedServer(server)}
                                                        >
                                                            <DeleteIcon />
                                                        </IconButton>
                                                    </span>
                                                </Tooltip>
                                            </PermissionGuard>
                                            <PermissionGuard permission="ADDITIONAL_SERVER_OPERATE">
                                                <Stack direction="row" spacing={1} sx={{alignItems: 'center'}}>
                                                    <FormControlLabel
                                                        label="Auto start"
                                                        control={
                                                            <Checkbox
                                                                checked={!!server.autoStart}
                                                                onChange={(e) =>
                                                                    handleToggleAutoStart(server.id!, e.target.checked)
                                                                }
                                                                size="small"
                                                            />
                                                        }
                                                    />
                                                    {server.alive ? (
                                                        <Button
                                                            variant="contained"
                                                            color="error"
                                                            onClick={() => handleStop(server.id!)}
                                                        >
                                                            Stop
                                                        </Button>
                                                    ) : (
                                                        <Button
                                                            variant="contained"
                                                            color="primary"
                                                            disabled={
                                                                server.status === ServerStatus.Starting ||
                                                                server.status === ServerStatus.Stopping
                                                            }
                                                            onClick={() => handleStart(server.id!)}
                                                        >
                                                            Start
                                                        </Button>
                                                    )}
                                                </Stack>
                                            </PermissionGuard>
                                        </Stack>
                                    </Stack>
                                ))}
                            </Stack>
                        )}
                    </Paper>
                )}
                {(creating || editedServer) && (
                    <AdditionalServerFormDialog
                        server={editedServer ?? undefined}
                        launchSettingsEditable={launchSettingsEditable}
                        executableBasePath={data?.executableBasePath}
                        onClose={() => {
                            setCreating(false);
                            setEditedServer(null);
                        }}
                    />
                )}
                {logsServer && (
                    <AdditionalServerLogsDialog
                        serverId={logsServer.id!}
                        serverName={logsServer.name ?? ''}
                        onClose={() => setLogsServer(null)}
                    />
                )}
                <ConfirmationDialog
                    open={!!deletedServer}
                    onClose={() => setDeletedServer(null)}
                    onConfirm={handleDelete}
                    title={`Delete ${deletedServer?.name ?? ''}?`}
                    description="The server is removed from ASM. Its files on disk and its logs are kept."
                    actionLabel="Delete"
                />
            </>
        </PermissionGuard>
    );
};

export default AdditionalServersPage;
