package org.riftdeck.app;
import java.util.Arrays;
public final class TouchOptionsTest {
    public static void main(String[] args) {
        String[] actual = TouchOptions.arguments(-5, 250, 100, 9, 8, 500, -1, 100, 80, 95, true, 500, true, 45, true);
        String[] expected = {"+touch_opacity", "0.05", "+touch_size", "2.0", "+touch_sensitivity", "1.0", "+touch_visibility", "3", "+touch_move_mode", "1", "+touch_turn_speed", "4.0", "+touch_deadzone", "0.0", "+touch_move_sensitivity", "1.0", "+touch_run_on", "0.8", "+touch_run_off", "0.8", "+touch_floating", "true", "+touch_aim_vertical", "4.0", "+touch_aim_invert_vertical", "true", "+touch_aim_start", "0.45", "+touch_swap_strafe_aim", "true"};
        if (!Arrays.equals(actual, expected)) throw new AssertionError(Arrays.toString(actual));
        String[] defaults = TouchOptions.arguments(35, 100, 100, 0, 0, 100, 15, 100, 80, 72, false, 100, false, 45);
        if (!"false".equals(defaults[defaults.length - 1]) || !"+touch_swap_strafe_aim".equals(defaults[defaults.length - 2]))
            throw new AssertionError("swap default");
        if (!Arrays.equals(actual, expected)) throw new AssertionError(Arrays.toString(actual));
        String[] noPitch = TouchOptions.arguments(35, 100, 100, 0, 0, 100, 15, 100, 80, 72, false, 0, false, 45);
        if (!"+touch_aim_vertical".equals(noPitch[22]) || !"0.0".equals(noPitch[23])) throw new AssertionError("vertical aim disabled");
        System.out.println("PASS: bounded touch settings and tokenized arguments");
    }
}
