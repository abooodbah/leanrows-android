"""Writes the Simplified Chinese and Japanese strings.xml from desktop LeanRows.

    python3 tools/l10n/generate.py [desktop-checkout]

With a checkout of https://github.com/abooodbah/leanrows, it first reads the
desktop's string tables at the tag in desktop-tag.txt and keeps the keys
mapping.json uses in desktop.json. Without one, it uses desktop.json as it is.
Then it writes app/src/main/res/values-zh-rCN/strings.xml and
app/src/main/res/values-ja/strings.xml and prints the strings that stay in
English because the desktop has no such text.

Only mechanical changes are made to the desktop's text; StringsTest checks
the result against desktop.json:
- Windows access keys go: "(&N)" after the words, "&" before a letter.
- The desktop's status bar puts " | " between parts. A leading or trailing
  one goes, and one inside the text becomes " · ", as the phone's status
  line joins its parts.
- " ({keys})", the keyboard shortcut in a tooltip, goes.
- {name} becomes %1$s, %2$s, in the order mapping.json gives.
- "before" in mapping.json is put in front, where the phone's English string
  starts with its own separator.
"""
import json
import pathlib
import re
import subprocess
import sys
import xml.etree.ElementTree as ElementTree

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parent.parent
RES = ROOT / "app" / "src" / "main" / "res"
TABLES = {"en": "english.rs", "zh": "chinese.rs", "ja": "japanese.rs"}
OUTPUT = {"zh": ("values-zh-rCN", "Simplified Chinese", "zh-CN"), "ja": ("values-ja", "Japanese", "ja")}

mapping = json.loads((HERE / "mapping.json").read_text(encoding="utf-8"))
tag = (HERE / "desktop-tag.txt").read_text(encoding="utf-8").strip()


def rust_string(text: str) -> str:
    """The value of a Rust string literal's contents."""
    out, index = [], 0
    while index < len(text):
        char = text[index]
        if char != "\\":
            out.append(char)
            index += 1
            continue
        escape = text[index + 1]
        if escape == "u":
            end = text.index("}", index)
            out.append(chr(int(text[index + 3:end], 16)))
            index = end + 1
            continue
        out.append({"n": "\n", "t": "\t", "r": "\r", "0": "\0", "\\": "\\", '"': '"', "'": "'"}[escape])
        index += 2
    return "".join(out)


def read_desktop(checkout: pathlib.Path) -> dict:
    keys = sorted({entry["desktop"] for entry in mapping.values()})
    tables = {}
    for language, file in TABLES.items():
        source = subprocess.run(
            ["git", "-C", str(checkout), "show", f"{tag}:crates/leanrows-win32/src/localization/{file}"],
            check=True, capture_output=True, text=True,
        ).stdout
        entries = {match.group(1): rust_string(match.group(2))
                   for match in re.finditer(r'^\s*([a-z0-9_]+): "((?:[^"\\]|\\.)*)",$', source, re.MULTILINE)}
        missing = [key for key in keys if key not in entries]
        if missing:
            raise SystemExit(f"{file} at {tag} has no {missing}")
        tables[language] = {key: entries[key] for key in keys}
    return tables


def clean(text: str) -> str:
    text = re.sub(r"\(&[A-Za-z]\)", "", text)
    text = re.sub(r"&([A-Za-z])", r"\1", text)
    text = re.sub(r"^ \| ", "", text)
    text = re.sub(r" \| $", "", text)
    text = text.replace(" | ", " · ")
    return text.replace(" ({keys})", "")


def android(text: str, arguments: dict) -> str:
    def place(match):
        name = match.group(1)
        if name not in arguments:
            raise SystemExit(f"{{{name}}} in {text!r} has no argument number in mapping.json")
        return f"%{arguments[name]}$s"
    text = re.sub(r"\{(\w+)\}", place, text)
    # A formatted string writes a literal % as %%.
    if arguments:
        text = re.sub(r"%(?!\d+\$s)", "%%", text)
    return text


def escape(text: str) -> str:
    text = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    text = text.replace("\\", "\\\\").replace("'", "\\'").replace('"', '\\"').replace("\n", "\\n")
    # Android drops spaces at either end unless the text is quoted.
    return f'"{text}"' if text != text.strip() else text


def main() -> None:
    desktop_json = HERE / "desktop.json"
    if len(sys.argv) > 1:
        tables = read_desktop(pathlib.Path(sys.argv[1]))
        desktop_json.write_text(json.dumps(tables, indent=2, ensure_ascii=False, sort_keys=True) + "\n", encoding="utf-8")
    tables = json.loads(desktop_json.read_text(encoding="utf-8"))

    english = {}
    untranslatable = set()
    for element in ElementTree.parse(RES / "values" / "strings.xml").getroot().iter("string"):
        english[element.get("name")] = "".join(element.itertext())
        if element.get("translatable") == "false":
            untranslatable.add(element.get("name"))
    unknown = [name for name in mapping if name not in english]
    if unknown:
        raise SystemExit(f"not in values/strings.xml: {unknown}")

    for language, (folder, label, code) in OUTPUT.items():
        lines = [
            '<?xml version="1.0" encoding="utf-8"?>',
            "<!--",
            f"  {label}, from desktop LeanRows {tag} (crates/leanrows-win32/src/localization/{TABLES[language]}).",
            "  Written by tools/l10n/generate.py; change mapping.json and run it again rather",
            "  than editing this file. Strings that exist only on Android are not here and",
            "  show in English.",
            "-->",
            "<resources>",
            "    <!-- Which table the app reads; not shown. -->",
            f'    <string name="language_tag">{code}</string>',
        ]
        for name, entry in mapping.items():
            text = entry.get("before", "") + clean(tables[language][entry["desktop"]])
            text = android(text, entry.get("arguments", {}))
            lines.append(f'    <string name="{name}">{escape(text)}</string>')
        lines.append("</resources>")
        out = RES / folder / "strings.xml"
        out.parent.mkdir(exist_ok=True)
        out.write_text("\n".join(lines) + "\n", encoding="utf-8")

    only_english = [name for name in english if name not in mapping and name not in untranslatable and name != "language_tag"]
    print(f"{len(mapping)} strings from desktop {tag}; {len(only_english)} only on Android, in English:")
    for name in only_english:
        print(f"- `{name}`: {english[name]}")


main()
