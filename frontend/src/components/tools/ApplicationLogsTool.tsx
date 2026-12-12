import {applicationLogApi} from '../../api/client';
import {downloadApplicationLog} from '../../api/downloads';
import {LogViewer} from '../../UI/LogViewer';

export const ApplicationLogsTool = () => (
    <LogViewer
        fetchLog={async () => (await applicationLogApi.getApplicationLog()).data}
        onDownload={downloadApplicationLog}
    />
);
