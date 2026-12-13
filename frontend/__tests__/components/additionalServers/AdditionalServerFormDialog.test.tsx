import React from 'react';
import {screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';

const {createAdditionalServer, updateAdditionalServer, getAdditionalServerStatusScripts} = vi.hoisted(() => ({
    createAdditionalServer: vi.fn(),
    updateAdditionalServer: vi.fn(),
    getAdditionalServerStatusScripts: vi.fn(),
}));
vi.mock('../../../src/api/client', () => ({
    additionalServersApi: {createAdditionalServer, updateAdditionalServer, getAdditionalServerStatusScripts},
}));

import AdditionalServerFormDialog from '../../../src/components/additionalServers/AdditionalServerFormDialog';
import {AdditionalServerDto} from '../../../src/api/generated';
import renderWithPermissions from '../../helpers/renderWithPermissions';

const existingServer: AdditionalServerDto = {
    id: 7,
    name: 'Minecraft',
    imageUrl: 'https://example.com/mc.png',
    executable: '/srv/scripts/java/bin/java',
    workingDirectory: '/srv/minecraft',
    arguments: ['-jar', 'server.jar', 'nogui'],
};

beforeEach(() => {
    vi.clearAllMocks();
    createAdditionalServer.mockResolvedValue({data: {}});
    updateAdditionalServer.mockResolvedValue({data: {}});
    getAdditionalServerStatusScripts.mockResolvedValue({data: {scripts: ['minecraft-java.sh', 'quake3.sh']}});
});

describe('AdditionalServerFormDialog', () => {
    it('creates a server with ordered arguments', async () => {
        const user = userEvent.setup();
        const onClose = vi.fn();
        renderWithPermissions(
            <AdditionalServerFormDialog launchSettingsEditable executableBasePath="/srv/scripts" onClose={onClose} />,
            [],
        );

        await user.type(screen.getByLabelText(/^Name/), 'Valheim');
        await user.type(screen.getByLabelText(/^Executable/), '/srv/scripts/valheim.sh');
        await user.type(screen.getByLabelText(/^Working directory/), '/srv/valheim');
        await user.click(screen.getByRole('button', {name: 'Add argument'}));
        await user.type(screen.getByLabelText('Argument 1'), '-port');
        await user.click(screen.getByRole('button', {name: 'Add argument'}));
        await user.type(screen.getByLabelText('Argument 2'), '-nographics');
        await user.click(screen.getByRole('button', {name: 'Add argument'}));
        await user.type(screen.getByLabelText('Argument 3'), '2456');
        await user.click(screen.getByRole('button', {name: 'move argument 3 up'}));
        await user.click(screen.getByRole('button', {name: 'remove argument 3'}));
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(createAdditionalServer).toHaveBeenCalledWith({
            additionalServerRequestDto: {
                name: 'Valheim',
                imageUrl: undefined,
                executable: '/srv/scripts/valheim.sh',
                workingDirectory: '/srv/valheim',
                arguments: ['-port', '2456'],
                ports: [],
                queryType: 'NONE',
                queryPort: undefined,
            },
        });
    });

    it('sends ports and rejects invalid ones', async () => {
        const user = userEvent.setup();
        const onClose = vi.fn();
        renderWithPermissions(
            <AdditionalServerFormDialog server={existingServer} launchSettingsEditable onClose={onClose} />,
            [],
        );

        await user.type(screen.getByLabelText(/^Ports/), '25565, 25565');
        await user.click(screen.getByRole('button', {name: 'Save'}));
        expect(await screen.findByText('Port 25565 is listed more than once')).toBeInTheDocument();

        await user.clear(screen.getByLabelText(/^Ports/));
        await user.type(screen.getByLabelText(/^Ports/), '70000');
        await user.click(screen.getByRole('button', {name: 'Save'}));
        expect(await screen.findByText('Ports must be whole numbers between 1 and 65535')).toBeInTheDocument();
        expect(updateAdditionalServer).not.toHaveBeenCalled();

        await user.clear(screen.getByLabelText(/^Ports/));
        await user.type(screen.getByLabelText(/^Ports/), '25565 25575');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(updateAdditionalServer).toHaveBeenCalledWith(
            expect.objectContaining({
                additionalServerRequestDto: expect.objectContaining({ports: [25565, 25575]}),
            }),
        );
    });

    it('requires a name', async () => {
        const user = userEvent.setup();
        renderWithPermissions(<AdditionalServerFormDialog launchSettingsEditable onClose={vi.fn()} />, []);

        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(await screen.findByText('Name is required')).toBeInTheDocument();
        expect(createAdditionalServer).not.toHaveBeenCalled();
    });

    it('locks launch settings and keeps them unchanged when they are not editable', async () => {
        const user = userEvent.setup();
        const onClose = vi.fn();
        renderWithPermissions(
            <AdditionalServerFormDialog server={existingServer} launchSettingsEditable={false} onClose={onClose} />,
            [],
        );

        expect(screen.getByLabelText(/^Executable/)).toBeDisabled();
        expect(screen.getByLabelText(/^Working directory/)).toBeDisabled();
        expect(screen.getByLabelText('Argument 1')).toBeDisabled();
        expect(screen.queryByRole('button', {name: 'Add argument'})).not.toBeInTheDocument();

        await user.clear(screen.getByLabelText(/^Name/));
        await user.type(screen.getByLabelText(/^Name/), 'Minecraft SMP');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(updateAdditionalServer).toHaveBeenCalledWith({
            serverId: 7,
            additionalServerRequestDto: {
                name: 'Minecraft SMP',
                imageUrl: 'https://example.com/mc.png',
                executable: '/srv/scripts/java/bin/java',
                workingDirectory: '/srv/minecraft',
                arguments: ['-jar', 'server.jar', 'nogui'],
                ports: [],
                queryType: 'NONE',
                queryPort: undefined,
            },
        });
    });

    it('sends query type and port, requiring the port when queried', async () => {
        const user = userEvent.setup();
        const onClose = vi.fn();
        renderWithPermissions(
            <AdditionalServerFormDialog server={existingServer} launchSettingsEditable onClose={onClose} />,
            [],
        );

        expect(screen.queryByLabelText(/^Query port/)).not.toBeInTheDocument();
        await user.click(screen.getByRole('combobox', {name: 'Status query'}));
        await user.click(screen.getByRole('option', {name: 'Steam server query (A2S)'}));
        await user.click(screen.getByRole('button', {name: 'Save'}));
        expect(await screen.findByText('Query port must be a number between 1 and 65535')).toBeInTheDocument();
        expect(updateAdditionalServer).not.toHaveBeenCalled();

        await user.type(screen.getByLabelText(/^Query port/), '27016');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(updateAdditionalServer).toHaveBeenCalledWith(
            expect.objectContaining({
                additionalServerRequestDto: expect.objectContaining({queryType: 'A2S', queryPort: 27016}),
            }),
        );
    });

    it('queries a server with a status script', async () => {
        const user = userEvent.setup();
        const onClose = vi.fn();
        renderWithPermissions(
            <AdditionalServerFormDialog server={existingServer} launchSettingsEditable onClose={onClose} />,
            [],
        );

        await user.click(screen.getByRole('combobox', {name: 'Status query'}));
        await user.click(await screen.findByRole('option', {name: 'Script: quake3.sh'}));
        await user.type(screen.getByLabelText(/^Query port/), '28960');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(updateAdditionalServer).toHaveBeenCalledWith(
            expect.objectContaining({
                additionalServerRequestDto: expect.objectContaining({
                    queryType: 'SCRIPT',
                    queryScript: 'quake3.sh',
                    queryPort: 28960,
                }),
            }),
        );
    });

    it('keeps a status script that is missing from the directory', async () => {
        const user = userEvent.setup();
        const onClose = vi.fn();
        const server: AdditionalServerDto = {
            ...existingServer,
            queryType: 'SCRIPT',
            queryScript: 'deleted.sh',
            queryPort: 25565,
        };
        renderWithPermissions(
            <AdditionalServerFormDialog server={server} launchSettingsEditable onClose={onClose} />,
            [],
        );

        expect(await screen.findByText('Script: deleted.sh (missing)')).toBeInTheDocument();
        await user.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(updateAdditionalServer).toHaveBeenCalledWith(
            expect.objectContaining({
                additionalServerRequestDto: expect.objectContaining({
                    queryType: 'SCRIPT',
                    queryScript: 'deleted.sh',
                    queryPort: 25565,
                }),
            }),
        );
    });

    it('points to the status scripts directory when there are no scripts', async () => {
        getAdditionalServerStatusScripts.mockResolvedValue({data: {scripts: []}});
        renderWithPermissions(
            <AdditionalServerFormDialog launchSettingsEditable executableBasePath="/srv/scripts" onClose={vi.fn()} />,
            [],
        );

        expect(await screen.findByText(/add status scripts to \/srv\/scripts\/status-queries/)).toBeInTheDocument();
    });

    it('does not list status scripts when launch settings are not editable', async () => {
        renderWithPermissions(
            <AdditionalServerFormDialog server={existingServer} launchSettingsEditable={false} onClose={vi.fn()} />,
            [],
        );

        expect(getAdditionalServerStatusScripts).not.toHaveBeenCalled();
    });
});
