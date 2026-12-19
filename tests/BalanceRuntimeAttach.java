import com.sun.tools.attach.VirtualMachine;
import java.lang.instrument.Instrumentation;
import java.net.URLClassLoader;

/** Attach a read-only runtime probe to the existing development server. */
public final class BalanceRuntimeAttach {
    public static void main(String[] args) throws Exception {
        VirtualMachine vm = VirtualMachine.attach(args[0]);
        try { vm.loadAgent(args[1], args[1] + "|" + args[2]); } finally { vm.detach(); }
    }
    public static void agentmain(String report, Instrumentation instrumentation) throws Exception {
        for (Class<?> type : instrumentation.getAllLoadedClasses()) {
            if (!type.getName().equals("org.bukkit.Bukkit")) continue;
            var url = java.nio.file.Path.of(report.substring(0, report.indexOf('|'))).toUri().toURL();
            var loader = new URLClassLoader(new java.net.URL[]{url}, type.getClassLoader()) {
                @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                    if (!name.startsWith("BalanceRuntimeProbe")) return super.loadClass(name, resolve);
                    Class<?> found = findLoadedClass(name);
                    if (found == null) found = findClass(name);
                    if (resolve) resolveClass(found);
                    return found;
                }
            };
            Class.forName("BalanceRuntimeProbe", true, loader).getMethod("run", String.class).invoke(null, report.substring(report.indexOf('|') + 1));
            return;
        }
        throw new IllegalStateException("Expected the existing development server");
    }
}
