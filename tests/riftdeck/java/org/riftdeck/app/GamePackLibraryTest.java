package org.riftdeck.app;

import java.util.HashMap;
import java.util.Map;

public final class GamePackLibraryTest {
    public static void main(String[] args) {
        String a = "11111111-1111-1111-1111-111111111111", b = "22222222-2222-2222-2222-222222222222";
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("pack.ids.base", a + "\n" + b + "\n" + a + "\n../bad");
        prefs.put("pack.name.base." + a, "Horde");
        prefs.put("mods.base." + a, "first/a.pk3\nsecond/b.pk3");
        java.util.ArrayList<GamePackLibrary.Pack> packs = GamePackLibrary.forBase("base", prefs);
        if (packs.size() != 2 || !packs.get(0).id.equals(a) || !packs.get(0).name.equals("Horde") ||
            !packs.get(0).mods.equals(java.util.Arrays.asList("first/a.pk3", "second/b.pk3")))
            throw new AssertionError("pack identity, deduplication or load order changed");
        if (!GamePackLibrary.shown(0, true) || GamePackLibrary.shown(1, true) || GamePackLibrary.shown(2, false) ||
            !GamePackLibrary.shown(3, true) || !GamePackLibrary.shown(3, false) ||
            !GamePackLibrary.shown(4, true) || !GamePackLibrary.shown(4, false))
            throw new AssertionError("library filtering");
        if (GamePackLibrary.packSaveNamespace("base", packs.get(0).mods, a).equals(
            GamePackLibrary.packSaveNamespace("base", packs.get(0).mods, b)))
            throw new AssertionError("different pack IDs share saves");
        if (!GamePackLibrary.forBase("missing", prefs).isEmpty()) throw new AssertionError("unexpected pack");
        prefs.put("pack.version.base." + b, 99);
        if (GamePackLibrary.forBase("base", prefs).get(1).supported || GamePackLibrary.supportedVersion("bad"))
            throw new AssertionError("unsupported or corrupt pack version accepted");
        if (!GamePackLibrary.validSelection(a, a + "\n" + b) || !GamePackLibrary.validSelection("", null) ||
            GamePackLibrary.validSelection(a, b) || GamePackLibrary.validSelection(4, a) ||
            GamePackLibrary.validSelection(a, 4) || GamePackLibrary.validMods(4))
            throw new AssertionError("corrupt selection could launch incomplete configuration");
        if (!GamePackLibrary.missingMods(packs.get(0), java.util.Collections.singleton("second/b.pk3"))
            .equals(java.util.Collections.singletonList("first/a.pk3"))) throw new AssertionError("missing mod detection");
        String generated = GamePackLibrary.newPackId();
        if (!GamePackLibrary.validId(generated)) throw new AssertionError("generated pack id invalid");
        if (GamePackLibrary.validId("pack-" + generated)) throw new AssertionError("prefixed pack id must be rejected");
        if (generated.equals(GamePackLibrary.newPackId())) throw new AssertionError("pack ids not unique");
        String base = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        prefs.put("pack.ids." + base, a);
        prefs.put("pack.ids.../bad", a);
        if (!GamePackLibrary.baseIds(prefs).equals(java.util.Collections.singletonList(base)))
            throw new AssertionError("missing base enumeration accepted invalid identity");
        prefs.put("mods." + base + "." + a, "first/a.pk3\nsecond/b.pk3");
        System.out.println("PASS: existing pack records, order, filtering and save isolation");
    }
}
