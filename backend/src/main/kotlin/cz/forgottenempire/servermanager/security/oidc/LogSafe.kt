package cz.forgottenempire.servermanager.security.oidc

private val CONTROL_CHARACTERS = Regex("\\p{Cntrl}")

/** Values from the identity provider end up in log lines; control characters (e.g. newlines) could forge entries. */
internal fun logSafe(value: Any?): String = value.toString().replace(CONTROL_CHARACTERS, "?")

internal fun containsControlCharacters(value: String): Boolean = CONTROL_CHARACTERS.containsMatchIn(value)
