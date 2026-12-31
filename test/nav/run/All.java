import java.io.*;
import java.net.*;
import java.nio.file.*;

/** Every walk begins with a new app. */
public final class All {
    public static void main(String[] a) throws Exception {
        URL[] path = new URL[a.length];
        for (int i = 0; i < a.length; i++) path[i] = Paths.get(a[i]).toUri().toURL();
        int walks = 0, checks = 0, bad = 0;
        PrintStream out = System.out;
        for (int i = 0; ; i++) {
            ByteArrayOutputStream said = new ByteArrayOutputStream();
            try (URLClassLoader l = new URLClassLoader(path, ClassLoader.getPlatformClassLoader())) {
                System.setOut(new PrintStream(said, true, "UTF-8"));
                l.loadClass("com.reslan.ytone.NavTest").getMethod("main", String[].class).invoke(null, (Object) new String[] {"" + i});
                System.setOut(out);
                if (said.toString().equals("-")) break;
                walks++;
                checks += Integer.parseInt(said.toString());
            } catch (java.lang.reflect.InvocationTargetException e) {
                System.setOut(out);
                bad++;
                Throwable t = e.getCause();
                StringBuilder where = new StringBuilder();
                int n = 0;
                for (StackTraceElement x : t.getStackTrace()) if (x.getClassName().startsWith("com.reslan") && n++ < 6) where.append("  ").append(x).append('\n');
                out.println("walk " + i + ": " + t + "\n" + where);
            }
        }
        out.println(bad == 0 ? "nav ok, " + walks + " walks, " + checks + " checks" : bad + " walks wrong");
        System.exit(bad == 0 ? 0 : 1);
    }
}
