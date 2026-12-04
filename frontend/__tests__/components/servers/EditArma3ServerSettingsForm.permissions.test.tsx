import React from 'react';
import {screen} from '@testing-library/react';

vi.mock('../../../src/api/client', () => ({}));
vi.mock('../../../src/components/servers/CustomLaunchParametersInput', () => ({
    CustomLaunchParametersInput: () => null,
}));
vi.mock('../../../src/components/servers/difficulty/Arma3DifficultySettingsForm', () => ({
    __esModule: true,
    default: () => null,
}));
vi.mock('../../../src/components/servers/Arma3NetworkSettingsForm', () => ({
    __esModule: true,
    default: () => null,
}));
vi.mock('../../../src/config', () => ({
    __esModule: true,
    default: {
        apiUrl: '/api',
        dateFormat: {year: 'numeric', month: '2-digit', day: 'numeric', hour: '2-digit', minute: '2-digit'},
        version: 'test',
    },
}));

import EditArma3ServerSettingsForm from '../../../src/components/servers/EditArma3ServerSettingsForm';
import {Arma3ServerDto} from '../../../src/api/serverModels';
import renderWithPermissions from '../../helpers/renderWithPermissions';
import {ServerType} from '../../../src/api/generated';

const server: Arma3ServerDto = {
    name: 'Test',
    port: 2302,
    maxPlayers: 32,
    type: ServerType.Arma3,
};

const defaultProps = {
    server,
    onSubmit: vi.fn(),
    onCancel: vi.fn(),
};

beforeEach(() => vi.clearAllMocks());

describe('EditArma3ServerSettingsForm permissions', () => {
    it('hides password fields without SERVER_SECRETS_VIEW', () => {
        renderWithPermissions(<EditArma3ServerSettingsForm {...defaultProps} />, ['SERVER_VIEW', 'SERVER_MODIFY']);
        expect(screen.queryByLabelText('Server password')).not.toBeInTheDocument();
        expect(screen.queryByLabelText('Admin password')).not.toBeInTheDocument();
    });

    it('shows password fields with SERVER_SECRETS_VIEW', () => {
        renderWithPermissions(<EditArma3ServerSettingsForm {...defaultProps} />, [
            'SERVER_VIEW',
            'SERVER_MODIFY',
            'SERVER_SECRETS_VIEW',
        ]);
        expect(screen.getByLabelText('Server password')).toBeInTheDocument();
        expect(screen.getByLabelText('Admin password')).toBeInTheDocument();
    });

    it('hides submit button without SERVER_MODIFY', () => {
        renderWithPermissions(<EditArma3ServerSettingsForm {...defaultProps} />, ['SERVER_VIEW']);
        expect(screen.queryByRole('button', {name: /submit/i})).not.toBeInTheDocument();
    });

    it('shows submit button with SERVER_MODIFY', () => {
        renderWithPermissions(<EditArma3ServerSettingsForm {...defaultProps} />, ['SERVER_VIEW', 'SERVER_MODIFY']);
        expect(screen.getByRole('button', {name: /submit/i})).toBeInTheDocument();
    });

    it('disables name input without SERVER_MODIFY', () => {
        renderWithPermissions(<EditArma3ServerSettingsForm {...defaultProps} />, ['SERVER_VIEW']);
        expect(screen.getByRole('textbox', {name: /server name/i})).toBeDisabled();
    });

    it('enables name input with SERVER_MODIFY', () => {
        renderWithPermissions(<EditArma3ServerSettingsForm {...defaultProps} />, ['SERVER_VIEW', 'SERVER_MODIFY']);
        expect(screen.getByRole('textbox', {name: /server name/i})).not.toBeDisabled();
    });
});
