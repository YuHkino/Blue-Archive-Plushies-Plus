"""Connect the shared editor dialogs to content workspaces."""
from PySide6.QtWidgets import QMessageBox

import content_author as author
from content_rules import FAILURES, unbumped
from content_store import check


def draft(w, doll):
    return author.seed(w.project.workspace.draft(), doll.id)


def schools(w):
    return True


def details(w, doll):
    data = draft(w, doll)
    return data["full"], data["display"]


def ask(w, title, text):
    return QMessageBox.question(w, title, text, defaultButton=QMessageBox.StandardButton.No) == QMessageBox.StandardButton.Yes


def finish(w, space, work, keys=(), preview=None):
    """Validate the whole draft. Revisions and motion bindings change only with consent."""
    try:
        stale = unbumped(work.files, space.history)
    except FAILURES:
        stale = []  # The plan below reports the broken file.
    if stale:
        moves = author.part_motions(work, stale)
        text = w.bi("以下款式的外观已变化：", "These designs look different now: ") + ", ".join(stale)
        if moves:
            text += "\n\n" + w.bi("绑定这些模型的部件动作接下来需要逐个复核：",
                                  "Part motions bound to these models are reviewed next: ") + ", ".join(moves)
        text += "\n\n" + w.bi("是否提升它们的修订号？", "Raise their revision numbers?")
        check(ask(w, w.bi("外观变化", "Visual change"), text),
              w.bi("未提升修订号，草稿未保存", "Revision not raised. The draft was not saved"))
        author.bump(work, stale, space.history)
    import content_motion_ui as motion_ui
    imported = motion_ui.settle(w, work, space.files)
    plan = space.plan(work)
    check(not plan.errors, "\n".join(map(str, plan.errors)))
    motion_ui.keep_sources(w, plan, imported)
    for key in keys:
        with author.preview(work, key, space.state / "preview") as doll:
            if preview:
                preview(doll)
    return plan


def prepare(w, rows, preview=None):
    space = w.project.workspace
    work, seen = space.draft(), set()
    for row in rows:
        check(row["id"] not in seen, f"ID 重复 / Duplicate id: {row['id']}")
        seen.add(row["id"])
        if "kind" not in row:
            row = dict(row, kind=draft_kind(work, row))
        author.apply(work, row)
    plan = finish(w, space, work, [row["id"] for row in rows], preview)
    import content_motion_ui as motion_ui
    import content_sources as sources
    motion_ui.keep_sources(w, plan, {sources.key("design", row["id"]): sources.entry(row["file"]) for row in rows if row.get("file")})
    return plan


def draft_kind(work, row):
    """Rows of the batch table name a parent only. Existing designs keep their relation."""
    if row["id"] in author.table(work, "plushies"):
        return author.relation(author.table(work, "buffs"), row["id"])[0]
    return "variant" if row.get("parent") else "base"


def remove(w, key):
    space = w.project.workspace
    work = space.draft()
    published = key in space.history
    author.remove(work, key, published)
    plan = finish(w, space, work)
    plan.warning = (w.bi("该 ID 已在基线中，将转为封存：保留 ID 供旧存档识别，移除模型、名称和配置。封存不可撤销为开放款。",
                         "This id is part of the baseline. It becomes archived: the id stays for existing saves while model, names and settings are removed. It cannot be reopened later.")
                    if published else
                    w.bi("该款不在导入基线中，将彻底删除。保存后可用“撤销最近一次保存”恢复。",
                         "This design is not in the imported baseline and will be deleted. Undo last save can restore it."))
    return plan
