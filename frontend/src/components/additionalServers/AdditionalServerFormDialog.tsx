import {
    Alert,
    Button,
    Dialog,
    DialogActions,
    DialogContent,
    DialogTitle,
    IconButton,
    MenuItem,
    Stack,
    TextField,
    Typography,
} from '@mui/material';
import ArrowUpwardIcon from '@mui/icons-material/ArrowUpward';
import ArrowDownwardIcon from '@mui/icons-material/ArrowDownward';
import DeleteIcon from '@mui/icons-material/Delete';
import {Controller, useFieldArray, useForm, useWatch} from 'react-hook-form';
import {useMutation, useQueryClient} from '@tanstack/react-query';
import {toast} from 'react-toastify';
import {additionalServersApi} from '../../api/client';
import {queryKeys} from '../../api/queryKeys';
import {AdditionalServerDto, AdditionalServerQueryType, AdditionalServerRequestDto} from '../../api/generated';
import {useAdditionalServerStatusScripts} from '../../hooks/queries/useAdditionalServerStatusScripts';

type FormValues = {
    name: string;
    imageUrl: string;
    executable: string;
    workingDirectory: string;
    arguments: {value: string}[];
    ports: string;
    /** NONE, A2S, or SCRIPT_PREFIX followed by the script's file name */
    query: string;
    queryPort: string;
};

type AdditionalServerFormDialogProps = {
    server?: AdditionalServerDto;
    launchSettingsEditable: boolean;
    executableBasePath?: string;
    onClose: () => void;
};

const toFormValues = (server?: AdditionalServerDto): FormValues => ({
    name: server?.name ?? '',
    imageUrl: server?.imageUrl ?? '',
    executable: server?.executable ?? '',
    workingDirectory: server?.workingDirectory ?? '',
    arguments: (server?.arguments ?? []).map((value) => ({value})),
    ports: (server?.ports ?? []).join(', '),
    query: toQueryOption(server),
    queryPort: server?.queryPort?.toString() ?? '',
});

const SCRIPT_PREFIX = 'script:';

const toQueryOption = (server?: AdditionalServerDto): string =>
    server?.queryType === AdditionalServerQueryType.SCRIPT
        ? SCRIPT_PREFIX + (server.queryScript ?? '')
        : (server?.queryType ?? AdditionalServerQueryType.NONE);

const fromQueryOption = (query: string): Pick<AdditionalServerRequestDto, 'queryType' | 'queryScript'> =>
    query.startsWith(SCRIPT_PREFIX)
        ? {queryType: AdditionalServerQueryType.SCRIPT, queryScript: query.slice(SCRIPT_PREFIX.length)}
        : {queryType: query as AdditionalServerQueryType};

const isValidPort = (port: number) => Number.isInteger(port) && port >= 1 && port <= 65535;

const parsePorts = (ports: string): number[] =>
    ports
        .split(/[\s,]+/)
        .filter((port) => port.length > 0)
        .map(Number);

const validatePorts = (ports: string): true | string => {
    const parsed = parsePorts(ports);
    const invalid = parsed.find((port) => !isValidPort(port));
    if (invalid !== undefined) {
        return 'Ports must be whole numbers between 1 and 65535';
    }
    const duplicate = parsed.find((port, index) => parsed.indexOf(port) !== index);
    return duplicate === undefined || `Port ${duplicate} is listed more than once`;
};

const AdditionalServerFormDialog = ({
    server,
    launchSettingsEditable,
    executableBasePath,
    onClose,
}: AdditionalServerFormDialogProps) => {
    const queryClient = useQueryClient();
    const isCreate = !server;
    const {control, handleSubmit} = useForm<FormValues>({defaultValues: toFormValues(server)});
    const {fields, append, remove, move} = useFieldArray({control, name: 'arguments'});
    const queried = useWatch({control, name: 'query'}) !== AdditionalServerQueryType.NONE;
    const statusScripts = useAdditionalServerStatusScripts({enabled: launchSettingsEditable});
    const availableScripts = statusScripts.data ?? [];
    const storedScript = server?.queryType === AdditionalServerQueryType.SCRIPT ? server.queryScript : undefined;
    const scriptOptions =
        storedScript && !availableScripts.includes(storedScript)
            ? [...availableScripts, storedScript]
            : availableScripts;
    const isMissing = (script: string) => statusScripts.isSuccess && !availableScripts.includes(script);

    const saveMutation = useMutation({
        mutationFn: (request: AdditionalServerRequestDto) =>
            isCreate
                ? additionalServersApi.createAdditionalServer({additionalServerRequestDto: request})
                : additionalServersApi.updateAdditionalServer({
                      serverId: server.id!,
                      additionalServerRequestDto: request,
                  }),
        onSuccess: async () => {
            await queryClient.invalidateQueries({queryKey: queryKeys.additionalServers});
            toast.success(isCreate ? 'Server created.' : 'Server updated.');
            onClose();
        },
    });

    const onSubmit = (values: FormValues) => {
        // Launch settings the user can't edit are sent unchanged, which the backend accepts.
        const launchSettings = launchSettingsEditable ? values : toFormValues(server);
        saveMutation.mutate({
            name: values.name.trim(),
            imageUrl: values.imageUrl.trim() || undefined,
            executable: launchSettings.executable.trim(),
            workingDirectory: launchSettings.workingDirectory.trim(),
            arguments: launchSettings.arguments.map((argument) => argument.value),
            ports: parsePorts(values.ports),
            ...fromQueryOption(values.query),
            queryPort: queried ? Number(values.queryPort) : undefined,
        });
    };

    const launchDisabled = !launchSettingsEditable;

    return (
        <Dialog open onClose={onClose} maxWidth="md" fullWidth>
            <form onSubmit={handleSubmit(onSubmit)} noValidate>
                <DialogTitle>{isCreate ? 'Add additional server' : `Edit ${server.name}`}</DialogTitle>
                <DialogContent>
                    <Stack spacing={2} sx={{pt: 1}}>
                        <Controller
                            name="name"
                            control={control}
                            rules={{validate: (value) => value.trim().length > 0 || 'Name is required'}}
                            render={({field, fieldState}) => (
                                <TextField
                                    {...field}
                                    label="Name"
                                    required
                                    error={!!fieldState.error}
                                    helperText={fieldState.error?.message}
                                />
                            )}
                        />
                        <Controller
                            name="imageUrl"
                            control={control}
                            render={({field}) => <TextField {...field} label="Image URL" />}
                        />
                        <Controller
                            name="ports"
                            control={control}
                            rules={{validate: validatePorts}}
                            render={({field, fieldState}) => (
                                <TextField
                                    {...field}
                                    label="Ports"
                                    error={!!fieldState.error}
                                    helperText={
                                        fieldState.error?.message ??
                                        'Comma-separated. The server is not started while another server uses one of them.'
                                    }
                                />
                            )}
                        />
                        <Controller
                            name="query"
                            control={control}
                            render={({field}) => (
                                <TextField
                                    {...field}
                                    select
                                    label="Status query"
                                    helperText={
                                        'A queried server shows as running once it answers, with its player count.' +
                                        (launchSettingsEditable &&
                                        statusScripts.isSuccess &&
                                        availableScripts.length === 0
                                            ? ` For other games, add status scripts to ${executableBasePath}/status-queries (see the Additional servers guide in the docs).`
                                            : '')
                                    }
                                >
                                    <MenuItem value={AdditionalServerQueryType.NONE}>None (process only)</MenuItem>
                                    <MenuItem value={AdditionalServerQueryType.A2S}>Steam server query (A2S)</MenuItem>
                                    {scriptOptions.map((script) => (
                                        <MenuItem key={script} value={SCRIPT_PREFIX + script}>
                                            Script: {script}
                                            {isMissing(script) && ' (missing)'}
                                        </MenuItem>
                                    ))}
                                </TextField>
                            )}
                        />
                        {queried && (
                            <Controller
                                name="queryPort"
                                control={control}
                                rules={{
                                    validate: (value) =>
                                        isValidPort(Number(value)) || 'Query port must be a number between 1 and 65535',
                                }}
                                render={({field, fieldState}) => (
                                    <TextField
                                        {...field}
                                        label="Query port"
                                        required
                                        error={!!fieldState.error}
                                        helperText={fieldState.error?.message}
                                    />
                                )}
                            />
                        )}

                        <Typography variant="h6">Launch settings</Typography>
                        {launchDisabled ? (
                            <Alert severity="info">
                                Launch settings can only be changed when{' '}
                                <code>additional-servers.executable-base-path</code> is configured.
                            </Alert>
                        ) : (
                            server?.alive && (
                                <Alert severity="info">Changes to launch settings apply on the next start.</Alert>
                            )
                        )}
                        <Controller
                            name="executable"
                            control={control}
                            rules={{
                                validate: (value) =>
                                    launchDisabled || value.trim().length > 0 || 'Executable is required',
                            }}
                            render={({field, fieldState}) => (
                                <TextField
                                    {...field}
                                    label="Executable"
                                    required
                                    disabled={launchDisabled}
                                    error={!!fieldState.error}
                                    helperText={
                                        fieldState.error?.message ??
                                        (executableBasePath && `Absolute path inside ${executableBasePath}`)
                                    }
                                />
                            )}
                        />
                        <Controller
                            name="workingDirectory"
                            control={control}
                            rules={{
                                validate: (value) =>
                                    launchDisabled || value.trim().length > 0 || 'Working directory is required',
                            }}
                            render={({field, fieldState}) => (
                                <TextField
                                    {...field}
                                    label="Working directory"
                                    required
                                    disabled={launchDisabled}
                                    error={!!fieldState.error}
                                    helperText={fieldState.error?.message}
                                />
                            )}
                        />

                        <Typography variant="subtitle1">Arguments</Typography>
                        {fields.length === 0 && (
                            <Typography variant="body2" color="text.secondary">
                                No arguments
                            </Typography>
                        )}
                        {fields.map((field, index) => (
                            <Stack key={field.id} direction="row" spacing={1} sx={{alignItems: 'center'}}>
                                <Controller
                                    name={`arguments.${index}.value`}
                                    control={control}
                                    render={({field: argumentField}) => (
                                        <TextField
                                            {...argumentField}
                                            label={`Argument ${index + 1}`}
                                            size="small"
                                            fullWidth
                                            disabled={launchDisabled}
                                        />
                                    )}
                                />
                                {!launchDisabled && (
                                    <>
                                        <IconButton
                                            aria-label={`move argument ${index + 1} up`}
                                            disabled={index === 0}
                                            onClick={() => move(index, index - 1)}
                                        >
                                            <ArrowUpwardIcon />
                                        </IconButton>
                                        <IconButton
                                            aria-label={`move argument ${index + 1} down`}
                                            disabled={index === fields.length - 1}
                                            onClick={() => move(index, index + 1)}
                                        >
                                            <ArrowDownwardIcon />
                                        </IconButton>
                                        <IconButton
                                            aria-label={`remove argument ${index + 1}`}
                                            onClick={() => remove(index)}
                                        >
                                            <DeleteIcon />
                                        </IconButton>
                                    </>
                                )}
                            </Stack>
                        ))}
                        {!launchDisabled && (
                            <Button sx={{alignSelf: 'flex-start'}} onClick={() => append({value: ''})}>
                                Add argument
                            </Button>
                        )}
                    </Stack>
                </DialogContent>
                <DialogActions>
                    <Button onClick={onClose}>Cancel</Button>
                    <Button type="submit" variant="contained" disabled={saveMutation.isPending}>
                        Save
                    </Button>
                </DialogActions>
            </form>
        </Dialog>
    );
};

export default AdditionalServerFormDialog;
