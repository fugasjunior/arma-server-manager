import {expect, test} from '@playwright/test';
import {getAuthenticatedPage} from '../fixtures/auth';
import {createBackendHelper} from '../fixtures/backend';
import {AdditionalServersPage} from '../pages/AdditionalServersPage';

let executableDir: string;

test.beforeEach(async () => {
    const backend = await createBackendHelper();
    await backend.reset();
    const servers = await backend.getJson<{executableBasePath: string}>('/api/additionalServers');
    executableDir = servers.executableBasePath;
    await backend.dispose();
});

test('add, edit, start, stop and delete an additional server', async ({browser}) => {
    const page = await getAuthenticatedPage(browser);
    const serversPage = new AdditionalServersPage(page);
    await serversPage.goto();
    await expect(page.getByText('No additional servers set up')).toBeVisible();

    await serversPage.openAddDialog();
    await serversPage.fill({
        name: 'Valheim',
        executable: `${executableDir}/server.sh`,
        workingDirectory: executableDir,
        arguments: ['-port', '2456'],
    });
    await serversPage.save();
    await expect(serversPage.dialog).toBeHidden();
    await expect(page.getByText('Valheim', {exact: true})).toBeVisible();

    await serversPage.openEditDialog('Valheim');
    await expect(serversPage.dialog.getByLabel('Argument 1', {exact: true})).toHaveValue('-port');
    await expect(serversPage.dialog.getByLabel('Argument 2', {exact: true})).toHaveValue('2456');
    await serversPage.fill({name: 'Valheim Rebirth'});
    await serversPage.save();
    await expect(page.getByText('Valheim Rebirth', {exact: true})).toBeVisible();

    await serversPage.startButton().click();
    await expect(page.getByText('Running', {exact: true})).toBeVisible();
    await expect(serversPage.deleteButton('Valheim Rebirth')).toBeDisabled();

    await serversPage.openLogs('Valheim Rebirth');
    await expect(serversPage.dialog.getByText('No logs available for this server')).toBeVisible();
    await page.keyboard.press('Escape');
    await expect(serversPage.dialog).toBeHidden();

    await serversPage.stopButton().click();
    await expect(serversPage.startButton()).toBeVisible({timeout: 10_000});

    await serversPage.delete('Valheim Rebirth');
    await expect(page.getByText('No additional servers set up')).toBeVisible();

    await page.close();
});

test('executable outside the configured directory is rejected', async ({browser}) => {
    const page = await getAuthenticatedPage(browser);
    const serversPage = new AdditionalServersPage(page);
    await serversPage.goto();

    await serversPage.openAddDialog();
    await expect(serversPage.dialog.getByText(`Absolute path inside ${executableDir}`)).toBeVisible();
    await serversPage.fill({name: 'Shell', executable: '/bin/sh', workingDirectory: executableDir});
    await serversPage.save();

    await expect(page.getByText(/must be located in/)).toBeVisible();
    await expect(serversPage.dialog).toBeVisible();

    await page.close();
});

test('server is not started while another server uses one of its ports', async ({browser}) => {
    const page = await getAuthenticatedPage(browser);
    const serversPage = new AdditionalServersPage(page);
    await serversPage.goto();

    for (const [name, ports] of [
        ["Garry's Mod", '27015'],
        ['Counter-Strike', '27020, 27015'],
    ]) {
        await serversPage.openAddDialog();
        await serversPage.fill({
            name,
            executable: `${executableDir}/server.sh`,
            workingDirectory: executableDir,
            ports,
        });
        await serversPage.save();
        await expect(serversPage.dialog).toBeHidden();
    }

    await serversPage.serverRow("Garry's Mod").getByRole('button', {name: 'Start', exact: true}).click();
    await expect(serversPage.serverRow("Garry's Mod").getByText('Running', {exact: true})).toBeVisible();

    await serversPage.serverRow('Counter-Strike').getByRole('button', {name: 'Start', exact: true}).click();
    await expect(page.getByText("Port conflict: Server 'Garry's Mod' already uses port 27015.")).toBeVisible();
    await expect(
        serversPage.serverRow('Counter-Strike').getByRole('button', {name: 'Start', exact: true}),
    ).toBeVisible();

    await serversPage.serverRow("Garry's Mod").getByRole('button', {name: 'Stop', exact: true}).click();
    await expect(serversPage.serverRow("Garry's Mod").getByRole('button', {name: 'Start', exact: true})).toBeVisible({
        timeout: 10_000,
    });

    await page.close();
});

test('server queried by a status script shows its player count', async ({browser}) => {
    const page = await getAuthenticatedPage(browser);
    const serversPage = new AdditionalServersPage(page);
    await serversPage.goto();

    await serversPage.openAddDialog();
    await serversPage.fill({
        name: 'Minecraft',
        executable: `${executableDir}/server.sh`,
        workingDirectory: executableDir,
        statusQuery: 'Script: e2e-status.sh',
        queryPort: '25565',
    });
    await serversPage.save();
    await expect(serversPage.dialog).toBeHidden();

    await serversPage.serverRow('Minecraft').getByRole('button', {name: 'Start', exact: true}).click();
    // The status query job runs every 10 seconds
    await expect(serversPage.serverRow('Minecraft').getByText('2/10 players')).toBeVisible({timeout: 20_000});
    await expect(serversPage.serverRow('Minecraft').getByText('Running', {exact: true})).toBeVisible();

    await serversPage.serverRow('Minecraft').getByRole('button', {name: 'Stop', exact: true}).click();
    await expect(serversPage.serverRow('Minecraft').getByRole('button', {name: 'Start', exact: true})).toBeVisible({
        timeout: 10_000,
    });

    await page.close();
});
