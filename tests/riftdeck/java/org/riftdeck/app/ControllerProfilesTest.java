package org.riftdeck.app;

public final class ControllerProfilesTest {
    public static void main(String[] args) {
        if (ControllerProfiles.resolveAssignment("", ControllerProfiles.GAME, false, false) != ControllerProfiles.GAME ||
            ControllerProfiles.resolveAssignment("global", ControllerProfiles.PACK, false, false) != ControllerProfiles.GLOBAL ||
            ControllerProfiles.resolveAssignment("game", ControllerProfiles.GLOBAL, false, false) != -1 ||
            ControllerProfiles.resolveAssignment("pack", ControllerProfiles.GLOBAL, true, true) != ControllerProfiles.PACK ||
            ControllerProfiles.resolveAssignment("bad", ControllerProfiles.GLOBAL, true, true) != -1)
            throw new AssertionError("assigned controller profile resolution");
        if (ControllerProfiles.resolve(false, false, false) != ControllerProfiles.GLOBAL ||
            ControllerProfiles.resolve(false, true, false) != ControllerProfiles.GLOBAL ||
            ControllerProfiles.resolve(false, false, true) != ControllerProfiles.GAME ||
            ControllerProfiles.resolve(true, false, false) != ControllerProfiles.GLOBAL ||
            ControllerProfiles.resolve(true, false, true) != ControllerProfiles.GAME ||
            ControllerProfiles.resolve(true, true, false) != ControllerProfiles.PACK ||
            ControllerProfiles.resolve(true, true, true) != ControllerProfiles.PACK)
            throw new AssertionError("profile precedence");
        System.out.println("PASS: controller profile precedence");
    }
}
