import React from 'react';
import {screen} from '@testing-library/react';

vi.mock('../../src/api/client', () => ({}));
vi.mock('../../src/config', () => ({
    __esModule: true,
    default: {
        apiUrl: '/api',
        dateFormat: {year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit'},
        version: 'test',
    },
}));
vi.mock('../../src/hooks/queries/useAdditionalServers');

import AdditionalServersPage from '../../src/pages/AdditionalServersPage';
import {AdditionalServerDto} from '../../src/api/generated';
import renderWithPermissions from '../helpers/renderWithPermissions';
import * as useAdditionalServersModule from '../../src/hooks/queries/useAdditionalServers';

const mockServer: AdditionalServerDto = {
    id: 1,
    name: 'Minecraft Server',
    imageUrl: 'http://example.com/minecraft.png',
    alive: true,
    startedAt: '2024-01-01T12:00:00Z',
};

beforeEach(() => {
    vi.clearAllMocks();
});

describe('AdditionalServersPage permissions', () => {
    it('does not poll API without ADDITIONAL_SERVER_VIEW', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: []},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, []);

        expect(mockUseAdditionalServers).toHaveBeenCalledWith({enabled: false});
    });

    it('polls API with ADDITIONAL_SERVER_VIEW', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: []},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW']);

        expect(mockUseAdditionalServers).toHaveBeenCalledWith({enabled: true});
    });

    it('hides server list without ADDITIONAL_SERVER_VIEW', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [mockServer]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, []);

        expect(screen.queryByText('Minecraft Server')).not.toBeInTheDocument();
    });

    it('shows server list with ADDITIONAL_SERVER_VIEW', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [mockServer]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW']);

        expect(screen.getByText('Minecraft Server')).toBeInTheDocument();
    });

    it('shows player count reported by the status query', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [{...mockServer, playersOnline: 12, maxPlayers: 32}]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW']);

        expect(screen.getByText('12/32 players')).toBeInTheDocument();
    });

    it('hides Stop button without ADDITIONAL_SERVER_OPERATE', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [mockServer]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW']);

        expect(screen.queryByRole('button', {name: 'Stop'})).not.toBeInTheDocument();
    });

    it('shows Stop button with ADDITIONAL_SERVER_OPERATE', () => {
        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [mockServer]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_OPERATE']);

        expect(screen.getByRole('button', {name: 'Stop'})).toBeInTheDocument();
    });

    it('hides Start button without ADDITIONAL_SERVER_OPERATE', () => {
        const notStartedServer: AdditionalServerDto = {
            ...mockServer,
            startedAt: undefined,
            alive: false,
        };

        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [notStartedServer]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW']);

        expect(screen.queryByRole('button', {name: 'Start'})).not.toBeInTheDocument();
    });

    it('shows Start button with ADDITIONAL_SERVER_OPERATE', () => {
        const notStartedServer: AdditionalServerDto = {
            ...mockServer,
            startedAt: undefined,
            alive: false,
        };

        const mockUseAdditionalServers = vi.spyOn(useAdditionalServersModule, 'useAdditionalServers');
        mockUseAdditionalServers.mockReturnValue({
            data: {servers: [notStartedServer]},
            isLoading: false,
        } as any);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_OPERATE']);

        expect(screen.getByRole('button', {name: 'Start'})).toBeInTheDocument();
    });

    const mockServers = (servers: AdditionalServerDto[], launchSettingsEditable = true) => {
        vi.spyOn(useAdditionalServersModule, 'useAdditionalServers').mockReturnValue({
            data: {servers, launchSettingsEditable},
            isLoading: false,
        } as any);
    };

    it('hides management actions without ADDITIONAL_SERVER_MANAGE', () => {
        mockServers([mockServer]);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_OPERATE']);

        expect(screen.queryByRole('button', {name: 'Add server'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'edit Minecraft Server'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'delete Minecraft Server'})).not.toBeInTheDocument();
    });

    it('shows management actions with ADDITIONAL_SERVER_MANAGE', () => {
        mockServers([mockServer]);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_MANAGE']);

        expect(screen.getByRole('button', {name: 'Add server'})).toBeEnabled();
        expect(screen.getByRole('button', {name: 'edit Minecraft Server'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'delete Minecraft Server'})).toBeInTheDocument();
    });

    it('disables Add server when launch settings are not editable', () => {
        mockServers([mockServer], false);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_MANAGE']);

        expect(screen.getByRole('button', {name: 'Add server'})).toBeDisabled();
    });

    it('disables delete while the server is running', () => {
        mockServers([mockServer]);

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_MANAGE']);

        expect(screen.getByRole('button', {name: 'delete Minecraft Server'})).toBeDisabled();
    });

    it('shows logs button only with ADDITIONAL_SERVER_LOGS_VIEW', () => {
        mockServers([mockServer]);

        const {unmount} = renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW']);
        expect(screen.queryByRole('button', {name: 'logs of Minecraft Server'})).not.toBeInTheDocument();
        unmount();

        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_LOGS_VIEW']);
        expect(screen.getByRole('button', {name: 'logs of Minecraft Server'})).toBeInTheDocument();
    });
});
