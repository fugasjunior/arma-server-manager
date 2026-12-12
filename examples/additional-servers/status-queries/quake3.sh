#!/bin/sh
# Status script for servers speaking the Quake 3 protocol (GameDig "protocol-quake3"), for example:
# Call of Duty, Call of Duty: United Offensive, Call of Duty 2, Call of Duty 4: Modern Warfare,
# Call of Duty: World at War, Urban Terror, Quake III Arena and Wolfenstein: Enemy Territory.
# Use the server's game port as the query port (28960 by default for Call of Duty).

# Where Node.js and the GameDig helper are installed (see README.md); adjust for installations without Docker
TOOLS=/home/steam/armaservermanager/tools

exec "$TOOLS/node/bin/node" "$TOOLS/gamedig/gamedig-status.mjs" protocol-quake3
