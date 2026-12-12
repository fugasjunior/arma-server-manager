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
