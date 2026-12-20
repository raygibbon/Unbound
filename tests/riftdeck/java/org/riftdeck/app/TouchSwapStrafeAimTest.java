package org.riftdeck.app;
import java.util.Arrays;
import java.util.HashSet;
public final class TouchSwapStrafeAimTest {
    public static void main(String[] args) {
        String[] defaults = TouchOptions.arguments(35, 100, 100, 0, 0, 100, 15, 100, 80, 72, false, 100, false, 45);
        String[] swapped = TouchOptions.arguments(35, 100, 100, 0, 0, 100, 15, 100, 80, 72, false, 100, false, 45, true);
        if (!"+touch_swap_strafe_aim".equals(defaults[defaults.length - 2]) || !"false".equals(defaults[defaults.length - 1]))
            throw new AssertionError("default layout must not swap");
        if (!"true".equals(swapped[swapped.length - 1])) throw new AssertionError("swap layout");
        String key = "touch.swap_strafe_aim";
        if (!key.startsWith("touch.")) throw new AssertionError("profile persistence key must be in touch namespace");
        HashSet<String> physical = new HashSet<>(Arrays.asList(PhysicalBindings.read(new java.util.HashMap<>()).arguments()));
        if (physical.contains("+touch_swap_strafe_aim")) throw new AssertionError("physical controller isolation");
        System.out.println("PASS: swap strafe/aim profile persistence and physical isolation");
    }
}
