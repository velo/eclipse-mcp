package com.eclipse.mcp.server.handlers;

import static org.junit.Assert.*;

import java.util.Map;

import org.junit.Test;

import com.eclipse.mcp.server.handlers.InitializeHandler;

public class InitializeHandlerTest {

    @Test
    public void testHandleReturnsValidResponse() throws Exception {
        InitializeHandler handler = new InitializeHandler();
        
        Object result = handler.handle(null);
        
        assertNotNull(result);
        assertTrue(result instanceof Map);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> resultMap = (Map<String, Object>) result;
        
        assertEquals("2024-11-05", resultMap.get("protocolVersion"));
        assertNotNull(resultMap.get("capabilities"));
        assertNotNull(resultMap.get("serverInfo"));
    }

    @Test
    public void testCapabilitiesStructure() throws Exception {
        InitializeHandler handler = new InitializeHandler();
        
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) handler.handle(null);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> capabilities = (Map<String, Object>) result.get("capabilities");
        
        assertNotNull(capabilities.get("tools"));
        assertNotNull(capabilities.get("resources"));
        
        @SuppressWarnings("unchecked")
        Map<String, Object> tools = (Map<String, Object>) capabilities.get("tools");
        assertEquals(true, tools.get("listChanged"));
        
        @SuppressWarnings("unchecked")
        Map<String, Object> resources = (Map<String, Object>) capabilities.get("resources");
        assertEquals(true, resources.get("subscribe"));
        assertEquals(true, resources.get("listChanged"));
    }

    @Test
    public void testServerInfo() throws Exception {
        InitializeHandler handler = new InitializeHandler();
        
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) handler.handle(null);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> serverInfo = (Map<String, Object>) result.get("serverInfo");
        
        assertEquals("Eclipse MCP Server", serverInfo.get("name"));
        assertEquals("1.0.0", serverInfo.get("version"));
    }
}