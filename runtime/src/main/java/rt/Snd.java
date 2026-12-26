package rt;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * Son de Windows refait : DirectSound pour les effets, MCI pour les musiques. Le jeu garde ses propres règles (voix,
 * volumes, fondus, reprises) ; cette classe joue seulement ce qu'il demande. L'application fournit la sortie.
 */
public final class Snd {
    private Snd() { }

    /** Sortie de l'appareil. */
    public interface Out {
        /** Un effet commence : la sortie doit appeler mix. */
        void wake();

        /** Ouvre une musique, prête à jouer ; null si le fichier est illisible. */
        Track open(File f);
    }

    /** Musique ouverte. */
    public interface Track {
        void start(boolean fromBeginning);

        void pause();

        boolean ended();

        /** Durée en millisecondes. */
        int length();

        /** Amplitude de 0 à 1. */
        void volume(float v);

        void close();
    }

    /** Sans sortie, le jeu se comporte comme sur un PC sans carte son. */
    public static Out out;

    static void install() {
        Mem.DLL.put("directsoundcreate8", a -> {
            if (out == null) return Rt.b(NO_DRIVER);
            a[1] = give(new Device());
            return Rt.b(0);
        });
        Mem.DLL.put("mcisendstringw", a -> {
            Object[] r = mci(Rt.s(a[0]));
            a[1] = r[1];
            return r[0];
        });
    }

    // ------------------------------------------------------------- DirectSound

    private static final int NO_DRIVER = 0x88780078;
    private static final int BAD_FORMAT = 0x88780064;
    private static final int BAD_PARAMETER = 0x80070057;

    /** Pointeurs d'interface rendus au jeu, hors de la plage des adresses de Mem. */
    private static final HashMap<Long, Mem.Com> OBJECTS = new HashMap<>();
    private static long nextObject = 0x6000000000000000L;

    private static Ptr give(Mem.Com o) {
        nextObject += 16;
        OBJECTS.put(nextObject, o);
        return new Ptr(nextObject);
    }

    public static Object objcreateinterface(Object pointer, Object iid, Object methods) {
        long p = Rt.l(pointer);
        Mem.Com o = OBJECTS.get(p);
        Rt.err = o == null ? 1 : 0;
        // Le jeu ne réutilise que le pointeur des buffers maîtres (DuplicateSoundBuffer).
        if (o instanceof Voice && ((Voice) o).copy) OBJECTS.remove(p);
        return o == null ? Rt.b(0) : o;
    }

    private static final class Device implements Mem.Com {
        @Override public Object call(String method, Object[] a) {
            switch (method) {
                case "setcooperativelevel":
                    return Rt.b(0);
                case "createsoundbuffer": {
                    long desc = Mem.address(a[0]);
                    ByteBuffer d = Mem.block(desc).b;
                    int bytes = d.getInt(Mem.off(desc) + 8);
                    long format = d.getLong(Mem.off(desc) + 16);
                    ByteBuffer f = Mem.block(format).b;
                    int o = Mem.off(format), channels = f.getShort(o + 2);
                    if (f.getShort(o) != 1 || f.getShort(o + 14) != 16 || channels < 1 || channels > 2) return Rt.b(BAD_FORMAT);
                    ((Ref) a[1]).v = give(new Voice(new Sample(bytes, channels, f.getInt(o + 4)), false));
                    return Rt.b(0);
                }
                case "duplicatesoundbuffer": {
                    Mem.Com o = OBJECTS.get(Rt.l(a[0]));
                    if (!(o instanceof Voice)) return Rt.b(BAD_PARAMETER);
                    ((Ref) a[1]).v = give(new Voice(((Voice) o).sample, true));
                    return Rt.b(0);
                }
                default:
                    throw new UnsupportedOperationException("IDirectSound8." + method);
            }
        }
    }

    /** Échantillon partagé par toutes les voix d'un son. */
    private static final class Sample {
        final int channels;
        final int rate;
        final int frames;
        /** Mémoire ouverte par Lock, relâchée une fois recopiée dans pcm. */
        Mem.Block raw;
        short[] pcm;

        Sample(int bytes, int channels, int rate) {
            this.channels = channels;
            this.rate = rate;
            frames = bytes / (2 * channels);
            raw = Mem.alloc(bytes);
            pcm = new short[frames * channels];
        }

        void fill() {
            ByteBuffer b = raw.b.duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN);
            b.position(0);
            b.asShortBuffer().get(pcm);
            raw = null;
        }
    }

    private static final Object LOCK = new Object();
    private static final ArrayList<Voice> PLAYING = new ArrayList<>();

    /** IDirectSoundBuffer8. */
    private static final class Voice implements Mem.Com {
        final Sample sample;
        final boolean copy;
        private double pos;
        private boolean playing;
        private boolean loop;
        private int volume;
        private int pan;
        private float left = 1;
        private float right = 1;

        Voice(Sample sample, boolean copy) {
            this.sample = sample;
            this.copy = copy;
        }

        @Override public Object call(String method, Object[] a) {
            switch (method) {
                case "lock":
                    if (sample.raw == null) sample.raw = Mem.alloc(sample.pcm.length * 2);
                    ((Ref) a[2]).v = Mem.ptr(sample.raw, Rt.i(a[0]));
                    ((Ref) a[3]).v = a[1];
                    ((Ref) a[4]).v = new Ptr(0);
                    ((Ref) a[5]).v = Rt.b(0);
                    return Rt.b(0);
                case "unlock":
                    sample.fill();
                    return Rt.b(0);
                case "getstatus":
                    synchronized (LOCK) {
                        ((Ref) a[0]).v = Rt.b(playing ? loop ? 5 : 1 : 0);
                    }
                    return Rt.b(0);
                case "play":
                    synchronized (LOCK) {
                        loop = (Rt.i(a[2]) & 1) != 0;
                        if (!playing) PLAYING.add(this);
                        playing = true;
                    }
                    if (out != null) out.wake();
                    return Rt.b(0);
                case "stop":
                    synchronized (LOCK) {
                        playing = false;
                        PLAYING.remove(this);
                    }
                    return Rt.b(0);
                case "setcurrentposition":
                    synchronized (LOCK) {
                        pos = Rt.i(a[0]) / (2 * sample.channels);
                    }
                    return Rt.b(0);
                case "setvolume":
                    volume = Rt.i(a[0]);
                    level();
                    return Rt.b(0);
                case "setpan":
                    pan = Rt.i(a[0]);
                    level();
                    return Rt.b(0);
                default:
                    throw new UnsupportedOperationException("IDirectSoundBuffer8." + method);
            }
        }

        /** Un panoramique positif baisse la gauche, un négatif la droite. */
        private void level() {
            synchronized (LOCK) {
                left = amplitude(volume - Math.max(0, pan));
                right = amplitude(volume + Math.min(0, pan));
            }
        }

        /** Ajoute la suite du son ; faux quand il est fini. */
        private boolean add(float[] to, int count, int outRate) {
            short[] d = sample.pcm;
            int n = sample.frames, ch = sample.channels, r = ch - 1;
            if (n == 0) return false;
            double step = (double) sample.rate / outRate;
            for (int i = 0; i < count; i++) {
                if (pos >= n) {
                    if (!loop) return false;
                    pos %= n;
                }
                int p = (int) pos;
                float t = (float) (pos - p);
                int p0 = near(p - 1, n) * ch, p1 = p * ch, p2 = near(p + 1, n) * ch, p3 = near(p + 2, n) * ch;
                float s = curve(d[p0], d[p1], d[p2], d[p3], t);
                to[2 * i] += s * left;
                to[2 * i + 1] += (r == 0 ? s : curve(d[p0 + r], d[p1 + r], d[p2 + r], d[p3 + r], t)) * right;
                pos += step;
            }
            return true;
        }

        private int near(int p, int n) {
            if (loop) return (p + n) % n;
            return p < 0 ? 0 : Math.min(p, n - 1);
        }
    }

    /** Centièmes de décibel vers amplitude ; -10000 est le silence. */
    static float amplitude(int hundredths) {
        return hundredths <= -10000 ? 0 : (float) Math.pow(10, Math.min(0, hundredths) / 2000.0);
    }

    /** Courbe de Hermite passant par b et c. */
    private static float curve(float a, float b, float c, float d, float t) {
        float m = (c - a) / 2, n = (d - b) / 2, k = b - c;
        return (((2 * k + m + n) * t - 3 * k - 2 * m - n) * t + m) * t + b;
    }

    /** Mélange les effets en cours dans to (gauche et droite alternées, de -1 à 1). Faux s'il n'y en a aucun. */
    public static boolean mix(float[] to, int count, int rate) {
        java.util.Arrays.fill(to, 0, 2 * count, 0);
        synchronized (LOCK) {
            if (PLAYING.isEmpty()) return false;
            for (int i = PLAYING.size() - 1; i >= 0; i--) {
                Voice v = PLAYING.get(i);
                if (v.add(to, count, rate)) continue;
                v.playing = false;
                v.pos = 0;
                PLAYING.remove(i);
            }
        }
        for (int i = 0; i < 2 * count; i++) to[i] = Math.max(-1, Math.min(1, to[i] / 32768));
        return true;
    }

    // --------------------------------------------------------------------- MCI

    private static final int UNKNOWN_ALIAS = 263;
    private static final int BAD_COMMAND = 261;
    private static final int NO_DEVICE = 266;
    private static final int NO_FILE = 275;
    private static final int BAD_FILE = 277;

    private static final class Alias {
        final Track track;
        String mode = "stopped";

        Alias(Track track) { this.track = track; }
    }

    private static final HashMap<String, Alias> ALIASES = new HashMap<>();

    private static Object[] mci(String command) {
        String text = "";
        int code = 0;
        String[] w = command.trim().split("\\s+");
        if (out == null) {
            code = NO_DEVICE;
        } else if (w[0].equals("open")) {
            int q = command.indexOf('"'), e = command.lastIndexOf('"');
            File f = Fs.file(command.substring(q + 1, e));
            Track t = f.isFile() ? out.open(f) : null;
            if (t == null) code = f.isFile() ? BAD_FILE : NO_FILE;
            else ALIASES.put(w[w.length - 1], new Alias(t));
        } else {
            Alias a = w.length < 2 ? null : ALIASES.get(w[1]);
            if (a == null) code = UNKNOWN_ALIAS;
            else {
                String r = run(a, w);
                if (r == null) code = BAD_COMMAND;
                else text = r;
            }
        }
        return new Object[] {Rt.b(code), text};
    }

    /** Résultat de la commande, ou null si elle est inconnue. */
    private static String run(Alias a, String[] w) {
        if (a.mode.equals("playing") && a.track.ended()) a.mode = "stopped";
        switch (w[0]) {
            case "play":
                a.track.start(w.length > 2);
                a.mode = "playing";
                return "";
            case "stop":
                a.track.pause();
                a.mode = "stopped";
                return "";
            case "pause":
                if (a.mode.equals("playing")) {
                    a.track.pause();
                    a.mode = "paused";
                }
                return "";
            case "resume":
                if (a.mode.equals("paused")) {
                    a.track.start(false);
                    a.mode = "playing";
                }
                return "";
            case "status":
                return w[2].equals("mode") ? a.mode : w[2].equals("length") ? String.valueOf(a.track.length()) : null;
            case "set":
                return "";
            case "setaudio":
                // Échelle 0 à 1000 de MCI : une amplitude.
                a.track.volume(Integer.parseInt(w[4]) / 1000f);
                return "";
            case "close":
                a.track.close();
                ALIASES.remove(w[1]);
                return "";
            default:
                return null;
        }
    }
}
