import type {Mock} from 'vitest';
import {screen, waitFor, act} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import SteamAuthForm from '../../../src/components/appConfig/SteamAuthForm';
import {steamAuthApi} from '../../../src/api/client';
import renderWithPermissions from '../../helpers/renderWithPermissions';

vi.mock('../../../src/api/client', () => ({
    steamAuthApi: {
        getSteamAuth: vi.fn(),
        getSteamAuthStatus: vi.fn(),
        steamLogin: vi.fn(),
        clearSteamAuth: vi.fn(),
    },
}));

vi.mock('react-toastify', () => ({toast: {success: vi.fn(), error: vi.fn()}}));

const mockedSteamAuthApi = vi.mocked(steamAuthApi);

const renderForm = () => renderWithPermissions(<SteamAuthForm />, ['STEAM_AUTH_ADMIN']);

describe('SteamAuthForm', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        (mockedSteamAuthApi.getSteamAuth as Mock).mockResolvedValue({
            data: {username: 'olduser', password: ''},
        });
        (mockedSteamAuthApi.getSteamAuthStatus as Mock).mockResolvedValue({
            data: {isConfigured: true, sessionStatus: 'ACTIVE'},
        });
        (mockedSteamAuthApi.steamLogin as Mock).mockResolvedValue({
            data: {result: 'SUCCESS'},
        });
        (mockedSteamAuthApi.clearSteamAuth as Mock).mockResolvedValue({});
    });

    it('loads and displays saved credentials', async () => {
        renderForm();

        await waitFor(() => {
            expect(screen.getByLabelText(/user name/i)).toHaveValue('olduser');
        });
    });

    it('reflects submitted values in form after save, not stale data', async () => {
        renderForm();

        await waitFor(() => {
            expect(screen.getByLabelText(/user name/i)).toHaveValue('olduser');
        });

        const usernameInput = screen.getByLabelText(/user name/i);
        await userEvent.clear(usernameInput);
        await userEvent.type(usernameInput, 'newuser');

        await act(async () => {
            screen.getByRole('button', {name: /submit/i}).click();
        });

        await waitFor(() => {
            expect(mockedSteamAuthApi.steamLogin).toHaveBeenCalledWith(
                expect.objectContaining({
                    steamLoginRequestDto: expect.objectContaining({username: 'newuser'}),
                }),
            );
        });

        expect(screen.getByLabelText(/user name/i)).toHaveValue('newuser');
        expect(screen.getByLabelText(/^password$/i)).toHaveValue('');
    });
});
