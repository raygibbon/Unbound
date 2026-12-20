#ifndef RIFTDECK_LAUNCH_SPEC_H
#define RIFTDECK_LAUNCH_SPEC_H

#include <stddef.h>

/* Paths and strings are borrowed and must remain valid while argv is in use. */
typedef struct {
    const char *engine_version;
    const char *iwad;
    const char *const *mods;
    size_t mod_count;
    const char *config;
    const char *save_dir;
} RdLaunchSpec;

/* Returns 0 on success; error receives a static diagnostic on failure. */
int rd_launch_validate(const RdLaunchSpec *spec, const char **error);
/* Caller owns the returned pointer array, but not its strings. */
char **rd_launch_argv(const RdLaunchSpec *spec, const char *executable,
                      const char **error);

#endif
