# Claude Instructions for Eclipse MCP Plugin

This project is an Eclipse plugin that provides MCP (Model Context Protocol) server functionality.

## Project Overview
- **Type**: Eclipse OSGi Plugin with Tycho build
- **Language**: Java 21
- **Framework**: Eclipse Platform, OSGi
- **Build System**: Maven Tycho
- **MCP Protocol**: JSON-RPC 2.0 over Streamable HTTP

## Development Guidelines

### Dependencies
- **NEVER** mix Maven dependencies with OSGi bundles
- Use only `Require-Bundle` in MANIFEST.MF for dependencies  
- Jackson libraries are OSGi bundles: `com.fasterxml.jackson.core.jackson-*`
- All Eclipse dependencies must be OSGi bundles

### Code Structure
- Main plugin: `com.eclipse.mcp.server/`
- MCP tools: `com.eclipse.mcp.server.tools/`
- Protocol classes: `com.eclipse.mcp.server.protocol/`
- Eclipse integration: Deep JDT, M2E, Debug API usage

### Build Commands
- Build: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 mvn clean verify`
- Test: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 mvn clean test`
- Package: `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 mvn clean package`
- Tycho requires Java 21 for the JavaSE-21 execution environment resolution

### MCP Tools Implemented
1. `find_type` - Java type search (Ctrl+Shift+T equivalent)
2. `find_resource` - Resource search (Ctrl+Shift+R equivalent) 
3. `run_tests` - JUnit test execution
4. `get_problems` - Project problems/errors
5. `source_actions` - Code generation (Alt+Shift+S)
6. `refactor_actions` - Refactoring (Alt+Shift+T)
7. `maven_goal` - Maven goal execution
8. `maven_update_project` - Maven project updates

### Key Files
- `MANIFEST.MF` - OSGi bundle configuration
- `plugin.xml` - Eclipse extension points
- `pom.xml` - Tycho build configuration
- `MCPServer.java` - Main server implementation

### Deploy to Eclipse

1. Build the project (see Build Commands above)
2. Copy the plugin jar to the Eclipse plugins folder, replacing the existing version:
   ```
   cp com.eclipse.mcp.server/target/com.eclipse.mcp.server-1.0.0-SNAPSHOT.jar \
     ~/eclipse/plugins/com.eclipse.mcp.server_1.0.0.202508011652.jar
   ```
3. Restart Eclipse — the MCP server auto-starts on port 3627 via `org.eclipse.ui.startup`
4. Do NOT use `dropins/` — Eclipse ignores it when the bundle is already in `plugins/`

### Testing

**Manual test with curl:**
```bash
# Initialize
curl -s -X POST http://localhost:3627/mcp \
  -H "Content-Type: application/json" \
  -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"test","version":"0.1"}}}'

# Use the Mcp-Session-Id from the response for subsequent requests
curl -s -X POST http://localhost:3627/mcp \
  -H "Content-Type: application/json" \
  -H "Mcp-Session-Id: <session-id>" \
  -d '{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}'
```

**Claude Code integration:**
```bash
# Add MCP server (user-level, available in all projects)
claude mcp add --transport http -s user eclipse http://localhost:3627/mcp

# Verify connection
claude mcp list

# Remove if needed
claude mcp remove eclipse -s user
```

### MCP Transport
- Protocol: Streamable HTTP (MCP spec 2025-03-26)
- Single endpoint: `POST /mcp` for all JSON-RPC messages
- Session management via `Mcp-Session-Id` header
- `GET /mcp` for server-initiated SSE stream (requires session)
- `DELETE /mcp` to terminate session
- CORS enabled for browser-based clients

### Common Issues
- Jackson must be OSGi bundles, not Maven deps
- Eclipse APIs require UI thread for many operations
- Use `PlatformUI.getWorkbench().getDisplay().syncCall()` for UI thread execution
- Do NOT configure MCP servers in `settings.json` `mcpServers` — use `claude mcp add` CLI instead
- If `claude mcp list` shows wrong transport type, check for stale project-scoped entries: `claude mcp remove <name> -s local`

## Git Workflow
- Main branch: `main`
- Feature branches: `feature/tool-name` or `feature/description`
- Bug fixes: `fix/issue-description`
- Always create PRs for changes
