"""Authorized, local-only audio. Build in a new directory using the trusted CLI module."""
from pathlib import Path
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from contextlib import redirect_stdout
from io import StringIO
from PySide6.QtWidgets import (QDialog, QListWidget, QVBoxLayout, QHBoxLayout, QFileDialog,
                               QMessageBox, QComboBox, QApplication)
from PySide6.QtCore import Qt
from widgets import label, button, MUTED
from storage import check, safe
from project import ASSETS, obj
import voice_pack

EVENTS = ("chat","hold","release","rescue")
EXE = ".exe" if os.name == "nt" else ""
NO_WINDOW = getattr(subprocess,"CREATE_NO_WINDOW",0)


def binary(name):
    for folder in os.environ.get("PATH","").split(os.pathsep):
        candidate = Path(folder)/(name+EXE)
        if candidate.is_absolute() and candidate.is_file() and os.access(candidate,os.X_OK):
            return str(candidate)
    raise ValueError(f"PATH: {name}{EXE}")


def convert(file, dest):
    check(file.is_file() and file.suffix.lower() in {".ogg",".wav",".flac",".mp3",".m4a"},str(file))
    result = subprocess.run([binary("ffmpeg"),"-nostdin","-v","error","-n","-protocol_whitelist","file",
                             "-i",str(file),"-map","0:a:0","-vn","-map_metadata","-1","-ac","1",
                             "-ar","24000","-c:a","libvorbis","-t","12.1",str(dest)],
                            creationflags=NO_WINDOW,capture_output=True,timeout=90)
    check(not result.returncode,result.stderr.decode("utf8","replace"))
    data = dest.read_bytes()
    end = data.rfind(b"OggS")+6
    duration = int.from_bytes(data[end:end+8],"little")/24000
    check(data.startswith(b"OggS") and data[29:35]==b"vorbis" and data[39]==1 and
          int.from_bytes(data[40:44],"little")==24000 and .3<duration<12,
          f"{file.name} · mono Vorbis 24 kHz · 0.3 < {duration:.2f} < 12 s")


def extend_path():
    """Programs started from the Finder do not inherit the shell's PATH."""
    if sys.platform == "darwin":
        known = os.environ.get("PATH","").split(os.pathsep)
        extra = [p for p in ("/opt/homebrew/bin","/opt/homebrew/opt/ffmpeg-full/bin","/usr/local/bin","/usr/local/opt/ffmpeg-full/bin")
                 if p not in known and Path(p).is_dir()]
        os.environ["PATH"] = os.pathsep.join(known+extra)


def recording(file, folder):
    """Bytes the game accepts. A file that already conforms is kept exactly as it is."""
    from content_voice import seconds
    file = Path(file)
    check(file.is_file() and file.stat().st_size <= 64<<20, f"{file.name}: 64 MB")
    data = file.read_bytes()
    try:
        seconds(data)
        return data
    except ValueError:
        pass
    folder.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(dir=folder,prefix="convert-") as tmp:
        out = Path(tmp)/"out.ogg"
        convert(file,out)
        data = out.read_bytes()
    seconds(data)
    return data


def listen(file):
    """Start playback. Ogg needs FFmpeg's player, macOS plays the other formats by itself."""
    try:
        command = [binary("ffplay"),"-nodisp","-autoexit","-loglevel","error","-protocol_whitelist","file","-i",str(file)]
    except ValueError:
        if sys.platform != "darwin" or Path(file).suffix.lower() == ".ogg":
            raise ValueError("试听需要 FFmpeg（ffplay） / Playback needs FFmpeg (ffplay)") from None
        command = ["/usr/bin/afplay",str(file)]
    return subprocess.Popen(command,creationflags=NO_WINDOW,stdin=subprocess.DEVNULL,
                            stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)


def package(root, seed, pools):
    check(__debug__, "Required: Python assertions enabled")
    with zipfile.ZipFile(seed) as jar:
        check(ASSETS+"/sounds.json" not in jar.namelist() and
              not any(k.startswith(ASSETS+"/voices/") for k in jar.namelist()),"Requires a voice-free JAR")
        catalogue = json.loads(jar.read("bapp/plushies.json"))
        check(all(actor in map(voice_pack.speaker,catalogue) for actor in pools),"Unknown speaker")
    folder = safe(root,".local/bapp-studio/voice")
    folder.mkdir(exist_ok=True,parents=True)
    work = Path(tempfile.mkdtemp(prefix="local-",dir=folder))
    selected = {}
    for actor,groups in pools.items():
        check(re.fullmatch("[a-z0-9_]+",actor),actor)
        (work/actor).mkdir()
        selected[actor] = {}
        for event in EVENTS:
            check(groups[event], f"{actor}: {event}")
            selected[actor][event] = []
            for i,file in enumerate(groups[event]):
                rel = f"{actor}/{event}_{i}.ogg"
                convert(file,work/rel)
                selected[actor][event].append(rel)
    selection = work/"selection.json"
    selection.write_text(json.dumps(selected,indent=2),"utf8")
    prior = voice_pack.root
    try:
        voice_pack.root = work
        with redirect_stdout(StringIO()):
            voice_pack.build(seed,selection)
    except (AssertionError,SystemExit) as exc:
        raise ValueError(f"voice_pack: {exc}") from exc
    finally:
        voice_pack.root = prior
    return work


class Voice(QDialog):
    def __init__(self,w):
        super().__init__(w)
        self.w, self.t = w, w.bi
        t = self.t
        self.setWindowTitle(t("语音工作室 · 仅本地","Voice studio · Local only"))
        self.resize(660,470)
        self.player = None
        self.pools = getattr(w,"voice_pools",{})
        w.voice_pools = self.pools
        col = QVBoxLayout(self)
        col.setContentsMargins(22,18,22,22)
        col.addWidget(label(t("语音事件","Voice events"),20,weight=650))
        col.addWidget(label(t("仅使用有权处理的音频。打包要求每位角色四池均非空。禁止分发本地产物。",
                              "Authorized audio only. Fill all four pools per speaker. Do not distribute."),12,MUTED))
        self.actor = QComboBox()
        actors = {}
        for key in w.project.dolls:
            actors.setdefault(voice_pack.speaker(key),[]).append(key)
        for actor,ids in actors.items():
            self.actor.addItem(actor+"   →   "+", ".join(ids),actor)
        self.actor.setCurrentIndex(self.actor.findData(voice_pack.speaker(w.current.id)))
        self.event = QComboBox()
        self.event.addItems(EVENTS)
        for combo in (self.actor,self.event):
            combo.currentIndexChanged.connect(self.refresh)
            col.addWidget(combo)
        self.files = QListWidget()
        col.addWidget(self.files)
        col.addWidget(label("OGG Vorbis    ·    mono    ·    24 kHz    ·    0.3–12 s",12,MUTED))
        row = QHBoxLayout()
        for title,fn in [(t("载入清单","Load pools"),self.load),(t("添加音频","Add"),self.add),(t("试听","Play"),self.play),
                         (t("停止","Stop"),self.stop),(t("移出池","Remove"),self.remove),
                         (t("生成 ZIP + 本地 JAR","Build ZIP + local JAR"),self.build)]:
            row.addWidget(button(title,lambda _,f=fn:self.run(f),kind="primary" if fn==self.build else "outline"))
        col.addLayout(row)
        self.finished.connect(self.stop)
        self.refresh()

    def run(self,fn):
        try:
            fn()
        except Exception as exc:
            QMessageBox.warning(self,"Audio",str(exc))

    def pool(self):
        return self.pools.setdefault(self.actor.currentData(),{e:[] for e in EVENTS})[self.event.currentText()]

    def refresh(self,*_):
        self.files.clear()
        self.files.addItems(list(map(str,self.pool())))
        self.files.setCurrentRow(0)

    def load(self):
        name,_ = QFileDialog.getOpenFileName(self,"selection.json",str(self.w.project.root/".local"),"JSON (*.json)")
        if not name:
            return
        path = Path(name).resolve()
        groups = obj(path.parent,path.name)
        pending = []
        for actor, events in groups.items():
            check(self.actor.findData(actor)>=0 and set(events)==set(EVENTS),actor)
            for event,files in events.items():
                check(isinstance(files,list),event)
                for rel in files:
                    file = safe(path.parent,rel)
                    check(file.is_file() and file.parent.name==actor and file.suffix.lower()==".ogg",rel)
                    pending.append((actor,event,file))
        for actor,event,file in pending:
            pool = self.pools.setdefault(actor,{e:[] for e in EVENTS})[event]
            if file not in pool:
                pool.append(file)
        if pending:
            self.actor.setCurrentIndex(self.actor.findData(pending[0][0]))
        self.refresh()

    def add(self):
        paths,_ = QFileDialog.getOpenFileNames(self,"Audio",str(self.w.project.root),
                                               "Audio (*.wav *.ogg *.flac *.mp3 *.m4a)")
        pool = self.pool()
        pool.extend(Path(p) for p in paths if Path(p) not in pool)
        self.refresh()

    def remove(self):
        if self.files.currentRow()>=0:
            self.pool().pop(self.files.currentRow())
            self.refresh()

    def stop(self,*_):
        if self.player and self.player.poll() is None:
            self.player.terminate()

    def play(self):
        if self.files.currentItem():
            self.stop()
            self.player = subprocess.Popen([binary("ffplay"),"-nodisp","-autoexit","-protocol_whitelist","file",
                                            "-i",self.files.currentItem().text()],creationflags=NO_WINDOW)

    def build(self):
        root = self.w.project.root
        selected = {a:g for a,g in self.pools.items() if any(g.values())}
        check(selected,"No files")
        seed,_ = QFileDialog.getOpenFileName(self,self.t("选择无语音基础 JAR","Choose voice-free JAR"),
                                            str(root/"build/libs"),"JAR (*.jar)")
        if not seed:
            return
        if QMessageBox.question(self,"Local only",", ".join(selected)+"\n"+
                self.t("确认已获授权，生成本地测试包？","Authorized for local testing? Build local artifacts?"),
                defaultButton=QMessageBox.StandardButton.No)!=QMessageBox.StandardButton.Yes:
            return
        QApplication.setOverrideCursor(Qt.CursorShape.WaitCursor)
        try:
            work = package(root,Path(seed),selected)
        finally:
            QApplication.restoreOverrideCursor()
        QMessageBox.information(self,"Local only",str(work/"test-builds"))
