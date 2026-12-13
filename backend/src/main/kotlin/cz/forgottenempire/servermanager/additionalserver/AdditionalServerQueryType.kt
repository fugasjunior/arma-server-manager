package cz.forgottenempire.servermanager.additionalserver

/** How ASM asks an additional server for its status. */
enum class AdditionalServerQueryType {
    /** Only the process is watched. */
    NONE,

    /** Steam server query protocol on the query port. */
    A2S,

    /** A status script from the status-queries directory, see [StatusScripts]. */
    SCRIPT,
}
