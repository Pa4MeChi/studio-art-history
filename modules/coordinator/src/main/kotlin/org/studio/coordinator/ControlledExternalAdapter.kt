package org.studio.coordinator

import java.net.URI
import java.time.Instant

/**
 * Fixed remote route. A request cannot supply or override the origin, path, method,
 * proxy, redirect target or credentials.
 */
data class FixedHttpsRoute(
    val routeId: String,
    val endpoint: URI,
    val allowedQueryKeys: Set<String>,
    val maxResponseBytes: Int
) {
    init {
        require(routeId.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")))
        require(endpoint.scheme == "https")
        require(endpoint.host != null && endpoint.userInfo == null)
        require(endpoint.port == -1 || endpoint.port == 443)
        require(endpoint.rawQuery == null && endpoint.rawFragment == null)
        require(endpoint.path.isNotBlank())
        require(maxResponseBytes in 1..1_048_576)
        require(allowedQueryKeys.size <= 16)
        allowedQueryKeys.forEach { require(it.matches(Regex("[A-Za-z][A-Za-z0-9_-]{0,39}"))) }
    }
}

/**
 * This is a security-sensitive platform port, not a ready-made HTTP client.
 * Implementations must enforce TLS, exact host/port/path, DNS resolution binding,
 * public-address policy, redirect rejection, connection/total deadlines, cancellation,
 * request/response limits and no ambient credentials. If they cannot, do not provide
 * an implementation and keep the adapter unavailable.
 */
fun interface EgressTransport {
    fun get(route: FixedHttpsRoute, query: Map<String, String>, deadline: Instant, cancelled: () -> Boolean): ByteArray
}

class ControlledExternalAdapter(
    private val routesByOperation: Map<String, FixedHttpsRoute>,
    private val transport: EgressTransport
) : OperationAdapter {
    override val adapterId: String = "controlled-external-v1"

    init {
        require(routesByOperation.isNotEmpty())
        require(routesByOperation.keys.all { it.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:-]{0,119}")) })
    }

    override fun execute(
        operation: OperationDefinition,
        request: OperationRequest,
        context: AdapterContext
    ): AdapterResult {
        check(!context.isCancelled()) { "Cancelled" }
        check(!context.isExpired(Instant.now())) { "Deadline elapsed" }
        val route = routesByOperation[operation.id] ?: error("No fixed route for operation")
        require(request.arguments.keys.all { it in route.allowedQueryKeys }) { "Unapproved query parameter" }
        val response = transport.get(route, request.arguments, context.deadline) { context.isCancelled() }
        check(!context.isCancelled()) { "Cancelled" }
        check(!context.isExpired(Instant.now())) { "Deadline elapsed" }
        require(response.size <= route.maxResponseBytes) { "Remote response exceeds limit" }
        return AdapterResult(response)
    }
}
