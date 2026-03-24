package com.eclipse.mcp.server.handlers;

import static org.junit.Assert.*;

import java.util.List;
import java.util.Map;

import org.junit.Test;

import com.eclipse.mcp.server.handlers.ToolsListHandler;

public class ToolsListHandlerTest {

    @Test
    public void testHandleReturnsToolsList() throws Exception {
        ToolsListHandler handler = new ToolsListHandler();
        
        Object result = handler.handle(null);
        
        assertNotNull(result);
        assertTrue(result instanceof Map);
        
        @SuppressWarnings("unchecked")
        Map<String, Object> resultMap = (Map<String, Object>) result;
        
        assertNotNull(resultMap.get("tools"));
        assertTrue(resultMap.get("tools") instanceof List);
    }

    @Test
    public void testToolsListContainsExpectedTools() throws Exception {
        ToolsListHandler handler = new ToolsListHandler();
        
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) handler.handle(null);
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tools = (List<Map<String, Object>>) result.get("tools");
        
        assertEquals(8, tools.size());
        
        String[] expectedToolNames = {
            "find_type", "find_resource", "run_tests", "get_problems",
            "source_actions", "refactor_actions", "maven_goal", "maven_update_project"
        };
        
        for (String expectedTool : expectedToolNames) {
            boolean found = tools.stream()
                .anyMatch(tool -> expectedTool.equals(tool.get("name")));
            assertTrue("Tool " + expectedTool + " should be present", found);
        }
    }

    @Test
    public void testToolStructure() throws Exception {
        ToolsListHandler handler = new ToolsListHandler();
        
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) handler.handle(null);
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tools = (List<Map<String, Object>>) result.get("tools");
        
        Map<String, Object> firstTool = tools.get(0);
        
        assertNotNull(firstTool.get("name"));
        assertNotNull(firstTool.get("description"));
        assertNotNull(firstTool.get("inputSchema"));
        
        assertTrue(firstTool.get("name") instanceof String);
        assertTrue(firstTool.get("description") instanceof String);
        assertTrue(firstTool.get("inputSchema") instanceof Map);
    }

    @Test
    public void testFindTypeToolSchema() throws Exception {
        ToolsListHandler handler = new ToolsListHandler();
        
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) handler.handle(null);
        
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> tools = (List<Map<String, Object>>) result.get("tools");
        
        Map<String, Object> findTypeTool = tools.stream()
            .filter(tool -> "find_type".equals(tool.get("name")))
            .findFirst()
            .orElse(null);
        
        assertNotNull(findTypeTool);
        assertEquals("Find Java types by name", findTypeTool.get("description"));
        
        @SuppressWarnings("unchecked")
        Map<String, Object> inputSchema = (Map<String, Object>) findTypeTool.get("inputSchema");
        assertEquals("object", inputSchema.get("type"));
        
        @SuppressWarnings("unchecked")
        Map<String, Object> properties = (Map<String, Object>) inputSchema.get("properties");
        assertNotNull(properties.get("typeName"));
        assertNotNull(properties.get("caseSensitive"));
    }
}