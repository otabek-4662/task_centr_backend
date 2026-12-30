package uz.choylashamiz.app.net;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
public class StreamFilesTest {
    private static final StreamFiles.Guard OK = () -> {};
    private static final StreamFiles.Progress QUIET = (a,b) -> {};
    @Test public void streamPreservesBytesAndReportsProgress() throws Exception {
        byte[] bytes = new byte[151_729]; new Random(1).nextBytes(bytes);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        List<Long> progress = new ArrayList<>();
        assertEquals(bytes.length, StreamFiles.copy(new ByteArrayInputStream(bytes), output, bytes.length, bytes.length, OK, (n,t)->progress.add(n)));
        assertArrayEquals(bytes,output.toByteArray());
        assertEquals((long)bytes.length,(long)progress.get(progress.size()-1));
    }
    @Test public void rejectShortResponseAndOversizeUnknownLength() {
        assertThrows(IOException.class,()->StreamFiles.copy(new ByteArrayInputStream(new byte[5]),new ByteArrayOutputStream(),8,20,OK,QUIET));
        assertThrows(IOException.class,()->StreamFiles.copy(new ByteArrayInputStream(new byte[5]),new ByteArrayOutputStream(),-1,4,OK,QUIET));
    }
    @Test public void rejectEmptyAttachmentWithDeclaredLength() {
        assertThrows(IOException.class, () -> StreamFiles.copy(
                new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream(), 0, 20, OK, QUIET));
    }
    @Test public void rejectEmptyAttachmentWithUnknownLength() {
        assertThrows(IOException.class, () -> StreamFiles.copy(
                new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream(), -1, 20, OK, QUIET));
    }
    @Test public void cancelledNeverWritesBytes() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertThrows(IOException.class,()->StreamFiles.copy(new ByteArrayInputStream(new byte[5]),output,5,5,()->{throw new IOException();},QUIET));
        assertEquals(0,output.size());
    }
}
