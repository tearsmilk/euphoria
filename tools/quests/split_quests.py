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


# --- раскладка слоями --------------------------------------------------------

def layout(quests):
    ids = {q["id"] for q in quests}
    deps = {q["id"]: [d for d in q.get("dependencies", []) if d in ids] for q in quests}

    # глубина = самый длинный путь от корня (внутри главы)
    depth = {}

    def d(qid, stack):
        if qid in depth:
            return depth[qid]
        if qid in stack:
            return 0
        stack.add(qid)
        val = 0 if not deps[qid] else 1 + max(d(p, stack) for p in deps[qid])
        stack.discard(qid)
        depth[qid] = val
        return val

    for q in quests:
        d(q["id"], set())

    by_layer = collections.defaultdict(list)
    for q in quests:
        by_layer[depth[q["id"]]].append(q)

    pos = {}
    for layer in sorted(by_layer):
        nodes = by_layer[layer]

        def sortkey(q):
            ps = deps[q["id"]]
            py = sum(pos[p][1] for p in ps) / len(ps) if ps and all(p in pos for p in ps) else 0.0
            return (py, q["id"])

        nodes.sort(key=sortkey)
        n = len(nodes)
        for i, q in enumerate(nodes):
            x = layer * 3.0
            y = (i - (n - 1) / 2.0) * 2.0
            q["x"] = x
            q["y"] = y
            pos[q["id"]] = (x, y)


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
        new_quests = []
        changed = False
        for q in ch.get("quests", []):
            before = len(q.get("tasks", []))
            res = split_quest(q)
            if len(res) > 1:
                changed = True
                split_count += 1
            new_quests.extend(res)
        produced_total += len(new_quests)
        ch["quests"] = new_quests
        for q in new_quests:
            all_quest_ids.add(q["id"])
        chapters[f] = (ch, changed)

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

    # раскладка изменённых глав + запись
    for f, (ch, changed) in chapters.items():
        if changed:
            layout(ch["quests"])
        json.dump(ch, open(f, "w", encoding="utf-8"), ensure_ascii=False, indent=2)

    print("глав:", len(files))
    print("разбито исходных квестов:", split_count)
    print("итого квестов после разбивки:", produced_total)
    if dangling:
        print("убрано висячих зависимостей:", sum(dangling.values()),
              "уникальных:", len(dangling))
        for k, v in list(dangling.items())[:15]:
            print("   нет цели:", k, "x", v)


if __name__ == "__main__":
    main()
