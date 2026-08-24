import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.SocketChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public class StreamUtil {

    public static void streamRange(Path file, long offset, long len, SocketChannel channel) {
        try(var fc = FileChannel.open(file, StandardOpenOption.READ)) {
            var segment = fc.map(FileChannel.MapMode.READ_ONLY, offset, len);

            while (segment.hasRemaining()) {
                int written = channel.write(segment);

                if (written == 0) {
                    Thread.yield();
                }
            }
        } catch (IOException e) {
            IO.println("Streaming error: " + e.getMessage());
        }
    }

    public static Range parseRange(String header, long fileSize) {

        if (header == null || !header.startsWith("bytes=")) {
            return new Range(0, fileSize - 1, false);
        }

        var parts = header.substring(6).split("-");

        long start = parts[0].isEmpty() ? 0 : Long.parseLong(parts[0]);
        long end = (parts.length > 1 && !parts[1].isEmpty())
                ? Long.parseLong(parts[1])
                : fileSize - 1;

        if (start >= fileSize) start = 0;
        if (end >= fileSize) end = fileSize - 1;
        if (start > end) { start = 0; end = fileSize - 1; }

        return new Range(start, end, true);
    }

    public static void sendError(SocketChannel ch, int code, String msg) {
        String body = code + " " + msg;
        String resp =
                "HTTP/1.1 " + body + "\r\n" +
                "Content-Type: text/plain\r\n" +
                "Content-Length: " + body.length() + "\r\n" +
                "\r\n" + body;

        String res =
                """
                HTTP/1.1 %d %s\r
                Content-Type: text/plain\r
                Content-Length: %d\r
                \r
                %s
                """.formatted(code, msg, body.length(), body);
        try {
            ch.write(ByteBuffer.wrap(resp.getBytes()));
        } catch (IOException e) {
            IO.println("Error sending response: " + e.getMessage());
        }
    }

}
