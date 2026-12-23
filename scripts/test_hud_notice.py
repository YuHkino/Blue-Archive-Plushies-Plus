"""Exercise the HUD queue's actual methods without drawing frames or starting Minecraft."""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
SCREEN=ROOT/'neoforge/src/main/java/dev/bapp/client/HudNotice.java'
HARNESS=r'''
import java.util.*;
public class HudNoticeCheck {
    record CompanionNotice(String role,int level) {}
    record Component(String text) {
        static Component translatable(String key,Object... args) { return new Component(key+Arrays.toString(args)); }
        Component copy() { return this; }
        Component append(String other) { return new Component(text+other); }
        Component append(Component other) { return append(other.text); }
    }
    record Notice(Component title,Component detail,boolean card,long duration) {}
    static class Bapp { static final String ID="bapp"; }
    record Setting<T>(T get) {}
    static class Feedback {
        static Setting<Boolean> BOND_NOTICES=new Setting<>(true),ANNIVERSARIES=new Setting<>(true);
        static Setting<Double> DURATION=new Setting<>(1.);
    }
    static class Minecraft {
        static final Minecraft INSTANCE=new Minecraft();
        final List<Runnable> tasks=new ArrayList<>();
        static Minecraft getInstance() { return INSTANCE; }
        void execute(Runnable task) { tasks.add(task); }
        void drain() { var batch=new ArrayList<>(tasks); tasks.clear(); batch.forEach(Runnable::run); }
    }
    static final ArrayDeque<Notice> QUEUED=new ArrayDeque<>();
    static final Set<String> ANNOUNCED=new LinkedHashSet<>();
    static final Map<String,CompanionNotice> PENDING_BOND=new LinkedHashMap<>();
    static Notice active;
    static long started,session;
    static Component displayName(String role) { return new Component(role); }
    // METHODS
    static void check(boolean ok,String text) { if(!ok) throw new AssertionError(text); }
    public static void main(String[] args) {
        clear();
        if(args[0].equals("settings")) {
            Feedback.BOND_NOTICES=Feedback.ANNIVERSARIES=new Setting<>(false);
            receive(new CompanionNotice("hina",3));
            Minecraft.getInstance().drain();
            anniversary("rio","serial",7);
            check(active==null && ANNOUNCED.isEmpty() && PENDING_BOND.isEmpty(),"Muted notice retained");
            Feedback.ANNIVERSARIES=new Setting<>(true);
            Feedback.DURATION=new Setting<>(.5);
            anniversary("rio","serial",7);
            check(active!=null && active.duration()==3250,"Duration or retry");
            return;
        }
        if(args[0].equals("logout")) {
            receive(new CompanionNotice("old-world",2));
            clear();
            Minecraft.getInstance().drain();
            check(active==null && QUEUED.isEmpty() && PENDING_BOND.isEmpty(),"Stale receive crossed logout");
            anniversary("rio","serial",7);
            clear();
            check(ANNOUNCED.isEmpty() && active==null,"Logout retained anniversary");
            return;
        }
        for(int i=0;i<12;i++) receive(new CompanionNotice("role"+i,2));
        Minecraft.getInstance().drain();
        check(active!=null && QUEUED.size()==4 && PENDING_BOND.size()==7,"Burst lost notices");
        if(args[0].equals("coalesce")) {
            receive(new CompanionNotice("role11",5));
            receive(new CompanionNotice("role11",3));
            Minecraft.getInstance().drain();
            check(PENDING_BOND.size()==7 && PENDING_BOND.get("role11").level()==5,"Wrong pending level");
        }
        if(args[0].equals("anniversary")) {
            anniversary("rio","serial",7);
            check(ANNOUNCED.isEmpty(),"Full queue consumed anniversary");
        }
        var seen=new LinkedHashSet<String>();
        while(active!=null) {
            check(seen.add(active.detail.text),"Duplicate design");
            active=QUEUED.pollFirst();
            flushPending();
        }
        check(seen.size()==12 && PENDING_BOND.isEmpty(),"Pending designs did not drain");
        check(new ArrayList<>(seen).getLast().equals("role11"),"Arrival order changed");
        if(args[0].equals("anniversary")) {
            anniversary("rio","serial",7);
            check(active!=null && ANNOUNCED.size()==1,"Anniversary could not retry");
        }
    }
}
'''


def method(source,signature):
    start=source.index(signature)
    end=source.index('{',start)+1
    depth=1
    while depth:
        depth+=(source[end]=='{')-(source[end]=='}')
        end+=1
    return source[start:end]


class HudNoticeTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp=tempfile.TemporaryDirectory(prefix='bapp-hud-notice-')
        cls.addClassCleanup(cls.temp.cleanup)
        folder=Path(cls.temp.name)
        source=SCREEN.read_text(encoding='utf8')
        methods='\n'.join(method(source,s) for s in ['static void clear(', 'static void receive(',
                         'private static void flushPending(', 'static void anniversary(', 'private static void enqueue('])
        (folder/'HudNoticeCheck.java').write_text(HARNESS.replace('// METHODS',methods),encoding='utf8')
        (folder/'Util.java').write_text('package net.minecraft; public class Util { public static long getMillis() { return 0; } }',encoding='utf8')
        java_home=os.environ.get('JAVA_HOME')
        def tool(name):
            return str(Path(java_home)/'bin'/(name+('.exe' if os.name=='nt' else ''))) if java_home else shutil.which(name)
        cls.java=tool('java')
        subprocess.run([tool('javac'),'--release','21','-encoding','UTF-8','-d',str(folder),
                        str(folder/'HudNoticeCheck.java'),str(folder/'Util.java')],check=True)
        render=method(source,'static void render(')
        if render.index('flushPending();')>render.index('if(active==null) return;'):
            raise AssertionError('Render must drain pending notices before returning')
        if 'started=now;\n            flushPending();' not in render:
            raise AssertionError('Render must refill after advancing the active notice')

    def run_case(self,name):
        result=subprocess.run([self.java,'-cp',self.temp.name,'HudNoticeCheck',name],capture_output=True,text=True)
        self.assertEqual(result.returncode,0,result.stdout+result.stderr)

    def test_burst(self): self.run_case('burst')
    def test_settings(self): self.run_case('settings')
    def test_coalesce(self): self.run_case('coalesce')
    def test_logout(self): self.run_case('logout')
    def test_anniversary_retry(self): self.run_case('anniversary')


if __name__=='__main__': unittest.main()
