package host;

import android.graphics.Bitmap;
import java.io.File;
import java.util.function.Consumer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.nativeruntime.DefaultNativeRuntimeLoader;
import rt.Boot;
import rt.Fs;
import rt.Gdip;
import rt.JdbcSqlite;
import rt.Mac;
import rt.Snd;
import rt.Sql;
import rt.Txt;
import rt.Ui;

/** Lance un programme traduit sur ordinateur, avec le vrai moteur graphique d'Android (Skia). */
@RunWith(BareRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Droid {
    @Test public void run() throws Throwable {
        try {
            DefaultNativeRuntimeLoader.injectAndLoad();
            Sql.engine = new JdbcSqlite();
            Mac.scriptDir = Fs.windows(new File(System.getProperty("jeu.dir")));
            Mac.isCompiled = 0;
            Txt.arial = new File(System.getProperty("jeu.arial"));
            Txt.arialBold = new File(System.getProperty("jeu.arialBold"));
            Gdip.install();
            Ui.install();
            Ui.host = new Ui.Host() {
                @Override public int[] cursor() { return new int[4]; }

                @Override public void resized(int w, int h) { Gdip.resizeWindow(w, h); }

                @Override public void enlarge() { }
            };
            Ui.realSleep = false;
            String son = System.getProperty("jeu.son");
            Wav wav = new Wav();
            if (son != null) {
                Snd.out = wav;
                Gdip.onScreen = b -> wav.frame();
                Boot.exit = code -> { };
            }
            String essai = System.getProperty("jeu.essai");
            if (essai != null) {
                @SuppressWarnings("unchecked")
                Consumer<Bitmap> c = (Consumer<Bitmap>) Class.forName(essai).getDeclaredConstructor().newInstance();
                Gdip.onScreen = c::accept;
            }
            Class.forName(System.getProperty("jeu.classe")).getMethod("main", String[].class).invoke(null, (Object) new String[0]);
            if (son != null) wav.save(new File(son));
        } catch (Throwable e) {
            Throwable t = e.getCause() != null ? e.getCause() : e;
            t.printStackTrace();
            Runtime.getRuntime().halt(1);
        }
    }
}
