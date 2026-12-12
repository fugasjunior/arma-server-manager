import React from 'react';
import {screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {QueryClient} from '@tanstack/react-query';

const {startAdditionalServer} = vi.hoisted(() => ({startAdditionalServer: vi.fn()}));
vi.mock('../../src/api/client', () => ({additionalServersApi: {startAdditionalServer}}));
vi.mock('../../src/hooks/queries/useAdditionalServers');

import AdditionalServersPage from '../../src/pages/AdditionalServersPage';
import {queryKeys} from '../../src/api/queryKeys';
import renderWithPermissions from '../helpers/renderWithPermissions';
import * as useAdditionalServersModule from '../../src/hooks/queries/useAdditionalServers';

beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(useAdditionalServersModule.useAdditionalServers).mockReturnValue({
        data: {servers: [{id: 1, name: 'Garry’s Mod', alive: false}]},
        isLoading: false,
    } as any);
});

describe('AdditionalServersPage actions', () => {
    it('refreshes the servers when starting fails', async () => {
        const invalidateQueries = vi.spyOn(QueryClient.prototype, 'invalidateQueries');
        startAdditionalServer.mockRejectedValue(new Error('Port conflict'));
        const user = userEvent.setup();
        renderWithPermissions(<AdditionalServersPage />, ['ADDITIONAL_SERVER_VIEW', 'ADDITIONAL_SERVER_OPERATE']);

        await user.click(screen.getByRole('button', {name: 'Start'}));

        await waitFor(() => expect(invalidateQueries).toHaveBeenCalledWith({queryKey: queryKeys.additionalServers}));
        expect(startAdditionalServer).toHaveBeenCalledWith({serverId: 1});
    });
});
