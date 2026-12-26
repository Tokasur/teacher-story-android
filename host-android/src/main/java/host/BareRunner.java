package host;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import org.junit.runners.model.FrameworkMethod;
import org.junit.runners.model.InitializationError;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.TestLifecycle;
import org.robolectric.internal.TestEnvironment;
import org.robolectric.internal.bytecode.Sandbox;

/** Robolectric sans application Android : seulement les classes graphiques du système. */
public class BareRunner extends RobolectricTestRunner {
    public BareRunner(Class<?> c) throws InitializationError { super(c); }

    private static void set(Object o, String name, Class<?> type) {
        try {
            Field f = o.getClass().getDeclaredField(name);
            f.setAccessible(true);
            f.set(o, Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (p, m, a) -> {
                if (a != null && a.length == 1 && a[0] instanceof Throwable) throw (Throwable) a[0];
                return null;
            }));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override protected void beforeTest(Sandbox s, FrameworkMethod m, Method b) {
        set(m, "testEnvironment", TestEnvironment.class);
        set(m, "testLifecycle", TestLifecycle.class);
    }

    @Override protected void afterTest(FrameworkMethod m, Method b) { }

    @Override protected void finallyAfterTest(FrameworkMethod m) { }
}
