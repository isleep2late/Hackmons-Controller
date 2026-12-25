package com.controllerlog.gcbridge;

/**
 * The text GC Bridge feeds to Android's shell {@code uinput -} tool to create and drive a
 * virtual Xbox 360 pad: one JSON command per line ({@code register} once, then {@code inject}).
 * The pad copies what the kernel's xpad driver exposes for 045e:028e, the same table as the
 * PC's {@code controllerlog/output/uinput_pad.py}, so Android applies its own
 * {@code Vendor_045e_Product_028e.kl} and every game sees a normal Xbox controller: A/B/X/Y,
 * LB/RB, Back/Start/Guide, stick clicks, sticks with y down = positive, triggers 0..255 and
 * the D-pad as a hat.
 *
 * <p>Pure Java (VirtualPadEventsTest).
 */
final class VirtualPadEvents {

    private VirtualPadEvents() {
    }

    /** The name Android shows for the pad; the classifier ignores a device with this name. */
    static final String NAME = "Xbox 360 Controller (GC Bridge)";
    static final int VENDOR_ID = 0x045E;
    static final int PRODUCT_ID = 0x028E;

    static final int EV_SYN = 0, EV_KEY = 1, EV_ABS = 3;
    static final int UI_SET_EVBIT = 100, UI_SET_KEYBIT = 101, UI_SET_ABSBIT = 103;

    static final int BTN_SOUTH = 0x130, BTN_EAST = 0x131, BTN_NORTH = 0x133, BTN_WEST = 0x134,
            BTN_TL = 0x136, BTN_TR = 0x137, BTN_SELECT = 0x13A, BTN_START = 0x13B,
            BTN_MODE = 0x13C, BTN_THUMBL = 0x13D, BTN_THUMBR = 0x13E;
    static final int ABS_X = 0, ABS_Y = 1, ABS_Z = 2, ABS_RX = 3, ABS_RY = 4, ABS_RZ = 5,
            ABS_HAT0X = 16, ABS_HAT0Y = 17;

    /**
     * Canonical button, key code. xpad calls the Xbox X button BTN_NORTH (0x133) and Y
     * BTN_WEST (0x134); Android's key layout turns 0x133 into BUTTON_X and 0x134 into BUTTON_Y.
     */
    static final int[][] KEYS = {
            {Pad.SOUTH, BTN_SOUTH}, {Pad.EAST, BTN_EAST}, {Pad.WEST, BTN_NORTH},
            {Pad.NORTH, BTN_WEST}, {Pad.LEFT_SHOULDER, BTN_TL}, {Pad.RIGHT_SHOULDER, BTN_TR},
            {Pad.BACK, BTN_SELECT}, {Pad.START, BTN_START}, {Pad.GUIDE, BTN_MODE},
            {Pad.LEFT_STICK, BTN_THUMBL}, {Pad.RIGHT_STICK, BTN_THUMBR},
    };
    static final int[] ABS = {ABS_X, ABS_Y, ABS_RX, ABS_RY, ABS_Z, ABS_RZ, ABS_HAT0X, ABS_HAT0Y};

    /** Number of values in {@link #values}: the keys, then the axes of {@link #ABS}. */
    static final int NUM_VALUES = KEYS.length + ABS.length;

    static int trigger(int canonical) {
        int v = Math.max(0, Math.min(Pad.AXIS_MAX, canonical));
        return (v * 255 + Pad.AXIS_MAX / 2) / Pad.AXIS_MAX;
    }

    static int source(int xboxButton, String family) {
        if (Pad.FAMILY_GAMECUBE.equals(family)) {
            if (xboxButton == Pad.EAST) {
                return Pad.WEST;
            }
            if (xboxButton == Pad.WEST) {
                return Pad.EAST;
            }
        }
        return xboxButton;
    }

    /** What the virtual pad should show for {@code state}; all zero is the pad at rest. */
    static int[] values(Pad.State state, String family) {
        int[] out = new int[NUM_VALUES];
        for (int i = 0; i < KEYS.length; i++) {
            out[i] = state.buttons[source(KEYS[i][0], family)] != 0 ? 1 : 0;
        }
        int a = KEYS.length;
        out[a] = Pad.clampAxis(state.axes[Pad.LEFT_X]);
        out[a + 1] = Pad.clampAxis(state.axes[Pad.LEFT_Y]);
        out[a + 2] = Pad.clampAxis(state.axes[Pad.RIGHT_X]);
        out[a + 3] = Pad.clampAxis(state.axes[Pad.RIGHT_Y]);
        out[a + 4] = trigger(state.axes[Pad.LEFT_TRIGGER]);
        out[a + 5] = trigger(state.axes[Pad.RIGHT_TRIGGER]);
        out[a + 6] = state.buttons[Pad.DPAD_RIGHT] - state.buttons[Pad.DPAD_LEFT];
        out[a + 7] = state.buttons[Pad.DPAD_DOWN] - state.buttons[Pad.DPAD_UP];
        return out;
    }

    /** The {@code register} command (one line, decimal numbers only). */
    static String register(int id) {
        StringBuilder sb = new StringBuilder(640);
        sb.append("{\"id\":").append(id).append(",\"command\":\"register\",\"name\":\"")
                .append(NAME).append("\",\"vid\":").append(VENDOR_ID).append(",\"pid\":")
                .append(PRODUCT_ID).append(",\"bus\":\"usb\",\"configuration\":[{\"type\":")
                .append(UI_SET_EVBIT).append(",\"data\":[").append(EV_KEY).append(',')
                .append(EV_ABS).append("]},{\"type\":").append(UI_SET_KEYBIT).append(",\"data\":[");
        for (int i = 0; i < KEYS.length; i++) {
            sb.append(i > 0 ? "," : "").append(KEYS[i][1]);
        }
        sb.append("]},{\"type\":").append(UI_SET_ABSBIT).append(",\"data\":[");
        for (int i = 0; i < ABS.length; i++) {
            sb.append(i > 0 ? "," : "").append(ABS[i]);
        }
        sb.append("]}],\"abs_info\":[");
        for (int i = 0; i < ABS.length; i++) {
            int code = ABS[i];
            int min, max, fuzz = 0, flat = 0;
            if (code == ABS_Z || code == ABS_RZ) {
                min = 0;
                max = 255;
            } else if (code == ABS_HAT0X || code == ABS_HAT0Y) {
                min = -1;
                max = 1;
            } else {
                min = Pad.AXIS_MIN;
                max = Pad.AXIS_MAX;
                fuzz = 16;
                flat = 128;
            }
            sb.append(i > 0 ? "," : "").append("{\"code\":").append(code)
                    .append(",\"info\":{\"value\":0,\"minimum\":").append(min)
                    .append(",\"maximum\":").append(max).append(",\"fuzz\":").append(fuzz)
                    .append(",\"flat\":").append(flat).append(",\"resolution\":0}}");
        }
        return sb.append("]}").toString();
    }

    /**
     * The {@code inject} command that takes the pad from {@code last} to {@code now} and ends
     * with SYN_REPORT; every value when {@code last} is null. Null when nothing changed.
     */
    static String inject(int id, int[] last, int[] now) {
        StringBuilder sb = null;
        for (int i = 0; i < NUM_VALUES; i++) {
            if (last != null && last[i] == now[i]) {
                continue;
            }
            if (sb == null) {
                sb = new StringBuilder(96);
                sb.append("{\"id\":").append(id).append(",\"command\":\"inject\",\"events\":[");
            }
            boolean key = i < KEYS.length;
            sb.append(key ? EV_KEY : EV_ABS).append(',')
                    .append(key ? KEYS[i][1] : ABS[i - KEYS.length]).append(',')
                    .append(now[i]).append(',');
        }
        if (sb == null) {
            return null;
        }
        return sb.append(EV_SYN).append(",0,0]}").toString();
    }
}
