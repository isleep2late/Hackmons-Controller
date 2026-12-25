package com.controllerlog.gcbridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Map;

/** The lines written to Android's {@code uinput -} tool for the virtual Xbox pad. */
public class VirtualPadEventsTest {

    private static final int K = VirtualPadEvents.KEYS.length;

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String line) {
        assertFalse("one command per line", line.contains("\n"));
        return (Map<String, Object>) Json.parse(line);
    }

    private static long num(Object o) {
        return ((Number) o).longValue();
    }

    @Test
    @SuppressWarnings("unchecked")
    public void registerDescribesAnXbox360Pad() {
        Map<String, Object> r = parse(VirtualPadEvents.register(1));
        assertEquals("register", r.get("command"));
        assertEquals(1, num(r.get("id")));
        assertEquals(VirtualPadEvents.NAME, r.get("name"));
        assertEquals(0x045E, num(r.get("vid")));
        assertEquals(0x028E, num(r.get("pid")));
        assertEquals("usb", r.get("bus"));
        List<Object> conf = (List<Object>) r.get("configuration");
        assertEquals(3, conf.size());
        Map<String, Object> ev = (Map<String, Object>) conf.get(0);
        assertEquals(100, num(ev.get("type")));
        assertEquals("[1, 3]", ev.get("data").toString());
        Map<String, Object> keys = (Map<String, Object>) conf.get(1);
        assertEquals(101, num(keys.get("type")));
        // xpad's keys, in the order of KEYS: A B X(0x133) Y(0x134) LB RB Back Start Guide LS RS
        assertEquals("[304, 305, 307, 308, 310, 311, 314, 315, 316, 317, 318]",
                keys.get("data").toString());
        Map<String, Object> abs = (Map<String, Object>) conf.get(2);
        assertEquals(103, num(abs.get("type")));
        assertEquals("[0, 1, 3, 4, 2, 5, 16, 17]", abs.get("data").toString());
        List<Object> info = (List<Object>) r.get("abs_info");
        assertEquals(8, info.size());
        for (Object o : info) {
            Map<String, Object> e = (Map<String, Object>) o;
            Map<String, Object> i = (Map<String, Object>) e.get("info");
            long code = num(e.get("code"));
            long min = num(i.get("minimum"));
            long max = num(i.get("maximum"));
            if (code == 2 || code == 5) {
                assertEquals(0, min);
                assertEquals(255, max);
            } else if (code >= 16) {
                assertEquals(-1, min);
                assertEquals(1, max);
            } else {
                assertEquals(-32768, min);
                assertEquals(32767, max);
            }
        }
    }

    @Test
    public void restIsAllZeroAndInjectsNothingNew() {
        int[] rest = VirtualPadEvents.values(new Pad.State(), Pad.FAMILY_SWITCH);
        assertEquals(VirtualPadEvents.NUM_VALUES, rest.length);
        for (int v : rest) {
            assertEquals(0, v);
        }
        assertNull(VirtualPadEvents.inject(1, rest, rest.clone()));
    }

    @Test
    public void xboxXAndYUseXpadsSwappedCodes() {
        Pad.State s = new Pad.State();
        s.setButton(Pad.WEST, true);   // Xbox X
        int[] rest = VirtualPadEvents.values(new Pad.State(), Pad.FAMILY_SWITCH);
        assertEquals("{\"id\":1,\"command\":\"inject\",\"events\":[1,307,1,0,0,0]}",
                VirtualPadEvents.inject(1, rest, VirtualPadEvents.values(s, Pad.FAMILY_SWITCH)));
        s.clear();
        s.setButton(Pad.NORTH, true);  // Xbox Y
        assertEquals("{\"id\":1,\"command\":\"inject\",\"events\":[1,308,1,0,0,0]}",
                VirtualPadEvents.inject(1, rest, VirtualPadEvents.values(s, Pad.FAMILY_SWITCH)));
    }

    private static String pressedKeys(String model, String family, int offset, int mask) {
        byte[] report = new byte[Switch2Protocol.REPORT_LEN];
        report[0] = 0x05;
        report[offset] = (byte) mask;
        Pad.State s = new Pad.State();
        assertTrue(Switch2Protocol.parseInputReport(model, report, 0, report.length,
                Switch2Protocol.Calibration.defaults(model), 0.0, s.buttons, s.axes));
        int[] v = VirtualPadEvents.values(s, family);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < K; i++) {
            if (v[i] != 0) {
                sb.append(VirtualPadEvents.KEYS[i][1]).append(' ');
            }
        }
        return sb.toString().trim();
    }

    @Test
    public void gameCubeButtonsReachGamesUnderTheirOwnLetters() {
        String gc = Switch2Protocol.MODEL_GAMECUBE;
        assertEquals("A", "304", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 5, 0x08));
        assertEquals("B", "305", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 5, 0x04));
        assertEquals("X", "307", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 5, 0x02));
        assertEquals("Y", "308", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 5, 0x01));
        assertEquals("ZL", "310", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 7, 0x80));
        assertEquals("Z", "311", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 5, 0x80));
        assertEquals("Start", "315", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 6, 0x02));
        assertEquals("Home", "316", pressedKeys(gc, Pad.FAMILY_GAMECUBE, 6, 0x10));
    }

    @Test
    public void proControllerFaceButtonsStayPositional() {
        String pro = Switch2Protocol.MODEL_PRO;
        assertEquals("B, bottom", "304", pressedKeys(pro, Pad.FAMILY_SWITCH, 5, 0x04));
        assertEquals("A, right", "305", pressedKeys(pro, Pad.FAMILY_SWITCH, 5, 0x08));
        assertEquals("Y, left", "307", pressedKeys(pro, Pad.FAMILY_SWITCH, 5, 0x01));
        assertEquals("X, top", "308", pressedKeys(pro, Pad.FAMILY_SWITCH, 5, 0x02));
    }

    @Test
    public void dpadBecomesAHatAndSticksKeepYDown() {
        Pad.State s = new Pad.State();
        s.setButton(Pad.DPAD_UP, true);
        s.setButton(Pad.DPAD_LEFT, true);
        s.setAxis(Pad.LEFT_Y, -32768);      // canonical: up is negative, as Android wants
        s.setAxis(Pad.RIGHT_X, 1000);
        s.setAxis(Pad.RIGHT_TRIGGER, 32767);
        s.setAxis(Pad.LEFT_TRIGGER, 16384);
        int[] v = VirtualPadEvents.values(s, Pad.FAMILY_SWITCH);
        assertEquals(-32768, v[K + 1]);
        assertEquals(1000, v[K + 2]);
        assertEquals(128, v[K + 4]);
        assertEquals(255, v[K + 5]);
        assertEquals(-1, v[K + 6]);
        assertEquals(-1, v[K + 7]);
        s.clear();
        s.setButton(Pad.DPAD_DOWN, true);
        s.setButton(Pad.DPAD_RIGHT, true);
        v = VirtualPadEvents.values(s, Pad.FAMILY_SWITCH);
        assertEquals(1, v[K + 6]);
        assertEquals(1, v[K + 7]);
    }

    @Test
    public void fullInjectSendsEveryValueOnceAndEndsWithSyn() {
        String line = VirtualPadEvents.inject(1, null, VirtualPadEvents.values(new Pad.State(), Pad.FAMILY_SWITCH));
        Map<String, Object> m = parse(line);
        List<?> events = (List<?>) m.get("events");
        assertEquals((VirtualPadEvents.NUM_VALUES + 1) * 3, events.size());
        assertTrue(line.endsWith(",0,0,0]}"));
    }

    @Test
    public void onlyControllersGcBridgeReadsItselfAreCopied() {
        assertTrue(VirtualPad.copies("gcbridge-usb"));
        assertTrue(VirtualPad.copies("gcbridge-ble"));
        assertFalse(VirtualPad.copies("android"));
        assertFalse(VirtualPad.copies(null));
    }

    @Test
    public void statusSaysWhatToDoNext() {
        assertEquals("off", VirtualPad.statusText(false, VirtualPad.ST_RUNNING, true, 3, ""));
        assertTrue(VirtualPad.statusText(true, VirtualPad.ST_NO_SHIZUKU, false, 0, "")
                .contains(ShizukuShell.SHIZUKU_URL));
        assertTrue(VirtualPad.statusText(true, VirtualPad.ST_RUNNING, false, 0, "")
                .contains("USB capture"));
        assertEquals("running, 7 updates sent to games",
                VirtualPad.statusText(true, VirtualPad.ST_RUNNING, true, 7, ""));
    }
}
