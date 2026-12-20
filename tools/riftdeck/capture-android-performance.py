#!/usr/bin/env python3
"""Opt-in Android performance capture; press Enter to mark, Ctrl-C to stop.

Temporarily sets a debug system property; does not modify app data.
"""
import argparse
import csv
from datetime import datetime, timezone
import html
import json
import math
import uuid
import os
from pathlib import Path
import re
import select
import signal
import subprocess
import sys
import time

PACKAGE = 'org.riftdeck.app'
UNAVAILABLE = {
    'gpu_time': 'GPU execution timing is not exported by native telemetry; GPU frequency/utilisation may be unavailable without readable device-specific sysfs counters.',
    'zscript': 'VM timing reuses existing VM counters; reset intervals are unavailable and nested/native exclusions follow the engine statistic. Thinker timing is the most recent tick, not per-frame work.',
    'shader_texture_audio_allocation': 'GLES shader compile, program-link, texture upload and texture creation misses are counted; Vulkan, cache hits, resident GPU memory, audio decoding and allocation events are not yet exported.',
    'level_events': 'Level load and same-map reload events were observed in an isolated device test; a reload or time reset does not by itself prove the intended restart.',
    'cpu_utilisation': 'CPU and per-thread utilisation require readable procfs counters; missing thread data may be denied by Android.',
}

def parse_frames(log, session):
    frames = []
    needle = 'session=' + session + ' frames '
    for line in log.splitlines():
        if needle not in line:
            continue
        prefix = re.match(r'^\s*[0-9]+\.[0-9]+\s+(\d+)\s+', line)
        if not prefix: continue
        pid = int(prefix.group(1))
        for item in line.split(needle, 1)[1].split():
            try:
                fields = item.split(',')
                if len(fields) != 31: continue
                ns = int(fields[0]); values = [float(v) for v in fields[1:6]]; level = int(fields[6]); thinker_ms = float(fields[7]); thinker_count = int(fields[8]); shader_ms = float(fields[9]); upload_ms = float(fields[10]); shader_count, upload_count, upload_bytes = (int(v) for v in fields[11:14]); swap_ms = float(fields[14]); gc_bytes, gc_allocated, gc_state = (int(v) for v in fields[15:18]); sim_cpu, display_cpu = (float(v) for v in fields[18:20]); pipeline_ms = float(fields[20]); pipeline_count = int(fields[21]); vm_ms = float(fields[22]); vm_calls = int(fields[23]); render_cpu, render_wall = (float(v) for v in fields[24:26]); miss_ms = float(fields[26]); miss_count = int(fields[27])
                if ns <= 0 or any(not math.isfinite(v) or v < 0 for v in values) or values[0] <= 0 or not math.isfinite(thinker_ms) or thinker_ms < 0 or thinker_count < 0 or not math.isfinite(shader_ms) or shader_ms < 0 or not math.isfinite(upload_ms) or upload_ms < 0 or min(shader_count, upload_count, upload_bytes, gc_bytes, gc_allocated, gc_state) < 0 or not math.isfinite(swap_ms) or swap_ms < 0 or not math.isfinite(sim_cpu) or sim_cpu < 0 or not math.isfinite(display_cpu) or display_cpu < 0 or not math.isfinite(pipeline_ms) or pipeline_ms < 0 or pipeline_count < 0 or not math.isfinite(vm_ms) or vm_ms < -1 or vm_calls < -1 or not math.isfinite(render_cpu) or render_cpu < 0 or not math.isfinite(render_wall) or render_wall < 0 or not math.isfinite(miss_ms) or miss_ms < 0 or miss_count < 0: continue
                frames.append({'pid': pid, 'sequence': int(fields[28]), 'menu_state': int(fields[29]), 'backend': int(fields[30]), 'device_monotonic_ns': ns, 'frame_ms': values[0], 'simulation_wall_ms': values[1],
                               'display_wall_ms': values[2], 'gc_check_wall_ms': values[3],
                               'music_update_wall_ms': values[4], 'level_tics': level, 'thinker_ms': thinker_ms, 'thinker_count': thinker_count, 'gles_shader_ms': shader_ms, 'gles_upload_ms': upload_ms, 'gles_shader_count': shader_count, 'gles_upload_count': upload_count, 'gles_upload_bytes': upload_bytes, 'gles_swap_ms': swap_ms, 'gc_bytes': gc_bytes, 'gc_allocated_bytes': gc_allocated, 'gc_state': gc_state, 'simulation_cpu_ms': sim_cpu, 'display_cpu_ms': display_cpu, 'gles_pipeline_ms': pipeline_ms, 'gles_pipeline_count': pipeline_count, 'vm_ms': None if vm_ms < 0 else vm_ms, 'vm_calls': None if vm_calls < 0 else vm_calls, 'render_cpu_ms': render_cpu, 'render_wall_ms': render_wall, 'gles_texture_miss_ms': miss_ms, 'gles_texture_miss_count': miss_count})
            except (ValueError, OverflowError):
                continue
    return frames

def capture_completeness(frames, events):
    processes = {}
    pids = {f['pid'] for f in frames} | {e['pid'] for e in events if e.get('name') == 'capture_started'}
    for pid in sorted(pids):
        seq = [f['sequence'] for f in frames if f['pid'] == pid]
        stops = [e for e in events if e.get('pid') == pid and e.get('name') == 'capture_stopped']
        expected = stops[-1]['level_tics'] if stops else None
        missing = max(0, (expected if expected is not None else max(seq, default=0)) - len(set(seq)))
        processes[str(pid)] = {'received': len(seq), 'first': seq[0] if seq else None, 'last': seq[-1] if seq else None,
            'expected': expected, 'missing': missing, 'duplicates': len(seq) - len(set(seq)),
            'ordered': seq == sorted(seq), 'stop_acknowledged': bool(stops)}
    complete = bool(processes) and all(p['stop_acknowledged'] and p['missing'] == 0 and p['duplicates'] == 0 and p['ordered'] and p['first'] == 1 and p['last'] == p['expected'] for p in processes.values())
    return {'complete': complete, 'processes': processes}

def parse_native_events(log, session):
    events = []
    pattern = re.compile(r'^(?:\s*)([0-9]+\.[0-9]+)\s+(\d+)\s+\d+\s+\w\s+UnboundPerf\s*:\s*session=' + re.escape(session) + r' event ([a-z_]+) (\d+) (-?\d+)')
    for line in log.splitlines():
        match = pattern.search(line)
        if match:
            events.append({'kind': 'native_event', 'name': match.group(3), 'pid': int(match.group(2)),
                           'device_monotonic_ns': int(match.group(4)), 'device_log_epoch_seconds': float(match.group(1)),
                           'level_tics': int(match.group(5))})
    return events

def parse_gl_diagnostics(log, session):
    totals, slow, dropped = [], [], []
    prefix = re.compile(r'^\s*([0-9]+\.[0-9]+)\s+(\d+)\s+(\d+)\s+\w\s+UnboundPerf\s*:\s*session=' + re.escape(session) + r' (.*)$')
    for line in log.splitlines():
        match = prefix.match(line)
        if not match: continue
        parts = match.group(4).split()
        try:
            if len(parts) == 5 and parts[0] == 'gl_total':
                totals.append({'pid': int(match.group(2)), 'operation': parts[1], 'count': int(parts[2]), 'wall_ns': int(parts[3]), 'thread_cpu_ns': int(parts[4])})
            elif len(parts) == 6 and parts[0] == 'gl_slow':
                slow.append({'pid': int(match.group(2)), 'tid': int(match.group(3)), 'device_monotonic_ns': int(parts[1]), 'operation': parts[2], 'site': parts[3], 'wall_ns': int(parts[4]), 'thread_cpu_ns': int(parts[5])})
            elif len(parts) == 2 and parts[0] == 'gl_slow_count':
                dropped.append({'pid': int(match.group(2)), 'total_slow_calls': int(parts[1]), 'event_limit': 64})
        except ValueError: continue
    return {'totals': totals, 'slow_calls': slow, 'slow_call_counts': dropped}

def parse_startup_resources(log, session):
    pattern = re.compile(r'^\s*[0-9]+\.[0-9]+\s+(\d+)\s+\d+\s+\w\s+UnboundPerf\s*:\s*session=' + re.escape(session) + r' startup ((?:\d+ ?){9})$')
    rows = []
    for line in log.splitlines():
        match = pattern.match(line)
        if not match: continue
        v = [int(x) for x in match.group(2).split()]
        if len(v) != 9: continue
        rows.append(dict(zip(('device_monotonic_ns', 'shader_ns', 'shader_count', 'pipeline_ns', 'pipeline_count', 'upload_ns', 'upload_count', 'upload_bytes', 'texture_miss_count'), v), kind='startup_resources', pid=int(match.group(1))))
    return rows

def parse_lifecycle(log, correlation, capture_start):
    pattern = re.compile(r'^\s*([0-9]+\.[0-9]+)\s+(\d+)\s+\d+\s+\w\s+RiftDeck\s*:\s*session=([^ ]+) phase=(PREPARING|STARTING|INITIALIZING|STOPPING|EXITED|FAILED)')
    events = []
    for line in log.splitlines():
        match = pattern.search(line)
        if not match: continue
        epoch = float(match.group(1))
        elapsed = None
        if correlation.get('device_epoch_seconds') is not None:
            elapsed = correlation['host_monotonic_midpoint_ns'] / 1e9 + epoch - correlation['device_epoch_seconds'] - capture_start
        events.append({'kind': 'application_lifecycle', 'phase': match.group(4), 'pid': int(match.group(2)),
                       'app_session': match.group(3), 'device_log_epoch_seconds': epoch, 'elapsed_seconds_estimate': elapsed})
    return events

def clock_correlation(adb, serial):
    host_before = time.time_ns(); mono_before = time.monotonic_ns()
    result = command(adb, serial, 'shell', 'date', '+%s.%N')
    mono_after = time.monotonic_ns(); host_after = time.time_ns()
    try:
        device_seconds = float(result['stdout'].strip()) if result['exit_code'] == 0 else None
        if device_seconds is not None and not math.isfinite(device_seconds): device_seconds = None
    except ValueError:
        device_seconds = None
    return {'device_epoch_seconds': device_seconds, 'host_epoch_midpoint_ns': (host_before + host_after) // 2,
            'host_monotonic_midpoint_ns': (mono_before + mono_after) // 2,
            'round_trip_ns': mono_after - mono_before}

def frame_summary(frames):
    durations = sorted((f['frame_ms'] for f in frames), reverse=True)
    if not durations: return None
    def low(fraction):
        worst = durations[:max(1, math.ceil(len(durations) * fraction))]
        return 1000 * len(worst) / sum(worst)
    return {'frames': len(durations), 'fps': 1000 * len(durations) / sum(durations),
            'fps_1_percent_low': low(.01), 'fps_0_1_percent_low': low(.001)}


def window_summary(frames):
    base = frame_summary(frames)
    if base is None: return None
    for key in ('simulation_cpu_ms', 'display_cpu_ms', 'render_cpu_ms', 'render_wall_ms', 'simulation_wall_ms', 'display_wall_ms', 'vm_ms', 'gc_check_wall_ms', 'gles_swap_ms', 'gles_shader_ms', 'gles_pipeline_ms', 'gles_upload_ms', 'gles_texture_miss_ms'):
        values = [f[key] for f in frames if f.get(key) is not None]
        base['mean_' + key] = sum(values) / len(values) if values else None
    for key in ('gles_shader_count', 'gles_pipeline_count', 'gles_upload_count', 'gles_upload_bytes', 'gles_texture_miss_count'):
        base['total_' + key] = sum(f[key] for f in frames)
    if frames:
        base['gc_allocated_bytes_last'] = frames[-1]['gc_allocated_bytes']
        base['gc_bytes_last'] = frames[-1]['gc_bytes']
    return base

def usable_menu_window(frames, start, end):
    if len(frames) < 30: return False
    times = [f['device_monotonic_ns'] for f in frames]
    return (times[0] - start <= 3_000_000_000 and end - times[-1] <= 3_000_000_000
            and all(b - a <= 5_000_000_000 for a, b in zip(times, times[1:])))

def system_window(records, start, end):
    samples = [r['metrics'] for r in records if r.get('kind') == 'sample' and start <= r['elapsed_seconds'] < end]
    def mean(key):
        values = [s[key] for s in samples if s.get(key) is not None]
        return sum(values) / len(values) if values else None
    threads = {}
    for sample in samples:
        for thread in sample['threads']:
            if thread.get('cpu_percent_one_core') is not None:
                threads.setdefault('%s (tid %s)' % (thread['name'], thread['tid']), []).append(thread['cpu_percent_one_core'])
    frequencies = {}
    for sample in samples:
        for core, frequency in sample['cpu_frequency_khz'].items():
            frequencies.setdefault(core, []).append(frequency)
    return {'samples': len(samples), 'mean_pss_kb': mean('mem_pss_kb'),
            'mean_native_heap_alloc_kb': mean('native_heap_alloc_kb'),
            'mean_system_cpu_percent': mean('system_cpu_percent'),
            'mean_thread_cpu_percent_one_core': {k: sum(v) / len(v) for k, v in threads.items()},
            'mean_cpu_frequency_khz': {k: sum(v) / len(v) for k, v in frequencies.items()}}

def command(adb, serial, *args, timeout=15):
    try:
        p = subprocess.run([adb, '-s', serial, *args], text=True, capture_output=True, timeout=timeout)
        return {'exit_code': p.returncode, 'stdout': p.stdout, 'stderr': p.stderr}
    except (OSError, subprocess.TimeoutExpired) as e:
        return {'exit_code': None, 'stdout': '', 'stderr': str(e)}

def devices(adb):
    p = subprocess.run([adb, 'devices'], capture_output=True, text=True, timeout=15, check=True)
    return [line.split()[0] for line in p.stdout.splitlines()[1:] if len(line.split()) == 2 and line.split()[1] == 'device']

def now():
    return datetime.now(timezone.utc).isoformat(timespec='milliseconds')

def parse_sys(text):
    result = {'cpu_frequency_khz': {}, 'gpu': {}, 'mem_pss_kb': None, 'thermal_status': None, 'engine_pid': None, 'cpu_ticks': None, 'threads': [], 'native_heap_alloc_kb': None, 'native_heap_size_kb': None, 'native_heap_free_kb': None, 'graphics_kb': None}
    for line in text.splitlines():
        key, sep, value = line.partition('=')
        if not sep: continue
        if key.startswith('cpu') and value.isdigit(): result['cpu_frequency_khz'][key] = int(value)
        elif key.startswith('gpu') and value: result['gpu'][key] = value
        elif key == 'cpu_total':
            try: result['cpu_ticks'] = [int(v) for v in value.split()]
            except ValueError: pass
        elif key == 'thread':
            match = re.match(r'^(\d+) \((.*)\) (.*)$', value)
            if match:
                fields = match.group(3).split()
                try:
                    result['threads'].append({'tid': int(match.group(1)), 'name': match.group(2),
                                              'cpu_ticks': int(fields[11]) + int(fields[12]), 'start_ticks': int(fields[19])})
                except (ValueError, IndexError): pass
        elif key == 'pid' and value.isdigit(): result['engine_pid'] = int(value)
        elif key == 'pss_kb' and value.isdigit(): result['mem_pss_kb'] = int(value)
        elif key in ('native_heap_alloc_kb', 'native_heap_size_kb', 'native_heap_free_kb', 'graphics_kb') and value.isdigit(): result[key] = int(value)
        elif key == 'thermal_status' and value: result['thermal_status'] = value
    return result

SHELL = r'''awk '/^cpu / {sub(/^cpu  */, ""); print "cpu_total=" $0; exit}' /proc/stat
for f in /sys/devices/system/cpu/cpu[0-9]*/cpufreq/scaling_cur_freq; do
 [ -r "$f" ] || continue; n=${f#*/cpu/cpu}; n=${n%%/*}; printf 'cpu%s=' "$n"; cat "$f" 2>/dev/null
done
for f in /sys/class/kgsl/kgsl-3d0/gpuclk /sys/class/kgsl/kgsl-3d0/gpubusy /sys/class/devfreq/*gpu*/cur_freq; do
 [ -r "$f" ] || continue; printf 'gpu_%s=' "$(basename "$f")"; cat "$f" 2>/dev/null
done
p=$(pidof org.riftdeck.app:engine 2>/dev/null | awk '{print $1}')
if [ -n "$p" ]; then printf 'pid=%s\n' "$p"; awk '{print "thread=" $0}' /proc/"$p"/task/[0-9]*/stat 2>/dev/null; dumpsys meminfo "$p" 2>/dev/null | awk '/^[[:space:]]*Native Heap[[:space:]]/ && NF >= 7 { print "native_heap_size_kb=" $(NF-2); print "native_heap_alloc_kb=" $(NF-1); print "native_heap_free_kb=" $NF } /^[[:space:]]*Graphics:/ { print "graphics_kb=" $2 } /TOTAL PSS:/ {print "pss_kb=" $3} /^ *TOTAL / {print "pss_kb=" $2}'; fi
dumpsys thermalservice 2>/dev/null | sed -n 's/^[[:space:]]*Thermal Status:[[:space:]]*\([0-9][0-9]*\).*/thermal_status=\1/p' | head -1
'''

def align_native(frames, events, correlation, capture_start):
    # logcat timestamps have millisecond precision; the date round trip and
    # event logging latency make this an estimate, not a synchronisation proof.
    device_epoch = correlation.get('device_epoch_seconds')
    if device_epoch is None: return
    anchors = {}
    for event in events:
        event_host_ns = correlation['host_monotonic_midpoint_ns'] + int((event['device_log_epoch_seconds'] - device_epoch) * 1e9)
        event['elapsed_seconds_estimate'] = (event_host_ns / 1e9) - capture_start
        anchors.setdefault(event['pid'], (event['device_monotonic_ns'], event_host_ns))
    for frame in frames:
        anchor = anchors.get(frame['pid'])
        if anchor:
            frame['elapsed_seconds_estimate'] = (anchor[1] + frame['device_monotonic_ns'] - anchor[0]) / 1e9 - capture_start
        else:
            frame['elapsed_seconds_estimate'] = None

def annotate_cpu(records, ticks_per_second):
    previous = None
    for row in records:
        if row['kind'] != 'sample': continue
        metrics = row['metrics']; metrics['system_cpu_percent'] = None
        if previous:
            old = previous['metrics']; elapsed = row['elapsed_seconds'] - previous['elapsed_seconds']
            if metrics['cpu_ticks'] and old['cpu_ticks'] and len(metrics['cpu_ticks']) >= 5 and len(old['cpu_ticks']) >= 5:
                delta = [a-b for a,b in zip(metrics['cpu_ticks'][:8], old['cpu_ticks'][:8])]
                total = sum(delta)
                if total > 0 and min(delta) >= 0:
                    metrics['system_cpu_percent'] = 100 * (total - delta[3] - delta[4]) / total
            if ticks_per_second and elapsed > 0 and metrics['engine_pid'] == old['engine_pid']:
                old_threads = {t['tid']: t for t in old['threads']}
                for thread in metrics['threads']:
                    prior = old_threads.get(thread['tid'])
                    if prior and prior['name'] == thread['name'] and prior.get('start_ticks') == thread.get('start_ticks') and thread['cpu_ticks'] >= prior['cpu_ticks']:
                        thread['cpu_percent_one_core'] = 100 * (thread['cpu_ticks'] - prior['cpu_ticks']) / (ticks_per_second * elapsed)
        previous = row

def report(directory, records, serial, started, ended, frames):
    completeness = capture_completeness(frames, records)
    menu_events = [r for r in records if r.get('kind') == 'native_event' and r.get('name') == 'menu_visible_observed']
    menu_comparison = None
    if menu_events:
        menu = menu_events[0]
        candidates = [f for f in frames if f['pid'] == menu['pid'] and f['device_monotonic_ns'] >= menu['device_monotonic_ns'] and f['level_tics'] < 0 and f['menu_state'] != 0]
        if candidates and candidates[-1]['device_monotonic_ns'] - menu['device_monotonic_ns'] >= 300_000_000_000 and all(f['menu_state'] != 0 and f['level_tics'] < 0 for f in frames if f['pid'] == menu['pid'] and menu['device_monotonic_ns'] <= f['device_monotonic_ns'] <= menu['device_monotonic_ns'] + 300_000_000_000) and completeness['complete']:
            start = menu['device_monotonic_ns']; window = 30_000_000_000
            cold = [f for f in candidates if f['device_monotonic_ns'] < start + window]
            warm = [f for f in candidates if start + 9 * window <= f['device_monotonic_ns'] < start + 10 * window]
            if usable_menu_window(cold, start, start + window) and usable_menu_window(warm, start + 9 * window, start + 10 * window):
                menu_comparison = {'note': 'First 30 seconds and 4:30–5:00 after menu observation outside a level. Engine menu state is checked on every recorded frame; input and workload still require review.',
                               'cold': window_summary(cold), 'warm': window_summary(warm)}
            elapsed = menu.get('elapsed_seconds_estimate')
            if menu_comparison and elapsed is not None:
                menu_comparison['cold_system'] = system_window(records, elapsed, elapsed + 30)
                menu_comparison['warm_system'] = system_window(records, elapsed + 270, elapsed + 300)
    payload = {'gl_diagnostics': next((r['data'] for r in records if r.get('kind') == 'gl_diagnostics'), None), 'startup_resources': [r for r in records if r.get('kind') == 'startup_resources'], 'schema': 3, 'completeness': completeness, 'menu_comparison': menu_comparison, 'serial': serial, 'started_utc': started, 'ended_utc': ended,
               'unavailable': UNAVAILABLE, 'records': records, 'frames': frames, 'frame_summary': frame_summary(frames),
               'notes': ['Backend codes: 0 OpenGL, 1 Vulkan, 2 OpenGL ES, -1 unknown. Menu state: 0 closed, 1 open, 2 awaiting key, 3 open without pause.',
                         'A final in-progress frame is intentionally excluded because its duration is not yet known at capture stop.',
                         'All sample and marker timestamps use host UTC and monotonic clocks.',
                         'Native-to-host elapsed alignment is estimated from the clock round trip and logcat event epoch, and is affected by logging latency or clock changes.',
                         'Raw gfxinfo is Android UI data and may not describe the SDL native surface.',
                         'Null/empty metrics mean unavailable, not zero.']}
    (directory / 'capture.json').write_text(json.dumps(payload, indent=2) + '\n')
    with (directory / 'samples.csv').open('w', newline='') as f:
        w = csv.DictWriter(f, fieldnames=['utc', 'elapsed_seconds', 'engine_pid', 'mem_pss_kb', 'thermal_status', 'system_cpu_percent', 'cpu_frequency_khz', 'threads', 'native_heap_size_kb', 'native_heap_alloc_kb', 'native_heap_free_kb', 'graphics_kb', 'gpu'])
        w.writeheader()
        for row in records:
            if row['kind'] == 'sample':
                data = row['metrics']
                w.writerow({'utc': row['utc'], 'elapsed_seconds': row['elapsed_seconds'],
                            'engine_pid': data['engine_pid'], 'mem_pss_kb': data['mem_pss_kb'], 'thermal_status': data['thermal_status'],
                            'system_cpu_percent': data.get('system_cpu_percent'), 'threads': json.dumps(data['threads']),
                            'native_heap_size_kb': data['native_heap_size_kb'], 'native_heap_alloc_kb': data['native_heap_alloc_kb'],
                            'native_heap_free_kb': data['native_heap_free_kb'], 'graphics_kb': data['graphics_kb'],
                            'cpu_frequency_khz': json.dumps(data['cpu_frequency_khz']), 'gpu': json.dumps(data['gpu'])})
    with (directory / 'frames.csv').open('w', newline='') as f:
        w = csv.DictWriter(f, fieldnames=['pid', 'sequence', 'menu_state', 'backend', 'device_monotonic_ns', 'elapsed_seconds_estimate', 'frame_ms', 'simulation_wall_ms', 'display_wall_ms', 'gc_check_wall_ms', 'music_update_wall_ms', 'level_tics', 'thinker_ms', 'thinker_count', 'gles_shader_ms', 'gles_upload_ms', 'gles_shader_count', 'gles_upload_count', 'gles_upload_bytes', 'gles_swap_ms', 'gc_bytes', 'gc_allocated_bytes', 'gc_state', 'simulation_cpu_ms', 'display_cpu_ms', 'gles_pipeline_ms', 'gles_pipeline_count', 'vm_ms', 'vm_calls', 'render_cpu_ms', 'render_wall_ms', 'gles_texture_miss_ms', 'gles_texture_miss_count'])
        w.writeheader(); w.writerows(frames)
    markers = ''.join('<li>%s — %s</li>' % (html.escape(str(r['elapsed_seconds'])), html.escape(r['label'])) for r in records if r['kind'] == 'marker')
    limitations = ''.join('<li><b>%s:</b> %s</li>' % (html.escape(k), html.escape(v)) for k, v in UNAVAILABLE.items())
    rows = ''.join('<tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>' % (r['elapsed_seconds'], html.escape(str(r['metrics']['mem_pss_kb'])), html.escape(str(r['metrics']['native_heap_alloc_kb'])), html.escape(str(r['metrics']['thermal_status'])), html.escape(json.dumps(r['metrics']['cpu_frequency_khz']))) for r in records if r['kind'] == 'sample')
    page = '<!doctype html><meta charset="utf-8"><title>Unbound capture</title><h1>Unbound Android capture</h1><p>Device %s; UTC %s to %s.</p><p>This report does not establish engine FPS or gameplay performance. See raw logcat and gfxinfo for context.</p><h2>Markers (seconds)</h2><ul>%s</ul><h2>Samples</h2><table><tr><th>Elapsed s</th><th>PSS KiB</th><th>Native heap allocated KiB</th><th>Thermal status</th><th>CPU frequency kHz</th></tr>%s</table><h2>Unavailable</h2><ul>%s</ul>' % (html.escape(serial), html.escape(started), html.escape(ended), markers, rows, limitations)
    page = page.replace('<h2>Markers (seconds)</h2>', '<h2>Startup resource preparation (nanoseconds)</h2><pre>' + html.escape(json.dumps(payload['startup_resources'], indent=2)) + '</pre><h2>Capture completeness</h2><pre>' + html.escape(json.dumps(completeness, indent=2)) + '</pre><h2>Markers (seconds)</h2>')
    if payload['gl_diagnostics'] is not None:
        page = page.replace('<h2>Markers (seconds)</h2>', '<h2>GLES call totals and slow events</h2><pre>' + html.escape(json.dumps(payload['gl_diagnostics'], indent=2)) + '</pre><h2>Markers (seconds)</h2>')
    if frames and not completeness['complete']:
        page = page.replace('<h1>Unbound Android capture</h1>', '<h1>INCOMPLETE: native frame loss or missing stop acknowledgement</h1>')
    if frames:
        summary = frame_summary(frames)
        max_ms = max(f['frame_ms'] for f in frames)
        first = frames[0]['device_monotonic_ns']; span = max(1, frames[-1]['device_monotonic_ns'] - first)
        points = ' '.join('%.2f,%.2f' % (800*(f['device_monotonic_ns']-first)/span, 180-170*f['frame_ms']/max_ms) for f in frames)
        graph = '<h2>Native frame times</h2><p>Backend codes observed: %s. Menu states observed: %s.</p><p>%d frames; mean FPS %.2f; 1%% low %.2f; 0.1%% low %.2f. Lows use the mean of the slowest frames in each tail.</p><svg viewBox="0 0 800 200" role="img" aria-label="Native frame time graph"><polyline fill="none" stroke="blue" points="%s"/></svg><p>Vertical scale: 0–%.2f ms. Horizontal scale: device monotonic time.</p>' % (html.escape(str(sorted({f['backend'] for f in frames}))), html.escape(str(sorted({f['menu_state'] for f in frames}))), summary['frames'], summary['fps'], summary['fps_1_percent_low'], summary['fps_0_1_percent_low'], points, max_ms)
        if menu_comparison:
            graph += '<h2>Cold and warm menu windows</h2><pre>' + html.escape(json.dumps(menu_comparison, indent=2)) + '</pre>'
        elif menu_events:
            graph += '<p>Menu comparison unavailable: at least five minutes of frames after menu observation are required, and the workload must remain on the menu.</p>'
        subsystems = ''.join('<li>%s: %.3f ms</li>' % (label, sum(f[key] for f in frames) / len(frames)) for key, label in [('simulation_cpu_ms', 'Simulation main-thread CPU time'), ('display_cpu_ms', 'Display main-thread CPU time (includes event handling and GC)'), ('render_cpu_ms', 'D_Display main-thread CPU time (includes overlays)'), ('render_wall_ms', 'D_Display wall time (includes swap waits)'), ('simulation_wall_ms', 'Simulation loop wall time (includes waits)'), ('display_wall_ms', 'Display wall time (includes event processing and GPU waits)'), ('gc_check_wall_ms', 'GC check wall time (included in display)'), ('music_update_wall_ms', 'Music update wall time'), ('thinker_ms', 'Most recent thinker tick (repeated across frames)'), ('gles_shader_ms', 'GLES shader compile wall time'), ('gles_pipeline_ms', 'GLES program link wall time'), ('gles_upload_ms', 'GLES texture upload call wall time'), ('gles_texture_miss_ms', 'GLES texture cache miss creation wall time'), ('gles_swap_ms', 'GLES swap call wall time')])
        native_events = ''.join('<li>%s at device monotonic %s ns (estimated capture elapsed %s s), PID %s</li>' % (html.escape(r['name']), r['device_monotonic_ns'], html.escape(str(r.get('elapsed_seconds_estimate'))), r['pid']) for r in records if r['kind'] == 'native_event')
        native_events += ''.join('<li>Observed process transition at %s s: %s → %s</li>' % (r['elapsed_seconds'], html.escape(str(r['previous_pid'])), html.escape(str(r['engine_pid']))) for r in records if r['kind'] == 'process_transition')
        native_events += ''.join('<li>Application %s at estimated %s s, PID %s</li>' % (html.escape(r['phase']), html.escape(str(r.get('elapsed_seconds_estimate'))), r['pid']) for r in records if r['kind'] == 'application_lifecycle')
        page = page.replace('<h2>Markers (seconds)</h2>', graph + '<h2>Mean recorded timings</h2><ul>' + subsystems + '</ul><h2>Native lifecycle observations</h2><ul>' + native_events + '</ul><h2>Markers (seconds)</h2>')
        page = page.replace('This report does not establish engine FPS or gameplay performance.', 'Native frames are measured at the game loop. Wall and main-thread CPU fields are separate; neither is GPU execution time.')
    else:
        page = page.replace('<h1>Unbound Android capture</h1>', '<h1>INCOMPLETE: no native frame samples</h1>')
    (directory / 'report.html').write_text(page, encoding='utf-8')

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--output', required=True, type=Path, help='New output directory')
    p.add_argument('--adb', default=os.environ.get('ADB', str(Path.home() / 'Android/Sdk/platform-tools/adb')))
    p.add_argument('--serial', help='Device serial; required when multiple devices are connected')
    p.add_argument('--duration', type=int, default=360, help='Total capture seconds, including startup (default: 360)')
    p.add_argument('--interval', type=int, default=5)
    a = p.parse_args()
    if not 1 <= a.duration <= 1800 or not 1 <= a.interval <= 60: p.error('duration must be 1–1800 and interval 1–60 seconds')
    try: available = devices(a.adb)
    except (OSError, subprocess.SubprocessError) as e: p.error('adb device discovery failed: ' + str(e))
    serial = a.serial or (available[0] if len(available) == 1 else None)
    if not serial or serial not in available: p.error('Select one connected, authorised device with --serial; found: ' + ', '.join(available))
    try: a.output.mkdir(parents=True, exist_ok=False)
    except OSError as e: p.error(str(e))
    previous_property = command(a.adb, serial, 'shell', 'getprop', 'debug.unbound.perf')
    if previous_property['exit_code'] != 0:
        p.error('cannot read telemetry property')
    previous = previous_property['stdout'].strip()
    if previous:
        p.error('telemetry property already in use; refusing to replace it')
    session = uuid.uuid4().hex[:16]
    try:
        start = time.monotonic(); started = now(); records = []
        correlation_start = clock_correlation(a.adb, serial)
        (a.output / '.capture-active').touch()
        stop = False
        def interrupt(signum, frame):
            nonlocal stop
            stop = True
        old = signal.signal(signal.SIGINT, interrupt)
        old_term = signal.signal(signal.SIGTERM, interrupt)
        print('Capturing to %s. Type a phase label and press Enter; Ctrl-C stops and writes the report.' % a.output, flush=True)
        with (a.output / 'logcat.txt').open('w') as log:
            try: logcat = subprocess.Popen([a.adb, '-s', serial, 'logcat', '-v', 'epoch', '-T', '1', 'UnboundPerf:I', 'RiftDeck:V', 'RiftTouch:V', 'SDL:V', 'AndroidRuntime:E', '*:S'], stdout=log, stderr=subprocess.STDOUT, start_new_session=True)
            except OSError as e: log.write('logcat unavailable: %s\n' % e); logcat = None
            try:
                if not logcat:
                    raise RuntimeError('cannot start logcat')
                time.sleep(.5)  # Attach before enabling an already-running engine.
                enabled = command(a.adb, serial, 'shell', 'setprop', 'debug.unbound.perf', session)
                if enabled['exit_code'] != 0:
                    raise RuntimeError('cannot enable native telemetry: ' + enabled['stderr'])
                deadline = start
                stdin_open = True
                while not stop and time.monotonic() - start < a.duration:
                    if time.monotonic() >= deadline:
                        utc = now(); elapsed = round(time.monotonic() - start, 3)
                        raw = command(a.adb, serial, 'shell', SHELL)
                        metrics = parse_sys(raw['stdout'])
                        prior = next((r for r in reversed(records) if r['kind'] == 'sample'), None)
                        if prior and metrics['engine_pid'] != prior['metrics']['engine_pid']:
                            records.append({'kind': 'process_transition', 'utc': utc, 'elapsed_seconds': elapsed,
                                            'previous_pid': prior['metrics']['engine_pid'], 'engine_pid': metrics['engine_pid']})
                        records.append({'kind': 'sample', 'utc': utc, 'elapsed_seconds': elapsed, 'metrics': metrics, 'raw': raw})
                        deadline = time.monotonic() + a.interval
                    if stdin_open and select.select([sys.stdin], [], [], 0.2)[0]:
                        line = sys.stdin.readline()
                        if not line:
                            stdin_open = False
                        else:
                            label = line.strip() or 'marker'
                            records.append({'kind': 'marker', 'utc': now(), 'elapsed_seconds': round(time.monotonic()-start, 3), 'label': label})
                            print('Marked: ' + label, flush=True)
                    else: time.sleep(0.2)
            finally:
                current = command(a.adb, serial, 'shell', 'getprop', 'debug.unbound.perf')
                if current['stdout'].strip() == session:
                    command(a.adb, serial, 'shell', 'setprop', 'debug.unbound.perf', "''")
                # Keep logcat alive for the engine's flush and stop acknowledgement.
                deadline_ack = time.monotonic() + 5
                while logcat and time.monotonic() < deadline_ack:
                    log.flush()
                    text = (a.output / 'logcat.txt').read_text(errors='replace')
                    if 'session=' + session + ' event capture_stopped ' in text: break
                    time.sleep(.2)
                if logcat:
                    logcat.terminate()
                    try: logcat.wait(timeout=5)
                    except subprocess.TimeoutExpired: logcat.kill(); logcat.wait()
                signal.signal(signal.SIGINT, old)
                signal.signal(signal.SIGTERM, old_term)
                current = command(a.adb, serial, 'shell', 'getprop', 'debug.unbound.perf')
                if current['stdout'].strip() == session:
                    command(a.adb, serial, 'shell', 'setprop', 'debug.unbound.perf', "''")
        (a.output / '.capture-active').unlink(missing_ok=True)
        markers = a.output / 'markers.jsonl'
        if markers.exists():
            for line in markers.read_text().splitlines():
                marker = json.loads(line)
                marker['elapsed_seconds'] = round(marker['host_monotonic_ns'] / 1e9 - start, 3)
                records.append(marker)
        gfx = command(a.adb, serial, 'shell', 'dumpsys', 'gfxinfo', PACKAGE, 'framestats')
        (a.output / 'gfxinfo.json').write_text(json.dumps(gfx, indent=2) + '\n')
        tick_result = command(a.adb, serial, 'shell', 'getconf', 'CLK_TCK')
        try: tick_rate = int(tick_result['stdout'].strip())
        except ValueError: tick_rate = None
        annotate_cpu(records, tick_rate)
        log_text = (a.output / 'logcat.txt').read_text(errors='replace')
        frames = parse_frames(log_text, session)
        native_events = parse_native_events(log_text, session)
        align_native(frames, native_events, correlation_start, start)
        records.extend(native_events)
        records.extend(parse_startup_resources(log_text, session))
        records.append({'kind': 'gl_diagnostics', 'data': parse_gl_diagnostics(log_text, session)})
        records.extend(parse_lifecycle(log_text, correlation_start, start))
        records.append({'kind': 'clock_correlation', 'start': correlation_start, 'end': clock_correlation(a.adb, serial)})
        report(a.output, records, serial, started, now(), frames)
        print('Saved capture.json, samples.csv, frames.csv, report.html, logcat.txt and gfxinfo.json in ' + str(a.output))
        if not frames:
            print('INCOMPLETE: no native frame samples received for this session', file=sys.stderr)
            return 2
        if not capture_completeness(frames, native_events)['complete']:
            print('INCOMPLETE: missing, duplicated, unordered, or unacknowledged native frame samples', file=sys.stderr)
            return 2
        return 0
    finally:
        try:
            (a.output / '.capture-active').unlink(missing_ok=True)
        except OSError as exc:
            print('Cannot remove active marker: ' + str(exc), file=sys.stderr)
        current = command(a.adb, serial, 'shell', 'getprop', 'debug.unbound.perf')
        if current['exit_code'] != 0:
            print('ERROR: cannot verify that the temporary telemetry property was cleared.', file=sys.stderr)
            raise SystemExit(3)
        if current['stdout'].strip() == session:
            cleared = command(a.adb, serial, 'shell', 'setprop', 'debug.unbound.perf', "''")
            check = command(a.adb, serial, 'shell', 'getprop', 'debug.unbound.perf')
            if cleared['exit_code'] != 0 or check['exit_code'] != 0 or check['stdout'].strip() == session:
                print('ERROR: could not clear the temporary telemetry property.', file=sys.stderr)
                raise SystemExit(3)

if __name__ == '__main__': sys.exit(main())
