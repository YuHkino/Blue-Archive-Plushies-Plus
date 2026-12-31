"""Exercise the shared option list and real Fabric preference storage outside Minecraft."""
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

from java_source import method, tokens

ROOT = Path(__file__).resolve().parents[1]
FABRIC = ROOT / 'fabric/src/main/java/dev/bapp'
COMMON = ROOT / 'common/minecraft-1.21.1/src/main/java/dev/bapp/client'


class TabletSettingsTests(unittest.TestCase):
    def test_shared_controls(self):
        definition = (COMMON / 'TabletSettingsDefinition.java').read_text('utf8')
        calls = re.findall(r'screen\.(toggle|number|cycle)\(\s*"([^"]+)"[^;]*?settings\.(\w+)', definition)
        self.assertEqual(len(calls), 23)
        self.assertEqual(len({name for _, _, name in calls}), len(calls))
        for kind, key, name in calls:
            self.assertEqual(key, ('configuration.' if kind == 'toggle' else '') + name)
        lang = ROOT / 'src/main/resources/assets/blue_archive_plushies_plus/lang'
        for locale in ('zh_cn', 'en_us', 'ja_jp', 'ko_kr'):
            data = json.loads((lang / (locale + '.json')).read_text('utf8'))
            for _, _, name in calls:
                self.assertTrue(data['blue_archive_plushies_plus.configuration.' + name].strip())

    def test_fabric_mute_round_trip(self):
        prefs = (FABRIC / 'TabletPreferences.java').read_text('utf8')
        adapter = (FABRIC / 'TabletSettingsAdapter.java').read_text('utf8')
        feedback = (FABRIC / 'client/Feedback.java').read_text('utf8')
        for signature in ('boolean audition(', 'boolean ready(', 'void play('):
            self.assertIn('audible', [t[0] for t in tokens(method(feedback, signature))])
        # Use a temporary config directory. No game loader, sound engine or player files.
        code = """
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
class SettingsCheck {
    record Binding<T>(Supplier<T> get, Consumer<T> set) {}
    static class VoiceSchedule { enum Rate { NORMAL, OFF } }
    static class TabletRequests { enum Display { SHORT } enum Order { RECENT } }
    static class Feedback {
        static float volume;
        static boolean voices, captions, events;
        static VoiceSchedule.Rate rate = VoiceSchedule.Rate.NORMAL;
        static int stops;
        static void stop() { stops++; }
        AUDIBLE
    }
    static class FabricClient { static TabletPreferences PREFERENCES; }
    static class TabletPlatform {
        static void save() { if (!FabricClient.PREFERENCES.save()) throw new AssertionError(); }
        static TabletRequests.Display display() { return TabletRequests.Display.SHORT; }
        static TabletRequests.Order order() { return TabletRequests.Order.RECENT; }
    }
    static class FabricLoader {
        static FabricLoader getInstance() { return new FabricLoader(); }
        Path getConfigDir() { return Path.of("."); }
    }
    static class LogUtils {
        static LogUtils getLogger() { return new LogUtils(); }
        void warn(String message, Exception ex) { throw new AssertionError(ex); }
    }
    static PREFS
    static ADAPTER
    public static void main(String[] args) throws Exception {
        Files.writeString(Path.of("bapp-tablet.properties"), "volume=65");
        FabricClient.PREFERENCES = new TabletPreferences();
        var settings = new TabletSettingsAdapter();
        assert Feedback.audible() && settings.voiceVolume.get().get() == 65;
        settings.voices.set().accept(false);
        assert !Feedback.audible() && Feedback.stops == 1;
        Feedback.voices = true;
        Feedback.volume = 0;
        new TabletPreferences();
        assert !Feedback.audible() && settings.voiceVolume.get().get() == 65;
        settings.voices.set().accept(true);
        assert Feedback.audible();
        settings.voiceVolume.set().accept(0);
        assert !Feedback.audible() && settings.voices.get().get();
    }
}
"""
        code = code.replace('AUDIBLE', method(feedback, 'static boolean audible('))
        code = code.replace('PREFS', prefs[prefs.index('final class TabletPreferences'):])
        code = code.replace('ADAPTER', adapter[adapter.index('public final class TabletSettingsAdapter'):])
        code = code.replace('com.mojang.logging.LogUtils', 'LogUtils')
        java = str(Path(os.environ['JAVA_HOME']) / 'bin/java') if os.getenv('JAVA_HOME') else 'java'
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder) / 'SettingsCheck.java'
            file.write_text(code, 'utf8')
            subprocess.run([java, '-ea', str(file)], cwd=folder, check=True)
