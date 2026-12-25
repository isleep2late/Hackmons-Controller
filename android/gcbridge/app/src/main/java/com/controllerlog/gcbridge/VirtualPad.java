package com.controllerlog.gcbridge;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Gives the controller that GC Bridge reads itself (USB capture or Bluetooth capture) to the
 * games on this phone as a virtual Xbox 360 pad. Android's own view of the Switch 2 pads is
 * unusable in games (buttons in the report's order, no D-pad, stick y reversed) and an app can
 * neither correct that nor create an input device; the shell user can, so this runs Android's
 * {@code uinput -} tool through Shizuku and writes it one line per change
 * ({@link VirtualPadEvents}).
 *
 * <p>Process-wide like {@link RemoteFeed}, and held the same way: it runs while the setting is
 * on and the screen is visible or {@link CaptureService} runs. Only controllers read by GC
 * Bridge itself are copied: one that Android reads is already a gamepad of its own, and
 * copying it would give every game two controllers.
 */
final class VirtualPad implements InputHub.Listener {

    static final String PREF_ENABLED = "virtual_pad";
    static final int DEVICE_ID = 1;
    static final long REPEAT_MS = 500;
    static final long RETRY_MS = 3000;
    /** The tool needs a moment between {@code register} and the first event. */
    static final long SETTLE_MS = 1000;

    static final int ST_OFF = 0;
    static final int ST_NO_SHIZUKU = 1;
    static final int ST_NEEDS_PERMISSION = 2;
    static final int ST_STARTING = 3;
    static final int ST_RUNNING = 4;
    static final int ST_FAILED = 5;

    // --- pure logic (VirtualPadEventsTest) -----------------------------------------------------

    /** True for a controller GC Bridge reads itself (the USB and Bluetooth readers). */
    static boolean copies(String backend) {
        return backend != null && !"android".equals(backend);
    }

    static String statusText(boolean enabled, int state, boolean hasSource, long sent,
                             String error) {
        if (!enabled) {
            return "off";
        }
        switch (state) {
            case ST_NO_SHIZUKU:
                return "Shizuku is not running. Install it from " + ShizukuShell.SHIZUKU_URL
                        + " , open it and start it with Wireless debugging (again after every"
                        + " restart of the phone)";
            case ST_NEEDS_PERMISSION:
                return "waiting for you to allow GC Bridge in Shizuku (switch this off and on"
                        + " to be asked again)";
            case ST_STARTING:
                return "creating the virtual controller";
            case ST_RUNNING:
                return hasSource ? "running, " + sent + " updates sent to games"
                        : "ready, but no controller to copy: start USB capture or Bluetooth"
                        + " capture";
            case ST_FAILED:
                return "failed: " + error;
            default:
                return "on, waiting";
        }
    }

    // --- singleton -----------------------------------------------------------------------------

    private static VirtualPad instance;

    static synchronized VirtualPad get(Context ctx) {
        if (instance == null) {
            instance = new VirtualPad(ctx.getApplicationContext());
        }
        return instance;
    }

    private static synchronized VirtualPad peek() {
        return instance;
    }

    static void hold(Context ctx, Object holder) {
        get(ctx).setHeld(holder, true);
    }

    static void release(Object holder) {
        VirtualPad p = peek();
        if (p != null) {
            p.setHeld(holder, false);
        }
    }

    static boolean running() {
        VirtualPad p = peek();
        return p != null && p.state == ST_RUNNING;
    }

    private final SharedPreferences prefs;
    private final InputHub hub = InputHub.get();
    private final Handler worker;
    private final Set<Object> holders = new HashSet<>();
    private final RemoteFeed.Throttle throttle = new RemoteFeed.Throttle();
    private final Pad.State snapshot = new Pad.State();

    private volatile boolean enabled;
    private volatile boolean held;
    private volatile boolean active;
    private volatile int state = ST_OFF;
    private volatile boolean hasSource;
    private volatile long sent;
    private volatile String error = "";

    // Worker thread only.
    private boolean listening;
    private Process process;
    private OutputStream stdin;
    private long readyAtMs;
    private volatile long retryAtMs;
    private int[] last;
    private boolean repeatDue;

    private final Runnable updater = this::update;
    private final Runnable flusher = this::flush;
    private final Runnable ticker = this::tick;

    private VirtualPad(Context app) {
        prefs = app.getSharedPreferences(PadSettings.PREFS, Context.MODE_PRIVATE);
        enabled = prefs.getBoolean(PREF_ENABLED, false);
        HandlerThread thread = new HandlerThread("gcbridge-virtualpad");
        thread.start();
        worker = new Handler(thread.getLooper());
        ShizukuShell.listen(() -> {
            retryAtMs = 0;
            worker.post(updater);
        });
    }

    boolean isEnabled() {
        return enabled;
    }

    void setEnabled(boolean on) {
        prefs.edit().putBoolean(PREF_ENABLED, on).apply();
        enabled = on;
        retryAtMs = 0;
        worker.post(updater);
    }

    String status() {
        return statusText(enabled, state, hasSource, sent, error);
    }

    private void setHeld(Object holder, boolean on) {
        synchronized (holders) {
            if (on) {
                holders.add(holder);
            } else {
                holders.remove(holder);
            }
            held = !holders.isEmpty();
        }
        worker.post(updater);
    }

    // --- hub listener (any thread) -------------------------------------------------------------

    @Override
    public void onInput(InputHub.Device device) {
        if (active && device == hub.activeDevice()) {
            requestFlush();
        }
    }

    @Override
    public void onStatus() {
        if (active) {
            requestFlush();
        }
    }

    private void requestFlush() {
        long delay = throttle.request(System.nanoTime());
        if (delay >= 0) {
            worker.postDelayed(flusher, delay);
        }
    }

    // --- worker thread -------------------------------------------------------------------------

    private void update() {
        boolean want = enabled && held;
        if (want && !active) {
            active = true;
            if (!listening) {
                hub.addListener(this);
                listening = true;
            }
            worker.removeCallbacks(ticker);
            worker.postDelayed(ticker, REPEAT_MS);
        } else if (!want && active) {
            active = false;
            if (listening) {
                hub.removeListener(this);
                listening = false;
            }
            worker.removeCallbacks(ticker);
            worker.removeCallbacks(flusher);
            throttle.reset();
            stopProcess();
            state = ST_OFF;
            return;
        }
        if (active && process == null) {
            start();
        }
    }

    private void start() {
        if (SystemClock.uptimeMillis() < retryAtMs) {
            return;
        }
        int shizuku = ShizukuShell.state();
        if (shizuku != ShizukuShell.READY) {
            int next = shizuku == ShizukuShell.NEEDS_PERMISSION ? ST_NEEDS_PERMISSION
                    : ST_NO_SHIZUKU;
            if (state != next) {
                MainActivity.log("Virtual controller: " + statusText(true, next, false, 0, ""));
            }
            state = next;
            return;
        }
        state = ST_STARTING;
        try {
            Process p = ShizukuShell.start("uinput", "-");
            OutputStream out = p.getOutputStream();
            out.write((VirtualPadEvents.register(DEVICE_ID) + "\n").getBytes(StandardCharsets.UTF_8));
            out.flush();
            process = p;
            stdin = out;
            last = null;
            readyAtMs = SystemClock.uptimeMillis() + SETTLE_MS;
            drain(p.getInputStream(), "uinput");
            drain(p.getErrorStream(), "uinput error");
            MainActivity.log("Virtual controller: asked Android to create \""
                    + VirtualPadEvents.NAME + "\"");
            worker.postDelayed(flusher, SETTLE_MS);
        } catch (Exception | LinkageError e) {
            fail("can't start Android's uinput tool through Shizuku: " + e);
        }
    }

    /** Logs what the tool prints (its errors are the only sign of a refused command). */
    private void drain(InputStream in, String what) {
        Thread t = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                int lines = 0;
                while ((line = r.readLine()) != null) {
                    if (lines++ < 40 && !line.trim().isEmpty()) {
                        MainActivity.log(what + ": " + line);
                    }
                }
            } catch (IOException | RuntimeException e) {
                Log.d(MainActivity.TAG, what + " reader: " + e);
            }
        }, "gcbridge-uinput-out");
        t.setDaemon(true);
        t.start();
    }

    private void fail(String message) {
        stopProcess();
        error = message;
        state = ST_FAILED;
        retryAtMs = SystemClock.uptimeMillis() + RETRY_MS;
        MainActivity.log("Virtual controller: " + message);
    }

    private void stopProcess() {
        Process p = process;
        process = null;
        if (stdin != null) {
            try {
                stdin.close();   // end of input removes the device
            } catch (IOException | RuntimeException e) {
                Log.d(MainActivity.TAG, "VirtualPad close: " + e);
            }
            stdin = null;
        }
        if (p != null) {
            try {
                p.destroy();
            } catch (RuntimeException e) {
                Log.d(MainActivity.TAG, "VirtualPad destroy: " + e);
            }
            MainActivity.log("Virtual controller: removed");
        }
        last = null;
        hasSource = false;
    }

    private boolean alive() {
        return ShizukuShell.alive(process);
    }

    private void tick() {
        if (!active) {
            return;
        }
        if (process == null) {
            start();
        } else if (!alive()) {
            fail("Android's uinput tool stopped (see the log above; it needs Android 12 or"
                    + " newer)");
        } else {
            repeatDue = true;
            requestFlush();
        }
        worker.postDelayed(ticker, REPEAT_MS);
    }

    private void flush() {
        throttle.flushed(System.nanoTime());
        if (!active || process == null || stdin == null) {
            return;
        }
        if (SystemClock.uptimeMillis() < readyAtMs) {
            return;   // the flush posted for the end of the settle time sends the state
        }
        state = ST_RUNNING;
        InputHub.Device d = hub.activeDevice();
        boolean source = d != null && d.connected && copies(d.backend);
        hasSource = source;
        if (source) {
            synchronized (hub) {   // the hub changes states under its own lock
                snapshot.set(d.state);
            }
        } else {
            snapshot.clear();      // nothing to copy: the pad rests
        }
        int[] now = VirtualPadEvents.values(snapshot,
                source ? d.family : Pad.FAMILY_GENERIC);
        boolean repeat = repeatDue;
        repeatDue = false;
        String line = VirtualPadEvents.inject(DEVICE_ID, repeat ? null : last, now);
        if (line == null) {
            return;
        }
        try {
            stdin.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            stdin.flush();
            last = now;
            if (source && !repeat) {
                sent++;
            }
        } catch (IOException | RuntimeException e) {
            fail("lost Android's uinput tool: " + e);
        }
    }
}
