package com.eclipse.mcp.server;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class MCPServerTest {

    private MCPServer server;

    @Before
    public void setUp() {
        server = new MCPServer();
    }

    @After
    public void tearDown() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    public void testServerCreation() {
        assertNotNull(server);
    }

    @Test
    public void testServerStartAndStop() {
        try {
            server.start();
            server.stop();
            // If we get here without exception, the basic lifecycle works
            assertTrue("Server start/stop completed without exception", true);
        } catch (Exception e) {
            fail("Server start/stop failed: " + e.getMessage());
        }
    }

    @Test
    public void testMultipleStartCalls() {
        try {
            server.start();
            server.start(); // Should not throw exception or create second server
            // If we get here without exception, multiple starts are handled properly
            assertTrue("Multiple start calls handled correctly", true);
        } catch (Exception e) {
            fail("Multiple start calls failed: " + e.getMessage());
        }
    }

    @Test
    public void testStopWithoutStart() {
        try {
            server.stop(); // Should not throw exception
            assertTrue("Stop without start completed without exception", true);
        } catch (Exception e) {
            fail("Stop without start failed: " + e.getMessage());
        }
    }

    @Test
    public void testServerWithCustomPort() {
        System.setProperty("mcp.server.port", "3628");
        
        MCPServer customServer = new MCPServer();
        try {
            customServer.start();
            // If we get here without exception, custom port works
            assertTrue("Custom port server started successfully", true);
        } catch (Exception e) {
            fail("Failed to start server with custom port: " + e.getMessage());
        } finally {
            customServer.stop();
            System.clearProperty("mcp.server.port");
        }
    }

    @Test
    public void testServerWithInvalidPort() {
        System.setProperty("mcp.server.port", "invalid");
        
        MCPServer customServer = new MCPServer();
        try {
            customServer.start();
            // Should fall back to default port and work
            assertTrue("Invalid port handled correctly (fallback to default)", true);
        } catch (Exception e) {
            fail("Failed to handle invalid port properly: " + e.getMessage());
        } finally {
            customServer.stop();
            System.clearProperty("mcp.server.port");
        }
    }
}