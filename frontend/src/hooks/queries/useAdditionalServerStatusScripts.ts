import {useQuery} from '@tanstack/react-query';
import {additionalServersApi} from '../../api/client';
import {queryKeys} from '../../api/queryKeys';

export function useAdditionalServerStatusScripts(options?: {enabled?: boolean}) {
    return useQuery({
        queryKey: queryKeys.additionalServerStatusScripts,
        queryFn: async () => (await additionalServersApi.getAdditionalServerStatusScripts()).data.scripts,
        enabled: options?.enabled,
    });
}
