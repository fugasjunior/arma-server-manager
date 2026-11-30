import {useQuery} from '@tanstack/react-query';
import {authApi} from '../../api/client';
import {queryKeys} from '../../api/queryKeys';

/** Enabled login methods. Undefined while loading or on error — callers fall back to local login only. */
export function useAuthConfig() {
    return useQuery({
        queryKey: queryKeys.authConfig,
        queryFn: async () => (await authApi.getAuthConfig()).data,
        staleTime: Infinity,
        retry: false,
    });
}
