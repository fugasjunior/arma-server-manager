# Configuration reference

## Where settings live
- **Docker:** in `.env`. `docker-compose.yml` passes them to the container as environment variables. The image sets
  the SteamCMD path and the data directories itself, so you don't configure those.
- **Without Docker:** in `config/application.properties`, in the directory you start the `.jar` from. Start from a copy
  of `config/application.properties.EXAMPLE`.

The tables below list each setting under both names. A `-` in the Docker column means `docker-compose.yml` doesn't pass
the setting on; see [Other settings with Docker](#other-settings-with-docker) to change it anyway.

## Required
| Property | Docker (`.env`) | Default | Description |
|---|---|---|---|
| - | `VERSION` | `latest` | Image version to run. See [Upgrading](upgrading.md). |
| - | `STORAGE_PATH` | - | Host directory for game server files, mods and logs. |
| `steam.api.key` | `STEAM_API_KEY` | - | Steam Web API key for Workshop mod information. Get one at https://steamcommunity.com/dev/apikey. |
| `spring.datasource.url` | `MYSQL_DB_URL` | - | JDBC URL of the database, for example `jdbc:mysql://localhost:3306/armaservermanager_db`. |
| `spring.datasource.username` | `MYSQL_USER` | - | Database user. |
| `spring.datasource.password` | `MYSQL_PASSWORD` | - | Database password. |
| - | `MYSQL_DB_NAME` | - | Name of the database the `db` service creates. Must match the name in `MYSQL_DB_URL`. |
| - | `MYSQL_ROOT_PASSWORD` | - | Root password of the `db` service. |

## Paths (without Docker)
Docker sets these for you.

| Property | Default | Description |
|---|---|---|
| `steamcmd.path` | - | Full path to the SteamCMD executable, for example `/usr/games/steamcmd`. |
| `steamcmd.cache.path` | - | Path to SteamCMD's saved login, `config.vdf`. |
| `directory.servers` | - | Where game servers are installed. |
| `directory.mods` | - | Where mods are installed. |
| `directory.logs` | - | Where game server logs are written. |

The manager refuses to start if one of these directories can't be created or isn't writable.

## Login and security
| Property | Docker (`.env`) | Default | Description |
|---|---|---|---|
| `auth.username` | `AUTH_USERNAME` | `admin` | Username of the first admin account. Only used on first start, when there are no users yet. |
| `auth.password` | `AUTH_PASSWORD` | generated | Password of the first admin account. If unset, a random one is printed to the log on first start. |
| `database.encryption.secret` | `DATABASE_ENCRYPTION_SECRET` | generated | Key that encrypts the stored Steam password. If unset, one is generated and saved in `config/secrets.properties`. See [Backup and restore](backup-and-restore.md#the-encryption-secret). |
| `server.servlet.session.timeout` | `SERVER_SERVLET_SESSION_TIMEOUT` | `2h` | How long users stay logged in, for example `30m`. Changes to a user (disabling, roles) take effect at their next login. |
| `cors.allowedOriginPatterns` | - | `*` | Origins allowed to call the API from a browser, comma-separated. |
| `server.forward-headers-strategy` | `SERVER_FORWARDHEADERSSTRATEGY` | - | Set to `framework` when the manager runs behind a reverse proxy. |

Single sign-on settings are described in [Single sign-on (OIDC)](sso-oidc.md).

## Servers
| Property | Docker (`.env`) | Default | Description |
|---|---|---|---|
| `server.stop.grace-period-seconds` | - | `60` | Seconds a server gets to shut down before it's killed. With Docker, keep `stop_grace_period` in `docker-compose.yml` (90 s) above it. |
| `additional-servers.executable-base-path` | `ADDITIONALSERVERS_EXECUTABLEBASEPATH` | - | Directory that additional server executables must be in. See [Additional servers](additional-servers.md). |
| `additionalMods` | - | - | Comma-separated mods added to every server start, outside the mod lists in the UI. |
| `log.rotation.max-files` | - | `5` | Rotated log files kept per server. |
| `log.rotation.max-size-mb` | - | `10` | Log size in MB at which a running server's log is rotated. |

## Web server
| Property | Docker (`.env`) | Default | Description |
|---|---|---|---|
| `server.port` | - | `8080` | Port of the web interface. |
| `spring.servlet.multipart.max-file-size` | - | `100MB` | Largest file you can upload, for example a scenario. |
| `spring.servlet.multipart.max-request-size` | - | `100MB` | Largest upload request. Keep it at least as large as `max-file-size`. |

## Docker only
| Docker (`.env`) | Default | Description |
|---|---|---|
| `TIMEZONE` | - | Container time zone, for example `Europe/London`. |
| `PUID`, `PGID` | owner of `STORAGE_PATH` | User and group ID the manager runs as. Only needed if `STORAGE_PATH` is owned by root. Uncomment them in `docker-compose.yml` too. |

## Other settings with Docker
`docker-compose.yml` passes only the variables it lists to the container. To change a setting marked `-` in the Docker
column, add it to the `environment:` list of the `armaservermanager` service. Write the property name in upper case,
replace dots with `_` and leave out dashes:

```yaml
    environment:
      # ...
      - LOG_ROTATION_MAXFILES=10
      - CORS_ALLOWEDORIGINPATTERNS=https://asm.example.com
```
