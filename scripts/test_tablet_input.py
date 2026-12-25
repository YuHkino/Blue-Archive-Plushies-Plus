"""Exercise the actual tablet key handlers with widget doubles, without launching Minecraft.

Run with python -B scripts/test_tablet_input.py using JDK 21 on PATH or in JAVA_HOME.
These tests cover handler control flow. They do not exercise GLFW or render widgets.
"""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[1]
SCREEN = ROOT/'neoforge/src/main/java/dev/bapp/client/HandbookScreen.java'


def handler(source, name):
    start = source.index('@Override public boolean '+name+'(')
    opening = source.index('{', start)
    depth = 1
    end = opening+1
    while depth:
        depth += (source[end] == '{')-(source[end] == '}')
        end += 1
    return source[start:end]


HARNESS = r'''
class BaseScreen {
    int fallback;
    public boolean mouseScrolled(double x,double y,double dx,double dy) { return false; }
    public boolean keyPressed(int key,int scan,int mods) { fallback++; return false; }
    public boolean charTyped(char c,int mods) { return false; }
}
public class TabletInputCheck extends BaseScreen {
    static class GLFW {
        static final int GLFW_KEY_ESCAPE=256, GLFW_KEY_ENTER=257,
                GLFW_KEY_LEFT=263, GLFW_KEY_RIGHT=262;
    }
    static class Field {
        boolean focused;
        int calls;
        String text="";
        boolean isFocused() { return focused; }
        void setFocused(boolean value) { focused=value; }
        // EditBox can leave a printable key for the separate charTyped event.
        boolean keyPressed(int key,int scan,int mods) { calls++; return false; }
        boolean charTyped(char c,int mods) {
            if(!focused) return false;
            text+=c;
            return true;
        }
    }
    static class Binding {
        int key=69;
        boolean matches(int key,int scan) { return this.key==key; }
    }
    static class Options { Binding keyInventory=new Binding(); }
    static class Minecraft { Options options=new Options(); }
    static class PartnerPage { int requests; void request(int page) { requests++; } }
    static class MailPage { int turns; void deskTurn(int step) { turns+=step; } }
    boolean home,desk,composing,partners,help,closed,history,stamps;
    int mx,memoryPage;
    int turns,partnerTurns,deleteMode,adoptionMode;
    String deleteTicket="";
    Field search=new Field(),partnerSearch=new Field(),target=new Field(),note=new Field();
    Minecraft minecraft=new Minecraft();
    PartnerPage partnerPage=new PartnerPage();
    MailPage mailPage=new MailPage();
    void onClose() { closed=true; }
    void goHome() { home=true; }
    void changePartner(int step) { partnerTurns+=step; }
    void turn(int step) { turns+=step; }

    // HANDLERS

    static void check(boolean value,String message) {
        if(!value) throw new AssertionError(message);
    }
    static void typing(TabletInputCheck screen,Field field) {
        field.setFocused(true);
        for(int inventoryKey:new int[]{69,82}) {
            screen.minecraft.options.keyInventory.key=inventoryKey;
            for(char c:new char[]{'e','r','w'}) {
                check(screen.keyPressed(Character.toUpperCase(c),0,0),"focused key must be consumed");
                check(!screen.closed && screen.fallback==0,"typing reached a screen shortcut");
                check(screen.charTyped(c,0),"character event must reach focused field");
            }
        }
        check(field.text.equals("erwerw") && field.calls==6,"text input was lost or duplicated");
        check(screen.keyPressed(GLFW.GLFW_KEY_RIGHT,0,0),"focused arrow must be consumed");
        check(screen.turns==0 && screen.partnerTurns==0 && screen.mailPage.turns==0,
                "focused arrow turned a page");
    }
    public static void main(String[] args) {
        switch(args[0]) {
            case "partners" -> {
                var screen=new TabletInputCheck();
                screen.partners=true;
                typing(screen,screen.partnerSearch);
                screen.keyPressed(GLFW.GLFW_KEY_ENTER,0,0);
                check(!screen.partnerSearch.isFocused() && screen.partnerPage.requests==1,
                        "Enter must submit the partner search");
                screen.partnerSearch.setFocused(true);
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                check(!screen.partnerSearch.isFocused() && !screen.home,"first Escape must leave input");
                screen.keyPressed(GLFW.GLFW_KEY_RIGHT,0,0);
                check(screen.partnerTurns==1,"unfocused partner navigation must still work");
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                check(screen.home,"second Escape must return home");
                screen.home=false;
                screen.deleteMode=1;
                screen.mouseScrolled(0,0,0,1);
                check(screen.partnerTurns==1,"delete dialog must block partner scrolling");
                screen.partnerSearch.setFocused(true);
                String beforeDialog=screen.partnerSearch.text;
                check(screen.charTyped('x',0) && screen.partnerSearch.text.equals(beforeDialog),
                        "delete dialog must block background typing");
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                check(screen.deleteMode==0 && !screen.partnerSearch.isFocused(),
                        "Escape must close deletion confirmation without leaving the tablet");
                screen.adoptionMode=1;
                screen.history=true;
                screen.mx=200;
                screen.mouseScrolled(0,0,0,-1);
                check(screen.memoryPage==0,"adoption dialog must block history scrolling");
                screen.partnerSearch.setFocused(true);
                check(screen.charTyped('x',0) && screen.partnerSearch.text.equals(beforeDialog),
                        "adoption dialog must block background typing");
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                check(screen.adoptionMode==0 && !screen.partnerSearch.isFocused(),
                        "Escape must close adoption confirmation without leaving the tablet");
            }
            case "directory" -> {
                var screen=new TabletInputCheck();
                typing(screen,screen.search);
                screen.keyPressed(GLFW.GLFW_KEY_ENTER,0,0);
                check(!screen.search.isFocused(),"Enter must leave directory input");
                screen.search.setFocused(true);
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                check(!screen.search.isFocused() && !screen.home,"Escape must leave directory input");
            }
            case "mail" -> {
                for(boolean recipient:new boolean[]{true,false}) {
                    var screen=new TabletInputCheck();
                    screen.desk=screen.composing=true;
                    typing(screen,recipient?screen.target:screen.note);
                    screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                    check(screen.home,"mail Escape must keep its existing return behavior");
                }
            }
            case "shortcuts" -> {
                for(int inventoryKey:new int[]{69,82}) {
                    var screen=new TabletInputCheck();
                    screen.partners=true;
                    screen.minecraft.options.keyInventory.key=inventoryKey;
                    check(screen.keyPressed(inventoryKey,0,0) && screen.closed,
                            "unfocused inventory shortcut must still close the screen");
                }
            }
            default -> throw new AssertionError("Unknown test");
        }
    }
}
'''


class TabletInputTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp = tempfile.TemporaryDirectory(prefix='bapp-tablet-input-')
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
        methods = '\n'.join(handler(source, name) for name in ('keyPressed','charTyped','mouseScrolled'))
        test = cls.folder/'TabletInputCheck.java'
        test.write_text(HARNESS.replace('// HANDLERS', methods), encoding='utf8')
        subprocess.run([javac, '--release', '21', '-encoding', 'UTF-8', str(test)], check=True)

    def run_case(self, name):
        result = subprocess.run([self.java, '-cp', str(self.folder), 'TabletInputCheck', name],
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout+result.stderr)

    def test_partner_search(self): self.run_case('partners')
    def test_directory_search(self): self.run_case('directory')
    def test_mail_fields(self): self.run_case('mail')
    def test_unfocused_shortcuts(self): self.run_case('shortcuts')


if __name__ == '__main__':
    unittest.main()
