// Status script helper for Arma Server Manager: queries a server with GameDig and prints the answer in the status
// script format. Called by the wrappers in status-queries/ with a GameDig game or protocol id, for example:
//
//   node gamedig-status.mjs protocol-quake3
//
// ASM passes the server's address in ASM_QUERY_HOST and ASM_QUERY_PORT.
import {GameDig} from 'gamedig';

const type = process.argv[2];
const host = process.env.ASM_QUERY_HOST;
const port = Number(process.env.ASM_QUERY_PORT);

if (!type || !host || !port) {
    console.error('Usage: ASM_QUERY_HOST=<host> ASM_QUERY_PORT=<port> node gamedig-status.mjs <GameDig id>');
    process.exit(1);
}

try {
    // ASM gives up after 5 s; finish earlier so the reason below ends up in its log
    const state = await GameDig.query({type, host, port, givenPortOnly: true, attemptTimeout: 4000});
    console.log(JSON.stringify({playersOnline: state.numplayers, maxPlayers: state.maxplayers}));
} catch (error) {
    console.error(reason(error));
    process.exit(1);
}

// GameDig reports "Failed all 1 attempts" and puts the actual cause in the stack, e.g. "Error: TCP Connection Refused"
function reason(error) {
    const causes = String(error?.stack ?? error)
        .split('\n')
        .map((line) => line.trim())
        .filter((line) => line.startsWith('Error: '));
    return causes.at(-1)?.slice('Error: '.length) ?? String(error);
}
