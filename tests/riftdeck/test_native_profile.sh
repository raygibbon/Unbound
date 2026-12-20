#!/bin/sh
set -eu
default=$(env -u RIFTDECK_NATIVE_PROFILE sh -c '. tools/riftdeck/native-profile.sh; printf "%s|%s" "$riftdeck_build_type" "$riftdeck_rel_flags"')
explicit=$(RIFTDECK_NATIVE_PROFILE=RelWithDebInfo sh -c '. tools/riftdeck/native-profile.sh; printf "%s|%s" "$riftdeck_build_type" "$riftdeck_rel_flags"')
[ "$default" = 'RelWithDebInfo|-O2 -g -DNDEBUG' ]
[ "$default" = "$explicit" ]
for pair in 'Debug:Debug' 'Release:Release' 'RelWithDebInfo:RelWithDebInfo' 'Profiling:RelWithDebInfo'; do
    profile=${pair%%:*}
    expected=${pair#*:}
    actual=$(RIFTDECK_NATIVE_PROFILE="$profile" sh -c '. tools/riftdeck/native-profile.sh; printf "%s" "$riftdeck_build_type"')
    [ "$actual" = "$expected" ]
done
flags=$(RIFTDECK_NATIVE_PROFILE=Profiling sh -c '. tools/riftdeck/native-profile.sh; printf "%s" "$riftdeck_rel_flags"')
case "$flags" in *-O2*'-fno-omit-frame-pointer'*) ;; *) exit 1 ;; esac
if RIFTDECK_NATIVE_PROFILE=invalid sh -c '. tools/riftdeck/native-profile.sh' >/dev/null 2>&1; then exit 1; fi
printf '%s\n' 'PASS: native build profiles and invalid profile rejection'
