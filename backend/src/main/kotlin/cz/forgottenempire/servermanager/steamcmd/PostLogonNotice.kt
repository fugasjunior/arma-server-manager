package cz.forgottenempire.servermanager.steamcmd

private val POST_LOGON_NOTICE = Regex("Waiting for compat in post-logon took: [\\d.]+s")

/**
 * SteamCMD prints this notice without a line break at a varying point of the login,
 * so it can end up between a login step and its result: `to Steam Public...<notice>OK`.
 */
fun removePostLogonNotice(output: String): String = output.replace(POST_LOGON_NOTICE, "")
