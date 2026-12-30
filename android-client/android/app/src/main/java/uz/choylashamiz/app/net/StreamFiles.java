package uz.choylashamiz.app.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Constant-sized buffer shared by Android file transfers and future native repositories. */
final class StreamFiles {
    interface Guard { void check() throws IOException; }
    interface Progress { void changed(long count, long expected); }
    static long copy(InputStream input, OutputStream output, long expected, long limit, Guard guard, Progress progress) throws IOException {
        if (expected < -1 || expected > limit || limit < 0) throw new IOException("File limit");
        byte[] buffer = new byte[32 * 1024];
        long count = 0;
        progress.changed(0, expected);
        for (;;) {
            guard.check();
            int read = input.read(buffer);
            if (read == -1) break;
            if (read == 0) continue;
            if (read > limit - count || (expected >= 0 && read > expected - count)) throw new IOException("File limit");
            guard.check();
            output.write(buffer, 0, read);
            count += read;
            progress.changed(count, expected);
        }
        guard.check();
        if (expected >= 0 && count != expected) throw new IOException("Incomplete file");
        if (count == 0) throw new IOException("Empty file");
        output.flush();
        guard.check();
        return count;
    }
}
