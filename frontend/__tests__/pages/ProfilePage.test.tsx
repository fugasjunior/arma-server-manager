import React from 'react';
import {render, screen} from '@testing-library/react';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import ProfilePage from '../../src/pages/ProfilePage';
import {AuthContext} from '../../src/store/auth-context';
import {AuthSource} from '../../src/api/generated';

vi.mock('../../src/api/client', () => ({}));

function renderProfile(authSource: AuthSource) {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <AuthContext.Provider
                value={{
                    isLoggedIn: true,
                    isLoadingUser: false,
                    currentUser: {id: 1, username: 'alice', permissions: [], roles: [], authSource},
                    hasPermission: () => false,
                    login: async () => undefined,
                    logout: async () => undefined,
                }}
            >
                <ProfilePage />
            </AuthContext.Provider>
        </QueryClientProvider>,
    );
}

describe('ProfilePage', () => {
    test('local user can change password', () => {
        renderProfile(AuthSource.Local);

        expect(screen.getByRole('heading', {name: 'Change password'})).toBeInTheDocument();
        expect(screen.getByLabelText('Current password')).toBeInTheDocument();
    });

    test('SSO user sees no password form', () => {
        renderProfile(AuthSource.Oidc);

        expect(screen.queryByRole('heading', {name: 'Change password'})).not.toBeInTheDocument();
        expect(screen.queryByLabelText('Current password')).not.toBeInTheDocument();
        expect(screen.getByText(/managed by your identity provider/i)).toBeInTheDocument();
    });
});
