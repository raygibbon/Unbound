package org.riftdeck.app;
import java.util.ArrayList;
import java.util.Arrays;

public final class ModSelectionTest {
    public static void main(String[] args) {
        ArrayList<String> ids = ModSelection.decode("");
        ModSelection.set(ids, "a/first mod.pk3", true);
        ModSelection.set(ids, "b/雪.wad", true);
        ModSelection.set(ids, "a/first mod.pk3", false);
        ModSelection.set(ids, "a/first mod.pk3", true);
        if (!ids.equals(Arrays.asList("b/雪.wad", "a/first mod.pk3"))) throw new AssertionError(ids);
        if (!ids.equals(ModSelection.decode(ModSelection.encode(ids)))) throw new AssertionError("order lost");
        ArrayList<String> ordered = new ArrayList<>(Arrays.asList("first", "second", "third"));
        ModSelection.move(ordered, 2, 0);
        if (!ordered.equals(Arrays.asList("third", "first", "second"))) throw new AssertionError("move up lost order");
        ModSelection.move(ordered, 0, 2);
        if (!ordered.equals(Arrays.asList("first", "second", "third"))) throw new AssertionError("move down lost order");
        try { ModSelection.move(ordered, 0, 3); throw new AssertionError("invalid move accepted"); } catch (IllegalArgumentException expected) { }
        String summary = ModSelection.launchSummary("doom2.wad", "My pack", ids);
        if (!summary.contains("Base game: doom2.wad") || !summary.contains("Profile: My pack") || !summary.contains("1. 雪.wad\n2. first mod.pk3")) throw new AssertionError(summary);
        if (!ModSelection.launchSummary("game", "Default", new ArrayList<>()).contains("Mods in load order: none")) throw new AssertionError("missing empty selection");
        if (!ModSelection.profileId("game", new ArrayList<>()).equals("game")) throw new AssertionError("base profile changed");
        String first = ModSelection.profileId("game", ids);
        ArrayList<String> reversed = new ArrayList<>(ids); java.util.Collections.reverse(reversed);
        if (first.equals(ModSelection.profileId("game", reversed))) throw new AssertionError("order shares profile");
        if (!first.equals(ModSelection.profileId("game", ModSelection.decode(ModSelection.encode(ids))))) throw new AssertionError("profile unstable");
        String a = "11111111-1111-1111-1111-111111111111", b = "22222222-2222-2222-2222-222222222222";
        if (ModSelection.packProfileId("game", ids, a).equals(ModSelection.packProfileId("game", ids, b))) throw new AssertionError("packs share saves");
        if (!ModSelection.packProfileId("game", ids, a).equals(ModSelection.packProfileId("game", reversed, a))) throw new AssertionError("editing pack changed saves");
        if (!ModSelection.packProfileId("game", ids, "").equals(first)) throw new AssertionError("default profile changed");
        try { ModSelection.packProfileId("game", ids, "../bad"); throw new AssertionError("unsafe pack id"); } catch (IllegalArgumentException expected) { }
        try { ModSelection.encode(Arrays.asList("bad\nentry")); throw new AssertionError("invalid id accepted"); }
        catch (IllegalArgumentException expected) { }
        System.out.println("PASS: mod selection ordering and persistence encoding");
    }
}
