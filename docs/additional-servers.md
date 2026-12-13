# Additional servers
If you need to manage other servers than the ones natively supported, you can use the Additional servers feature.
This allows you to start and stop any server you have installed on the machine yourself, view its logs and start it
automatically with the application.

## Enabling it
An additional server runs a program of your choice on the host, as the user the application runs as. To keep that under
control, servers can only be added and their launch settings changed when you choose a directory the executables must be
located in:

```properties
additional-servers.executable-base-path=/path/to/scripts
```

With Docker, set `ADDITIONALSERVERS_EXECUTABLEBASEPATH` in `.env` instead, to a path inside the container, for example
`/home/steam/armaservermanager/scripts` (a `scripts` directory in your `STORAGE_PATH`).

Only keep scripts and programs you trust in that directory. In particular, don't put interpreters like `java`, `python`
or `bash` there: their arguments can make them run anything.

Adding, editing and deleting servers requires the *ADDITIONAL_SERVER_MANAGE* permission (Admin role by default). Viewing
logs requires *ADDITIONAL_SERVER_LOGS_VIEW*.

## Adding a server
1. Install and configure the server you wish to control with the app.
2. Create a script in the executable directory that starts the server. A script is also the place to set environment
   variables the server needs.
3. In the Additional servers tab, click *Add server* and fill in the script path, the working directory (usually the
   server's directory) and optional arguments, one per row.

The script might look like:
`minecraft.sh`
```shell
#!/bin/bash
cd /path/to/minecraft/server/directory
java --add-opens java.desktop/java.awt=ALL-UNNAMED -Xms2G -Xmx8G -XX:+UseG1GC -jar server.jar nogui
```

When stopping a server, the app sends it SIGTERM and kills it if it doesn't exit within
`server.stop.grace-period-seconds`.

## Ports and status
List the ports a server uses in its *Ports* field. The app then refuses to start it while another running server,
native or additional, uses one of them, and the other way round.

If the server answers the Steam server query (A2S), as for example Valheim, Garry's Mod or Counter-Strike servers do,
choose *Steam server query (A2S)* as its status query and enter its query port. The server then shows as starting until
it answers, and once it does as running with its player count. Servers without a status query show as running as soon
as their process starts.

**Docker:** the server's ports must be published in `docker-compose.yml`, which means recreating the container when you
add a server with new ports. The executable and everything it needs (for example a Java runtime) must exist inside the
container, so keep them in your `STORAGE_PATH`.

## Status scripts
For games that don't answer the Steam server query, such as Minecraft or Call of Duty, a status script can do the
query instead. Put executable scripts into a `status-queries` directory inside the executable base path (for example
`/home/steam/armaservermanager/scripts/status-queries`). Each one then shows up as a *Status query* option.

Ready-made scripts for Minecraft and Quake 3 based games (Call of Duty and others), with installation steps, are in
[`examples/additional-servers/status-queries`](../examples/additional-servers/status-queries).

Every 10 seconds while the server runs, the app runs its script with these environment variables, without arguments:

| Variable | Value |
|---|---|
| `ASM_STATUS_SCRIPT_VERSION` | `1` |
| `ASM_QUERY_HOST` | `127.0.0.1` |
| `ASM_QUERY_PORT` | The server's query port |

The script answers by printing one JSON object and exiting with `0`; both fields are optional:

```json
{"playersOnline": 3, "maxPlayers": 20}
```

Exiting with `1` means the server didn't answer; the last line the script wrote to stderr is logged as the reason.
Scripts that take longer than 5 seconds are stopped, together with any processes they started.

The format only ever grows: new fields and variables may be added, so scripts must ignore variables they don't know,
and the app ignores fields it doesn't know. Exit codes other than `0` and `1` are reserved for future use and count as
no answer for now.

Status scripts run on the host like the servers themselves. If a script needs a runtime such as Node.js or Python,
keep that runtime **outside** the executable base path, for the same reason as above.
