package com.eclipse.mcp.server;

import org.junit.runner.RunWith;
import org.junit.runners.Suite;
import org.junit.runners.Suite.SuiteClasses;

import com.eclipse.mcp.server.handlers.InitializeHandlerTest;
import com.eclipse.mcp.server.handlers.ToolsListHandlerTest;
import com.eclipse.mcp.server.protocol.MCPErrorTest;
import com.eclipse.mcp.server.protocol.MCPMessageTest;

@RunWith(Suite.class)
@SuiteClasses({
    MCPMessageTest.class,
    MCPErrorTest.class,
    InitializeHandlerTest.class,
    ToolsListHandlerTest.class,
    MCPServerTest.class
})
public class AllTests {
    // Test suite runner
}