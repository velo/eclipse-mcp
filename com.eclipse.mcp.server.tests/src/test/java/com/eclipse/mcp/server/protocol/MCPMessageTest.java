package com.eclipse.mcp.server.protocol;

import static org.junit.Assert.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class MCPMessageTest {

    @Test
    public void testDefaultJsonRpcVersion() {
        MCPMessage message = new MCPMessage();
        assertEquals("2.0", message.getJsonrpc());
    }

    @Test
    public void testRequestMessage() {
        Map<String, Object> params = new HashMap<>();
        params.put("param1", "value1");
        MCPMessage message = new MCPMessage("test_method", params);
        message.setId(1);
        
        assertTrue(message.isRequest());
        assertFalse(message.isResponse());
        assertFalse(message.isNotification());
        assertEquals("test_method", message.getMethod());
        assertEquals(1, message.getId());
        assertNotNull(message.getParams());
    }

    @Test
    public void testResponseMessage() {
        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        MCPMessage message = new MCPMessage(1, result);
        
        assertFalse(message.isRequest());
        assertTrue(message.isResponse());
        assertFalse(message.isNotification());
        assertEquals(1, message.getId());
        assertEquals(result, message.getResult());
    }

    @Test
    public void testNotificationMessage() {
        Map<String, Object> params = new HashMap<>();
        params.put("data", "value");
        MCPMessage message = new MCPMessage("notification_method", params);
        
        assertFalse(message.isRequest());
        assertFalse(message.isResponse());
        assertTrue(message.isNotification());
        assertEquals("notification_method", message.getMethod());
        assertNull(message.getId());
    }

    @Test
    public void testErrorResponseMessage() {
        MCPError error = new MCPError(MCPError.INVALID_REQUEST, "Invalid request");
        MCPMessage message = new MCPMessage(1, error);
        
        assertFalse(message.isRequest());
        assertTrue(message.isResponse());
        assertFalse(message.isNotification());
        assertEquals(1, message.getId());
        assertEquals(error, message.getError());
        assertNull(message.getResult());
    }

    @Test
    public void testSettersAndGetters() {
        MCPMessage message = new MCPMessage();
        
        message.setId("string_id");
        assertEquals("string_id", message.getId());
        
        message.setMethod("custom_method");
        assertEquals("custom_method", message.getMethod());
        
        Map<String, Object> params = new HashMap<>();
        params.put("key", "value");
        message.setParams(params);
        assertEquals(params, message.getParams());
        
        Map<String, Object> result = new HashMap<>();
        result.put("data", "result");
        message.setResult(result);
        assertEquals(result, message.getResult());
        
        MCPError error = new MCPError(500, "Internal error");
        message.setError(error);
        assertEquals(error, message.getError());
        
        message.setJsonrpc("2.1");
        assertEquals("2.1", message.getJsonrpc());
    }
}