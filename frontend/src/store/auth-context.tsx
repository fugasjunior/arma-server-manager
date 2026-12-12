import {createContext} from 'react';
import {AuthSource} from '../api/generated';

export interface CurrentUser {
    id: number;
    username: string;
    permissions: string[];
    roles: string[];
    authSource?: AuthSource;
}

export interface AuthContextType {
    isLoggedIn: boolean;
    isLoadingUser: boolean;
    currentUser: CurrentUser | null;
    hasPermission: (permission: string) => boolean;
    login: (username: string, password: string) => Promise<void>;
    logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextType>({
    isLoggedIn: false,
    isLoadingUser: true,
    currentUser: null,
    hasPermission: () => false,
    login: async () => undefined,
    logout: async () => undefined,
});
