import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Compare chaque expression traduite avec la réponse du vrai AutoIt (ref_exprs.txt). */
public final class ExprCheck {
    public static void main(String[] a) throws Exception {
        List<String> exprs = Files.readAllLines(Paths.get(a[0]));
        List<String> refs = Files.readAllLines(Paths.get(a[1]));
        Set<String> known = new HashSet<>();
        for (String s : Files.readAllLines(Paths.get(a[2]))) if (!s.startsWith("#")) known.add(s);
        int limit = a.length > 3 ? Integer.parseInt(a[3]) : 40, bad = 0, skipped = 0;
        Method run = null;
        for (int i = 0; i < exprs.size(); i++) {
            if (i % 500 == 0) run = Class.forName("gen.exprs.Exprs" + i / 500).getMethod("run", int.class);
            String got;
            try {
                rt.Rt.err = 0;
                Object v = run.invoke(null, i % 500);
                int err = rt.Rt.err;
                String x = v instanceof Double ? g17((Double) v) : "";
                got = rt.Bi.vargettype(v) + "|" + esc(rt.Rt.s(v)) + "|" + x + "|" + err;
            } catch (java.lang.reflect.InvocationTargetException e) {
                got = e.getCause().toString();
            }
            String ref = refs.get(i);
            if (i == 0 && ref.startsWith("\uFEFF")) ref = ref.substring(1);
            if (!got.equals(ref) && known.contains(exprs.get(i))) skipped++;
            else if (!got.equals(ref) && ++bad <= limit) System.out.println(exprs.get(i) + "   AutoIt: " + ref + "   Java: " + got);
        }
        System.out.println((exprs.size() - bad - skipped) + " / " + exprs.size() + " identiques, " + skipped + " écarts admis, "
                + bad + " erreurs");
        System.exit(bad == 0 ? 0 : 1);
    }

    /** La sonde écrit les fins de ligne sous la forme \\r et \\n. */
    private static String esc(String s) { return s.replace("\r", "\\r").replace("\n", "\\n"); }

    private static String g17(double d) {
        return rt.Rt.g17(d);
    }
}
