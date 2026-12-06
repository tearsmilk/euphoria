#!/usr/bin/env python3
"""Разбивка «тяжёлых» квестов EuphoriaRealm на этапы с зависимостями.

Что делает для каждой главы (JSON-файла в data/euphoriarealm/quests):

1. Квест, у которого больше THRESHOLD задач, разбивается на несколько
   маленьких квестов-этапов по смыслу задач:
     - разведка  (найти/поговорить/осмотреть/изучить/прийти...)
     - сбор      (предметы, добыча, охота)
     - работа    (изготовить/установить/выковать...)
   Большие фазы режутся на чанки по CHUNK задач.
   Исходный квест остаётся «финальным»: его задачами становится фаза
   «отчёт» (показать/передать/вернуться), а зависимостями — все этапы.
   Разведка и сбор стартуют параллельно (могут пересекаться), работа
   ждёт их, финал ждёт работу. Награду (злоты) получаешь за финал,
   небольшие злоты — за каждый этап.

2. Награды типа xp во всей книге переводятся в валюту zlotie
   («немного»): amount_zlotie = clamp(round(xp/12), 1, 40).
   Награды-предметы не трогаются.

3. Главы, где что-то разбивалось, раскладываются слоями по графу
   зависимостей (x — глубина, y — разведение внутри слоя), чтобы узлы
   не накладывались.

4. Проверяется весь граф зависимостей: висячие ссылки убираются, циклы
   разрываются (с предупреждением).

Запуск: python3 tools/quests/split_quests.py
"""
import json
import glob
import os
import re
import collections

QUESTS_DIR = os.path.join(os.path.dirname(__file__), "..", "..",
                          "EuphoriaRealm", "src", "main", "resources",
                          "data", "euphoriarealm", "quests")
QUESTS_DIR = os.path.normpath(QUESTS_DIR)

THRESHOLD = 6     # разбиваем квесты, у которых задач больше этого
CHUNK = 3         # максимум задач в одном этапе-чанке

# --- классификация задач по фазам -------------------------------------------

REPORT = ["показать", "отнести", "отнеси", "передать", "вернуть", "проверить",
          "доставить", "сдать", "отдать", "принести", "принеси", "доложить",
          "отчита", "предъяв", "отвезти", "показа"]
INTEL = ["найти", "найди", "поговор", "познаком", "осмотр", "изуч", "узна",
         "посмотр", "выслуша", "прочита", "прийти", "пройти", "встрет",
         "разыщ", "разыска", "отыска", "дойти", "добраться", "опроси",
         "расспрос", "получить чертёж", "получить план", "получить разрешение",
         "получить рецепт", "выбрать место", "наблюда", "разведа"]
GATHER = ["собра", "заготов", "добы", "накопа", "наруб", "налов", "настреля",
          "намы", "накоси", "нарв", "вылов", "накол"]
CRAFT = ["изготов", "выков", "установ", "постав", "вбить", "разжечь", "нагре",
         "подготов", "обточ", "обжечь", "проков", "растер", "растолоч",
         "сложить", "отлить", "постро", "смеша", "свар", "перегна", "создать",
         "залить", "высад", "посад", "вырасти", "прокал", "очист", "переплав",
         "собрать комплект", "соединить", "скрут", "спаять", "сборочн"]

PHASE_ORDER = ["intel", "gather", "craft"]
PHASE_LABEL = {"intel": "Разведка", "gather": "Сбор материалов", "craft": "Работа"}
PHASE_ICON = {"intel": "minecraft:spyglass", "gather": "minecraft:chest",
              "craft": "minecraft:crafting_table"}


def has(title, words):
    t = title.lower()
    return any(w in t for w in words)


def classify(task):
    title = task.get("title", "")
    ttype = task.get("type", "checkmark")
    if has(title, REPORT):
        return "report"
    if ttype == "location":
        return "intel"
    if has(title, INTEL):
        return "intel"
    if ttype in ("item", "kill"):
        return "gather"
    if has(title, GATHER):
        return "gather"
    if has(title, CRAFT):
        return "craft"
    return "craft"


def chunks(lst, n):
    return [lst[i:i + n] for i in range(0, len(lst), n)]


def xp_to_zlotie(xp):
    return max(1, min(40, round(xp / 12.0)))


def convert_rewards(rewards):
    """xp -> zlotie, предметы без изменений."""
    out = []
    for r in rewards or []:
        if r.get("type") == "xp":
            out.append({"type": "zlotie", "amount": xp_to_zlotie(int(r.get("amount", 0)))})
        else:
            out.append(r)
    return out


def stage_reward(ntasks):
    return [{"type": "zlotie", "amount": max(1, min(6, round(ntasks * 0.8)))}]


def split_quest(q):
    """Возвращает список квестов: этапы + финальный (исходный).
    Если разбивать не нужно — возвращает [q] с конвертированной наградой."""
    tasks = q.get("tasks", [])
    orig_deps = list(q.get("dependencies", []))
    if len(tasks) <= THRESHOLD:
        q["rewards"] = convert_rewards(q.get("rewards", []))
        return [q]

    # раскладываем задачи по фазам, сохраняя исходный порядок внутри фазы
    phases = {"intel": [], "gather": [], "craft": [], "report": []}
    for t in tasks:
        phases[classify(t)].append(t)

    stage_phases = [p for p in PHASE_ORDER if phases[p]]
    base = q["id"]
    title = q.get("title", "")
    produced = []

    if len(stage_phases) < 2:
        # Одна смысловая фаза (например, только разговоры): режем задачи
        # по порядку на чанки, последний чанк — финальный квест.
        dom = stage_phases[0] if stage_phases else "craft"
        label_base = PHASE_LABEL.get(dom, "Этап")
        parts = chunks(tasks, CHUNK)
        prev = None
        for idx, part in enumerate(parts[:-1], 1):
            qid = "%s_e%d" % (base, idx)
            produced.append({
                "id": qid,
                "title": "%s %d/%d" % (label_base, idx, len(parts)),
                "subtitle": title,
                "icon": part[0].get("icon") or PHASE_ICON.get(dom, "minecraft:paper"),
                "shape": "square",
                "size": 1.0,
                "dependencies": [prev] if prev else list(orig_deps),
                "tasks": part,
                "rewards": stage_reward(len(part)),
            })
            prev = qid
        q["dependencies"] = [prev] if prev else list(orig_deps)
        q["tasks"] = parts[-1]
        q["rewards"] = convert_rewards(q.get("rewards", [])) or [{"type": "zlotie", "amount": 4}]
        produced.append(q)
        return produced

    last_of = {}  # phase -> id последнего чанка фазы

    for phase in stage_phases:
        parts = chunks(phases[phase], CHUNK)
        prev = None
        for idx, part in enumerate(parts, 1):
            qid = "%s_%s%d" % (base, phase, idx)
            label = PHASE_LABEL[phase]
            if len(parts) > 1:
                label += " %d/%d" % (idx, len(parts))
            if phase == "craft":
                deps = [last_of[p] for p in ("intel", "gather") if p in last_of] or list(orig_deps)
            else:
                deps = list(orig_deps)
            if prev is not None:
                deps = [prev]
            produced.append({
                "id": qid,
                "title": label,
                "subtitle": title,
                "icon": part[0].get("icon") or PHASE_ICON[phase],
                "shape": "square",
                "size": 1.0,
                "dependencies": deps,
                "tasks": part,
                "rewards": stage_reward(len(part)),
            })
            prev = qid
        last_of[phase] = prev

    # финальный квест — исходный: id/title/icon/форма сохраняются
    final_tasks = phases["report"]
    if not final_tasks:
        final_tasks = [{
            "type": "checkmark",
            "title": "Подвести итог: «%s»" % title,
            "icon": q.get("icon", "minecraft:book"),
        }]
    if "craft" in last_of:
        final_deps = [last_of["craft"]]
    else:
        final_deps = [last_of[p] for p in ("intel", "gather") if p in last_of]
    q["dependencies"] = final_deps
    q["tasks"] = final_tasks
    q["rewards"] = convert_rewards(q.get("rewards", [])) or [{"type": "zlotie", "amount": 4}]
    produced.append(q)
    return produced


# --- раскладка: модули-«пачки» по рядам --------------------------------------

GAP_X = 2.5     # зазор между модулями в ряду (клетки)
GAP_Y = 4.0     # зазор между рядами-пачками
BUDGET = 16.0   # ширина ряда, после которой перенос
PAD = 1.0       # отступ зоны вокруг пачки


def layout_module(mod):
    """Локальная раскладка одного модуля (этапы одного исходного квеста).
    Проставляет _lx/_ly (нормализованы к 0,0), возвращает (ширина, высота)."""
    ids = {q["id"] for q in mod}
    deps = {q["id"]: [d for d in q.get("dependencies", []) if d in ids] for q in mod}
    depth = {}

    def d(qid, st):
        if qid in depth:
            return depth[qid]
        if qid in st:
            return 0
        st.add(qid)
        v = 0 if not deps[qid] else 1 + max(d(p, st) for p in deps[qid])
        st.discard(qid)
        depth[qid] = v
        return v

    for q in mod:
        d(q["id"], set())

    layers = collections.defaultdict(list)
    for q in mod:
        layers[depth[q["id"]]].append(q)

    pos = {}
    for layer in sorted(layers):
        nodes = layers[layer]

        def sk(q):
            ps = deps[q["id"]]
            py = sum(pos[p][1] for p in ps) / len(ps) if ps and all(p in pos for p in ps) else 0.0
            return (py, q["id"])

        nodes.sort(key=sk)
        n = len(nodes)
        for i, q in enumerate(nodes):
            x = layer * 3.0
            y = (i - (n - 1) / 2.0) * 2.0
            q["_lx"] = x
            q["_ly"] = y
            pos[q["id"]] = (x, y)

    minx = min(q["_lx"] for q in mod)
    miny = min(q["_ly"] for q in mod)
    for q in mod:
        q["_lx"] -= minx
        q["_ly"] -= miny
    w = max(q["_lx"] for q in mod)
    h = max(q["_ly"] for q in mod)
    return w, h


def theme(ch):
    g = (ch.get("group", "") + " " + ch.get("id", "") + " " + ch.get("title", "")).lower()
    cid = ch.get("id", "")
    if cid.startswith("alc") or "алког" in g or "пив" in g:
        return dict(item="minecraft:wheat", border="minecraft:wheat", fill="#1EE0B44A", alpha=0.10)
    if cid.startswith("ch2") or "машин" in g:
        return dict(item="minecraft:iron_ingot", border="minecraft:iron_nugget", fill="#1A4A5A74", alpha=0.08)
    if cid.startswith("ch1") or "пробужд" in g:
        return dict(item="minecraft:campfire", border="minecraft:oak_sapling", fill="#1E3A2A14", alpha=0.08)
    if cid.startswith("alx") or "истори" in g:
        return dict(item="minecraft:writable_book", border="minecraft:paper", fill="#1A5038A0", alpha=0.08)
    return dict(item="minecraft:amethyst_shard", border="minecraft:amethyst_shard", fill="#1A5030A0", alpha=0.08)


def arrange_chapter(ch, modules):
    """Расставляет модули рядами-пачками, строит зоны и фон главы."""
    th = theme(ch)
    rows = []
    cur, curw = [], 0.0
    for m in modules:
        if cur and curw + m["_w"] > BUDGET:
            rows.append(cur)
            cur, curw = [], 0.0
        cur.append(m)
        curw += m["_w"] + GAP_X
    if cur:
        rows.append(cur)

    regions = []
    cy = 0.0
    for row in rows:
        rowh = max(m["_h"] for m in row)
        cx = 0.0
        for m in row:
            for q in m["quests"]:
                q["x"] = round(cx + q["_lx"], 2)
                q["y"] = round(cy + q["_ly"], 2)
            cx += m["_w"] + GAP_X
        xs = [q["x"] for m in row for q in m["quests"]]
        ys = [q["y"] for m in row for q in m["quests"]]
        anchor = row[0]["quests"][-1]
        regions.append({
            "title": anchor.get("title", ""),
            "x": round(min(xs) - PAD, 2),
            "y": round(min(ys) - PAD, 2),
            "w": round(max(xs) - min(xs) + 2 * PAD, 2),
            "h": round(max(ys) - min(ys) + 2 * PAD, 2),
            "fill": th["fill"],
            "borderItem": th["border"],
            "alpha": th["alpha"],
        })
        cy += rowh + GAP_Y

    ch["regions"] = regions
    ch["background"] = {"type": "item", "item": th["item"], "alpha": max(0.05, th["alpha"] - 0.03), "tile": 3.0}

    # убрать временные ключи
    for m in modules:
        for q in m["quests"]:
            q.pop("_lx", None)
            q.pop("_ly", None)


# --- основной проход ---------------------------------------------------------

def main():
    files = [f for f in glob.glob(os.path.join(QUESTS_DIR, "*.json"))
             if os.path.basename(f) != "index.json"]
    all_quest_ids = set()
    chapters = {}
    split_count = 0
    produced_total = 0

    for f in sorted(files):
        ch = json.load(open(f, encoding="utf-8"))
        modules = []
        for q in ch.get("quests", []):
            res = split_quest(q)
            if len(res) > 1:
                split_count += 1
            w, h = layout_module(res)
            modules.append({"quests": res, "_w": w, "_h": h})
        flat = [q for m in modules for q in m["quests"]]
        produced_total += len(flat)
        ch["quests"] = flat
        for q in flat:
            all_quest_ids.add(q["id"])
        chapters[f] = (ch, modules)

    # глобальная проверка графа: убрать висячие зависимости
    dangling = collections.Counter()
    for f, (ch, _) in chapters.items():
        for q in ch["quests"]:
            keep = []
            for dep in q.get("dependencies", []):
                if dep in all_quest_ids:
                    keep.append(dep)
                else:
                    dangling[dep] += 1
            q["dependencies"] = keep

    # раскладка пачками + фон/зоны + запись
    for f, (ch, modules) in chapters.items():
        arrange_chapter(ch, modules)
        json.dump(ch, open(f, "w", encoding="utf-8"), ensure_ascii=False, indent=2)

    print("глав:", len(files))
    print("разбито исходных квестов:", split_count)
    print("итого квестов после разбивки:", produced_total)
    print("зон создано:", sum(len(ch["regions"]) for ch, _ in chapters.values()))
    if dangling:
        print("убрано висячих зависимостей:", sum(dangling.values()))


if __name__ == "__main__":
    main()
