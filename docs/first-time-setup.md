# First time setup

## Connecting your Steam account
The manager uses SteamCMD to download and update game servers and workshop mods, and SteamCMD needs a Steam account to
log in with. We recommend creating a separate Steam account for this rather than using your main one.

### Setup wizard
The first time you log in, the manager opens a setup wizard if no Steam account is set up yet. You need the
*STEAM_AUTH_ADMIN* permission to see it (Admin role by default).

1. Enter your Steam username and password.
2. Confirm the login with Steam Guard:
   - **Email Steam Guard:** Steam emails you a code. Enter it in the *Steam Guard* step.
   - **Steam mobile app:** approve the login in the app while the wizard says it's logging in (this can take up to
     about a minute). You can also type the current code from the app instead, either straight away in the optional
     *Steam Guard Code* field or in the next step.
3. Click *Finish*.

If you skipped the wizard, set up the account on the **Settings** page under *Steam Auth*, or open the wizard again
with *Re-run setup wizard*.

### When the Steam session expires
The manager logs in with your password and Steam Guard code once. SteamCMD then remembers the session, and downloads
and updates reuse it without asking for a code. The manager checks the session every 15 minutes and shows its state on
the **Settings** page (*Session: Active* or *Session: Expired*).

If Steam ends the session, downloads fail and the page shows *Session: Expired*. Log in again on the **Settings** page
with your password and a new Steam Guard code.

## Installing server files
After connecting your Steam account, navigate to "Dashboard" tab and just click the "Install/Update" button on the servers you want
to install. The server will download its necessary files. This might take a few minutes or even a couple of hours depending on your network bandwidth, but eventually, the installation
should finish.

## Configuring your first server
Head to "Servers" tab and click the "Create new server" button. From the dropdown, select which server you want to create.
After that, finish the configuration and press "Submit" to create the server.

Now, you should already see the server appear in the servers list. Now you're pretty much done - try running the server!
