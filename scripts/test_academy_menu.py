"""Compile the shared reader and picker against input and rendering doubles, without a client."""
import os
from pathlib import Path
import subprocess
import tempfile
import unittest

from content import ROOT, RES
from test_academies import fixture
from resource_rules import ACADEMY_FILE


DOUBLES = {
    'Bapp': 'package dev.bapp; class Bapp { static final String ID="blue_archive_plushies_plus"; }',
    'Component': '''package net.minecraft.network.chat;
        public record Component(String key) {
            public static Component translatable(String key) { return new Component(key); }
        }''',
    'GLFW': '''package org.lwjgl.glfw;
        public class GLFW {public static final int GLFW_KEY_ESCAPE=256, GLFW_KEY_ENTER=257,
                           GLFW_KEY_DOWN=264, GLFW_KEY_UP=265;}''',
    'GuiGraphics': '''package net.minecraft.client.gui;
        public class GuiGraphics {
            public void fill(int... args) {}
            public GuiGraphics pose() { return this; }
            public void translate(int... args) {}
            public void pushPose() {}
            public void popPose() {}
        }''',
    'TabletScreen': '''package dev.bapp.client;
        import net.minecraft.network.chat.Component;
        class TabletScreen {
            static final int INK=1, BLUE=2, WHITE=3;
            int mx, my;
            String value="any";
            Component tip;
            TabletScreen roster=this;
            String school(){return value;}
            void refine(String id){value=id;}
            void label(Object... args){}
            boolean hit(int x,int y,int w,int h) {
                return mx>=x && mx<x+w && my>=y && my<y+h;
            }
        }'''
}

PROBE = '''package dev.bapp.client;
import dev.bapp.TabletAcademies;
import net.minecraft.client.gui.GuiGraphics;
public class Probe {
    public static void main(String[] args) {
        var ui=new TabletScreen();
        var menu=new TabletAcademyMenu(ui);
        var graphics=new GuiGraphics();
        var options=TabletAcademies.OPTIONS;
        assert options.size()==Integer.parseInt(args[0]);
        assert options.getFirst().id().equals("any") && options.getLast().id().equals("other");
        ui.mx=200; ui.my=240;
        assert menu.click(1) && ui.value.equals("other");
        assert menu.click(0) && ui.value.equals("any");
        ui.mx=257;
        assert menu.click(0) && menu.key(265) && menu.key(257) && ui.value.equals("other");
        assert menu.click(0) && menu.key(264) && menu.key(256) && ui.value.equals("other");
        assert !menu.scroll(1);
        assert menu.click(0);
        for(int i=0;i<150;i++) assert menu.scroll(1);
        ui.my=231;
        menu.overlay(graphics);
        assert ui.tip.key().equals(options.get(Math.min(8,options.size()-1)).name());
        for(int i=0;i<150;i++) assert menu.scroll(-1);
        assert menu.click(0) && ui.value.equals("other");
        ui.my=240;
        assert menu.click(0);
        ui.mx=5;ui.my=5;
        assert menu.click(0) && ui.value.equals("other") && !menu.click(0);
        if(options.size()>6){
            ui.value="trinity";
            assert TabletAcademies.get("trinity").color()==0xfff4dda5;
            ui.mx=215;ui.my=240;
            menu.button(graphics);
            assert ui.tip.key().equals("academy.blue_archive_plushies_plus.trinity");
        }
    }
}'''


class MenuTests(unittest.TestCase):
    def test_packaged_reader_and_navigation(self):
        cache = Path(os.getenv('GRADLE_USER_HOME',ROOT/'.gradle-home'))/'caches/modules-2/files-2.1'
        gson = next((cache/'com.google.code.gson/gson/2.10.1').rglob('*.jar'))
        src = ROOT/'common/minecraft-1.21.1/src/main/java/dev/bapp'
        def tool(name):
            return str(Path(os.environ['JAVA_HOME'])/'bin'/name) if os.getenv('JAVA_HOME') else name
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            for name,source in dict(DOUBLES,Probe=PROBE).items():
                (folder/(name+'.java')).write_text(source,encoding='utf8')
            subprocess.run([tool('javac'),'--release','21','-encoding','UTF-8','-cp',str(gson),
                            '-d',tmp,*folder.glob('*.java'),src/'TabletAcademies.java',
                            src/'client/TabletAcademyMenu.java'],check=True)
            (folder/'bapp').mkdir()
            defaults = 'bapp/academy_defaults.json'
            (folder/defaults).write_bytes((RES/defaults).read_bytes())
            command = [tool('java'),'-ea','-cp',tmp+os.pathsep+str(gson),'dev.bapp.client.Probe']
            subprocess.run([*command,'6'],check=True)
            (folder/'bapp/academies.json').write_bytes(fixture()[ACADEMY_FILE])
            subprocess.run([*command,'17'],check=True)
