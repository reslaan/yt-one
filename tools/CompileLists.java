import com.reslan.ytone.filter.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
public class CompileLists {
    public static void main(String[] a) throws Exception {
        com.reslan.ytone.filter.Compiler c = new com.reslan.ytone.filter.Compiler();
        for (int i = 1; i < a.length; i++) try (BufferedReader r = Files.newBufferedReader(Paths.get(a[i]), StandardCharsets.UTF_8)) { c.add(r); }
        long t = System.nanoTime();
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(a[0])))) { System.out.println(c.write(o)); }
        System.out.println("wrote " + new File(a[0]).length() + " bytes in " + (System.nanoTime() - t) / 1000000 + " ms");
    }
}
