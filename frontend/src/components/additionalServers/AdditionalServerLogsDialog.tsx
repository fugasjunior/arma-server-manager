import {Dialog, DialogContent, DialogTitle} from '@mui/material';
import {additionalServersApi} from '../../api/client';
import {downloadAdditionalServerLog} from '../../api/downloads';
import {LogViewer} from '../../UI/LogViewer';

type AdditionalServerLogsDialogProps = {
    serverId: number;
    serverName: string;
    onClose: () => void;
};

const AdditionalServerLogsDialog = ({serverId, serverName, onClose}: AdditionalServerLogsDialogProps) => (
    <Dialog open onClose={onClose} maxWidth="lg" fullWidth>
        <DialogTitle>Logs: {serverName}</DialogTitle>
        <DialogContent>
            <LogViewer
                fetchLog={async () => (await additionalServersApi.getAdditionalServerLog({serverId})).data}
                onDownload={() => downloadAdditionalServerLog(serverId)}
                emptyMessage="No logs available for this server"
            />
        </DialogContent>
    </Dialog>
);

export default AdditionalServerLogsDialog;
