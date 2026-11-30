import React from 'react';
import {render, screen} from '@testing-library/react';
import {MemoryRouter} from 'react-router';
import Login from '../../../src/components/auth/Login';
import {AuthContext} from '../../../src/store/auth-context';
import {useAuthConfig} from '../../../src/hooks/queries/useAuthConfig';
import {authConfigQuery, LOCAL_AND_SSO, LOCAL_ONLY, SSO_ONLY} from '../../helpers/authConfigQuery';

vi.mock('../../../src/api/client', () => ({}));
vi.mock('../../../src/hooks/queries/useAuthConfig');

const mockUseAuthConfig = vi.mocked(useAuthConfig);

function renderLogin(url = '/login') {
    render(
        <MemoryRouter initialEntries={[url]}>
            <AuthContext.Provider
                value={{
                    isLoggedIn: false,
                    isLoadingUser: false,
                    currentUser: null,
                    hasPermission: () => false,
                    login: async () => undefined,
                    logout: async () => undefined,
                }}
            >
                <Login />
            </AuthContext.Provider>
        </MemoryRouter>,
    );
}

beforeEach(() => vi.clearAllMocks());

describe('Login', () => {
    test('default config shows only the local login form', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_ONLY));
        renderLogin();

        expect(screen.getByLabelText(/user name/i)).toBeInTheDocument();
        expect(screen.getByTestId('login-submit')).toBeInTheDocument();
        expect(screen.queryByTestId('sso-login')).not.toBeInTheDocument();
    });

    test('falls back to the local login form when auth config is unavailable', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(undefined));
        renderLogin();

        expect(screen.getByTestId('login-submit')).toBeInTheDocument();
        expect(screen.queryByTestId('sso-login')).not.toBeInTheDocument();
    });

    test('shows SSO button below the local form when both are enabled', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderLogin();

        expect(screen.getByTestId('login-submit')).toBeInTheDocument();
        expect(screen.getByText('or')).toBeInTheDocument();
        const ssoButton = screen.getByTestId('sso-login');
        expect(ssoButton).toHaveTextContent('Sign in with Authentik');
        expect(ssoButton).toHaveAttribute('href', '/oauth2/authorization/oidc');
    });

    test('shows only the SSO button when local login is disabled', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(SSO_ONLY));
        renderLogin();

        expect(screen.queryByLabelText(/user name/i)).not.toBeInTheDocument();
        expect(screen.queryByTestId('login-submit')).not.toBeInTheDocument();
        expect(screen.getByTestId('sso-login')).toBeInTheDocument();
    });

    test('shows message for SSO error code', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderLogin('/login?error=no_matching_group');

        expect(screen.getByRole('alert')).toHaveTextContent(/not in any group that has access/i);
    });

    test('unknown SSO error code shows generic message', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderLogin('/login?error=something_else');

        expect(screen.getByRole('alert')).toHaveTextContent(/single sign-on failed/i);
    });
});
