# U13: Configurable appearance, artwork and theme architecture

Status: IN PROGRESS

The bundled Classic Inferno manifest describes asset roles, mappings, dimensions, colours, font and prospective frame slices. `ThemeConfig`, `UnboundTheme`, `AppearanceOptions` and `ArtworkOverrides` separate parts of presentation, theme lookup, preferences and private content overrides. The Appearance dialog provides interface scale, navigation icon size and labels, game artwork size, grid density, font size, header height, background and controller hint visibility, plus an all-settings reset. Long-press game and mod entries to import bounded PNG/JPEG/WebP artwork, rename display labels, restore artwork or inspect content. A game or mod override is keyed by content SHA-256. Existing game, mod, pack and touch configuration are stored separately.

Validation: host regression suite passed, including a check of the built-in manifest and artwork paths. Android APK packaging passed; the Appearance dialog was opened on the connected Android 16 tablet. No preference persistence, custom-image picker, invalid image, controller or rotation test was performed for this milestone.

Remaining: theme switching and safe ZIP import/export; portable package validation; user logo/background/navigation icons; individual reset and live preview; pack artwork and naming; complete manifest-driven rendering and true layered theme fallback; bounded override bitmap cache and EXIF handling; scalable frame rendering, font support, application/adaptive icon and Cart icon configuration; comprehensive tests and hardware validation. The current mapping by filename is only a preliminary visual hint. Do not mark U13 complete.

Continuation: the renderer now consumes frame margins and the bundled font asset. Icon-only crops, measured grid fitting and cache invalidation were added; display-name reset is available. The wider theme and appearance requirements remain incomplete.
