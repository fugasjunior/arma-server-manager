# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [1.8.0]

### Added
- Optional single sign-on via OIDC for advanced setups (e.g. Authentik, Keycloak): users are created on first login, with optional role sync from identity provider groups. Local login is unchanged and remains the default. See [docs/sso-oidc.md](docs/sso-oidc.md)
- Graceful server stop: servers and headless clients get time to shut down (default 60 s, `server.stop.grace-period-seconds`) before being killed, shown with a new `STOPPING` status. On application shutdown all servers stop in parallel
- `/actuator/health` endpoint for health checks (public, returns status only)
- When a server crashes during the post-install dry run, its output is saved to `<logs>/<TYPE>_dryrun.log` and the exit code and last output lines are written to the application log

### Changed
- Smaller Docker image (1.2 GB → ~760 MB); updates now download ~85 MB instead of ~350 MB
- `docker-compose.yml`: MySQL and Adminer now listen on localhost only. Access from other machines needs an SSH tunnel (e.g. `ssh -L 8090:localhost:8090 <host>`)
- `docker-compose.yml`: `init: true` and `stop_grace_period: 90s` so servers can shut down cleanly when the container stops
- `docker-compose.yml`: MySQL 8.3 → 8.4 (`mysql:8.4.13.1`). The existing database is upgraded on first start; back it up before upgrading
- The application now refuses to start, naming the setting, if a configured data directory (`directory.servers`, `directory.mods`, `directory.logs`) can't be created or isn't writable. A missing SteamCMD binary only logs a warning
- Upgraded to Spring Boot 4.2, Kotlin 2.4 and Flyway 13, plus dependency updates

### Fixed
- `docker-compose.yml` uses the published image (`VERSION` from `.env`) again instead of building from source (regression in 1.7.0)
- Headless clients are now stopped when their Arma 3 server crashes
- Server restart no longer starts the new process while the old one is still running
- Arma 3 servers on the `profiling` branch failing to start in the Docker image (missing `libavahi-client3`)

### Security
- Scenario and BIKey file names are now confined to their directories (path traversal)

## [1.7.0]

### Added
- Per-instance Arma 3 server management — each server gets its own isolated instance directory (mods, keys, scenarios, profiles), with automatic migration of existing data on startup
- Per-server scenario and BIKey management, including BIKey upload/validation and server-provided key listing
- Per-headless-client profile directories
- Client-only and server-only mod flags, applied to server and headless client launch parameters
- Workshop mod update availability check — mods with a newer Workshop version are marked in the mods table
- Configurable automatic Workshop update schedule (app settings page, with its own permission)
- Automatic server start on application startup (Arma/DayZ/Reforger and additional servers)
- Server status indicator in the server and additional server lists
- Application log viewing and download from the Tools page
- Steam Guard mobile TOTP support in the Steam Auth wizard
- Reforger per-instance profile directory, shared addon download path, and `maxFPS` launch parameter
- Reforger scenario listing

### Changed
- Session timeout increased; 401 responses now redirect to the login page reliably
- Mod flags control reworked (replaces the previous toggle group)
- Various UI and mobile layout improvements (navbar, tables, list builder, additional servers page)
- Rate limit error message clarified

### Fixed
- Deleting mods that are still in use by a server
- Generic error shown when cached Steam credentials are not found
- Automatic restart request fired on first render

## [1.6.0]

### Added
- Advanced server configuration editing — edit raw server config directly with config overrides
- Headless client mod selection — assign mods per headless client

### Changed
- Authentication switched from JWT to session-based auth

### Fixed
- Container now runs as a non-root user
- Local mod directories are now initialized on startup
- Removed non-functional headless client field from the Arma 3 server settings form
- Steam Auth form and unauthorized API call handling
- About page rendering in dark mode

## [1.5.0]

### Added
- Local mods: sync and enable locally stored mod folders directly from the filesystem (#135)
- Role-based access control: multiple user accounts with configurable roles and permissions (#140)
- Server uninstallation from the dashboard (#125)
- Mod drag-to-reorder (load order is reflected in server launch parameters) (#155)
- Persistent headless clients (configuration survives manager restarts) (#118)
- Automatic daily server restart scheduling (per-server, configurable time)
- Auto-generated admin credentials on first startup when `AUTH_USERNAME`/`AUTH_PASSWORD` are not set in `.env`
- GitHub Actions CI/CD workflows
- Log file rotation (#119, #128)
- @extDB3 support (#137)

### Fixed
- Workshop mod installation is now async — the UI no longer blocks during downloads
- Server installation status no longer returns a stale cached response
- Deleting scenarios with '#' in the name now works correctly (#160)

## [1.4.1]

### Added
- Support for Expeditionary Forces CDLC

### Changed
- Workshop mod metadata now fetched via IPublishedFileService Steam API (more reliable than HTML scraping)

### Fixed
- `LazyInitializationException` on mod operations

## [1.4.0]

### Added
- Dark mode
- Server duplicate button
- SteamCMD download reliability improvements

### Fixed
- Error when toggling light/dark mode
- Various dependency updates and security patches

## [1.3.0]

### Added
- Server branch selection (stable vs. experimental)
- Support for installing unlisted Workshop mods
- Tactical ping option (Arma 3)
- Server-only mods flag

### Fixed
- Empty network settings form on edit
- Whitelabel error page replaced with proper error handling
- Incorrect "third person view" option labels

## [1.2.0]

### Added
- About page (shows app version)
- DayZ Experimental server support

### Fixed
- DayZ server config not loading on startup
- Headless client incorrectly available for DayZ and Reforger servers

## [1.1.0]

### Added
- Arma 3 difficulty settings configuration
- Mod preset import/export (Arma Launcher HTML format)
- Access to server logs from the UI
- Docker support

### Fixed
- Various authentication and stability fixes

## [1.0.0]

Initial release.

### Features
- Manage Arma 3, DayZ, and Arma Reforger dedicated servers
- SteamCMD-driven server installation and updates
- Steam Workshop mod download and management
- Community DLCs (cDLCs) selection
- Mod presets
- Scenario upload and management
- Headless client management (Arma 3)
- Additional game server support (Minecraft, etc.)
- System resource dashboard
- JWT-based authentication
