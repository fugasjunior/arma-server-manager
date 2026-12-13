# Troubleshooting

## Where to look first
- **Tools** page: the *SteamCMD logs* tab shows the output of server and mod downloads, the *Application logs* tab
  the manager's own log. You need the *APPLICATION_LOGS_VIEW* permission.
- **Server logs:** on the **Servers** page, expand a server and click *Logs*.
- **When the manager doesn't start**, the web interface isn't available, so read the log directly:
  - Docker: `docker compose logs armaservermanager`
  - Without Docker: `logs/spring-boot-logger.log` in the directory you start the `.jar` from

When a SteamCMD download fails, the application log contains SteamCMD's full output between
`SteamCMD ERROR OUTPUT START` and `SteamCMD ERROR OUTPUT END`.

## The manager doesn't start
**`Access denied for user 'armaservermanager'`**\
The manager can't log in to the database.
- Keep `.env` in the same directory as `docker-compose.yml`, and run `docker compose` from there.
- The `db` service creates the database user only the first time it starts with an empty volume. If you changed
  `MYSQL_USER` or `MYSQL_PASSWORD` in `.env` later, the database still expects the old values. Change them back, or
  change the password in the database.

**`directory.servers: directory '...' is not writable by the application user`** (or `cannot create directory`, or the
same for `directory.mods` or `directory.logs`)\
The manager checks on start that it can write to its data directories.
- Without Docker, give the user running the manager write access to the directory.
- With Docker, the manager runs as the owner of `STORAGE_PATH`. If that directory is owned by root, set `PUID` and
  `PGID` (see [Configuration reference](configuration.md#docker-only)).

**`auth.local-login-enabled=false requires a configured OIDC client registration`**\
You turned off local login without setting up single sign-on, so nobody could log in. Remove
`AUTH_LOCALLOGINENABLED=false` or finish the setup in [Single sign-on (OIDC)](sso-oidc.md).

## Downloads and installations fail
The **Dashboard** (game servers) and the **Mods** page (mods) show why a download failed:

| Message | What to do |
|---|---|
| Steam session expired. Re-authenticate on the Settings page. | Log in again on the **Settings** page, see [First time setup](first-time-setup.md#when-the-steam-session-expires). |
| Incorrect Steam authorization. Please check your username and password. | Enter the correct Steam username and password on the **Settings** page. |
| The given Steam account doesn't have correct subscription and cannot download the mod. | The Steam account must own the game the mod is for. |
| Steam rate limit reached from too many download/install requests. | Wait a while, then try again. |
| The mod was not found on the Workshop. | Check the mod ID. The mod may have been removed or made private. |
| The target game server is not installed. | Install the game server on the **Dashboard** first, then try again. |
| This mod is not compatible with any supported game (Arma 3 / DayZ). | The mod is for a game the manager doesn't support. |
| The installation was interrupted. Please try again. | The manager stopped during the download. Start the download again. |
| The server crashed during its verification run. | After installing, the manager starts the server once to check it. Look for the server's output in the application log. |
| Unidentified error / File system I/O error | Look at the *SteamCMD logs* on the **Tools** page. Check that there is enough free disk space: the manager doesn't check it. |

## A server doesn't start
**`Port conflict: Server '...' already uses port ...`**\
Another server run by the manager uses one of the same ports. Stop it, or change the ports of one of the servers. The
manager only checks its own servers, not ports taken by other programs on the machine.

For any other problem, open the server's *Logs*. The game server's own output usually shows why it stopped.

## Login problems
**A user forgot their password**\
An admin can set a new one: on the **Users** page, click *Reset password* next to the user.

**The only admin forgot their password**\
There's no built-in way to reset it. `AUTH_USERNAME` and `AUTH_PASSWORD` only create the first account, while there are
no users yet. To avoid this, give a second person the Admin role.

## Windows
Docker on Windows doesn't support `network_mode: host`, which `docker-compose.yml` uses. Remove it and publish the ports
yourself, as the comments in `docker-compose.yml` show, and use `jdbc:mysql://db:3306/...` as `MYSQL_DB_URL`
(see the comment in `.env.EXAMPLE`). Windows support is best effort.

## Getting help
Ask on [Discord](https://discord.gg/Yn93vCADPg) or open an
[issue](https://github.com/fugasjunior/arma-server-manager/issues). Include the version (see the **About** page) and the
relevant part of the log.
