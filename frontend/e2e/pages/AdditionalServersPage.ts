import {Locator, Page} from '@playwright/test';

export type AdditionalServerForm = {
    name?: string;
    executable?: string;
    workingDirectory?: string;
    arguments?: string[];
    ports?: string;
    /** Option of the "Status query" select, e.g. "Script: quake3.sh" */
    statusQuery?: string;
    queryPort?: string;
};

export class AdditionalServersPage {
    constructor(private readonly page: Page) {}

    async goto() {
        await this.page.goto('/additionalServers');
    }

    get dialog(): Locator {
        return this.page.getByRole('dialog');
    }

    async openAddDialog() {
        await this.page.getByRole('button', {name: 'Add server'}).click();
    }

    async openEditDialog(name: string) {
        await this.page.getByRole('button', {name: `edit ${name}`}).click();
    }

    async fill(form: AdditionalServerForm) {
        if (form.name !== undefined) await this.dialog.getByLabel('Name').fill(form.name);
        if (form.executable !== undefined) await this.dialog.getByLabel('Executable').fill(form.executable);
        if (form.workingDirectory !== undefined) {
            await this.dialog.getByLabel('Working directory').fill(form.workingDirectory);
        }
        if (form.ports !== undefined) await this.dialog.getByLabel('Ports').fill(form.ports);
        if (form.statusQuery !== undefined) {
            await this.dialog.getByRole('combobox', {name: 'Status query'}).click();
            await this.page.getByRole('option', {name: form.statusQuery}).click();
        }
        if (form.queryPort !== undefined) await this.dialog.getByLabel('Query port').fill(form.queryPort);
        for (const argument of form.arguments ?? []) {
            await this.dialog.getByRole('button', {name: 'Add argument'}).click();
            await this.dialog
                .getByLabel(/^Argument \d+$/)
                .last()
                .fill(argument);
        }
    }

    async save() {
        await this.dialog.getByRole('button', {name: 'Save'}).click();
    }

    startButton(): Locator {
        return this.page.getByRole('button', {name: 'Start', exact: true});
    }

    /** The innermost element holding both the server's name and its edit button. */
    serverRow(name: string): Locator {
        return this.page
            .locator('div')
            .filter({has: this.page.getByText(name, {exact: true})})
            .filter({has: this.page.getByRole('button', {name: `edit ${name}`})})
            .last();
    }

    stopButton(): Locator {
        return this.page.getByRole('button', {name: 'Stop', exact: true});
    }

    deleteButton(name: string): Locator {
        return this.page.getByRole('button', {name: `delete ${name}`});
    }

    async openLogs(name: string) {
        await this.page.getByRole('button', {name: `logs of ${name}`}).click();
    }

    async delete(name: string) {
        await this.deleteButton(name).click();
        await this.dialog.getByRole('button', {name: 'Delete'}).click();
    }
}
