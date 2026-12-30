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
SCREEN = ROOT/'common/minecraft-1.21.1/src/main/java/dev/bapp/client/TabletScreen.java'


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
        static final int GLFW_KEY_ESCAPE=256, GLFW_KEY_ENTER=257, GLFW_KEY_TAB=258,
                GLFW_KEY_LEFT=263, GLFW_KEY_RIGHT=262;
    }
    static class Student {
        boolean open;
        void scroll(double dy) {}
        boolean key(int key) { return true; }
    }
    Student student=new Student();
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
    static class Minecraft {
        Options options=new Options();
        static Minecraft getInstance() { return new Minecraft(); }
        Minecraft player=this;
        void displayClientMessage(String text,boolean bar) { notice=text; }
    }
    static String notice;
    static String tr(String key) { return key; }
    record Pending(String action) { Pending sent() { return this; } }
    class PartnerPage {
        final TabletInputCheck ui=TabletInputCheck.this;
        int requests;
        Pending waiting;
        void request(int page) { requests++; }
        // LEAVE_PENDING
    }
    static class MailPage { int turns; void deskTurn(int step) { turns+=step; } }
    boolean home,desk,composing,confirm,partners,help,closed,history,stamps;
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
            case "pending" -> {
                for(String action:new String[]{"prepare","erase","confirm","adopt"}) {
                    var screen=new TabletInputCheck();
                    screen.partners=true;
                    screen.partnerPage.waiting=new Pending(action);
                    if(action.equals("adopt")) screen.adoptionMode=2;
                    else screen.deleteMode=action.equals("prepare")?3:5;
                    screen.deleteTicket="old";
                    notice=null;
                    screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                    check(screen.partnerPage.waiting==null && screen.deleteTicket.isEmpty()
                            && screen.adoptionMode==0 && screen.deleteMode==0,"stuck pending dialog");
                    check(action.equals("prepare") ? !screen.closed && notice==null
                            : screen.closed && "checkResult".equals(notice),"missing verification notice");
                }
            }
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
                    screen.keyPressed(GLFW.GLFW_KEY_TAB,0,0);
                    check(screen.note.isFocused()==recipient && screen.target.isFocused()!=recipient,"Tab moves between fields");
                    screen.confirm=true;
                    screen.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);
                    check(!screen.confirm && !screen.home,"Escape cancels gift confirmation first");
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


DETAILS = r'''
import java.util.*;
class DetailsCheck {
    static final int INK=1, BLUE=2;
    static class GLFW {
        static final int GLFW_KEY_UP=1, GLFW_KEY_DOWN=2, GLFW_KEY_HOME=3, GLFW_KEY_END=4,
                GLFW_KEY_PAGE_UP=5, GLFW_KEY_PAGE_DOWN=6;
    }
    record Row(String label,String value) {}
    record Profile(List<Row> fields,List<Row> sections) {}
    record Component(String value) {
        static Component translatable(String s) { return new Component(s); }
    }
    static Component tr(String s) { return new Component(s); }
    record FormattedCharSequence(String text) {}
    static class Minecraft {
        static Minecraft getInstance() { return new Minecraft(); }
        Minecraft font=this;
        List<FormattedCharSequence> split(Component value,int width) {
            return value.value().lines().map(FormattedCharSequence::new).toList();
        }
    }
    static class GuiGraphics {
        boolean clipped,bar;
        List<String> visible=new ArrayList<>();
        void fill(int x,int y,int r,int b,int color) { if(!clipped && x==354) bar=true; }
        void disableScissor() { clipped=false; }
        void drawString(Minecraft font,FormattedCharSequence text,int x,int y,int color,boolean shadow) {
            if(!clipped || y>=216) throw new AssertionError();
            if(y>=56) visible.add(text.text());
        }
    }
    static class TabletScreen {
        int my;
        void label(Object... args) {}
        void beginClip(GuiGraphics g,int x,int y,int r,int b) { g.clipped=true; }
        boolean hit(int x,int y,int w,int h) { return my>=y && my<y+h; }
    }
    // DOCUMENT
    static TabletScreen ui=new TabletScreen();
    static StudentDetails doc=new StudentDetails();
    static GuiGraphics render() {
        var g=new GuiGraphics();
        doc.draw(ui,g);
        if(g.clipped) throw new AssertionError("clip leaked");
        return g;
    }
    public static void main(String[] args) {
        var fields=Collections.nCopies(8,new Row("label","field"));
        doc.load(new Profile(fields,List.of(new Row("bio","first\n"+"line\n".repeat(50)+"last"))));
        var top=render();
        assert top.bar && top.visible.size()==9 && top.visible.getLast().equals("first");
        doc.scroll(24);
        assert !render().visible.equals(top.visible);
        doc.key(GLFW.GLFW_KEY_END);
        assert render().visible.getLast().equals("last");
        doc.key(GLFW.GLFW_KEY_PAGE_UP);
        assert !render().visible.contains("last");
        doc.key(GLFW.GLFW_KEY_HOME);
        ui.my=57;
        doc.click(ui);
        assert doc.drag(400) && render().visible.getLast().equals("last");
        doc.release();
        assert !doc.drag(0);
        doc.load(new Profile(List.of(new Row("label","one\ntwo")),List.of()));
        doc.scroll(10000);
        assert !render().bar && render().visible.equals(List.of("one","two"));
        doc.load(new Profile(List.of(),List.of()));
        assert !render().bar;
    }
}
'''


MAIL = r"""
import java.util.List;
class MailCheck {
    static class TabletPlatform { static boolean ARCHIVE=Boolean.getBoolean("archive"); }
    static class Field { void setFocused(boolean value) {} }
    static class TabletScreen {
        int mx,my;
        boolean desk=true,composing,confirm;
        Field target=new Field(),note=new Field();
        TabletScreen progress=this;
        List<String> desk() { return List.of(); }
        boolean hit(int x,int y,int w,int h) { return mx>=x && mx<x+w && my>=y && my<y+h; }
    }
    static class MailPage {
        String pending;
        boolean loading() { return pending!=null; }
        void submit(String action,String a,String b,String c,int n) { pending=action; }
        // TABS
        // INPUT
            return true;
        }
    }
    public static void main(String[] args) {
        var ui=new TabletScreen();
        var page=new MailPage(ui);
        int right=0;
        for(var tab:MailPage.TABS) {
            assert tab.x()>=right && tab.x()+tab.width()<=319;
            right=tab.x()+tab.width();
            ui.mx=right-1; ui.my=21;
            page.deskClick(0);
            if(tab.action().equals("compose")) assert ui.composing;
            else assert tab.action().equals(page.pending);
            page.cancel();
            ui.composing=false;
        }
        ui.mx=22; ui.my=170;
        page.deskClick(0);
        assert page.pending==null && !ui.composing;
        ui.mx=186;
        page.deskClick(1);
        assert !ui.composing;
        page.enter();
        page.deskClick(0);
        assert !ui.composing;
        page.cancel();
        page.deskClick(0);
        assert ui.composing && page.pending==null;
        if(TabletPlatform.ARCHIVE) {
            ui.composing=false;
            page.folder="sentLetters";
            ui.mx=340; ui.my=9;
            page.deskClick(0);
            assert "sentLetters".equals(page.pending);
            page.pending=null;
            ui.mx=186; ui.my=172;
            page.deskClick(0);
            assert "mail".equals(page.pending);
        }
    }
}
"""


class SharedTabletTests(unittest.TestCase):
    def test_loader_independent_pages(self):
        package = SCREEN.parent.parent
        pages = ('TabletRoster', 'TabletRequests', 'TabletView', 'client/TabletScreen',
                 'client/SewingPanel', 'client/TabletSettingsScreen', 'client/DirectoryPage', 'client/StudentPage',
                 'client/StudentDetails', 'client/VoicePage', 'client/PartnerPage', 'client/MailPage')
        for page in pages:
            source = (package / (page + '.java')).read_text(encoding='utf8')
            for api in ('net.neoforged.', 'net.fabricmc.', 'net.minecraftforge.', 'mezz.jei.'):
                self.assertNotIn(api, source, page)
            for loader in ('fabric', 'neoforge'):
                root = ROOT / loader / 'src/main/java/dev/bapp'
                self.assertFalse(list(root.rglob(Path(page).name + '.java')), (page, loader))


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
        page = SCREEN.with_name('PartnerPage.java').read_text(encoding='utf8')
        start = page.index('boolean leavePending()')
        leave = page[start:page.index('\n    }', start)+6]
        test.write_text(HARNESS.replace('// HANDLERS', methods).replace('// LEAVE_PENDING', leave), encoding='utf8')
        details = SCREEN.with_name('StudentDetails.java').read_text(encoding='utf8')
        document = cls.folder/'DetailsCheck.java'
        document.write_text(DETAILS.replace('// DOCUMENT', 'static '+details[details.index('final class StudentDetails'):]),
                            encoding='utf8')
        mail = SCREEN.with_name('MailPage.java').read_text(encoding='utf8')
        tabs = mail[mail.index('    private record Tab'):mail.index('    void deskPage')]
        inputs = mail[mail.index('    void cancel()'):mail.index('    void deskTurn')]
        click = mail[mail.index('    boolean deskClick'):]
        inputs += click[:click.index('        if(ui.composing) {')]
        mailbox = cls.folder/'MailCheck.java'
        mailbox.write_text(MAIL.replace('// TABS', tabs).replace('// INPUT', inputs), encoding='utf8')
        subprocess.run([javac, '--release', '21', '-encoding', 'UTF-8', str(test), str(document), str(mailbox)], check=True)

    def test_mail_tabs_and_empty_actions(self):
        for archive in ('true', 'false'):
            subprocess.run([self.java, '-ea', '-Darchive='+archive, '-cp', str(self.folder), 'MailCheck'], check=True)

    def test_profile_scroll(self):
        subprocess.run([self.java, '-ea', '-cp', str(self.folder), 'DetailsCheck'], check=True)

    def run_case(self, name):
        result = subprocess.run([self.java, '-cp', str(self.folder), 'TabletInputCheck', name],
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout+result.stderr)

    def test_partner_search(self): self.run_case('partners')
    def test_pending_escape(self): self.run_case('pending')
    def test_directory_search(self): self.run_case('directory')
    def test_mail_fields(self): self.run_case('mail')
    def test_unfocused_shortcuts(self): self.run_case('shortcuts')


if __name__ == '__main__':
    unittest.main()
