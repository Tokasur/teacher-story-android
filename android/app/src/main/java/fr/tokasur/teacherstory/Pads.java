package fr.tokasur.teacherstory;

import android.content.Context;
import android.hardware.input.InputManager;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseIntArray;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import rt.Ui;

/**
 * Manette et clavier branchés au téléphone, en Bluetooth ou en USB.
 *
 * <p>Le jeu lit leur état une fois par image. Un appui plus court qu'une image compte quand même : il dure une image.
 */
final class Pads {
    private Pads() { }

    /** Gâchettes des manettes qui les annoncent comme des boutons. */
    private static final int L2 = 0x10000;
    private static final int R2 = 0x20000;
    private static final int CROSS = Ui.Pad.UP | Ui.Pad.DOWN | Ui.Pad.LEFT | Ui.Pad.RIGHT;

    private static final SparseIntArray BUTTONS = new SparseIntArray();
    /** Les touches du jeu, dans l'ordre des bits de {@link #keysHeld}, et leurs codes sur Windows. */
    private static final int[] KEYS = {KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT,
        KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_Q};
    private static final int[] WINDOWS = {0x08, 0x10, 0x10, 0x1B, 0x43, 0x44, 0x51};

    static {
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_A, Ui.Pad.A);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_B, Ui.Pad.B);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_X, Ui.Pad.X);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_Y, Ui.Pad.Y);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_L1, Ui.Pad.LB);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_R1, Ui.Pad.RB);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_L2, L2);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_R2, R2);
        BUTTONS.put(KeyEvent.KEYCODE_BUTTON_START, Ui.Pad.START);
        BUTTONS.put(KeyEvent.KEYCODE_DPAD_UP, Ui.Pad.UP);
        BUTTONS.put(KeyEvent.KEYCODE_DPAD_DOWN, Ui.Pad.DOWN);
        BUTTONS.put(KeyEvent.KEYCODE_DPAD_LEFT, Ui.Pad.LEFT);
        BUTTONS.put(KeyEvent.KEYCODE_DPAD_RIGHT, Ui.Pad.RIGHT);
    }

    private static InputManager.InputDeviceListener listener;
    /** Manette en main, ou -1. */
    private static int device = -1;
    private static int vendor;
    private static int product;

    /** Enfoncés maintenant, et enfoncés depuis la dernière image. La croix arrive en boutons ou en axes selon la manette. */
    private static int held;
    private static int cross;
    private static int tapped;
    private static int keysHeld;
    private static int keysTapped;
    /** Stick gauche, stick droit, gâchettes. */
    private static float[] axes = new float[6];

    private static Ui.Pad pad;
    private static int[] keys = {};

    /** L'écran est visible : suit les manettes qu'on branche et débranche. */
    static void watch(Context c) {
        if (listener != null) return;
        listener = new InputManager.InputDeviceListener() {
            @Override public void onInputDeviceAdded(int id) { find(); }

            @Override public void onInputDeviceRemoved(int id) { find(); }

            @Override public void onInputDeviceChanged(int id) { find(); }
        };
        manager(c).registerInputDeviceListener(listener, new Handler(Looper.getMainLooper()));
        find();
    }

    static void unwatch(Context c) {
        if (listener == null) return;
        manager(c).unregisterInputDeviceListener(listener);
        listener = null;
    }

    private static InputManager manager(Context c) { return (InputManager) c.getSystemService(Context.INPUT_SERVICE); }

    private static synchronized void find() {
        if (isPad(InputDevice.getDevice(device))) return;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (!isPad(d)) continue;
            use(d);
            return;
        }
        if (device != -1) Journal.note("Manette débranchée");
        device = -1;
        release();
    }

    /** Des boutons et des sticks : un lecteur d'empreintes se dit parfois manette. */
    private static boolean isPad(InputDevice d) {
        return d != null && !d.isVirtual() && d.supportsSource(InputDevice.SOURCE_GAMEPAD) && d.supportsSource(InputDevice.SOURCE_JOYSTICK);
    }

    private static void use(InputDevice d) {
        if (d.getId() == device) return;
        release();
        device = d.getId();
        vendor = d.getVendorId();
        product = d.getProductId();
        Journal.note(String.format("Manette : %s (%04x:%04x)", d.getName(), vendor, product));
    }

    /** Rien n'est plus enfoncé : une autre fenêtre reçoit la suite. */
    static synchronized void release() {
        held = cross = tapped = keysHeld = keysTapped = 0;
        axes = new float[6];
    }

    /** Vrai si le jeu se sert de cette touche ou de ce bouton. */
    static synchronized boolean key(KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        InputDevice d = e.getDevice();
        if (isPad(d)) {
            int b = BUTTONS.get(e.getKeyCode());
            if (b == 0) return false;
            use(d);
            held = down ? held | b : held & ~b;
            if (down) tapped |= b;
            return true;
        }
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i] != e.getKeyCode()) continue;
            keysHeld = down ? keysHeld | 1 << i : keysHeld & ~(1 << i);
            if (down) keysTapped |= 1 << i;
            return true;
        }
        return false;
    }

    /** Vrai si l'événement vient des sticks, des gâchettes ou de la croix d'une manette. */
    static synchronized boolean motion(MotionEvent e) {
        InputDevice d = e.getDevice();
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.getActionMasked() != MotionEvent.ACTION_MOVE || !isPad(d)) return false;
        use(d);
        axes = new float[] {e.getAxisValue(MotionEvent.AXIS_X), e.getAxisValue(MotionEvent.AXIS_Y),
            e.getAxisValue(MotionEvent.AXIS_Z), e.getAxisValue(MotionEvent.AXIS_RZ),
            Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE)),
            Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))};
        float x = e.getAxisValue(MotionEvent.AXIS_HAT_X), y = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        int now = (x < -0.5f ? Ui.Pad.LEFT : x > 0.5f ? Ui.Pad.RIGHT : 0) | (y < -0.5f ? Ui.Pad.UP : y > 0.5f ? Ui.Pad.DOWN : 0);
        tapped |= now & ~cross;
        cross = now;
        return true;
    }

    /** Une fois par image, sur le fil du jeu. */
    static synchronized void step() {
        int b = held | cross | tapped, k = keysHeld | keysTapped;
        // Une direction relâchée depuis l'image d'avant ne s'ajoute pas à la suivante.
        if (((held | cross) & CROSS) != 0) b = b & ~CROSS | (held | cross) & CROSS;
        tapped = keysTapped = 0;
        keys = new int[Integer.bitCount(k)];
        for (int i = 0, n = 0; i < KEYS.length; i++) if ((k & 1 << i) != 0) keys[n++] = WINDOWS[i];
        if (device == -1) {
            pad = null;
            return;
        }
        Ui.Pad p = new Ui.Pad();
        p.buttons = b & 0xFFFF;
        p.leftX = axes[0];
        p.leftY = axes[1];
        p.rightX = axes[2];
        p.rightY = axes[3];
        p.leftTrigger = (b & L2) != 0 ? 1 : axes[4];
        p.rightTrigger = (b & R2) != 0 ? 1 : axes[5];
        p.vendor = vendor;
        p.product = product;
        pad = p;
    }

    static synchronized Ui.Pad pad() { return pad; }

    static synchronized int[] keys() { return keys; }
}
