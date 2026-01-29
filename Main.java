void main() {
    var path = Config.get("path");
    IO.println(path);
    var port = Integer.parseInt(Config.get("port"));

    if (!Files.exists(Path.of(path))) {
        IO.println("Path does not exist: " + path);
        return;
    }

    try (var server = ServerSocketChannel.open()) {
        server.bind(new InetSocketAddress(port));
        IO.println("Server started on port " + port);

        try (var scope = StructuredTaskScope.open()) {
            for (;;) {
                var client = server.accept();
                scope.fork(() -> handleClient(client));
            }
        }

    } catch (IOException e) {
        IO.println(e.getMessage());
    }
}

private static void handleClient(SocketChannel client) {
    try (client) {
        IO.println("Client connected: " + client.getRemoteAddress());

        var req = HttpRequest.parse(client).orElseThrow();

        var filePath = Path.of(Config.get("path")).resolve(req.path());

        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            StreamUtil.sendError(client, 404, "Not Found");
            IO.println("File not found: " + filePath);
            return;
        }

        long length = Files.size(filePath);
        var range = StreamUtil.parseRange(req.rangeHeader(), length);

        IO.println("Partial (HTTP 206): " + range.partial());

        var headers = new StringBuilder();
        headers.append("HTTP/1.1 ").append(range.partial() ? "206 Partial Content" : "200 OK").append("\r\n");
        headers.append("Content-Type: ").append("video/mp4").append("\r\n");
        headers.append("Accept-Ranges: bytes\r\n");

        if (range.partial()) {
            headers.append("Content-Range: bytes ")
                    .append(range.start()).append('-')
                    .append(range.end()).append('/')
                    .append(length).append("\r\n");
        }
        headers.append("Content-Length: ").append(range.length()).append("\r\n");
        headers.append("Connection: keep-alive\r\n");
        headers.append("\r\n");

        int x = client.write(ByteBuffer.wrap(headers.toString().getBytes()));
        IO.println("Sent header bytes: " + x);

        StreamUtil.streamRange(filePath, range.start(), range.length(), client);

    } catch (IOException e) {
        IO.println("Error handling client: " + e.getMessage());
    }
}
