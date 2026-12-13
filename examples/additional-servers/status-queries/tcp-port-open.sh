#!/bin/bash
# Status script without dependencies: the server counts as answering once its TCP port accepts connections. It reports
# no player counts. Use it for TCP games without a query protocol, or as a template for your own script:
#
# - ASM passes the server's address in ASM_QUERY_HOST and ASM_QUERY_PORT.
# - Answering: print a JSON object such as {"playersOnline": 3, "maxPlayers": 20} (both optional) and exit with 0.
# - Not answering: exit with 1. The last line written to stderr ends up in the ASM log as the reason.

if timeout 3 bash -c 'exec 3<>"/dev/tcp/$0/$1"' "$ASM_QUERY_HOST" "$ASM_QUERY_PORT" 2>/dev/null; then
    echo '{}'
else
    echo "TCP port $ASM_QUERY_PORT on $ASM_QUERY_HOST doesn't accept connections" >&2
    exit 1
fi
