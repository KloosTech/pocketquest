package de.jackbeback.pocketquest.designer.mcp

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities

private const val DEFAULT_PORT = 7887

/**
 * docs/56-mcp-editor-server.md: the embedded MCP server, started once alongside the Compose
 * `application { }` block in Main.kt — never instead of it, this JVM process hosts both. Binds
 * `127.0.0.1` only (never `0.0.0.0`): the entire security model for this local, single-operator
 * tool is "not reachable off this machine," not auth (see the doc's Security section). Streamable
 * HTTP, not the legacy SSE transport, per the SDK's own recommendation for new servers — wired via
 * its `mcpStreamableHttp { }` Ktor plugin, which owns session bookkeeping itself; no auth means no
 * need for the sample's hand-rolled per-session transport map.
 */
object DesignerMcpServer {
    /** Port overridable via `POCKETQUEST_MCP_PORT` for the rare two-Designer-instances case. A bind failure (most likely: a second instance already holds the port) is logged and swallowed — an editor whose MCP integration didn't start is still a fully working editor. */
    fun start() {
        val port = System.getenv("POCKETQUEST_MCP_PORT")?.toIntOrNull() ?: DEFAULT_PORT
        try {
            embeddedServer(Netty, host = "127.0.0.1", port = port) {
                install(ContentNegotiation) { json(McpJson) }
                mcpStreamableHttp { buildServer() }
            }.start(wait = false)
            println("PocketQuest Designer MCP server listening on http://127.0.0.1:$port/mcp")
            println("Connect once with: claude mcp add --transport http pocketquest-designer http://127.0.0.1:$port/mcp")
        } catch (e: Exception) {
            println("PocketQuest Designer MCP server did not start on port $port (${e.message}) — continuing without it. If another Designer instance is already running, that's expected.")
        }
    }

    private fun buildServer(): Server {
        val server = Server(
            Implementation(name = "pocketquest-designer", version = "1.0.0"),
            ServerOptions(capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))),
        )
        server.registerDesignerTools()
        return server
    }
}
