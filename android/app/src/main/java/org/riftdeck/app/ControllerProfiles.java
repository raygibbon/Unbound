package org.riftdeck.app;

/** Resolution policy shared by launcher profile selection and host tests. */
final class ControllerProfiles {
    static final int GLOBAL = 0, GAME = 1, PACK = 2;
    static int resolve(boolean hasPack, boolean packActive, boolean gameActive) {
        if (hasPack && packActive) return PACK;
        return gameActive ? GAME : GLOBAL;
    }
    /** An empty assignment inherits existing precedence; unavailable assignments fail closed. */
    static int resolveAssignment(String assignment, int inherited, boolean gameActive, boolean packActive) {
        if (assignment == null || assignment.isEmpty()) return inherited;
        if (assignment.equals("global")) return GLOBAL;
        if (assignment.equals("game")) return gameActive ? GAME : -1;
        if (assignment.equals("pack")) return packActive ? PACK : -1;
        return -1;
    }
}
