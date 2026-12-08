package com.moontarot.module.reading.ai;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** A quota window shared across local JVM restarts. */
public final class PersistentCallBudget {
    public static final String EXHAUSTED_MESSAGE = "本轮 AI 解读额度已用完";
    public static final String UNAVAILABLE_MESSAGE = "AI 解读额度暂时无法核验，请稍后再试";
    private PersistentCallBudget() {}

    public static synchronized boolean available(Path file, int limit, boolean reserve) throws IOException {
        if (limit < 0) throw new IOException("Finite budget required");
        try (var channel = FileChannel.open(file, StandardOpenOption.CREATE,
                StandardOpenOption.READ, StandardOpenOption.WRITE);
             var lock = channel.lock()) {
            if (channel.size() > 32) throw new IOException("Invalid counter");
            var bytes = ByteBuffer.allocate(32);
            channel.read(bytes);
            bytes.flip();
            String text = StandardCharsets.UTF_8.decode(bytes).toString().trim();
            if (!text.isEmpty() && !text.matches("[0-9]+")) throw new IOException("Invalid counter");
            long used;
            try { used = text.isEmpty() ? 0 : Long.parseLong(text); }
            catch (NumberFormatException e) { throw new IOException("Invalid counter", e); }
            if (used >= limit) return false;
            if (reserve) {
                channel.position(0);
                var next = StandardCharsets.UTF_8.encode(Long.toString(used + 1));
                while (next.hasRemaining()) channel.write(next);
                channel.truncate(channel.position());
                channel.force(true);
            }
            return true;
        }
    }
}
