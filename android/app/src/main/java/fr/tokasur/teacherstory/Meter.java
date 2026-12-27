package fr.tokasur.teacherstory;

import android.os.Build;
import android.os.Debug;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/** Mesure de vitesse : images par seconde et temps de calcul, par tranches de cinq secondes (les dernières seulement). */
final class Meter {
    private static final long SLICE_NS = 5_000_000_000L;
    private static final int MAX = 30;

    private final long[] work = new long[600];
    private int count;
    private long time;
    private final ArrayList<String> slices = new ArrayList<>();
    private String now = "";

    synchronized void add(long frame, long calc) {
        if (count < work.length) work[count] = calc;
        count++;
        time += frame;
        if (time < SLICE_NS) return;
        int n = Math.min(count, work.length);
        long[] w = Arrays.copyOf(work, n);
        Arrays.sort(w);
        long sum = 0;
        for (long v : w) sum += v;
        double fps = count * 1e9 / time;
        now = String.format(Locale.FRANCE, "%.0f img/s\n%.0f ms", fps, sum / 1e6 / n);
        slices.add(String.format(Locale.FRANCE, "%.1f img/s, calcul %.1f ms (médiane %.1f, 95 %% %.1f, max %.0f), mémoire %d Mo", fps,
                sum / 1e6 / n, w[n / 2] / 1e6, w[n * 95 / 100] / 1e6, w[n - 1] / 1e6, memory()));
        if (slices.size() > MAX) slices.remove(0);
        count = 0;
        time = 0;
    }

    private static long memory() {
        Runtime r = Runtime.getRuntime();
        return Debug.getNativeHeapAllocatedSize() + r.totalMemory() - r.freeMemory() >> 20;
    }

    synchronized String now() { return now; }

    synchronized String report(int w, int h) {
        StringBuilder s = new StringBuilder("Teacher Story Android, rapport\n");
        s.append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(", Android ").append(Build.VERSION.RELEASE)
                .append(", écran ").append(w).append(" x ").append(h).append(Game.saving ? ", économie d'énergie\n" : "\n");
        for (String l : slices) s.append(l).append('\n');
        return s.toString();
    }
}
