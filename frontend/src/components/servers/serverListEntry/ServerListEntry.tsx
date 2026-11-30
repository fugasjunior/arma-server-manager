import TableRow from '@mui/material/TableRow';
import TableCell from '@mui/material/TableCell';
import {Stack} from '@mui/material';
import {ServerDto} from '../../../api/generated';
import ExpandMoreIcon from '@mui/icons-material/ExpandMore';
import ExpandLessIcon from '@mui/icons-material/ExpandLess';
import {useState} from 'react';
import IconButton from '@mui/material/IconButton';
import {ServerListEntryDetails} from './ServerListEntryDetails.tsx';
import {ServerStatusDetails} from './ServerStatusDetails.tsx';
import {ServerHeader} from './ServerHeader.tsx';
import {SeverControls} from './SeverControls.tsx';
import {ServerActionsMenu} from './ServerActionsMenu.tsx';
import {useServerStatus} from '../../../hooks/queries/useServerStatus.ts';
import PermissionGuard from '../../auth/PermissionGuard';
import ServerStatusIndicator from '../../../UI/ServerStatusIndicator.tsx';
import {ServerStatus} from '../../../api/generated';

type ServerListEntryProps = {
    server: ServerDto;
    serverWithSamePortRunning: boolean;
    onStartServer: (id: number) => void;
    onStopServer: (id: number) => void;
    onRestartServer: (id: number) => void;
    onDeleteServer: (id: number) => void;
    onOpenLogs: (id: number) => void;
    onDuplicateServer: (server: ServerDto) => void;
    onTargetHcChanged?: () => void;
    onToggleAutoStart?: (id: number, enabled: boolean) => void;
};

const ServerListEntry = (props: ServerListEntryProps) => {
    const {
        server,
        onStartServer,
        onStopServer,
        onRestartServer,
        onDeleteServer,
        onDuplicateServer,
        serverWithSamePortRunning,
    } = props;

    const {data: status = null} = useServerStatus(server.id);
    const [isExpanded, setExpanded] = useState(false);

    if (server.id === undefined) {
        console.error('Server should have ID assigned.');
        return;
    }

    const handleExpandClick = () => {
        setExpanded((prevState) => !prevState);
    };

    return (
        <>
            <TableRow id={`server-${server.id}-list-entry`} className="server-list-entry">
                <TableCell colSpan={5}>
                    <Stack
                        direction={{xs: 'column', sm: 'row'}}
                        sx={{alignItems: {xs: 'stretch', sm: 'center'}, gap: 2, minWidth: 0}}
                    >
                        <ServerHeader server={server} />
                        <Stack
                            direction="row"
                            spacing={1}
                            sx={{
                                alignItems: 'center',
                                flexWrap: 'wrap',
                                ml: {sm: 'auto'},
                                justifyContent: {xs: 'space-between', sm: 'flex-end'},
                            }}
                        >
                            <ServerStatusIndicator status={status?.status} />
                            {status?.status === ServerStatus.Running && <ServerStatusDetails status={status} />}
                            <PermissionGuard permission="SERVER_OPERATE">
                                <SeverControls
                                    serverRunning={status?.alive ?? null}
                                    server={server}
                                    onStartServer={() => onStartServer(server.id as number)}
                                    onStopServer={() => onStopServer(server.id as number)}
                                    onRestartServer={() => onRestartServer(server.id as number)}
                                    disabled={serverWithSamePortRunning || status?.status === ServerStatus.Stopping}
                                />
                            </PermissionGuard>
                            <ServerActionsMenu
                                server={server}
                                onDuplicateServer={onDuplicateServer}
                                onDeleteServer={onDeleteServer}
                            />
                            <IconButton data-testid={`server-${server.id}-expand-btn`} onClick={handleExpandClick}>
                                {isExpanded ? <ExpandLessIcon /> : <ExpandMoreIcon />}
                            </IconButton>
                        </Stack>
                    </Stack>
                </TableCell>
            </TableRow>
            {isExpanded && (
                <TableRow>
                    <TableCell colSpan={5}>
                        <ServerListEntryDetails
                            server={server}
                            serverStatus={status}
                            onClick={() => props.onOpenLogs(server.id as number)}
                            onTargetHcChanged={props.onTargetHcChanged}
                            onToggleAutoStart={props.onToggleAutoStart}
                        />
                    </TableCell>
                </TableRow>
            )}
        </>
    );
};

export default ServerListEntry;
