import com.reslan.ytone.voice.*;
import java.io.*;
import java.nio.file.*;

/** PackageTest file.tar.bz2 folder, or PackageTest -b file.bz2 file.out */
public final class PackageTest {
    public static void main(String[] a) throws Exception {
        long t = System.nanoTime();
        if (a[0].equals("-b")) {
            Files.copy(new Bunzip(new FileInputStream(a[1])), Paths.get(a[2]), StandardCopyOption.REPLACE_EXISTING);
        } else {
            if (!com.reslan.ytone.voice.Package.isWhole(new File(a[0]))) throw new Error("not whole");
            com.reslan.ytone.voice.Package.open(new File(a[0]), new File(a[1]), new com.reslan.ytone.voice.Package.Progress() {
                @Override public boolean at(int percent) { return percent >= 0 && percent <= 100; }
            });
        }
        System.out.println("opened in " + (System.nanoTime() - t) / 1000000 + " ms");
    }
}
