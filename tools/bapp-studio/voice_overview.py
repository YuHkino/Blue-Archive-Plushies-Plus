"""Effective playback, including inherited pools. Never infer coverage from filenames."""
from PySide6.QtWidgets import (QAbstractItemView, QComboBox, QDialog, QHBoxLayout, QLineEdit,
                               QTableWidget, QTableWidgetItem, QVBoxLayout)
from PySide6.QtCore import Qt
import content_voice as voice
from content_rules import LOCALES
from content_voice_ui import open_vault, event_name, VoiceForm
from widgets import label, button, MUTED


def coverage(content, files):
    events = voice.DIRECT + voice.AUTOMATIC
    for key in voice.decode(content["catalog/plushies.json"]):
        rows = voice.lines(content, files, key)
        pools = voice.pools(content, files, key)
        # Count individual playable clips, not the number of events they serve.
        captioned = {line["sound"] for line in rows.values()
                     if all(line.get("captions", {}).get(lang, "").strip() for lang in LOCALES)}
        missing = len({clip for pool in pools.values() for clip in pool} - captioned)
        counts = [len(pools.get(e, [])) for e in events]
        yield key, counts, len(rows), missing


class Overview(QDialog):
    def __init__(self, w):
        super().__init__(w)
        self.w, t = w, w.bi
        vault = open_vault(w)
        self.setWindowTitle(t("语音覆盖与检查", "Voice coverage and checks"))
        self.resize(min(1120, w.screen().availableGeometry().width()-60), 640)
        layout = QVBoxLayout(self)
        layout.setContentsMargins(22, 18, 22, 18)
        layout.setSpacing(12)
        layout.addWidget(label(t("语音覆盖 · 本地", "Voice coverage · Local"), 20, weight=650))
        if any(i.level == "error" for i in vault.issues):
            from PySide6.QtWidgets import QPlainTextEdit
            details = QPlainTextEdit("\n".join(map(str, vault.issues)))
            details.setReadOnly(True)
            layout.addWidget(details)
            return
        self.rows = list(coverage(vault.space.files, vault.files))
        clips = voice.clips(vault.files)
        covered = sum(bool(any(c)) for _, c, _, _ in self.rows)
        total = sum(len(doc.get("entries", [])) for doc in voice.table(vault.files, voice.LIBRARY).values())
        summary = [(t("录音", "Clips"), len(clips)), (t("说话人", "Speakers"), len({c.actor for c in clips})),
                   (t("覆盖款式", "Covered"), f"{covered}/{len(self.rows)}"),
                   (t("清单行数", "Stored rows"), total), (t("警告", "Warnings"), len(vault.issues))]
        layout.addWidget(label("     ·     ".join(f"{k}  {v}" for k, v in summary), 14, weight=600))
        if vault.issues:
            issues = label(str(vault.issues[0]), 12, "#bc5a30")
            issues.setWordWrap(True)
            issues.setToolTip("\n".join(map(str, vault.issues)))
            layout.addWidget(issues)
        bar = QHBoxLayout()
        self.query, self.filter = QLineEdit(), QComboBox()
        self.query.setPlaceholderText(t("搜索角色名或 ID", "Search name or ID"))
        self.filter.addItems([t("全部款式", "All designs"), t("静默", "Silent"),
                              t("未覆盖全部互动", "Missing direct events"), t("缺少字幕", "Missing captions")])
        bar.addWidget(self.query, 1)
        bar.addWidget(self.filter)
        layout.addLayout(bar)
        headers = [t("款式", "Design")] + [event_name(e, t) for e in voice.DIRECT + voice.AUTOMATIC]
        headers.extend([t("鉴赏", "Gallery"), t("无字幕", "No caption")])
        self.table = table = QTableWidget(len(self.rows), len(headers))
        table.setHorizontalHeaderLabels(headers)
        table.verticalHeader().hide()
        table.setSelectionBehavior(QAbstractItemView.SelectRows)
        table.setSelectionMode(QAbstractItemView.SingleSelection)
        table.setEditTriggers(QAbstractItemView.NoEditTriggers)
        for row, (key, counts, lines, missing) in enumerate(self.rows):
            title = w.project.dolls[key].title(w.locale_id)
            for col, value in enumerate([title + " · " + key, *counts, lines, missing]):
                item = QTableWidgetItem(str(value))
                if col:
                    item.setTextAlignment(Qt.AlignCenter)
                table.setItem(row, col, item)
        table.resizeColumnsToContents()
        for col, text in enumerate(headers):
            table.setColumnWidth(col, max(table.columnWidth(col)+16, table.fontMetrics().horizontalAdvance(text)+32))
        table.horizontalHeader().setStretchLastSection(True)
        layout.addWidget(table)
        bottom = QHBoxLayout()
        bottom.addWidget(label(t("显示继承与同步后的播放池；缺译按四语统计。", "Effective pools after inheritance and sync. Captions checked in four locales."), 12, MUTED))
        bottom.addStretch()
        self.go = button(t("编辑选中款式", "Edit selected"), self.edit, kind="primary")
        bottom.addWidget(self.go)
        layout.addLayout(bottom)
        table.cellDoubleClicked.connect(self.edit)
        self.filter.currentIndexChanged.connect(self.refresh)
        self.query.textChanged.connect(self.refresh)
        self.refresh()

    def refresh(self):
        first = None
        for i, (_, counts, _, missing) in enumerate(self.rows):
            visible = (True, not any(counts), not all(counts[:4]), bool(missing))[self.filter.currentIndex()]
            visible = visible and self.query.text().strip().casefold() in self.table.item(i, 0).text().casefold()
            self.table.setRowHidden(i, not visible)
            if visible and first is None:
                first = i
        self.go.setEnabled(first is not None)
        if first is not None:
            self.table.selectRow(first)

    def edit(self, *_):
        row = self.table.currentRow()
        if row >= 0 and not self.table.isRowHidden(row):
            key = self.rows[row][0]
            self.accept()
            self.w.jump(key)
            VoiceForm(self.w, key).exec()
