package org.riftdeck.app;

/** Numeric launcher settings translated to individual engine arguments. */
final class TouchOptions {
    private static int clamp(int value, int low, int high) { return Math.max(low, Math.min(high, value)); }
    static String[] arguments(int opacity, int size, int sensitivity, int visibility, int mode, int turnSpeed, int deadzone, int moveSensitivity, int runOn, int runOff, boolean floating, int aimVertical, boolean invertVertical, int aimStart) {
        return arguments(opacity, size, sensitivity, visibility, mode, turnSpeed, deadzone, moveSensitivity, runOn, runOff, floating, aimVertical, invertVertical, aimStart, false);
    }
    static String[] arguments(int opacity, int size, int sensitivity, int visibility, int mode, int turnSpeed, int deadzone, int moveSensitivity, int runOn, int runOff, boolean floating, int aimVertical, boolean invertVertical, int aimStart, boolean swapStrafeAim) {
        return new String[]{"+touch_opacity", Float.toString(clamp(opacity, 5, 100) / 100f),
            "+touch_size", Float.toString(clamp(size, 50, 200) / 100f),
            "+touch_sensitivity", Float.toString(clamp(sensitivity, 5, 400) / 100f),
            "+touch_visibility", Integer.toString(clamp(visibility, 0, 3)),
            "+touch_move_mode", Integer.toString(clamp(mode, 0, 1)),
            "+touch_turn_speed", Float.toString(clamp(turnSpeed, 5, 400) / 100f),
            "+touch_deadzone", Float.toString(clamp(deadzone, 0, 85) / 100f),
            "+touch_move_sensitivity", Float.toString(clamp(moveSensitivity, 5, 400) / 100f),
            "+touch_run_on", Float.toString(clamp(runOn, 1, 100) / 100f),
            "+touch_run_off", Float.toString(clamp(runOff, 0, clamp(runOn, 1, 100)) / 100f),
            "+touch_floating", floating ? "true" : "false",
            "+touch_aim_vertical", Float.toString(clamp(aimVertical, 0, 400) / 100f),
            "+touch_aim_invert_vertical", invertVertical ? "true" : "false",
            "+touch_aim_start", Float.toString(clamp(aimStart, 0, 100) / 100f),
            "+touch_swap_strafe_aim", swapStrafeAim ? "true" : "false"};
    }
}
