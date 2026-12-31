"""Run the shared caption handler against a fake sound manager and HUD with JDK 21."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from java_source import start

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'common/minecraft-1.21.1/src/main/java/dev/bapp/client/VoiceCaptions.java'

HARNESS = r"""
import java.util.*;

class CaptionCheck {
    record SoundInstance(int id) {}
    record FormattedCharSequence(String value) {}
    static class Component { static String literal(String s) { return s; } }
    static class StudentCatalog { record Line(String sound,Map<String,String> captions) {} }
    static class TabletAccess { static String base(String role) { return "base"; } }
    static class StudentResources {
        static List<StudentCatalog.Line> lines(String role,String base,boolean collected) {
            assert collected && role.equals("variant") && base.equals("base");
            return List.of(new StudentCatalog.Line("other",Map.of("en_us","wrong")),
                    new StudentCatalog.Line("clip",Map.of("en_us","hello","zh_cn","你好","ja_jp","こんにちは","ko_kr","안녕")));
        }
    }
    static class Feedback {
        static boolean enabled=true, audio=true;
        static boolean captionsEnabled() { return enabled; }
        static boolean audible() { return audio; }
    }
    static class Minecraft {
        static final Minecraft mc=new Minecraft();
        static Minecraft getInstance() { return mc; }
        final Minecraft options=this,font=this,player=this;
        boolean hideGui;
        Object screen;
        String locale="en_us";
        SoundInstance active;
        int splits;
        Minecraft getLanguageManager() { return this; }
        Minecraft getSoundManager() { return this; }
        boolean isActive(SoundInstance sound) { return sound==active; }
        String getSelected() { return locale; }
        int width(FormattedCharSequence s) { return s.value().length()*6; }
        List<FormattedCharSequence> split(String text,int width) {
            splits++;
            assert width>0 && width<=340;
            return List.of(new FormattedCharSequence(text));
        }
    }
    static class GuiGraphics {
        int width=480;
        String text;
        int guiWidth() { return width; }
        int guiHeight() { return 240; }
        void fill(int a,int b,int c,int d,int color) { assert color==0xb0112338; }
        void drawString(Minecraft font,FormattedCharSequence row,int x,int y,int color,boolean shadow) {
            assert x==(width-font.width(row))/2 && y==161;
            text=row.value();
        }
        void expect(String expected) {
            text=null;
            VoiceCaptions.render(this);
            assert Objects.equals(text,expected):text;
        }
    }
    // IMPLEMENTATION
    public static void main(String[] args) {
        var mc=Minecraft.mc;
        var hud=new GuiGraphics();
        mc.active=new SoundInstance(1);
        VoiceCaptions.start("variant","clip",mc.active);
        hud.expect("hello");
        for(int i=0;i<160;i++) { VoiceCaptions.tick(mc); hud.expect("hello"); }
        assert mc.splits==1;
        hud.width=200; hud.expect("hello"); assert mc.splits==2;
        mc.locale="zh_cn"; hud.expect("你好");
        mc.locale="ja_jp"; hud.expect("こんにちは");
        mc.locale="ko_kr"; hud.expect("안녕");
        mc.locale="fr_fr"; hud.expect(null);
        mc.locale="en_us"; mc.hideGui=true; hud.expect(null);
        mc.hideGui=false; mc.screen=mc; hud.expect(null);
        mc.screen=null; hud.expect("hello");
        mc.active=new SoundInstance(2); VoiceCaptions.tick(mc); hud.expect(null);
        VoiceCaptions.start("variant","clip",mc.active);
        mc.active=null; VoiceCaptions.tick(mc); hud.expect(null);
        mc.active=new SoundInstance(3);
        VoiceCaptions.start("variant","clip",mc.active);
        VoiceCaptions.start("variant","missing",mc.active); hud.expect(null);
        VoiceCaptions.start("variant","clip",mc.active);
        Feedback.enabled=false; VoiceCaptions.tick(mc); hud.expect(null);
        Feedback.enabled=true; hud.expect(null);
        VoiceCaptions.start("variant","clip",mc.active);
        Feedback.audio=false; VoiceCaptions.tick(mc); hud.expect(null);
        Feedback.audio=true; VoiceCaptions.start("variant","clip",mc.active);
        VoiceCaptions.clear(); hud.expect(null);
    }
}
"""


class CaptionTests(unittest.TestCase):
    def test_playback_and_layout(self):
        source = SOURCE.read_text(encoding='utf8')
        body = 'static ' + source[start(source,'final class VoiceCaptions'):]
        with tempfile.TemporaryDirectory(prefix='bapp-caption-') as tmp:
            test = Path(tmp) / 'CaptionCheck.java'
            test.write_text(HARNESS.replace('// IMPLEMENTATION', body), encoding='utf8')
            java = str(Path(os.environ['JAVA_HOME']) / 'bin/java') if os.getenv('JAVA_HOME') else 'java'
            subprocess.run([java, '-ea', '-Dfile.encoding=UTF-8', str(test)], check=True)

    def test_four_languages(self):
        lang = ROOT / 'src/main/resources/assets/blue_archive_plushies_plus/lang'
        for locale in ('zh_cn', 'en_us', 'ja_jp', 'ko_kr'):
            data = json.loads((lang / (locale + '.json')).read_text(encoding='utf8'))
            self.assertTrue(data['blue_archive_plushies_plus.configuration.voiceCaptions'].strip())
