# Compatibility matrix

Observations below are user reports or earlier device observations, not complete milestone acceptance. Current debug APK `fa6f56b6f94200b6a30db9b10971779c073bdf0d368dfb14f6bcd85bcf96958e` was installed on the Redmi tablet; gameplay and compatibility testing on this APK remain NOT RUN. Use legally acquired files; never commit them.

| Content | Base / launch | Earlier reported observation | New gate |
|---|---|---|---|
| Doom / Ultimate Doom | doom.wad | Ultimate Doom E1M1 movement/turn/fire | NOT RUN |
| Doom II | doom2.wad | User reports Doom II with Brutal Doom launches and effects and music are audible on an earlier APK | NOT RUN |
| TNT | tnt.wad | Title/menu | NOT RUN |
| Plutonia | plutonia.wad | Title | NOT RUN |
| Freedoom Phase 1 | freedoom1.wad | Not validated | NOT RUN |
| Freedoom Phase 2 | freedoom2.wad | Earlier Freedoom graphics init failure; exact phase not established | NOT RUN |
| Doom rerelease base IWADs | Exact selected base | Not validated | NOT RUN |
| No Rest for the Living | Compatible Doom II + nerve.wad | Not validated | NOT RUN |
| Master Levels | Compatible Doom II + appropriate map files | Not validated | NOT RUN |
| Brutal Doom | Doom II + `brutal22test6.pk3` | User reports effects and music audible on an earlier APK; Horde Level 3 and its starting menu perform poorly on the previous debug-native build | User reports Horde runs well on optimized build; full gameplay, audio and performance gates NOT RUN. New overlay skin builds require separate device regression. |
| Project Brutality | Version-specific IWAD + mods | Not validated | NOT RUN |
| MyHouse.wad / PK3 | Version-specific Doom II | Not validated | NOT RUN |
| Ashes 2063 | Follow exact release requirements | Not validated | NOT RUN |
| Ordered multi-mod profile | Compatible base + ordered files | Not validated | NOT RUN |

For each run record date, milestone, commit, APK hash, engine version, device/OS, renderer, content version/hash and exact arguments (redact private paths), desktop comparison if relevant, import/identification/startup/gameplay/level completion/save/load/exit/relaunch results, touch/controller, audio and frame metrics as applicable, error phase/log excerpt, and PASS/FAIL/BLOCKED/NOT RUN. Title screens alone never qualify as gameplay PASS. Unavailable tests remain BLOCKED with reason; no universal compatibility claim.
