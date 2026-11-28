import React from 'react';
import {act, render, screen} from '@testing-library/react';
import '@testing-library/jest-dom';
import userEvent from '@testing-library/user-event';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MuiChipsInput} from 'mui-chips-input';
import RoleFormDialog from '../../../src/components/user-management/RoleFormDialog';
import {rolesApi} from '../../../src/api/client';
import {RoleDto} from '../../../src/api/generated';
import {useAuthConfig} from '../../../src/hooks/queries/useAuthConfig';
import {authConfigQuery, LOCAL_AND_SSO, LOCAL_ONLY} from '../../helpers/authConfigQuery';

jest.mock('../../../src/api/client', () => ({
    rolesApi: {createRole: jest.fn(), updateRole: jest.fn()},
}));
jest.mock('../../../src/hooks/queries/useAuthConfig');
// ESM-only library Jest cannot parse; chip entry itself (Enter / addOnBlur) is the library's behaviour
jest.mock('mui-chips-input', () => ({MuiChipsInput: jest.fn(() => null)}));

const mockUseAuthConfig = jest.mocked(useAuthConfig);
const mockCreateRole = jest.mocked(rolesApi.createRole);
const mockUpdateRole = jest.mocked(rolesApi.updateRole);
const mockChipsInput = jest.mocked(MuiChipsInput);

const existingRole: RoleDto = {id: 5, name: 'Operators', permissions: [], idpGroups: ['asm-ops']};

function renderDialog(role: RoleDto | null) {
    render(
        <QueryClientProvider client={new QueryClient()}>
            <RoleFormDialog open={true} role={role} permissions={[]} onClose={jest.fn()}/>
        </QueryClientProvider>
    );
}

const groupsInputProps = () => mockChipsInput.mock.lastCall![0];

beforeEach(() => {
    jest.clearAllMocks();
    mockCreateRole.mockResolvedValue({data: {}} as Awaited<ReturnType<typeof rolesApi.createRole>>);
    mockUpdateRole.mockResolvedValue({data: {}} as Awaited<ReturnType<typeof rolesApi.updateRole>>);
});

describe('RoleFormDialog IdP groups', () => {
    test('hidden and not sent when OIDC is disabled', async () => {
        const user = userEvent.setup();
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_ONLY));
        renderDialog(existingRole);

        expect(mockChipsInput).not.toHaveBeenCalled();
        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(mockUpdateRole).toHaveBeenCalledWith({
            id: 5,
            updateRoleRequest: expect.objectContaining({idpGroups: undefined}),
        });
    });

    test('shows existing groups and commits typed text on blur, like launch parameters', () => {
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderDialog(existingRole);

        expect(groupsInputProps()).toEqual(expect.objectContaining({
            label: 'Identity provider groups',
            value: ['asm-ops'],
            addOnBlur: true,
        }));
    });

    test('group typed but not yet committed as a chip is sent on save', async () => {
        const user = userEvent.setup();
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderDialog(existingRole);

        act(() => groupsInputProps().onInputChange!('  asm-admins '));
        expect(groupsInputProps().inputValue).toBe('  asm-admins ');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(mockUpdateRole).toHaveBeenCalledWith({
            id: 5,
            updateRoleRequest: expect.objectContaining({idpGroups: ['asm-ops', 'asm-admins']}),
        });
    });

    test('normalizes entered groups and sends them on save', async () => {
        const user = userEvent.setup();
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderDialog(existingRole);

        act(() => groupsInputProps().onChange!([' asm-ops ', '', 'asm-ops', 'asm-admins']));
        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(mockUpdateRole).toHaveBeenCalledWith({
            id: 5,
            updateRoleRequest: expect.objectContaining({idpGroups: ['asm-ops', 'asm-admins']}),
        });
    });

    test('new role is created with entered groups', async () => {
        const user = userEvent.setup();
        mockUseAuthConfig.mockReturnValue(authConfigQuery(LOCAL_AND_SSO));
        renderDialog(null);

        await user.type(screen.getByLabelText('Name'), 'SsoAdmins');
        act(() => groupsInputProps().onChange!(['asm-admins']));
        await user.click(screen.getByRole('button', {name: 'Create'}));

        expect(mockCreateRole).toHaveBeenCalledWith({
            createRoleRequest: expect.objectContaining({name: 'SsoAdmins', idpGroups: ['asm-admins']}),
        });
    });
});
