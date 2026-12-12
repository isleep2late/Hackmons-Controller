package com.controllerlog.gcbridge;

import android.content.pm.PackageManager;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuRemoteProcess;

/**
 * The only place that touches Shizuku (https://shizuku.rikka.app), a separate app that lets an
 * app the user approves run commands as Android's shell user, started from Wireless debugging
 * without root. GC Bridge needs it for one thing: the shell user may create input devices
 * ({@code uinput}), an ordinary app may not.
 */
final class ShizukuShell {

    private ShizukuShell() {
    }

    static final String SHIZUKU_URL = "https://shizuku.rikka.app/download/";
    static final int REQUEST_CODE = 7301;

    static final int NOT_RUNNING = 0;
    static final int NEEDS_PERMISSION = 1;
    static final int READY = 2;

    static int state() {
        try {
            if (!Shizuku.pingBinder() || Shizuku.isPreV11()) {
                return NOT_RUNNING;
            }
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                    ? READY : NEEDS_PERMISSION;
        } catch (RuntimeException e) {
            return NOT_RUNNING;
        }
    }

    /** Shows Shizuku's own "allow GC Bridge?" dialog; the answer arrives at the listener. */
    static void requestPermission() {
        try {
            Shizuku.requestPermission(REQUEST_CODE);
        } catch (RuntimeException e) {
            MainActivity.log("Shizuku: can't ask for permission: " + e);
        }
    }

    /** {@code changed} runs (on any thread) when Shizuku starts, stops or answers. */
    static void listen(Runnable changed) {
        Shizuku.addBinderReceivedListenerSticky(changed::run);
        Shizuku.addBinderDeadListener(changed::run);
        Shizuku.addRequestPermissionResultListener((code, result) -> changed.run());
    }

    /**
     * Starts {@code command} as the shell user. Shizuku keeps this call private in favour of a
     * bound service; a single long-lived process with a pipe is all GC Bridge needs, so it is
     * called by reflection (the library version is pinned in build.gradle.kts).
     */
    static Process start(String... command) throws Exception {
        Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class,
                String.class);
        m.setAccessible(true);
        try {
            return (Process) m.invoke(null, command, null, null);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            throw cause instanceof Exception ? (Exception) cause : e;
        }
    }

    /**
     * Whether a process from {@link #start} still runs. Process.exitValue() can't tell here: its
     * "still running" exception crosses Shizuku's binder as a different type.
     */
    static boolean alive(Process process) {
        try {
            return process instanceof ShizukuRemoteProcess
                    ? ((ShizukuRemoteProcess) process).alive() : process.isAlive();
        } catch (RuntimeException e) {   // Shizuku went away with the process
            return false;
        }
    }
}
