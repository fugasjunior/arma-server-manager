# Status script samples

Status scripts let Arma Server Manager show whether an additional server is really up, and how many players are
online, for games that don't answer the Steam server query (A2S). See "Status scripts" in the
[Additional servers guide](../../../docs/additional-servers.md#status-scripts) for how they work.

| Script | Protocol | Example games |
|---|---|---|
| `quake3.sh` | Quake 3 (GameDig `protocol-quake3`) | Call of Duty, CoD: United Offensive, CoD 2, CoD 4: Modern Warfare, CoD: World at War, Urban Terror, Quake III Arena, Wolfenstein: Enemy Territory |
| `minecraft-java.sh` | Minecraft Server List Ping (GameDig `protocol-minecraftvanilla`) | Minecraft: Java Edition, including Paper, Spigot, Forge and Fabric servers |
| `tcp-port-open.sh` | none: checks that the TCP port accepts connections | Any TCP game; no player counts. Also a template for your own scripts. |

Valheim, Project Zomboid, Counter-Strike, Garry's Mod and other Steam games don't need a script: use the built-in
*Steam server query (A2S)*.

## Installation (Docker)

The paths below are inside the container; `/home/steam/armaservermanager` is your `STORAGE_PATH`. The executable base
path is assumed to be `/home/steam/armaservermanager/scripts` (`ADDITIONALSERVERS_EXECUTABLEBASEPATH`).

The `quake3.sh` and `minecraft-java.sh` scripts use [GameDig](https://github.com/gamedig/node-gamedig), which needs
Node.js. Node.js isn't part of the Docker image, so install it into the storage, **outside** the executable base path:
anyone allowed to manage additional servers can run whatever is in the base path with any arguments, and an
interpreter like `node` would run any code.

1. Download the Linux x64 Node.js tarball (LTS) from https://nodejs.org/en/download and extract it to
   `STORAGE_PATH/tools/node`, so that `tools/node/bin/node` exists.
2. Copy the `gamedig` directory to `STORAGE_PATH/tools/gamedig` and install GameDig there:
   ```sh
   docker compose exec -u steam armaservermanager sh -c \
     'cd /home/steam/armaservermanager/tools/gamedig && PATH=../node/bin:$PATH npm ci --omit=dev'
   ```
3. Copy the scripts you want into `STORAGE_PATH/scripts/status-queries/` and make them executable:
   ```sh
   chmod +x STORAGE_PATH/scripts/status-queries/*.sh
   ```
4. The container runs as the owner of `STORAGE_PATH`, so copy the files as that user (or `chown` them to it).
5. In ASM, edit the server: choose the script as its *Status query* and enter the query port.

Without Docker, use any directory for the tools and change `TOOLS=` at the top of each GameDig script to match.

## Trying a script

Run it the way ASM does, with the server's address in the environment:

```sh
ASM_STATUS_SCRIPT_VERSION=1 ASM_QUERY_HOST=127.0.0.1 ASM_QUERY_PORT=28960 ./quake3.sh
# {"playersOnline":3,"maxPlayers":20}
```

When the server doesn't answer, the script exits with 1 and prints the reason to stderr.

## Adding another protocol

Copy `quake3.sh` and replace `protocol-quake3` with another GameDig protocol (`protocol-<name>`) or game id. The
[GameDig games list](https://github.com/gamedig/node-gamedig/blob/master/GAMES_LIST.md) shows which ids exist and
notes games that need extra setup. A game id applies that game's defaults, but the port ASM passes always wins.

To use something other than GameDig, write a script that follows the contract in the [Additional servers guide](../../../docs/additional-servers.md#status-scripts). `tcp-port-open.sh`
is a small example.
