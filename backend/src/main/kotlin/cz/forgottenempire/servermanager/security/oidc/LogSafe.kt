package cz.forgottenempire.servermanager.security.oidc

// Unicode control (Cc) and format (Cf, e.g. bidi overrides, zero-width) characters plus line/paragraph separators.
// Unlike \p{Cntrl}, which is ASCII-only, this also covers NEL (U+0085) and U+2028/U+2029.
private val CONTROL_CHARACTERS = Regex("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]")

/** Values from the identity provider end up in log lines; control characters (e.g. newlines) could forge entries. */
internal fun logSafe(value: Any?): String = value.toString().replace(CONTROL_CHARACTERS, "?")

/** Also rejects invisible characters that would let a username look like another one. */
internal fun containsControlCharacters(value: String): Boolean = CONTROL_CHARACTERS.containsMatchIn(value)
