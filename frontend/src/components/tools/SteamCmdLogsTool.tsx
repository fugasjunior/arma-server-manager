import {steamCmdApi} from '../../api/client';
import {downloadSteamCmdLog} from '../../api/downloads';
import {LogViewer} from '../../UI/LogViewer';

export const SteamCmdLogsTool = () => (
    <LogViewer fetchLog={async () => (await steamCmdApi.getSteamCmdLog()).data} onDownload={downloadSteamCmdLog} />
);
