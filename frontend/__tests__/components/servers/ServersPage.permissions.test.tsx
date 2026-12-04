import React from 'react';
import ServersPage from '../../../src/pages/ServersPage';
import {useServers} from '../../../src/hooks/queries/useServers';
import renderWithPermissions from '../../helpers/renderWithPermissions';

vi.mock('../../../src/hooks/queries/useServers');
vi.mock('../../../src/api/client', () => ({
    serversApi: {
        getServerStatus: vi.fn(),
        startServer: vi.fn(),
        stopServer: vi.fn(),
        restartServer: vi.fn(),
        deleteServer: vi.fn(),
        createServer: vi.fn(),
    },
    scenariosApi: {},
}));
vi.mock('../../../src/hooks/queries/useServerScenarios', () => ({
    useServerScenarios: () => ({data: [], isLoading: false}),
}));
vi.mock('../../../src/config', () => ({
    __esModule: true,
    default: {
        apiUrl: '/api',
        dateFormat: {year: 'numeric', month: '2-digit', day: 'numeric', hour: '2-digit', minute: '2-digit'},
        version: 'test',
    },
}));
vi.mock('react-router', () => ({
    Link: ({children}: {children: React.ReactNode}) => <a>{children}</a>,
}));
vi.mock('react-toastify', () => ({toast: {success: vi.fn(), error: vi.fn()}}));

const mockUseServers = vi.mocked(useServers);

beforeEach(() => {
    vi.clearAllMocks();
    mockUseServers.mockReturnValue({data: []} as any);
});

describe('ServersPage permissions', () => {
    it('passes enabled:false to useServers without SERVER_VIEW', () => {
        renderWithPermissions(<ServersPage />, []);
        expect(mockUseServers).toHaveBeenCalledWith(expect.objectContaining({enabled: false}));
    });

    it('passes enabled:true to useServers with SERVER_VIEW', () => {
        renderWithPermissions(<ServersPage />, ['SERVER_VIEW']);
        expect(mockUseServers).toHaveBeenCalledWith(expect.objectContaining({enabled: true}));
    });
});
