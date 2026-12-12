package cz.forgottenempire.servermanager.common

import com.ibasco.agql.protocols.valve.source.query.SourceQueryClient
import com.ibasco.agql.protocols.valve.source.query.info.SourceServer
import org.springframework.stereotype.Component
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Queries game servers running on this machine over A2S, the Steam server query protocol. */
@Component
class SourceQuery {
    /** Returns the server info, or throws if the server doesn't answer within [timeout]. */
    @Throws(ExecutionException::class, TimeoutException::class, InterruptedException::class)
    fun queryInfo(port: Int, timeout: Duration): SourceServer = SourceQueryClient().use { client ->
        client.getInfo(InetSocketAddress(LOCALHOST, port)).get(timeout.toMillis(), TimeUnit.MILLISECONDS).result
    }

    companion object {
        private const val LOCALHOST = "localhost"
    }
}
