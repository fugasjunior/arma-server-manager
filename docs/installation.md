# Installation
There are two ways to run the project.

## Docker setup (recommended)

### Prerequisites
- [Docker](https://docs.docker.com/engine/install/) installed

### Installation
Download `docker-compose.yml` and `.env` from the root of this repository and place them in the same directory. Follow the comments inside `.env` to configure the required values (database credentials, storage path, Steam API key). The remaining settings are optional and have sensible defaults.

`DATABASE_ENCRYPTION_SECRET` in `.env` is optional — if omitted, the app auto-generates a secure value on first startup and persists it to `config/secrets.properties` inside the container volume so it survives restarts. Keep a copy of it: see [Backup and restore](backup-and-restore.md).

After you've set up the values, run `docker compose up` to start the database and the server manager. The app will be accessible at http://localhost:8080 by default.

### First login

If you did not set `AUTH_USERNAME` / `AUTH_PASSWORD` in `.env`, the app creates an `admin` account with a randomly generated password on first startup. The credentials are printed **once** to the container log:

```
INFO c.f.s.s.SecurityBootstrap: Initial admin credentials (shown only once):
INFO c.f.s.s.SecurityBootstrap: Username: admin
INFO c.f.s.s.SecurityBootstrap: Password: <generated-password>
```

Retrieve them with `docker compose logs armaservermanager | grep -A2 "Initial admin credentials"`. Change the password after first login.

## Custom installation without Docker
While the Docker approach is recommended because of the ease of setup, there might be reasons why you'd wish to run
the manager natively.

You can find the `.jar` file in releases section of this repository. Follow the next steps to set it up manually.

### Prerequisites
[JDK 25](https://www.oracle.com/java/technologies/downloads/) + MySQL database

### Installing SteamCMD
Follow [this guide](https://developer.valvesoftware.com/wiki/SteamCMD#Downloading_SteamCMD) to install SteamCMD on your
server. After the installation is finished, set the full path to SteamCMD executable in `application.properties`. On
Linux, the default path when installing with package manager is `/usr/games/steamcmd`.

### Configuring the Admin UI app
There is a `config` directory bundled with the .jar executable file. In it, you will
find `application.properties.EXAMPLE`
file which contains sample configuration. Copy this file and name it `application.properties`.

Open the new file and set all the required properties as described.

`database.encryption.secret` in `application.properties` is optional — if omitted, the app auto-generates a secure random value on first startup and persists it to `config/secrets.properties` so it survives restarts. Do not commit this file, but keep a copy of it: see [Backup and restore](backup-and-restore.md).

### Setting up MySQL database with Docker
In the project you can find `docker-compose.yml` file for the MySQL database Docker container. Edit the environment
variables to match `application.properties`, **especially the database properties**, comment out the `armaservermanager`
service and then start the container with `docker-compose up -d`.

You can also use your own MySQL database server instead if you prefer to do so.

### Running the Admin UI app
Launch the application by running: `java -jar arma-server-manager.jar`. You should be able to access the GUI through
`http://localhost:8080` by default.

Next: [First time setup](first-time-setup.md).
