#!/usr/bin/env python3
"""Moves string literals out of Kotlin into the module's string resources.

The default pass only touches calls that are always made from a composable and take their text first:
Text("…"), SectionHeader("…"), FullScreenPage("…"). Run it from the repository root; it is safe to run again (it only
finds what is still a literal). Without --write it lists what it would move.

    scripts/extract-strings.py            # report
    scripts/extract-strings.py --write    # rewrite the sources and append to res/values/strings.xml

The deep pass takes every literal that reads like interface text, wherever it stands, and turns templates into
placeholders ("$n left" becomes stringResource(Res.string.left, n) and "%1$s left"). It cannot know which of them sit
in a composable, so it works with the compiler: rewrite, compile, put back the lines the compiler rejects, repeat.

    scripts/extract-strings.py --deep --write             # rewrite, and write the journal
    ./gradlew :app:compileDebugKotlin … > build.log       # see what does not compile
    scripts/extract-strings.py --revert build.log         # put those lines back; compile again until it is clean
    scripts/extract-strings.py --prune                    # drop strings and imports nothing uses any more

What is left afterwards is text built outside composables (label tables, notifications, widgets, tiles): that needs
a person, because the code has to carry a resource id instead of a string.
"""
import json, os, re, sys

MODULES = {
    "app": "com.occaecat.hush",
    "ui": "com.occaecat.hush.ui",
    "devices/api": "com.occaecat.hush.devices",
    "devices/sony": "com.occaecat.hush.sony",
    "devices/apple": "com.occaecat.hush.apple",
    "devices/jabra": "com.occaecat.hush.jabra",
    "wear": "com.occaecat.hush.wear",
    "tv": "com.occaecat.hush.tv",
}
LIT = r'"((?:[^"\\$\n]|\\[^u$]|\\u[0-9a-fA-F]{4})*)"'
CALL = re.compile(r'\b(Text|SectionHeader|FullScreenPage)\(\s*' + LIT + r'(?=\s*[,)])')
ALIAS = "Res"
# Resource names become Java fields.
JAVA_KEYWORDS = set("abstract assert boolean break byte case catch char class const continue default do double else enum extends final finally float for goto if implements import instanceof int interface long native new package private protected public return short static strictfp super switch synchronized this throw throws transient try void volatile while true false null".split())


def unescape(k):
    """A Kotlin literal's body as the text it stands for."""
    out, i = [], 0
    while i < len(k):
        c = k[i]
        if c == "\\":
            n = k[i + 1]
            if n == "u":
                out.append(chr(int(k[i + 2:i + 6], 16))); i += 6; continue
            out.append({"n": "\n", "t": "\t", '"': '"', "'": "'", "\\": "\\"}.get(n, n)); i += 2; continue
        out.append(c); i += 1
    return "".join(out)


def xml(text):
    t = text.replace("\\", "\\\\").replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    t = t.replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    if t[:1] in "@?":
        t = "\\" + t
    # Leading, trailing or doubled spaces only survive inside quotes.
    if t != t.strip() or "  " in t:
        t = '"' + t.replace('\\"', '\\"') + '"'
    return t


def key_for(text, taken):
    words = re.findall(r"[A-Za-z0-9]+", text.lower())
    base = "_".join(words[:6])[:48].strip("_") or "text"
    if base[0].isdigit():
        base = "s_" + base
    k, n = base, 2
    while k in JAVA_KEYWORDS or (k in taken and taken[k] != text):
        k = f"{base}_{n}"; n += 1
    return k


def has_letters(text):
    return re.search(r"[A-Za-z]{2,}", text) is not None


JOURNAL = "build/extract-strings.journal.json"
SKIP_LINE = re.compile(r'^\s*(//|\*|/\*|import |package |@|const val )|\bLog\.|\bTAG\b')
# What stands right before a literal that is a key, a pattern or a message for a developer, not interface text.
NOT_TEXT_BEFORE = re.compile(
    r'(\b(startsWith|endsWith|contains|equals|has|get|getString|getBoolean|getInt|getLong|getFloat|put\w*|opt\w*|'
    r'remove|parse|launch|setRequestProperty|addRequestProperty|Regex|split|indexOf|substring\w*|removePrefix|'
    r'removeSuffix|replace|trace|error|require|check|println|print|w|d|e|i|v|wtf|\w*Exception|\w*Error|'
    r'rememberSharedContentState|getSharedPreferences|Intent|setAction|testTag|composable|navigate|ofPattern|'
    r'SimpleDateFormat|format|forName|loadLibrary|sharedBounds|sharedElement|key|rememberSaveable|File|'
    r'getQueryParameter|appendQueryParameter|setPackage|setClassName|ComponentName|hasExtra|get\w*Extra)\(\s*'
    r'|==\s*|!=\s*|\bin\s+|\bis\s+)$')
NOT_TEXT_AFTER = re.compile(r'^\s*(->|==|!=|\.toRegex|\.toUri|\.toMediaType)')


def literals(line):
    """Every "…" literal on a line as (start, end, parts); parts are ("s", raw text) or ("e", expression).
    Returns None when the line has something this scanner does not follow (raw strings, a string in a template)."""
    out, i, n = [], 0, len(line)
    while i < n:
        c = line[i]
        if line.startswith("//", i):
            break
        if c == "'":
            j = i + 2 if line[i + 1:i + 2] == "\\" else i + 1
            i = j + 2 if line[j + 1:j + 2] == "'" else i + 1
            continue
        if c != '"':
            i += 1; continue
        if line.startswith('"""', i):
            return None
        j, parts, buf = i + 1, [], []
        while j < n and line[j] != '"':
            ch = line[j]
            if ch == "\\":
                step = 6 if line[j + 1:j + 2] == "u" else 2
                buf.append(line[j:j + step]); j += step; continue
            if ch == "$" and line[j + 1:j + 2] == "{":
                depth, k = 1, j + 2
                while k < n and depth:
                    if line[k] == "{": depth += 1
                    elif line[k] == "}": depth -= 1
                    elif line[k] == '"': return None
                    k += 1
                if depth: return None
                if buf: parts.append(("s", "".join(buf))); buf = []
                parts.append(("e", line[j + 2:k - 1].strip())); j = k; continue
            m = re.match(r"\$([A-Za-z_]\w*)", line[j:])
            if m:
                if buf: parts.append(("s", "".join(buf))); buf = []
                parts.append(("e", m.group(1))); j += len(m.group(0)); continue
            buf.append(ch); j += 1
        if j >= n:
            return None
        if buf: parts.append(("s", "".join(buf)))
        out.append((i, j + 1, parts)); i = j + 1
    return out


def reads_like_text(static):
    if not re.search(r"[A-Za-z]{3,}", static) or "://" in static:
        return False
    if re.fullmatch(r"[a-z0-9_.:/\-]+", static) or re.fullmatch(r"[A-Z][a-z0-9]*[A-Z]\w*", static):
        return False  # a key, a path, a CamelCase identifier
    if re.match(r"(android|com|org|java)\.", static) or re.search(r"\w=($|[\s,])", static):
        return False
    return bool(re.search(r"(^|[\s(“‘\"'])[A-Z][a-z]{2,}", static) or re.search(r"[a-z]{2,} [a-z]{2,}", static))


def load_strings(res):
    """name → raw XML value of what is in a strings.xml."""
    if not os.path.exists(res):
        return None, {}
    src = open(res).read()
    return src, {m.group(1): m.group(2) for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>', src, re.S)}


def deep(write):
    journal = {"lines": [], "keys": {}}
    total = 0
    for module, ns in MODULES.items():
        res = os.path.join(module, "src/main/res/values/strings.xml")
        existing, have = load_strings(res)
        by_value = {v: k for k, v in have.items()}
        taken = {k: None for k in have}
        added = []
        for root, _, files in os.walk(os.path.join(module, "src/main")):
            for name in sorted(files):
                path = os.path.join(root, name)
                if not name.endswith(".kt") or "/xposed/" in path:
                    continue
                src = open(path).read()
                if "androidx.glance" in src or "protolayout" in src:
                    continue
                imports = [f"import {ns}.R as {ALIAS}", "import androidx.compose.ui.res.stringResource"]
                shift = sum(1 for imp in imports if imp not in src)
                lines, changes = src.split("\n"), []
                for no, line in enumerate(lines):
                    if SKIP_LINE.search(line):
                        continue
                    found = literals(line)
                    if not found:
                        continue
                    new = line
                    for start, end, parts in reversed(found):
                        static = unescape("".join(t for kind, t in parts if kind == "s"))
                        before, after = line[:start], line[end:]
                        if not reads_like_text(static) or NOT_TEXT_BEFORE.search(before) or NOT_TEXT_AFTER.search(after):
                            continue
                        # "a", "b" -> … : the conditions of a when branch.
                        if "->" in after and "->" not in before and "(" not in before and before.strip().rstrip(",").strip('" ,\\w') == "":
                            continue
                        args, text = [], ""
                        for kind, t in parts:
                            if kind == "s":
                                text += unescape(t)
                            else:
                                if t not in args: args.append(t)
                                text += f"\0{args.index(t) + 1}\0"
                        if args:
                            text = text.replace("%", "%%")
                        text = re.sub("\0(\\d+)\0", r"%\1$s", text)
                        value = xml(text)
                        k = by_value.get(value)
                        if k is None:
                            k = key_for(static, taken)
                            while k in taken:
                                k += "_x"
                            taken[k] = text; by_value[value] = k
                            added.append((k, value, bool(args) or "%" not in text))
                        call = f"stringResource({ALIAS}.string.{k}" + "".join(", " + a for a in args) + ")"
                        new = new[:start] + call + new[end:]
                        total += 1
                    if new != line:
                        changes.append((no, line, new))
                if not changes or not write:
                    continue
                for no, old, new in changes:
                    lines[no] = new
                    journal["lines"].append({"path": path, "line": no + 1 + shift, "old": old})
                out = "\n".join(lines)
                for imp in imports:
                    if imp not in out:
                        out = re.sub(r"(?m)^(package [^\n]+\n)", lambda mm: mm.group(1) + "\n" + imp, out, count=1)
                open(path, "w").write(out)
        if not added:
            continue
        print(f"{module}: {len(added)} strings")
        journal["keys"][module] = [k for k, _, _ in added]
        if write:
            new_lines = "".join(
                f'    <string name="{k}"' + ("" if fmt else ' formatted="false"') + f">{v}</string>\n" for k, v, fmt in added)
            if existing:
                out = existing.replace("</resources>", new_lines + "</resources>")
            else:
                os.makedirs(os.path.dirname(res), exist_ok=True)
                out = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + new_lines + "</resources>\n"
            open(res, "w").write(out)
    if write:
        os.makedirs(os.path.dirname(JOURNAL), exist_ok=True)
        old = json.load(open(JOURNAL)) if os.path.exists(JOURNAL) else {"lines": [], "keys": {}}
        old["lines"] += journal["lines"]
        for m, ks in journal["keys"].items():
            old["keys"].setdefault(m, []).extend(ks)
        json.dump(old, open(JOURNAL, "w"))
    print(f"{total} literals" + ("" if write else " (dry run; pass --write)"))


def revert(log):
    """Puts back every journalled line the compiler complained about."""
    journal = json.load(open(JOURNAL))
    bad = set()
    for m in re.finditer(r"^e: file://(\S+?):(\d+):\d+ ", open(log).read(), re.M):
        bad.add((os.path.relpath(m.group(1)), int(m.group(2))))
    keep, n = [], 0
    by_path = {}
    for e in journal["lines"]:
        if (e["path"], e["line"]) in bad:
            by_path.setdefault(e["path"], []).append(e); n += 1
        else:
            keep.append(e)
    for path, entries in by_path.items():
        lines = open(path).read().split("\n")
        for e in entries:
            lines[e["line"] - 1] = e["old"]
        open(path, "w").write("\n".join(lines))
    journal["lines"] = keep
    json.dump(journal, open(JOURNAL, "w"))
    print(f"{n} lines put back, {len(bad) - n} errors on lines this tool did not touch")


def prune():
    """Drops the strings of the deep pass that nothing refers to any more, and imports left without a use."""
    journal = json.load(open(JOURNAL))
    dropped = 0
    for module, ns in MODULES.items():
        sources = {}
        for root, _, files in os.walk(os.path.join(module, "src/main")):
            for name in files:
                if name.endswith(".kt"):
                    sources[os.path.join(root, name)] = open(os.path.join(root, name)).read()
        for path, src in sources.items():
            out = src
            if f"{ALIAS}.string." not in src and f"{ALIAS}.plurals." not in src:
                out = out.replace(f"\nimport {ns}.R as {ALIAS}\n", "\n", 1)
            if "stringResource(" not in src:
                out = out.replace("\nimport androidx.compose.ui.res.stringResource\n", "\n", 1)
            if out != src:
                open(path, "w").write(out)
        res = os.path.join(module, "src/main/res/values/strings.xml")
        if not os.path.exists(res):
            continue
        xml_src = open(res).read()
        everything = "\n".join(sources.values())
        for k in journal["keys"].get(module, []):
            if not re.search(r"\.string\." + re.escape(k) + r"\b", everything):
                xml_src, c = re.subn(r'    <string name="' + re.escape(k) + r'"[^>]*>.*?</string>\n', "", xml_src, flags=re.S)
                dropped += c
        open(res, "w").write(xml_src)
    print(f"{dropped} unused strings dropped")


def main():
    if "--revert" in sys.argv:
        return revert(sys.argv[sys.argv.index("--revert") + 1])
    if "--prune" in sys.argv:
        return prune()
    if "--deep" in sys.argv:
        return deep("--write" in sys.argv)
    write = "--write" in sys.argv
    total = 0
    for module, ns in MODULES.items():
        res = os.path.join(module, "src/main/res/values/strings.xml")
        existing = open(res).read() if os.path.exists(res) else None
        taken = {}
        if existing:
            for m in re.finditer(r'<(?:string|plurals)\s+name="([^"]+)"', existing):
                taken[m.group(1)] = None  # a key that is there already is never reused for other text
        added = []
        for root, _, files in os.walk(os.path.join(module, "src/main")):
            for name in files:
                if not name.endswith(".kt"):
                    continue
                path = os.path.join(root, name)
                src = open(path).read()
                # Glance draws outside Compose's resources; Wear tiles are not composables at all.
                if "androidx.glance" in src or "protolayout" in src:
                    continue
                changed = [False]

                def repl(m):
                    text = unescape(m.group(2))
                    if not has_letters(text):
                        return m.group(0)
                    k = key_for(text, taken)
                    if k not in taken:
                        taken[k] = text; added.append((k, text))
                    changed[0] = True
                    return f"{m.group(1)}(stringResource({ALIAS}.string.{k})"

                new = CALL.sub(repl, src)
                if not changed[0]:
                    continue
                total += len(CALL.findall(src))
                if write:
                    imports = [f"import {ns}.R as {ALIAS}", "import androidx.compose.ui.res.stringResource"]
                    for imp in imports:
                        if imp not in new:
                            new = re.sub(r"(?m)^(package [^\n]+\n)", lambda mm: mm.group(1) + "\n" + imp, new, count=1)
                    open(path, "w").write(new)
        if not added:
            continue
        print(f"{module}: {len(added)} strings")
        if write:
            lines = "".join(f'    <string name="{k}">{xml(t)}</string>\n' for k, t in added)
            if existing:
                out = existing.replace("</resources>", lines + "</resources>")
            else:
                os.makedirs(os.path.dirname(res), exist_ok=True)
                out = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n' + lines + "</resources>\n"
            open(res, "w").write(out)
    print(f"{total} call sites" + ("" if write else " (dry run; pass --write)"))


if __name__ == "__main__":
    main()
