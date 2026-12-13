# Upgrading

## Before you upgrade
1. **Read the release notes** of every version between yours and the new one, in
   [CHANGELOG.md](../CHANGELOG.md) or on the [releases page](https://github.com/fugasjunior/arma-server-manager/releases).
   They mention changes you may have to make yourself, such as changes to `docker-compose.yml`.
2. **Back up**, as described in [Backup and restore](backup-and-restore.md). The new version updates the database on
   its first start, and you can't go back to an older version without restoring a backup.

You can see which version you're running on the **About** page.

## Upgrading with Docker
`VERSION` in `.env` selects the image. `latest` is the newest release; a version number such as `1.8.0` pins that
release. With a pinned version, you decide when to upgrade.

1. Set `VERSION` in `.env` to the new version, or keep `latest`.
2. Compare your `docker-compose.yml` with the one from the new release (for example
   `https://github.com/fugasjunior/arma-server-manager/blob/v1.8.0/docker-compose.yml`) and copy over any changes.
   Keep your own changes, such as published ports. Do the same for new settings in `.env.EXAMPLE`.
3. Download the new image and restart:
   ```shell
   docker compose pull
   docker compose up -d
   ```

## Upgrading without Docker
1. Download the new `.jar` from the [releases page](https://github.com/fugasjunior/arma-server-manager/releases).
2. Compare your `config/application.properties` with `config/application.properties.EXAMPLE` from the new release
   and add any new settings you need.
3. Stop the manager, replace the `.jar` and start it again. Check that your Java version still matches the one in
   [Installation](installation.md).

## What happens during the upgrade
- Stopping the manager stops all game servers it runs. After the upgrade, servers with *Auto start* turned on start
  again by themselves; the others stay stopped until you start them.
- On its first start, the new version updates the database. This can make the first start take longer than usual.

## Going back to an older version
Downgrading isn't supported, because an older version doesn't know the newer database. To go back, restore the backup
you made before the upgrade, together with the older version.
