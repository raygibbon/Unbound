#!/usr/bin/env python3
import importlib.util
import json
import os
import signal
import time
from pathlib import Path
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
script = root / 'tools/riftdeck/capture-android-performance.py'
marker = root / 'tools/riftdeck/mark-android-performance.py'
sys.dont_write_bytecode = True
spec = importlib.util.spec_from_file_location('capture', script)
capture = importlib.util.module_from_spec(spec)
spec.loader.exec_module(capture)
parsed = capture.parse_sys('cpu0=1200000\npid=42\npss_kb=1234\nnative_heap_alloc_kb=456\nthermal_status=2\n')
assert parsed['cpu_frequency_khz'] == {'cpu0': 1200000}
assert parsed['engine_pid'] == 42 and parsed['mem_pss_kb'] == 1234 and parsed['native_heap_alloc_kb'] == 456
assert capture.parse_sys('')['mem_pss_kb'] is None
log = '1.2 3 4 I UnboundPerf: session=abc frames ' + ','.join(map(str, [100,10,2,3,.1,.2,0,1.5,20] + [0]*19 + [1,1,2])) + ' ' + ','.join(map(str, [200,20,4,5,.2,.3,1,2.5,30] + [0]*19 + [2,1,2])) + '\n'

frames = capture.parse_frames(log, 'abc')
assert len(frames) == 2 and frames[1]['frame_ms'] == 20
assert not capture.parse_frames(log, 'other')
assert not capture.parse_frames(log.split('UnboundPerf: ', 1)[1], 'abc')
assert not capture.parse_frames('session=abc frames 100,nan,2,3,4,5,0', 'abc')
summary = capture.frame_summary(frames)
assert abs(summary['fps'] - 2000/30) < .001 and summary['fps_1_percent_low'] == 50
event_log = '100.500 3 4 I UnboundPerf: session=abc event menu_visible_observed 1000000000 -1\n'
events = capture.parse_native_events(event_log, 'abc')
assert events[0]['name'] == 'menu_visible_observed' and events[0]['pid'] == 3
capture.align_native(frames, events, {'device_epoch_seconds': 100.0, 'host_monotonic_midpoint_ns': 2000000000}, 1.0)
assert abs(events[0]['elapsed_seconds_estimate'] - 1.5) < .001
assert frames[0]['elapsed_seconds_estimate'] is not None
stop = {'kind': 'native_event', 'name': 'capture_stopped', 'pid': 3, 'level_tics': 2}
assert capture.capture_completeness(frames, [stop, {'kind': 'sample'}, {'kind': 'marker'}])['complete']
assert not capture.capture_completeness(frames[1:], [stop])['complete']
assert not capture.capture_completeness(frames + frames[:1], [stop])['complete']
assert not capture.capture_completeness(frames, [])['complete']
assert not capture.capture_completeness(frames, [stop, {'name': 'capture_started', 'pid': 4}])['complete']
startup = capture.parse_startup_resources('100.5 3 4 I UnboundPerf: session=abc startup 1 2 3 4 5 6 7 8 9\n', 'abc')
assert startup[0]['shader_ns'] == 2 and startup[0]['upload_bytes'] == 8
gl = capture.parse_gl_diagnostics('100.5 3 4 I UnboundPerf: session=abc gl_total finish 2 1000 200\n100.6 3 4 I UnboundPerf: session=abc gl_slow 123 finish gles_framebuffer.cpp:348 999 123\n100.7 3 4 I UnboundPerf: session=abc gl_slow_count 70\n', 'abc')
assert gl['totals'][0]['count'] == 2 and gl['slow_calls'][0]['site'] == 'gles_framebuffer.cpp:348'
assert gl['slow_call_counts'][0]['total_slow_calls'] == 70


life = capture.parse_lifecycle('100.000 3 4 I RiftDeck: session=s phase=STOPPING pid=3\n',
                               {'device_epoch_seconds': 100.0, 'host_monotonic_midpoint_ns': 2000000000}, 1.0)
assert life[0]['phase'] == 'STOPPING' and abs(life[0]['elapsed_seconds_estimate'] - 1.0) < .001
rows = [
    {'kind': 'sample', 'elapsed_seconds': 0, 'metrics': {'cpu_ticks': [10, 0, 10, 70, 10, 0, 0, 0], 'engine_pid': 3, 'threads': [{'tid': 3, 'name': 'game', 'cpu_ticks': 1}]}},
    {'kind': 'sample', 'elapsed_seconds': 1, 'metrics': {'cpu_ticks': [20, 0, 20, 140, 20, 0, 0, 0], 'engine_pid': 3, 'threads': [{'tid': 3, 'name': 'game', 'cpu_ticks': 51}]}}
]
capture.annotate_cpu(rows, 100)
assert rows[1]['metrics']['system_cpu_percent'] == 20 and rows[1]['metrics']['threads'][0]['cpu_percent_one_core'] == 50
with tempfile.TemporaryDirectory() as temp:
    path = Path(temp)
    render_dir = path / 'render'; render_dir.mkdir()
    menu_ns = events[0]['device_monotonic_ns']
    synthetic = []
    for seconds in list(range(31)) + list(range(270, 301)):
        sample = dict(frames[0]); sample['device_monotonic_ns'] = menu_ns + seconds * 1000000000
        sample['level_tics'] = -1; sample['sequence'] = len(synthetic) + 1
        synthetic.append(sample)
    events.append({'kind': 'native_event', 'name': 'capture_stopped', 'pid': 3, 'device_monotonic_ns': menu_ns + 301000000000, 'level_tics': len(synthetic)})
    metrics = capture.parse_sys('pid=3\n')
    full_records = events + [{'kind': 'sample', 'utc': 'start', 'elapsed_seconds': 0, 'metrics': metrics}, {'kind': 'marker', 'utc': 'start', 'elapsed_seconds': 0, 'label': 'test'}]
    capture.report(render_dir, full_records, 'serial', 'start', 'end', synthetic)
    rendered = json.loads((render_dir / 'capture.json').read_text())
    assert rendered['menu_comparison']['cold']['frames'] == 30
    assert rendered['menu_comparison']['warm']['frames'] == 30
    assert not capture.usable_menu_window(synthetic[:1], menu_ns, menu_ns + 30000000000)
    assert '<svg' in (render_dir / 'report.html').read_text()
    active = path / 'active'; active.mkdir(); (active / '.capture-active').touch()
    subprocess.run(['python3', str(marker), str(active), 'improved'], check=True, stdout=subprocess.DEVNULL)
    assert json.loads((active / 'markers.jsonl').read_text())['label'] == 'improved'
    (active / '.capture-active').unlink()
    assert subprocess.run(['python3', str(marker), str(active), 'late'], capture_output=True).returncode != 0
    adb = path / 'adb'
    adb.write_text('''#!/bin/sh
if [ "$1" = devices ]; then printf 'List of devices attached\\nserial1\\tdevice\\n'; exit; fi
case "$3" in
logcat) echo 'fixture'; sleep 5 ;;
shell) case "$4" in getprop|setprop) exit 0 ;; *) printf 'cpu0=1000\\npss_kb=222\\nthermal_status=1\\n' ;; esac ;;
esac
''')
    adb.chmod(0o755)
    out = path / 'capture'
    cmd = ['python3', str(script), '--adb', str(adb), '--output', str(out), '--duration', '1', '--interval', '1']
    result = subprocess.run(cmd, input='piped phase\n', text=True, capture_output=True, timeout=15)
    assert result.returncode == 2 and 'no native frame samples' in result.stderr
    data = json.loads((out / 'capture.json').read_text())
    assert data['serial'] == 'serial1' and data['records'][0]['metrics']['mem_pss_kb'] == 222
    assert any(r.get('label') == 'piped phase' for r in data['records'])
    assert not data['frames'] and 'INCOMPLETE' in (out / 'report.html').read_text()
    assert not (out / '.capture-active').exists()
    assert subprocess.run(cmd, capture_output=True).returncode != 0
    # Ctrl-C reaches the collector process group. The isolated logcat reader must
    # survive long enough to receive the engine's final flush and acknowledgement.
    signal_adb = path / 'signal-adb'
    state = path / 'property'; state.write_text('')
    signal_adb.write_text("""#!/usr/bin/env python3
import os, pathlib, sys, time
state=pathlib.Path(os.environ['UNBOUND_TEST_PROPERTY'])
a=sys.argv[1:]
if a[0]=='devices': print('List of devices attached\\nserial1\\tdevice'); sys.exit()
if a[2]=='logcat':
    session=''
    while True:
        value=state.read_text()
        if value and not session:
            session=value
            fields=[1000000000,10,2,3,.1,.2,-1,1.5,20]+[0]*19+[1,1,2]
            print('100.0 3 4 I UnboundPerf: session='+session+' event capture_started 1000000000 0',flush=True)
            print('100.0 3 4 I UnboundPerf: session='+session+' frames '+','.join(map(str,fields)),flush=True)
        elif session and not value:
            print('101.0 3 4 I UnboundPerf: session='+session+' event capture_stopped 1100000000 1',flush=True)
            break
        time.sleep(.05)
elif a[2]=='shell':
    if a[3]=='getprop': print(state.read_text())
    elif a[3]=='setprop': state.write_text('' if a[5]=="''" else a[5])
    elif a[3]=='date': print('100.0')
""")
    signal_adb.chmod(0o755)
    signal_out = path / 'signal-capture'
    env = dict(os.environ, UNBOUND_TEST_PROPERTY=str(state))
    process = subprocess.Popen(['python3', str(script), '--adb', str(signal_adb), '--output', str(signal_out), '--duration', '30'],
                               stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True,
                               start_new_session=True, env=env)
    limit = time.monotonic() + 8
    while time.monotonic() < limit and (not state.read_text() or not (signal_out / 'logcat.txt').exists() or ' frames ' not in (signal_out / 'logcat.txt').read_text()):
        time.sleep(.05)
    assert state.read_text(), 'fixture did not start telemetry'
    os.killpg(process.pid, signal.SIGINT)
    stdout, stderr = process.communicate(timeout=15)
    assert process.returncode == 0, (stdout, stderr)
    assert json.loads((signal_out / 'capture.json').read_text())['completeness']['complete']
print('PASS: native frame parsing, phase markers, missing-frame rejection and output preservation')
