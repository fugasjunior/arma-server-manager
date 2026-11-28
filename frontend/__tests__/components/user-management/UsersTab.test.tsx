import React from 'react';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import '@testing-library/jest-dom';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import UsersTab from '../../../src/components/user-management/UsersTab';
import {AuthContext} from '../../../src/store/auth-context';
import {AuthSource, UserDto} from '../../../src/api/generated';
import {useAuthConfig} from '../../../src/hooks/queries/useAuthConfig';
import {authConfigQuery, LOCAL_AND_SSO, LOCAL_ONLY, SSO_ONLY} from '../../helpers/authConfigQuery';

jest.mock('../../../src/api/client', () => ({usersApi: {}}));
jest.mock('../../../src/hooks/queries/useAuthConfig');

const mockUseAuthConfig = jest.mocked(useAuthConfig);

const localUser: UserDto = {id: 1, username: 'admin', enabled: true, roles: [], authSource: AuthSource.Local};
const ssoUser: UserDto = {
    id: 2, username: 'sso-alice', enabled: true, roles: [],
    authSource: AuthSource.Oidc, rolesManagedExternally: true,
};

function renderUsersTab() {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AuthContext.Provider value={{
                isLoggedIn: true,
                isLoadingUser: false,
                currentUser: {id: 1, username: 'admin', permissions: ['USER_ADMIN'], roles: []},
                hasPermission: () => true,
                login: async () => undefined,
                logout: async () => undefined,
            }}>
                <UsersTab users={[localUser, ssoUser]} roles={[]}/>
            </AuthContext.Provider>
        </QueryClientProvider>
    );
}

beforeEach(() => jest.clearAllMocks());

describe('UsersTab', () => {
    test('default config shows no SSO elements', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_ONLY));
        renderUsersTab();

        expect(screen.queryByText('SSO')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: /new user/i})).toBeInTheDocument();
    });

    test('marks SSO users and locks their externally managed roles', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderUsersTab();

        expect(screen.getAllByText('SSO')).toHaveLength(1);
        const [localEdit, ssoEdit] = screen.getAllByRole('button', {name: 'Edit roles'});
        expect(localEdit).toBeEnabled();
        expect(ssoEdit).toBeDisabled();
        expect(screen.getByTitle('Roles are managed by the identity provider')).toBeInTheDocument();
    });

    test('offers password reset only for local users', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderUsersTab();

        expect(screen.getAllByTitle('Reset password')).toHaveLength(1);
    });

    test('delete dialog explains that SSO accounts are recreated and suggests disabling', async () => {
        const user = userEvent.setup();
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderUsersTab();

        await user.click(screen.getAllByTitle('Delete')[1]);

        expect(screen.getByText(/recreated on their next login with the same roles/)).toBeInTheDocument();
        expect(screen.getByText(/disable the user instead/)).toBeInTheDocument();
    });

    test('delete dialog for local user has no SSO hint', async () => {
        const user = userEvent.setup();
        const otherLocalUser: UserDto = {...localUser, id: 3, username: 'bob'};
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        render(
            <QueryClientProvider client={new QueryClient()}>
                <AuthContext.Provider value={{
                    isLoggedIn: true, isLoadingUser: false,
                    currentUser: {id: 1, username: 'admin', permissions: ['USER_ADMIN'], roles: []},
                    hasPermission: () => true, login: async () => undefined, logout: async () => undefined,
                }}>
                    <UsersTab users={[localUser, otherLocalUser]} roles={[]}/>
                </AuthContext.Provider>
            </QueryClientProvider>
        );

        await user.click(screen.getAllByTitle('Delete')[1]);

        expect(screen.getByText('Delete user "bob"? This cannot be undone.')).toBeInTheDocument();
    });

    test('hides user creation when local login is disabled', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(SSO_ONLY));
        renderUsersTab();

        expect(screen.queryByRole('button', {name: /new user/i})).not.toBeInTheDocument();
    });
});
