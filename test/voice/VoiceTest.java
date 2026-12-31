import com.reslan.ytone.voice.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.Arrays;

/** VoiceTest voices.onnx rest.onnx in.s16 out.s16 piece-samples [samples ahead [strong.onnx]] */
public final class VoiceTest {
    private static ByteBuffer map(String f) throws IOException {
        try (FileChannel c = FileChannel.open(Paths.get(f))) { return c.map(FileChannel.MapMode.READ_ONLY, 0, c.size()); }
    }

    public static void main(String[] a) throws Exception {
        long t = System.nanoTime();
        Splitter s = new Splitter(map(a[0]), map(a[1]), 2);
        System.out.println("open ms " + (System.nanoTime() - t) / 1000000);
        if (a.length > 6) s.strengthen(map(a[6]));
        byte[] in = Files.readAllBytes(Paths.get(a[2]));
        int piece = Integer.parseInt(a[4]) * 4, ahead = a.length > 5 ? Integer.parseInt(a[5]) * 4 : 0;
        Stretch one = new Stretch();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        t = System.nanoTime();
        for (int i = 0; i < in.length; i += piece) {
            byte[] p = Arrays.copyOfRange(in, i, Math.min(in.length, i + piece + ahead));
            int after = Math.max(0, p.length - piece) / 4;
            one.voices(s, p, after, true);
            out.write(p, 0, p.length - 4 * after);
        }
        double sec = (System.nanoTime() - t) / 1e9;
        System.out.printf("%.1f s of sound in %.2f s, x%.1f%n", in.length / 192000.0, sec, in.length / 192000.0 / sec);
        Files.write(Paths.get(a[3]), out.toByteArray());
        s.close();
        for (String l : Files.readAllLines(Paths.get("/proc/self/status"))) if (l.startsWith("VmHWM")) System.out.println(l);
    }
}
