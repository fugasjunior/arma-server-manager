import type {AuthConfigDto} from '../../src/api/generated';
import type {useAuthConfig} from '../../src/hooks/queries/useAuthConfig';

/** Return value for a mocked useAuthConfig; undefined data = still loading or request failed. */
export const authConfigQuery = (data?: AuthConfigDto) => ({data}) as ReturnType<typeof useAuthConfig>;

export const LOCAL_ONLY: AuthConfigDto = {localLoginEnabled: true, oidcEnabled: false};
export const LOCAL_AND_SSO: AuthConfigDto = {
    localLoginEnabled: true,
    oidcEnabled: true,
    oidcDisplayName: 'Authentik',
    oidcLoginUrl: '/oauth2/authorization/oidc',
};
export const SSO_ONLY: AuthConfigDto = {...LOCAL_AND_SSO, localLoginEnabled: false};
