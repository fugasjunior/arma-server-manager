import {useEffect, useRef, useState} from 'react';
import {TextField, Typography} from '@mui/material';
import IconButton from '@mui/material/IconButton';
import RefreshIcon from '@mui/icons-material/Refresh';
import FileDownloadIcon from '@mui/icons-material/FileDownload';

type LogViewerProps = {
    fetchLog: () => Promise<string>;
    onDownload: () => void;
    emptyMessage?: string;
};

export const LogViewer = ({fetchLog, onDownload, emptyMessage}: LogViewerProps) => {
    const [log, setLog] = useState('');
    const logTextArea = useRef<HTMLTextAreaElement>(null);

    async function refresh() {
        setLog(await fetchLog());
    }

    useEffect(() => {
        void refresh();
    }, []);

    useEffect(() => {
        if (logTextArea.current) {
            logTextArea.current.scrollTop = logTextArea.current.scrollHeight;
        }
    }, [log]);

    const isEmpty = log.length === 0;

    return (
        <div>
            {isEmpty && emptyMessage ? (
                <Typography sx={{m: 2}}>{emptyMessage}</Typography>
            ) : (
                <TextField multiline value={log} disabled fullWidth rows={25} inputRef={logTextArea} />
            )}
            <IconButton color="primary" aria-label="refresh logs" component="label" onClick={refresh}>
                <RefreshIcon />
            </IconButton>
            <IconButton
                color="primary"
                aria-label="download log file"
                component="label"
                onClick={onDownload}
                disabled={isEmpty}
            >
                <FileDownloadIcon />
            </IconButton>
        </div>
    );
};
