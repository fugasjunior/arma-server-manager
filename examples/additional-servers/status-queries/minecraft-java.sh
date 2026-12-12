#!/bin/sh
# Status script for Minecraft: Java Edition servers (GameDig "protocol-minecraftvanilla"): vanilla servers and server
# software built on them, such as Paper, Spigot, Forge or Fabric.
# Use the server's game port as the query port (TCP 25565 by default). For Bedrock Edition, copy this script and use
# protocol-minecraftbedrock instead.

# Where Node.js and the GameDig helper are installed (see README.md); adjust for installations without Docker
TOOLS=/home/steam/armaservermanager/tools

exec "$TOOLS/node/bin/node" "$TOOLS/gamedig/gamedig-status.mjs" protocol-minecraftvanilla
