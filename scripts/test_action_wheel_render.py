"""Check the wheel's actual render ordering with doubles, without launching Minecraft."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[1]
SCREEN = ROOT/'common/minecraft-1.21.1/src/main/java/dev/bapp/client/ActionWheelScreen.java'

HARNESS = r'''
import java.util.*;
class BaseScreen {
    public void render(WheelRenderCheck.GuiGraphics g,int x,int y,float partial) {
        g.events.add("background");
    }
}
public class WheelRenderCheck extends BaseScreen {
    static class Component {}
    static class Action {
        boolean oneShot() { return true; }
    }
    static class GuiGraphics {
        final List<String> events=new ArrayList<>();
        void fill(int x,int y,int right,int bottom,int color) { events.add("fill"); }
        void drawCenteredString(Object font,Component label,int x,int y,int color) { events.add("text"); }
    }
    static class Offer {
        boolean placed() { return true; }
        String target() { return "haruka"; }
        String selected() { return "default"; }
    }
    static class Layout {
        List<Action> ring() { return List.of(new Action()); }
        List<Action> more() { return List.of(new Action()); }
    }
    static class Motions {
        static Motions catalogue() { return new Motions(); }
        Motions wheel() { return this; }
        Action resolve(String target,String selected) { return new Action(); }
    }
    int width=640,height=360,cx=320,focus=-1,offset;
    boolean more,compatible=true;
    static final int INK=0,BLUE=0,TEXT=0;
    Object font=new Object();
    Component title=new Component();
    Offer offer=new Offer();
    Layout layout=new Layout();
    Component text(String key,Object... args) { return new Component(); }
    Component name(Action action) { return new Component(); }
    boolean enabled(Action action) { return compatible; }
    int visible() { return 8; }
    int listTop() { return 60; }
    void ring(GuiGraphics g) { g.events.add("ring"); }

    // RENDER

    public static void main(String[] args) {
        var screen=new WheelRenderCheck();
        screen.more=args[0].equals("overflow");
        if(!args[0].equals("current")) screen.focus=0;
        screen.compatible=!args[0].equals("incompatible");
        var g=new GuiGraphics();
        screen.render(g,100,100,.5f);
        if(Collections.frequency(g.events,"background")!=1 || !g.events.getFirst().equals("background"))
            throw new AssertionError("Background blur must run once before wheel content: "+g.events);
        if(!g.events.get(1).equals("fill") || !g.events.getLast().equals("text"))
            throw new AssertionError("Missing custom backdrop or foreground text: "+g.events);
        if(g.events.contains("ring")==screen.more)
            throw new AssertionError("Wrong wheel or overflow branch: "+g.events);
    }
}
'''


class ActionWheelRenderTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory(prefix='bapp-wheel-render-')
        cls.addClassCleanup(cls.temp.cleanup)
        cls.folder = Path(cls.temp.name)
        java_home = os.environ.get('JAVA_HOME')

        def tool(name):
            executable = name+('.exe' if os.name == 'nt' else '')
            return str(Path(java_home)/'bin'/executable) if java_home else shutil.which(name)

        cls.java = tool('java')
        javac = tool('javac')
        if not cls.java or not javac:
            raise RuntimeError('JDK 21 is required')
        source = SCREEN.read_text(encoding='utf8')
        start = source.index('@Override public void render(')
        end = source.index('{', start)+1
        depth = 1
        while depth:
            depth += (source[end] == '{')-(source[end] == '}')
            end += 1
        test = cls.folder/'WheelRenderCheck.java'
        test.write_text(HARNESS.replace('// RENDER', source[start:end]), encoding='utf8')
        subprocess.run([javac, '--release', '21', '-encoding', 'UTF-8', str(test)], check=True)

    def run_case(self, name):
        result = subprocess.run([self.java, '-cp', str(self.folder), 'WheelRenderCheck', name],
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout+result.stderr)

    def test_current_action(self): self.run_case('current')
    def test_hovered_action(self): self.run_case('hovered')
    def test_incompatible_action(self): self.run_case('incompatible')
    def test_overflow_list(self): self.run_case('overflow')


if __name__ == '__main__':
    unittest.main()
