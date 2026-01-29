import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.util.Optional;

public record HttpRequest(
    String method,
    String path,
    String rangeHeader
) {

    static Optional<HttpRequest> parse(SocketChannel channel) throws IOException {

        var buf = ByteBuffer.allocate(8 * 1024);

        int read = channel.read(buf);

        if (read <= 0) return Optional.empty();
        buf.flip();

        var requestText = new String(buf.array(), 0, buf.limit());

        var lines = requestText.split("\r?\n");
        if (lines.length == 0) return Optional.empty();

        var first = lines[0].split(" ");
        if (first.length < 2 || !"GET".equals(first[0])) return Optional.empty();

        var path = first[1];
        if (!path.startsWith("/")) return Optional.empty();

        var file = path.substring(1);
        if (file.isEmpty() || file.contains("..")) return Optional.empty();

        String range = null;
        for (String line : lines) {
            if (line.toLowerCase().startsWith("range:")) {
                range = line.substring(6).trim();
                break;
            }
        }

        return Optional.of(new HttpRequest("GET", file, range));
    }
}
