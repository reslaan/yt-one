import com.reslan.ytone.voice.*;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;

/** VoiceServer voices.onnx rest.onnx: reads (length, goesOn, samples ahead, sound) and answers with the voices, as Voices.java does on the phone. */
public final class VoiceServer {
    public static void main(String[] a) throws Exception {
        FileChannel v = FileChannel.open(Paths.get(a[0])), r = FileChannel.open(Paths.get(a[1]));
        Splitter s = new Splitter(v.map(FileChannel.MapMode.READ_ONLY, 0, v.size()), r.map(FileChannel.MapMode.READ_ONLY, 0, r.size()), 2);
        Stretch one = new Stretch();
        DataInputStream in = new DataInputStream(new BufferedInputStream(System.in));
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(System.out));
        while (true) {
            int n;
            try { n = in.readInt(); } catch (EOFException e) { return; }
            if (!in.readBoolean()) one.forget();
            int after = in.readInt();
            byte[] d = new byte[n];
            in.readFully(d);
            one.voices(s, d, after, false);
            out.write(d, 0, n - 4 * after);
            out.flush();
        }
    }
}
