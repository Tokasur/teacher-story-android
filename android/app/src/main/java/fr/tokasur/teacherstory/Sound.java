package fr.tokasur.teacherstory;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import rt.Snd;

/** Sortie audio : les effets passent par un AudioTrack, chaque musique par un MediaPlayer. */
final class Sound implements Snd.Out {
    private static final String TAG = "TeacherStory";
    private static final AudioAttributes GAME = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    /** Tranches de 5 ms : un effet part presque tout de suite. */
    private static final int SLICES_PER_SECOND = 200;
    /** Silence gardé après le dernier effet avant d'endormir la sortie. */
    private static final int IDLE_SLICES = 2 * SLICES_PER_SECOND;

    private final AudioManager manager;
    private final AudioFocusRequest focus;
    private final int rate;
    private final Object lock = new Object();
    private final ArrayList<Music> musics = new ArrayList<>();
    private boolean wanted;
    private boolean silenced;

    Sound(Context c) {
        manager = c.getSystemService(AudioManager.class);
        String r = manager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
        rate = r == null ? 48000 : Integer.parseInt(r);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(GAME)
                .setOnAudioFocusChangeListener(change -> {
                    // Un appel ou une autre musique : le jeu se tait jusqu'à ce que l'autre application ait fini.
                    if (change == AudioManager.AUDIOFOCUS_GAIN) silence(false);
                    else if (change != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) silence(true);
                }).build();
        Thread t = new Thread(this::effects, "effets");
        t.setPriority(Thread.MAX_PRIORITY);
        t.setDaemon(true);
        t.start();
    }

    /** L'écran du jeu est visible ou caché. */
    void visible(boolean on) {
        if (on) {
            silence(manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED);
        } else {
            manager.abandonAudioFocusRequest(focus);
            silence(true);
        }
    }

    private void silence(boolean on) {
        synchronized (lock) {
            silenced = on;
            // Au retour, les effets interrompus finissent.
            wanted = true;
            for (Music m : musics) m.apply();
            lock.notifyAll();
        }
    }

    // ------------------------------------------------------------------ effets

    @Override public void wake() {
        synchronized (lock) {
            wanted = true;
            lock.notifyAll();
        }
    }

    private void effects() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
        int frames = rate / SLICES_PER_SECOND;
        AudioFormat f = new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build();
        int least = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
        AudioTrack track = new AudioTrack.Builder().setAudioAttributes(GAME).setAudioFormat(f)
                .setBufferSizeInBytes(Math.max(least, 4 * 8 * frames)).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build();
        float[] slice = new float[2 * frames];
        int idle = 0;
        boolean playing = false;
        while (true) {
            synchronized (lock) {
                if (silenced || !wanted && idle > IDLE_SLICES) {
                    if (playing) track.pause();
                    playing = false;
                    while (silenced || !wanted) {
                        try {
                            lock.wait();
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    idle = 0;
                }
                wanted = false;
            }
            if (!playing) {
                track.play();
                playing = true;
            }
            idle = Snd.mix(slice, frames, rate) ? 0 : idle + 1;
            if (track.write(slice, 0, slice.length, AudioTrack.WRITE_BLOCKING) < 0) {
                Log.w(TAG, "Sortie audio perdue");
                return;
            }
        }
    }

    // ---------------------------------------------------------------- musiques

    @Override public Snd.Track open(File f) {
        try {
            Music m = new Music(f);
            synchronized (lock) {
                musics.add(m);
            }
            return m;
        } catch (IOException | IllegalStateException e) {
            Log.w(TAG, "Musique illisible : " + f, e);
            return null;
        }
    }

    private final class Music implements Snd.Track {
        private final MediaPlayer player = new MediaPlayer();
        private final int length;
        /** Voulu par le jeu ; la lecture réelle attend aussi que l'écran soit visible. */
        private boolean on;

        Music(File f) throws IOException {
            player.setAudioAttributes(GAME);
            player.setDataSource(f.getPath());
            player.prepare();
            length = player.getDuration();
        }

        private void apply() {
            if (on && !silenced) player.start();
            else if (player.isPlaying()) player.pause();
        }

        @Override public void start(boolean fromBeginning) {
            synchronized (lock) {
                if (fromBeginning) player.seekTo(0);
                on = true;
                apply();
            }
        }

        @Override public void pause() {
            synchronized (lock) {
                on = false;
                apply();
            }
        }

        @Override public boolean ended() {
            synchronized (lock) {
                return on && !silenced && !player.isPlaying();
            }
        }

        @Override public int length() { return length; }

        @Override public void volume(float v) { player.setVolume(v, v); }

        @Override public void close() {
            synchronized (lock) {
                musics.remove(this);
                player.release();
            }
        }
    }
}
