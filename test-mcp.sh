#!/bin/bash

# Test MCP server with initialize request
echo "Testing MCP server on localhost:3627..."
echo ""

# Initialize request
echo "Sending initialize request:"
echo '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"1.0.0","clientInfo":{"name":"test-client","version":"1.0.0"}}}' | nc localhost 3627

echo ""
echo ""

# List tools request
echo "Sending tools/list request:"
echo '{"jsonrpc":"2.0","id":2,"method":"tools/list","params":{}}' | nc localhost 3627

echo ""