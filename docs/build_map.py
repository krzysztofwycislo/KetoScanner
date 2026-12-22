import json
import math
import os
import re

VAULT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "carbpeek")
TARGET = os.path.join(VAULT, "CarbPeek mind map.canvas")
GRAPH = os.path.join(VAULT, ".obsidian", "graph.json")
ROOT = "CarbPeek"
DETACHED = ["Decisions", "Reference"]
TREE_GAP = 400
WIDTHS = [300, 260, 320, 340, 340, 320, 320]
COLUMN_GAP = 90
ROW_GAP = 18
GROUP_GAP = 50
LINE_STYLES = [("# ", 40, 15.0), ("## ", 34, 12.5), ("", 26, 8.6)]
PADDING = 34


def read(path):
    with open(path, encoding="utf-8") as source:
        return source.read().replace("\r\n", "\n")


def properties(text):
    match = re.match(r"^---\n(.*?)\n---\n", text, re.S)
    if not match:
        return {}, text
    return dict(re.findall(r"^(\w+):\s*(.+?)\s*$", match[1], re.M)), text[match.end():]


def first_paragraph(text):
    block = text.strip().split("\n\n")[0].strip()
    if not block or block[0] in "|-#":
        return ""
    return " ".join(line.strip() for line in block.splitlines())


def card(text, link=None):
    return {"text": text, "link": link, "children": []}


def note(key):
    fields, text = properties(read(os.path.join(VAULT, *key.split("/")) + ".md"))
    title = re.match(r"\A\s*# (.+)\n", text)
    body = text[title.end():] if title else text
    head = re.split(r"^## ", body, maxsplit=1, flags=re.M)[0]
    made = card("", key)
    made["title"] = title[1].strip() if title else os.path.basename(key)
    made["order"] = float(fields.get("order", 99))
    made["parent"] = re.sub(r"[\"'\[\]]", "", fields.get("parent", "")).split("|")[0]
    made["intro"] = first_paragraph(head)
    made["color"] = fields.get("color", "").strip("\"'")
    return made


def note_keys():
    for folder, _, files in os.walk(VAULT):
        for name in files:
            if name.endswith(".md"):
                yield os.path.relpath(os.path.join(folder, name[:-3]), VAULT).replace(os.sep, "/")


def label(made, depth):
    heading = f"## {made['title']}" if depth == 1 else f"**{made['title']}**"
    return f"{heading}\n{made['intro']}".strip()


def attach(made, notes, depth):
    made["text"] = label(made, depth)
    made["children"] += sorted(notes.pop(made["link"] + "/children", []), key=lambda child: child["order"])
    for child in made["children"]:
        if child.get("title"):
            attach(child, notes, depth + 1)


def notes_and_groups():
    notes = {key: note(key) for key in sorted(note_keys())}
    by_name = {os.path.basename(key): key for key in notes}
    groups = {}
    for made in notes.values():
        parent = made["parent"] if made["parent"] in notes else by_name.get(made["parent"])
        if parent:
            groups.setdefault(parent + "/children", []).append(made)
    return notes, groups


def tree(notes, groups, name):
    root = notes[name]
    top = sorted(groups.pop(name + "/children", []), key=lambda made: made["order"])
    for made in top:
        attach(made, groups, 1)
        made["color"] = made["color"] or root["color"]
    center = card(f"# {name}\n{root['intro']}".strip())
    center["color"] = root["color"]
    center["height"] = card_height(center["text"], WIDTHS[0])
    for made in top:
        measure(made, 1)
    return center, top


def card_height(text, width):
    total = PADDING
    for line in text.split("\n"):
        prefix, line_height, char_width = next(style for style in LINE_STYLES if line.startswith(style[0]))
        plain = re.sub(r"\*\*|\[\[[^\]|]*\||\[\[|\]\]|`", "", line[len(prefix):])
        total += line_height * max(1, math.ceil(len(plain) * char_width / (width - PADDING)))
    return total


def measure(node, depth):
    node["height"] = card_height(node["text"], WIDTHS[depth])
    for child in node["children"]:
        measure(child, depth + 1)
    inner = sum(child["span"] for child in node["children"]) + ROW_GAP * max(0, len(node["children"]) - 1)
    node["span"] = max(node["height"], inner)


def split_sides(top):
    total = sum(node["span"] for node in top)
    right, used = [], 0
    for node in top:
        if used >= total / 2 and right:
            break
        right.append(node)
        used += node["span"]
    return right, top[len(right):]


def column_x(depth, side):
    distance = WIDTHS[0] // 2 + sum(WIDTHS[1:depth]) + depth * COLUMN_GAP
    return distance if side == "right" else -distance - WIDTHS[depth]


class Canvas:
    def __init__(self):
        self.nodes = []
        self.edges = []

    def add(self, key, node, depth, x, y, color):
        made = {"id": key, "type": "text", "text": node["text"], "x": x, "y": round(y), "width": WIDTHS[depth],
                "height": node["height"]}
        if color:
            made["color"] = color
        self.nodes.append(made)

    def connect(self, source, target, side):
        other = "left" if side == "right" else "right"
        self.edges.append({"id": f"{source}>{target}", "fromNode": source, "fromSide": side, "toNode": target,
                           "toSide": other})

    def place(self, node, key, depth, top, side, color):
        self.add(key, node, depth, column_x(depth, side), top + (node["span"] - node["height"]) / 2, color)
        inner = sum(child["span"] for child in node["children"]) + ROW_GAP * max(0, len(node["children"]) - 1)
        y = top + (node["span"] - inner) / 2
        for index, child in enumerate(node["children"]):
            child_key = f"{key}.{index}"
            self.place(child, child_key, depth + 1, y, side, color)
            self.connect(key, child_key, side)
            y += child["span"] + ROW_GAP

    def side(self, nodes, side, center_key, middle):
        y = middle - (sum(node["span"] for node in nodes) + GROUP_GAP * max(0, len(nodes) - 1)) / 2
        for node in nodes:
            key = re.sub(r"\W+", "-", node["link"].lower())
            self.place(node, key, 1, y, side, node["color"] or None)
            self.connect(center_key, key, side)
            y += node["span"] + GROUP_GAP

    def bottom(self):
        return max(node["y"] + node["height"] for node in self.nodes)


def color_group(node):
    query = f'path:"{node["link"]}/" OR path:"{node["link"]}.md"'
    return {"query": query, "color": {"a": 1, "rgb": int(node["color"].lstrip("#"), 16)}}


def write_graph_colors(colored):
    with open(GRAPH, encoding="utf-8") as source:
        settings = json.load(source)
    settings["colorGroups"] = [color_group(node) for node in colored if node["color"]]
    with open(GRAPH, "w", encoding="utf-8", newline="\n") as target:
        json.dump(settings, target, ensure_ascii=False, indent=2)


def draw_main(canvas, notes, groups):
    center, top = tree(notes, groups, ROOT)
    right, left = split_sides(top)
    canvas.add("center", center, 0, -WIDTHS[0] // 2, -center["height"] / 2, None)
    canvas.side(right, "right", "center", 0)
    canvas.side(left, "left", "center", 0)
    return top


def draw_detached(canvas, notes, groups, name):
    if name not in notes:
        return []
    center, top = tree(notes, groups, name)
    span = max(center["height"], sum(node["span"] for node in top) + GROUP_GAP * max(0, len(top) - 1))
    middle = canvas.bottom() + TREE_GAP + span / 2
    key = re.sub(r"\W+", "-", name.lower())
    canvas.add(key, center, 0, -WIDTHS[0] // 2, middle - center["height"] / 2, center["color"] or None)
    canvas.side(top, "right", key, middle)
    return [notes[name] | {"link": name}]


def build():
    notes, groups = notes_and_groups()
    canvas = Canvas()
    colored = draw_main(canvas, notes, groups)
    for name in DETACHED:
        colored += draw_detached(canvas, notes, groups, name)
    with open(TARGET, "w", encoding="utf-8", newline="\n") as target:
        json.dump({"nodes": canvas.nodes, "edges": canvas.edges}, target, ensure_ascii=False, indent="\t")
    write_graph_colors(colored)
    return canvas


if __name__ == "__main__":
    made = build()
    print(f"{TARGET}: {len(made.nodes)} cards")
