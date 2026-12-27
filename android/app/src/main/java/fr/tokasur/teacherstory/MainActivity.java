package fr.tokasur.teacherstory;

import android.app.Activity;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

/** Seul écran de l'application : le jeu en paysage, en plein écran. */
public final class MainActivity extends Activity {
    private static final int LEAVE_MS = 2500;

    private Menu menu;
    private GameView view;
    private boolean stopped;
    private long lastBack = -LEAVE_MS;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        Journal.open(getApplicationContext());
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        Game.start(getApplicationContext());
        menu = new Menu(this);
        view = new GameView(this, menu);
        setContentView(view);
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
    }

    /** Ancienne méthode, mais la même sur toutes les versions d'Android visées. */
    @SuppressWarnings("deprecation")
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) Pads.release();
        else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        stopped = false;
        Pads.watch(this);
        // Revenu avant la fin du processus précédent : le jeu repart de la partie enregistrée.
        if (Game.closed() && !menu.choosing) {
            Journal.note("Retour pendant la fermeture : redémarrage");
            Menu.restart(this);
        }
    }

    /** Ancienne méthode, sans bibliothèque à ajouter. */
    @SuppressWarnings("deprecation")
    @Override protected void onActivityResult(int request, int result, Intent data) { menu.chosen(request, result, data); }

    @Override protected void onStop() {
        stopped = true;
        Pads.unwatch(this);
        Journal.note("Application quittée");
        Game.close();
        super.onStop();
        // Android note d'abord l'arrêt de l'écran, puis le processus se termine : le prochain lancement est neuf.
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (stopped && !menu.choosing) Runtime.getRuntime().exit(0);
        }, 500);
    }

    @Override protected void onResume() {
        super.onResume();
        Game.pause(false);
    }

    /** Le bouton Select n'a pas d'emploi dans le jeu sans le signalement de bug. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_SELECT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) view.openMenu();
            return true;
        }
        return Pads.key(e) || super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return Pads.motion(e) || super.dispatchGenericMotionEvent(e); }

    /** Le bouton Retour ferme la fenêtre ou l'écran ouvert dans le jeu ; sans rien à fermer, deux appuis quittent l'application. */
    private void back() {
        if (Game.crashed) finish();
        else Touch.back(() -> runOnUiThread(this::leave));
    }

    /** Un geste de retour fait par erreur, le long du bord, ne doit pas fermer le jeu. */
    private void leave() {
        long now = SystemClock.uptimeMillis();
        if (now - lastBack < LEAVE_MS) {
            Journal.note("Quitté par le bouton Retour");
            moveTaskToBack(true);
            return;
        }
        lastBack = now;
        Toast.makeText(this, "Encore une fois sur Retour pour quitter", Toast.LENGTH_SHORT).show();
    }

    /** Avant Android 13. */
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { back(); }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        Journal.note("Android demande de la mémoire, niveau " + level);
    }

    @Override protected void onPause() {
        Game.pause(true);
        super.onPause();
    }
}
