# Backup and restore

## What to back up
The manager keeps its state in three places. Back them up together, so that the database matches the files on disk.

| What | Docker | Without Docker | Why it matters |
|---|---|---|---|
| Database | `db` service, volume `armaservermanager-db` | Your MySQL database | Users, roles, server settings, mod lists and presets, additional servers, Steam login |
| Storage | The `STORAGE_PATH` directory | The `directory.servers`, `directory.mods` and `directory.logs` directories | Game server files, mods, uploaded scenarios, logs |
| Configuration | `.env`, and the volume `armaservermanager-config` | The `config` directory in the directory you start the `.jar` from | Settings, and the **encryption secret** in `config/secrets.properties` |

### The encryption secret
The Steam password is stored encrypted with the encryption secret. If you didn't set `DATABASE_ENCRYPTION_SECRET`
(Docker) or `database.encryption.secret` (without Docker), the manager generated one on first start and saved it in
`config/secrets.properties`.

**If you restore the database without this secret, the stored Steam password can't be decrypted.** The manager starts
anyway, but downloads fail until you enter the Steam password again on the **Settings** page.

## Backing up with Docker
Run these commands in the directory with `docker-compose.yml` and `.env`.

1. Stop the manager, so that no server or download changes files during the backup. This also stops the game servers it
   runs.
   ```shell
   docker compose stop armaservermanager
   ```
2. Back up the database:
   ```shell
   docker compose exec db sh -c 'exec mysqldump --single-transaction -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' > asm-db.sql
   ```
3. Copy the `STORAGE_PATH` directory, for example with `rsync` or `tar`. It holds the game server files, so it can be
   large.
4. Copy `.env` and `docker-compose.yml`.
5. Back up the `armaservermanager-config` volume, which holds the encryption secret. Docker Compose adds the project
   name to volume names, so look up the full name with `docker volume ls` first:
   ```shell
   docker run --rm -v <project>_armaservermanager-config:/data -v "$PWD":/backup alpine tar czf /backup/asm-config.tgz -C /data .
   ```
6. Start the manager again:
   ```shell
   docker compose start armaservermanager
   ```

## Restoring with Docker
1. Put `.env` and `docker-compose.yml` back, and restore the `STORAGE_PATH` directory to the path set in `.env`.
2. Restore the `armaservermanager-config` volume before the first start:
   ```shell
   docker volume create <project>_armaservermanager-config
   docker run --rm -v <project>_armaservermanager-config:/data -v "$PWD":/backup alpine tar xzf /backup/asm-config.tgz -C /data
   ```
3. Start only the database (`--wait` waits until it is ready) and import the dump:
   ```shell
   docker compose up -d --wait db
   docker compose exec -T db sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' < asm-db.sql
   ```
4. Start everything:
   ```shell
   docker compose up -d
   ```

Restore with the same version of the manager you backed up, or a newer one: a newer version updates the database on
start. Don't run an older version on a database from a newer one.

## Without Docker
Back up the same things with your usual tools:

- the database, for example with `mysqldump --single-transaction <database name> > asm-db.sql`
- the `directory.servers`, `directory.mods` and `directory.logs` directories
- the `config` directory in the directory you start the `.jar` from, which holds
  `application.properties` and `secrets.properties`

Stop the manager before the backup. To restore, put everything back, import the dump into an empty database and start
the manager.
