"""One throwaway offline GameTest project per measurement. No client or player saves."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import os
import argparse

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument('phase', choices=['disk','latency','growth','render','compare','memory'])
phase = parser.parse_args().phase
(root/'.local').mkdir(exist_ok=True)
folder = Path(tempfile.mkdtemp(dir=root/'.local', prefix='perf-'+phase+'-'))
print(folder, flush=True)
for name in ('common','neoforge','src','gradle','scripts/compat'):
    shutil.copytree(root/name,folder/name)
for name in ('gradlew','gradlew.bat','settings.gradle','build.gradle','gradle.properties','CREDITS.md'):
    shutil.copyfile(root/name,folder/name)
fixture = 'RenderProbe.java' if phase in ('render','compare') else 'PerfTests.java'
shutil.copyfile(root/'scripts/fixtures'/fixture,folder/'neoforge/src/main/java/dev/bapp'/fixture)
if phase == 'latency':
    # Only the disposable copy is instrumented; refuse a changed journal layout.
    journal = folder/'neoforge/src/main/java/dev/bapp/JournalFiles.java'
    code = journal.read_text('utf8')
    for step, anchor in enumerate(('fault.check("before_write");', 'fault.check("before_force");',
                                   'file.getChannel().force(true);', 'fault.check("before_replace");',
                                   'Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);')):
        if code.count(anchor) != 1:
            raise RuntimeError('Review journal timing anchors: '+anchor)
        code = code.replace(anchor, anchor+' PerfTests.mark('+str(step)+');')
    journal.write_text(code,encoding='utf8')
with (folder/'build.gradle').open('a',encoding='utf8') as f:
    f.write("""
sourceSets.main.java.exclude('dev/bapp/test/**')
tasks.register('renderProbe',JavaExec) {
    classpath = sourceSets.main.runtimeClasspath
    mainClass = 'dev.bapp.client.RenderProbe'
    args providers.gradleProperty('perfPhase').get()
    maxHeapSize = '2G'
}
neoForge.runs.gameTestServer {
    systemProperty 'bapp.phase', providers.gradleProperty('perfPhase').get()
    jvmArgument '-Xmx2G'
}
""")
cmd = ['gradlew.bat'] if os.name == 'nt' else ['sh','gradlew']
if phase in ('render','compare'):
    subprocess.run(cmd+['--offline','-PperfPhase='+phase,'renderProbe'],cwd=folder,check=True)
    if 'complete' not in (folder/'render.txt').read_text('utf8'):
        raise RuntimeError('Missing render results')
    raise SystemExit(0)
subprocess.run(cmd+['--offline','-PperfPhase='+phase,'runGameTestServer'],cwd=folder,check=True)
log = (folder/'build/schema3/gametest/logs/latest.log').read_text('utf8',errors='replace')
if 'All 1 required tests passed' not in log or 'PERF '+phase not in log:
    raise RuntimeError('No successful benchmark: '+phase)
