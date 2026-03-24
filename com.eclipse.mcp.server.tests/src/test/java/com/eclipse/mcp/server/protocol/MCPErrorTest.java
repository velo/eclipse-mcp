package com.eclipse.mcp.server.protocol;

import static org.junit.Assert.*;

import org.junit.Test;

public class MCPErrorTest {

    @Test
    public void testErrorConstants() {
        assertEquals(-32700, MCPError.PARSE_ERROR);
        assertEquals(-32600, MCPError.INVALID_REQUEST);
        assertEquals(-32601, MCPError.METHOD_NOT_FOUND);
        assertEquals(-32602, MCPError.INVALID_PARAMS);
        assertEquals(-32603, MCPError.INTERNAL_ERROR);
    }

    @Test
    public void testDefaultConstructor() {
        MCPError error = new MCPError();
        assertEquals(0, error.getCode());
        assertNull(error.getMessage());
        assertNull(error.getData());
    }

    @Test
    public void testConstructorWithCodeAndMessage() {
        MCPError error = new MCPError(MCPError.METHOD_NOT_FOUND, "Method not found");
        
        assertEquals(MCPError.METHOD_NOT_FOUND, error.getCode());
        assertEquals("Method not found", error.getMessage());
        assertNull(error.getData());
    }

    @Test
    public void testConstructorWithCodeMessageAndData() {
        String errorData = "Additional error information";
        MCPError error = new MCPError(MCPError.INVALID_PARAMS, "Invalid parameters", errorData);
        
        assertEquals(MCPError.INVALID_PARAMS, error.getCode());
        assertEquals("Invalid parameters", error.getMessage());
        assertEquals(errorData, error.getData());
    }

    @Test
    public void testSettersAndGetters() {
        MCPError error = new MCPError();
        
        error.setCode(MCPError.INTERNAL_ERROR);
        assertEquals(MCPError.INTERNAL_ERROR, error.getCode());
        
        error.setMessage("Internal server error");
        assertEquals("Internal server error", error.getMessage());
        
        Object data = new Object();
        error.setData(data);
        assertEquals(data, error.getData());
    }

    @Test
    public void testParseError() {
        MCPError error = new MCPError(MCPError.PARSE_ERROR, "Parse error");
        assertEquals(-32700, error.getCode());
        assertEquals("Parse error", error.getMessage());
    }

    @Test
    public void testInvalidRequest() {
        MCPError error = new MCPError(MCPError.INVALID_REQUEST, "Invalid Request");
        assertEquals(-32600, error.getCode());
        assertEquals("Invalid Request", error.getMessage());
    }

    @Test
    public void testMethodNotFound() {
        MCPError error = new MCPError(MCPError.METHOD_NOT_FOUND, "Method not found");
        assertEquals(-32601, error.getCode());
        assertEquals("Method not found", error.getMessage());
    }

    @Test
    public void testInvalidParams() {
        MCPError error = new MCPError(MCPError.INVALID_PARAMS, "Invalid params");
        assertEquals(-32602, error.getCode());
        assertEquals("Invalid params", error.getMessage());
    }

    @Test
    public void testInternalError() {
        MCPError error = new MCPError(MCPError.INTERNAL_ERROR, "Internal error");
        assertEquals(-32603, error.getCode());
        assertEquals("Internal error", error.getMessage());
    }
}