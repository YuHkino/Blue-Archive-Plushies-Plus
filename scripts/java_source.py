"""Locators for small Java test harnesses. Keep original method bodies and literal contents."""
import re

# Skip comments while treating strings, characters and text blocks as indivisible tokens.
TOKEN = re.compile(r'//[^\n]*|/\*.*?\*/|""".*?"""|"(?:\\.|[^"\\])*"|\'(?:\\.|[^\'\\])*\'|[\w$]+|\S', re.S)


def tokens(text):
    return [m for m in TOKEN.finditer(text) if not m[0].startswith(('//','/*'))]


def span(text, signature, *, unique=False):
    parts = tokens(text)
    key = [m[0] for m in tokens(signature)]
    found = []
    for i, part in enumerate(parts):
        if part[0] == key[0] and [m[0] for m in parts[i:i+len(key)]] == key:
            found.append((part.start(),parts[i+len(key)-1].end()))
            if not unique:
                return found[0]
    if len(found) != 1:
        raise ValueError(f'Expected one Java anchor {signature!r}, found {len(found)}')
    return found[0]


def start(text, signature):
    return span(text,signature)[0]


def method(text, signature):
    offset = start(text,signature)
    depth = 0
    for part in tokens(text[offset:]):
        if part[0] == '{':
            depth += 1
        elif part[0] == '}':
            depth -= 1
            if depth == 0:
                return text[offset:offset+part.end()]
    raise ValueError('Unclosed method: '+signature)
