package com.eclipse.mcp.server.integration;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.IJavaProject;
import org.eclipse.jdt.core.IPackageFragment;
import org.eclipse.jdt.core.IPackageFragmentRoot;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.launching.JavaRuntime;
import org.eclipse.jdt.launching.LibraryLocation;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;

import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

public class MCPServerIT {

    private static int port;
    private static String sessionId;
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static IProject testProject;

    @BeforeClass
    public static void setUp() throws Exception {
        Bundle mcpBundle = startMCPBundle();

        Object activator = mcpBundle.loadClass("com.eclipse.mcp.server.Activator")
            .getMethod("getDefault").invoke(null);
        Object mcpServer = activator.getClass().getMethod("getMCPServer").invoke(activator);
        port = (int) mcpServer.getClass().getMethod("getPort").invoke(mcpServer);
        assertTrue("MCP server should be running on a valid port, got: " + port, port > 0);

        sessionId = initialize();
        assertNotNull("Session ID should not be null", sessionId);

        createTestJavaProject();
    }

    @AfterClass
    public static void tearDown() throws Exception {
        if (testProject != null && testProject.exists()) {
            testProject.delete(true, true, new NullProgressMonitor());
        }
    }

    @Test
    public void testToolsList() throws Exception {
        JsonNode result = callMethod("tools/list", "{}");
        JsonNode tools = result.get("tools");
        assertNotNull("tools/list should return tools", tools);
        assertTrue("Should have 8 tools", tools.size() == 8);

        List<String> toolNames = new ArrayList<>();
        for (JsonNode tool : tools) {
            toolNames.add(tool.get("name").asText());
        }
        assertTrue(toolNames.contains("find_type"));
        assertTrue(toolNames.contains("find_resource"));
        assertTrue(toolNames.contains("source_actions"));
        assertTrue(toolNames.contains("refactor_actions"));
    }

    @Test
    public void testFindType() throws Exception {
        JsonNode result = callTool("find_type", "{\"typeName\":\"TestPojo\"}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode types = MAPPER.readTree(text);
        assertTrue("Should find TestPojo", types.size() > 0);
        assertEquals("TestPojo", types.get(0).get("elementName").asText());
        assertEquals("MCPTestProject", types.get(0).get("projectName").asText());
    }

    @Test
    public void testFindResource() throws Exception {
        JsonNode result = callTool("find_resource", "{\"resourceName\":\"TestPojo.java\"}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode resources = MAPPER.readTree(text);
        assertTrue("Should find TestPojo.java", resources.size() > 0);
    }

    @Test
    public void testGetProblems() throws Exception {
        JsonNode result = callTool("get_problems", "{\"projectName\":\"MCPTestProject\"}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode problems = MAPPER.readTree(text);
        assertNotNull(problems.get("totalProblems"));
    }

    @Test
    public void testSourceActionsGenerateGettersSetters() throws Exception {
        JsonNode result = callTool("source_actions",
            "{\"filePath\":\"/MCPTestProject/src/com/test/TestPojo.java\","
            + "\"action\":\"generate_getters_setters\"}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode response = MAPPER.readTree(text);
        assertEquals("success", response.get("status").asText());

        List<String> generated = new ArrayList<>();
        for (JsonNode m : response.get("generatedMethods")) {
            generated.add(m.asText());
        }
        assertTrue("Should generate getName", generated.contains("getName"));
        assertTrue("Should generate setName", generated.contains("setName"));
        assertTrue("Should generate getAge", generated.contains("getAge"));
        assertTrue("Should generate setAge", generated.contains("setAge"));
    }

    @Test
    public void testSourceActionsGenerateToString() throws Exception {
        JsonNode result = callTool("source_actions",
            "{\"filePath\":\"/MCPTestProject/src/com/test/TestPojo.java\","
            + "\"action\":\"generate_toString\"}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode response = MAPPER.readTree(text);
        assertEquals("success", response.get("status").asText());
    }

    @Test
    public void testSourceActionsGenerateHashCodeEquals() throws Exception {
        JsonNode result = callTool("source_actions",
            "{\"filePath\":\"/MCPTestProject/src/com/test/TestPojo.java\","
            + "\"action\":\"generate_hashcode_equals\"}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode response = MAPPER.readTree(text);
        assertEquals("success", response.get("status").asText());
    }

    @Test
    public void testRefactorRenameField() throws Exception {
        createRenameTestClass();

        JsonNode result = callTool("refactor_actions",
            "{\"filePath\":\"/MCPTestProject/src/com/test/RenameTarget.java\","
            + "\"action\":\"rename\","
            + "\"parameters\":{\"elementName\":\"oldFieldName\",\"newName\":\"newFieldName\"}}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode response = MAPPER.readTree(text);
        assertEquals("success", response.get("status").asText());
    }

    @Test
    public void testRefactorRenameType() throws Exception {
        createSecondRenameTestClass();

        JsonNode result = callTool("refactor_actions",
            "{\"filePath\":\"/MCPTestProject/src/com/test/TypeToRename.java\","
            + "\"action\":\"rename\","
            + "\"parameters\":{\"elementName\":\"TypeToRename\",\"newName\":\"RenamedType\"}}");
        String text = result.get("content").get(0).get("text").asText();
        JsonNode response = MAPPER.readTree(text);
        assertEquals("success", response.get("status").asText());
    }

    // --- Bundle activation ---

    private static Bundle startMCPBundle() throws Exception {
        BundleContext ctx = FrameworkUtil.getBundle(MCPServerIT.class).getBundleContext();
        for (Bundle bundle : ctx.getBundles()) {
            if ("com.eclipse.mcp.server".equals(bundle.getSymbolicName())) {
                if (bundle.getState() != Bundle.ACTIVE) {
                    bundle.start();
                }
                return bundle;
            }
        }
        throw new IllegalStateException("com.eclipse.mcp.server bundle not found in test runtime");
    }

    // --- HTTP helpers ---

    private static String initialize() throws Exception {
        HttpURLConnection conn = post("/mcp",
            "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\","
            + "\"params\":{\"protocolVersion\":\"2025-03-26\",\"capabilities\":{},"
            + "\"clientInfo\":{\"name\":\"integration-test\",\"version\":\"1.0\"}}}",
            null);
        assertEquals(200, conn.getResponseCode());
        String sid = conn.getHeaderField("Mcp-Session-Id");
        conn.disconnect();
        return sid;
    }

    private JsonNode callMethod(String method, String params) throws Exception {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":" + System.nanoTime()
            + ",\"method\":\"" + method + "\",\"params\":" + params + "}";
        HttpURLConnection conn = post("/mcp", body, sessionId);
        assertEquals(200, conn.getResponseCode());
        byte[] responseBytes = conn.getInputStream().readAllBytes();
        conn.disconnect();
        JsonNode response = MAPPER.readTree(responseBytes);
        return response.get("result");
    }

    private JsonNode callTool(String toolName, String arguments) throws Exception {
        String params = "{\"name\":\"" + toolName + "\",\"arguments\":" + arguments + "}";
        return callMethod("tools/call", params);
    }

    private static HttpURLConnection post(String path, String body, String sid) throws IOException {
        URI uri = URI.create("http://localhost:" + port + path);
        HttpURLConnection conn = (HttpURLConnection) uri.toURL().openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json");
        if (sid != null) {
            conn.setRequestProperty("Mcp-Session-Id", sid);
        }
        conn.setDoOutput(true);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
        }
        return conn;
    }

    // --- Test workspace setup ---

    private static void createTestJavaProject() throws Exception {
        org.eclipse.ui.PlatformUI.getWorkbench().getDisplay().syncExec(() -> {
            try {
                doCreateTestJavaProject();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private static void doCreateTestJavaProject() throws Exception {
        NullProgressMonitor monitor = new NullProgressMonitor();

        IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject("MCPTestProject");
        if (project.exists()) {
            project.delete(true, true, monitor);
        }
        project.create(monitor);
        project.open(monitor);

        IProjectDescription description = project.getDescription();
        description.setNatureIds(new String[]{JavaCore.NATURE_ID});
        project.setDescription(description, monitor);

        IJavaProject javaProject = JavaCore.create(project);

        IFolder binFolder = project.getFolder("bin");
        binFolder.create(false, true, monitor);
        javaProject.setOutputLocation(binFolder.getFullPath(), monitor);

        List<IClasspathEntry> entries = new ArrayList<>();
        LibraryLocation[] locations = JavaRuntime.getLibraryLocations(JavaRuntime.getDefaultVMInstall());
        for (LibraryLocation loc : locations) {
            entries.add(JavaCore.newLibraryEntry(loc.getSystemLibraryPath(), null, null));
        }

        IFolder sourceFolder = project.getFolder("src");
        sourceFolder.create(false, true, monitor);
        IPackageFragmentRoot srcRoot = javaProject.getPackageFragmentRoot(sourceFolder);
        entries.add(JavaCore.newSourceEntry(srcRoot.getPath()));

        javaProject.setRawClasspath(entries.toArray(new IClasspathEntry[0]), monitor);

        IPackageFragment pkg = srcRoot.createPackageFragment("com.test", false, monitor);
        pkg.createCompilationUnit("TestPojo.java",
            "package com.test;\n\n"
            + "public class TestPojo {\n"
            + "\tprivate String name;\n"
            + "\tprivate int age;\n"
            + "}\n",
            false, monitor);

        testProject = project;

        ResourcesPlugin.getWorkspace().getRoot().refreshLocal(
            org.eclipse.core.resources.IResource.DEPTH_INFINITE, monitor);
    }

    private void createRenameTestClass() throws Exception {
        org.eclipse.ui.PlatformUI.getWorkbench().getDisplay().syncExec(() -> {
            try {
                IJavaProject jp = JavaCore.create(testProject);
                IPackageFragmentRoot srcRoot = jp.getPackageFragmentRoot(testProject.getFolder("src"));
                IPackageFragment pkg = srcRoot.getPackageFragment("com.test");
                if (pkg.getCompilationUnit("RenameTarget.java").exists()) return;
                pkg.createCompilationUnit("RenameTarget.java",
                    "package com.test;\n\n"
                    + "public class RenameTarget {\n"
                    + "\tprivate String oldFieldName;\n"
                    + "}\n",
                    false, new NullProgressMonitor());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    private void createSecondRenameTestClass() throws Exception {
        org.eclipse.ui.PlatformUI.getWorkbench().getDisplay().syncExec(() -> {
            try {
                IJavaProject jp = JavaCore.create(testProject);
                IPackageFragmentRoot srcRoot = jp.getPackageFragmentRoot(testProject.getFolder("src"));
                IPackageFragment pkg = srcRoot.getPackageFragment("com.test");
                if (pkg.getCompilationUnit("TypeToRename.java").exists()) return;
                pkg.createCompilationUnit("TypeToRename.java",
                    "package com.test;\n\n"
                    + "public class TypeToRename {\n"
                    + "\tprivate int value;\n"
                    + "}\n",
                    false, new NullProgressMonitor());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }
}
