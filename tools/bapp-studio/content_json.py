"""Strict JSON reading and minimal edits. Bytes outside an edited value never change."""
import copy
import json
import re

BOM = b"\xef\xbb\xbf"
SPACE = re.compile(r"[ \t\r\n]*")
SCALAR = re.compile(r"[^\s,\]}]+")
MAX_DEPTH = 64


def _unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError("重复键 / Duplicate key: " + key)
        result[key] = value
    return result


def _constant(name):
    raise ValueError("非有限数值 / Non-finite number: " + name)


def _text(data):
    return data.removeprefix(BOM).decode("utf-8")


def depth(value):
    level, nodes = 0, [value]
    while nodes:
        level += 1
        nodes = [child for node in nodes if isinstance(node, (dict, list))
                 for child in (node.values() if isinstance(node, dict) else node)]
    return level


def decode(data):
    try:
        value = json.loads(_text(data), object_pairs_hook=_unique, parse_constant=_constant)
        # Python reads 1e999 as infinity without calling parse_constant.
        json.dumps(value, allow_nan=False)
    except RecursionError as exc:
        raise ValueError("JSON 嵌套过深 / JSON nesting too deep") from exc
    if depth(value) > MAX_DEPTH:
        raise ValueError("JSON 嵌套过深 / JSON nesting too deep")
    return value


def encode(value):
    """Canonical form for new files, identical to the exporter in the Mod repository."""
    return (json.dumps(value, ensure_ascii=False, indent=2, allow_nan=False) + "\n").encode()


def same(a, b):
    """JSON equality. Unlike ==, tells 1, 1.0 and true apart and respects key order."""
    if type(a) is not type(b):
        return False
    if isinstance(a, dict):
        return list(a) == list(b) and all(same(a[k], b[k]) for k in a)
    if isinstance(a, list):
        return len(a) == len(b) and all(map(same, a, b))
    return a == b


class _Node:
    """Source span of one value. rows holds (key, start of member, value node)."""
    def __init__(self, start):
        self.start, self.end, self.rows = start, start, []


def _scan(text, pos):
    skip = lambda at: SPACE.match(text, at).end()
    node = _Node(pos)
    char = text[pos]
    if char == '"':
        node.end = json.decoder.scanstring(text, pos + 1)[1]
    elif char in "{[":
        close = "}" if char == "{" else "]"
        pos = skip(pos + 1)
        while text[pos] != close:
            start, key = pos, len(node.rows)
            if char == "{":
                key, pos = json.decoder.scanstring(text, pos + 1)
                pos = skip(skip(pos) + 1)
            child = _scan(text, pos)
            node.rows.append((key, start, child))
            pos = skip(child.end)
            if text[pos] == ",":
                pos = skip(pos + 1)
        node.end = pos + 1
    else:
        node.end = SCALAR.match(text, pos).end()
    return node


class _Editor:
    def __init__(self, text):
        self.text = text
        self.newline = "\r\n" if "\r\n" in text else "\n"
        self.multiline = "\n" in text.strip()
        self.edits = []

    def margin(self, pos):
        line = self.text[self.text.rfind("\n", 0, pos) + 1:pos]
        return line[:len(line) - len(line.lstrip(" \t"))]

    def dump(self, value, margin, inline):
        if inline:
            separators = (", ", ": ") if self.multiline else (",", ":")
            return json.dumps(value, ensure_ascii=False, separators=separators, allow_nan=False)
        return json.dumps(value, ensure_ascii=False, indent=2,
                          allow_nan=False).replace("\n", self.newline + margin)

    def one_line(self, node):
        return not self.multiline or "\n" not in self.text[node.start:node.end]

    def member(self, node, key, value):
        """Format a new member like its last sibling."""
        prefix = "" if key is None else json.dumps(key, ensure_ascii=False) + (": " if self.multiline else ":")
        if not node.rows:
            margin = self.margin(node.start)
            if not self.multiline:
                return "", prefix + self.dump(value, "", True), ""
            return (self.newline + margin + "  ", prefix + self.dump(value, margin + "  ", False),
                    self.newline + margin)
        _, start, last = node.rows[-1]
        before = self.text[:start]
        gap = before[len(before.rstrip(" \t\r\n")):]
        if not gap and self.multiline:
            gap = " "
        container = self.text[last.start] in "{["
        inline = "\n" not in gap or (container and self.one_line(last))
        return "," + gap, prefix + self.dump(value, self.margin(start), inline), ""

    def replace(self, node, value):
        inline = self.one_line(node) and self.text[node.start] in "{["
        self.edits.append((node.start, node.end, self.dump(value, self.margin(node.start), inline)))

    def append(self, node, items):
        if node.rows:
            text = "".join("".join(self.member(node, k, v)) for k, v in items)
            end = node.rows[-1][2].end
            self.edits.append((end, end, text))
        else:
            parts = [self.member(node, k, v) for k, v in items]
            text = parts[0][0] + ("," + parts[0][0]).join(p[1] for p in parts) + parts[0][2]
            self.edits.append((node.start + 1, node.end - 1, text))

    def diff(self, node, old, new):
        if same(old, new):
            return
        if isinstance(old, dict) and isinstance(new, dict):
            kept = [k for k in old if k in new]
            added = [k for k in new if k not in old]
            # Reordered or interleaved members cannot be expressed as a local edit.
            if list(new) == kept + added and (kept or not old):
                self.remove(node, [k not in new for k in old])
                for key, _, child in node.rows:
                    if key in new:
                        self.diff(child, old[key], new[key])
                if added:
                    if len(kept) < len(old):
                        # The insertion point may touch a removed tail, so rebuild from the last kept row.
                        node = self.keep(node, new)
                    self.append(node, [(k, new[k]) for k in added])
                return
        elif isinstance(old, list) and isinstance(new, list) and old and len(new) >= len(old):
            for (_, _, child), a, b in zip(node.rows, old, new):
                self.diff(child, a, b)
            if len(new) > len(old):
                self.append(node, [(None, v) for v in new[len(old):]])
            return
        elif isinstance(old, list) and isinstance(new, list) and new:
            # Shorter arrays keep the exact text of surviving rows when rows were only removed.
            gone, at = [], 0
            for value in old:
                hit = at < len(new) and same(value, new[at])
                gone.append(not hit)
                at += hit
            if at == len(new):
                self.remove(node, gone)
                return
        self.replace(node, new)

    @staticmethod
    def keep(node, new):
        result = _Node(node.start)
        result.end = node.end
        result.rows = [row for row in node.rows if row[0] in new]
        return result

    def remove(self, node, gone):
        rows = node.rows
        kept = [i for i, drop in enumerate(gone) if not drop]
        if len(kept) == len(rows):
            return
        if not kept:
            self.edits.append((node.start + 1, node.end - 1, ""))
            return
        for i, drop in enumerate(gone):
            if drop and i < kept[-1]:
                self.edits.append((rows[i][1], rows[i + 1][1], ""))
        if kept[-1] < len(rows) - 1:
            self.edits.append((rows[kept[-1]][2].end, rows[-1][2].end, ""))

    def result(self):
        text = self.text
        # Insertions at the edge of a removed tail are applied after that removal.
        for start, end, value in sorted(self.edits, key=lambda e: (e[0], e[1]), reverse=True):
            text = text[:start] + value + text[end:]
        return text


def rewrite(data, value):
    """Return data edited to hold value. Untouched members keep their exact bytes."""
    old = decode(data)
    if same(old, value):
        return data
    text = _text(data)
    editor = _Editor(text)
    editor.diff(_scan(text, SPACE.match(text).end()), old, value)
    result = data[:len(data) - len(data.removeprefix(BOM))] + editor.result().encode()
    if not same(decode(result), value):
        raise RuntimeError("无损写入校验失败 / Lossless edit verification failed")
    return result


def edit(data, change):
    """Apply change(value) in place on a copy and return the edited bytes."""
    value = copy.deepcopy(decode(data))
    change(value)
    return rewrite(data, value)
