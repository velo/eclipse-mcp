package com.eclipse.mcp.server;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.eclipse.mcp.server.handlers.InitializeHandler;
import com.eclipse.mcp.server.handlers.MCPRequestHandler;
import com.eclipse.mcp.server.handlers.ResourcesListHandler;
import com.eclipse.mcp.server.handlers.ResourcesReadHandler;
import com.eclipse.mcp.server.handlers.ToolsCallHandler;
import com.eclipse.mcp.server.handlers.ToolsListHandler;
import com.eclipse.mcp.server.protocol.MCPError;
import com.eclipse.mcp.server.protocol.MCPMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public class MCPServer {

    private static final int DEFAULT_PORT = 3627;
    private HttpServer httpServer;
    private ExecutorService executor;
    private boolean running = false;
    private ObjectMapper objectMapper;
    private ConcurrentHashMap<String, MCPRequestHandler> handlers;
    private ConcurrentHashMap<String, Boolean> sessions;

    public MCPServer() {
        this.objectMapper = new ObjectMapper();
        this.handlers = new ConcurrentHashMap<>();
        this.sessions = new ConcurrentHashMap<>();
        this.executor = Executors.newCachedThreadPool();

        registerHandlers();
    }

    private void registerHandlers() {
        handlers.put("tools/list", new ToolsListHandler());
        handlers.put("tools/call", new ToolsCallHandler());
        handlers.put("resources/list", new ResourcesListHandler());
        handlers.put("resources/read", new ResourcesReadHandler());
        handlers.put("initialize", new InitializeHandler());
    }

    public void start() throws IOException {
        if (running) {
            return;
        }

        int port = getConfiguredPort();
        httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        httpServer.setExecutor(executor);

        httpServer.createContext("/mcp", this::handleMcp);

        httpServer.start();
        running = true;

        System.out.println("MCP Server (Streamable HTTP) started on port " + getPort());
    }

    public int getPort() {
        if (httpServer == null) {
            return -1;
        }
        return httpServer.getAddress().getPort();
    }

    public void stop() {
        running = false;
        sessions.clear();

        if (httpServer != null) {
            httpServer.stop(1);
        }

        if (executor != null) {
            executor.shutdown();
        }
    }

    private void handleMcp(HttpExchange exchange) throws IOException {
        addCorsHeaders(exchange);

        switch (exchange.getRequestMethod()) {
            case "OPTIONS":
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            case "GET":
                handleGet(exchange);
                return;
            case "POST":
                handlePost(exchange);
                return;
            case "DELETE":
                handleDelete(exchange);
                return;
            default:
                exchange.sendResponseHeaders(405, -1);
                exchange.close();
        }
    }

    private void handleGet(HttpExchange exchange) throws IOException {
        String sessionId = exchange.getRequestHeaders().getFirst("Mcp-Session-Id");
        if (sessionId == null || !sessions.containsKey(sessionId)) {
            sendHttpError(exchange, 400, "Missing or invalid Mcp-Session-Id");
            return;
        }

        exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
        exchange.getResponseHeaders().set("Cache-Control", "no-cache");
        exchange.getResponseHeaders().set("Connection", "keep-alive");
        exchange.getResponseHeaders().set("Mcp-Session-Id", sessionId);
        exchange.sendResponseHeaders(200, 0);

        // keep connection open — server-initiated notifications would be sent here
        // for now just hold the stream open
    }

    private void handlePost(HttpExchange exchange) throws IOException {
        InputStream is = exchange.getRequestBody();
        byte[] body = is.readAllBytes();
        String messageStr = new String(body, StandardCharsets.UTF_8);

        MCPMessage message;
        try {
            message = objectMapper.readValue(messageStr, MCPMessage.class);
        } catch (Exception e) {
            sendJsonResponse(exchange, null, MCPError.PARSE_ERROR, "Parse error");
            return;
        }

        if (message.isNotification()) {
            handleNotification(message, exchange);
            return;
        }

        if (!message.isRequest()) {
            sendJsonResponse(exchange, null, MCPError.INVALID_REQUEST, "Invalid request");
            return;
        }

        String sessionId = exchange.getRequestHeaders().getFirst("Mcp-Session-Id");

        if ("initialize".equals(message.getMethod())) {
            handleInitialize(message, exchange);
            return;
        }

        if (sessionId == null || !sessions.containsKey(sessionId)) {
            sendHttpError(exchange, 400, "Missing or invalid Mcp-Session-Id");
            return;
        }

        handleRequest(message, exchange);
    }

    private void handleInitialize(MCPMessage request, HttpExchange exchange) throws IOException {
        MCPRequestHandler handler = handlers.get("initialize");

        try {
            Object result = handler.handle(request.getParams());

            String sessionId = UUID.randomUUID().toString();
            sessions.put(sessionId, Boolean.TRUE);

            MCPMessage response = new MCPMessage(request.getId(), result);
            String responseStr = objectMapper.writeValueAsString(response);
            byte[] responseBytes = responseStr.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Mcp-Session-Id", sessionId);
            exchange.sendResponseHeaders(200, responseBytes.length);

            OutputStream os = exchange.getResponseBody();
            os.write(responseBytes);
            os.close();
        } catch (Exception e) {
            sendJsonResponse(exchange, request.getId(), MCPError.INTERNAL_ERROR, e.getMessage());
        }
    }

    private void handleRequest(MCPMessage request, HttpExchange exchange) throws IOException {
        String method = request.getMethod();
        MCPRequestHandler handler = handlers.get(method);

        if (handler == null) {
            sendJsonResponse(exchange, request.getId(), MCPError.METHOD_NOT_FOUND, "Method not found: " + method);
            return;
        }

        try {
            Object result = handler.handle(request.getParams());

            MCPMessage response = new MCPMessage(request.getId(), result);
            String responseStr = objectMapper.writeValueAsString(response);
            byte[] responseBytes = responseStr.getBytes(StandardCharsets.UTF_8);

            String sessionId = exchange.getRequestHeaders().getFirst("Mcp-Session-Id");
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.getResponseHeaders().set("Mcp-Session-Id", sessionId);
            exchange.sendResponseHeaders(200, responseBytes.length);

            OutputStream os = exchange.getResponseBody();
            os.write(responseBytes);
            os.close();
        } catch (Exception e) {
            sendJsonResponse(exchange, request.getId(), MCPError.INTERNAL_ERROR, e.getMessage());
        }
    }

    private void handleNotification(MCPMessage notification, HttpExchange exchange) throws IOException {
        String method = notification.getMethod();
        MCPRequestHandler handler = handlers.get(method);

        if (handler != null) {
            executor.submit(() -> {
                try {
                    handler.handle(notification.getParams());
                } catch (Exception e) {
                    e.printStackTrace();
                }
            });
        }

        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }

    private void handleDelete(HttpExchange exchange) throws IOException {
        String sessionId = exchange.getRequestHeaders().getFirst("Mcp-Session-Id");
        if (sessionId != null) {
            sessions.remove(sessionId);
        }
        exchange.sendResponseHeaders(204, -1);
        exchange.close();
    }

    private void sendJsonResponse(HttpExchange exchange, Object id, int code, String message) throws IOException {
        MCPError error = new MCPError(code, message);
        MCPMessage response = new MCPMessage(id, error);
        String responseStr = objectMapper.writeValueAsString(response);
        byte[] responseBytes = responseStr.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, responseBytes.length);

        OutputStream os = exchange.getResponseBody();
        os.write(responseBytes);
        os.close();
    }

    private void addCorsHeaders(HttpExchange exchange) {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Mcp-Session-Id");
        exchange.getResponseHeaders().set("Access-Control-Expose-Headers", "Mcp-Session-Id");
    }

    private void sendHttpError(HttpExchange exchange, int code, String message) throws IOException {
        byte[] body = message.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(code, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private int getConfiguredPort() {
        String portStr = System.getProperty("mcp.server.port", String.valueOf(DEFAULT_PORT));
        try {
            return Integer.parseInt(portStr);
        } catch (NumberFormatException e) {
            return DEFAULT_PORT;
        }
    }
}
