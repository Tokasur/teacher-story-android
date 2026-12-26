package host;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import rt.Snd;

/** Sortie audio d'essai : écrit les effets dans un fichier WAV, une tranche par image, et note les musiques. */
final class Wav implements Snd.Out {
    private static final int RATE = 48000;
    private static final int SLICE = RATE / 25;
    private final float[] slice = new float[2 * SLICE];
    private final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
    private final StringBuilder log = new StringBuilder();
    private int frame;

    void frame() {
        frame++;
        Snd.mix(slice, SLICE, RATE);
        ByteBuffer b = ByteBuffer.allocate(4 * SLICE).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : slice) b.putShort((short) Math.round(f * 32767));
        pcm.writeBytes(b.array());
    }

    void save(File f) throws IOException {
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt(36 + pcm.size()).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2)
                .putInt(RATE).putInt(4 * RATE).putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(pcm.size());
        try (java.io.OutputStream o = Files.newOutputStream(f.toPath())) {
            o.write(h.array());
            pcm.writeTo(o);
        }
        Files.writeString(new File(f.getPath() + ".txt").toPath(), log);
    }

    @Override public void wake() { log.append(frame).append(" effet\n"); }

    @Override public Snd.Track open(File f) {
        String name = f.getName();
        log.append(frame).append(" ouvre ").append(name).append('\n');
        return new Snd.Track() {
            private int since = -1;

            private void note(String s) { log.append(frame).append(' ').append(s).append(' ').append(name).append('\n'); }

            @Override public void start(boolean fromBeginning) {
                since = frame;
                note(fromBeginning ? "joue" : "reprend");
            }

            @Override public void pause() { note("arrête"); }

            // Musiques d'essai d'une minute.
            @Override public boolean ended() { return since >= 0 && frame - since > 60 * 25; }

            @Override public int length() { return 60000; }

            @Override public void volume(float v) { note("volume " + v); }

            @Override public void close() { note("ferme"); }
        };
    }
}
