package com.euphoria.realm.client;

import com.euphoria.realm.quest.QuestBook;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * Редактор квеста: вкладки "Основное", "Описание", "Задачи", "Награды".
 * Правки идут в копию главы и уходят на сервер кнопкой "Сохранить".
 */
public class QuestEditScreen extends Screen {

    private static final String[] TABS = {"Основное", "Описание", "Задачи", "Награды"};
    private static final String[] TASK_TYPES = {"checkmark", "item", "kill", "location"};
    private static final int LABEL_W = 70;
    private static final int ROW_H = 22;

    private final QuestBookScreen parent;
    private final QuestBook.Chapter chapter;
    private final QuestBook.Quest quest;
    private final String originalId;

    private int tab;
    private int page;
    private String error;

    public QuestEditScreen(QuestBookScreen parent, QuestBook.Chapter source, String questId) {
        super(Text.literal("Редактор квеста"));
        this.parent = parent;
        this.chapter = QuestBook.GSON.fromJson(QuestBook.GSON.toJson(source), QuestBook.Chapter.class);
        QuestBook.Quest found = null;
        for (QuestBook.Quest q : this.chapter.quests) {
            if (q.id.equals(questId)) {
                found = q;
            }
        }
        if (found == null) {
            found = new QuestBook.Quest();
            found.id = questId;
            this.chapter.quests.add(found);
        }
        this.quest = found;
        this.originalId = questId;
    }

    // ------------------------------------------------------------------ раскладка

    private int formW() {
        return Math.min(380, this.width - 16);
    }

    private int formX() {
        return (this.width - formW()) / 2;
    }

    private int contentTop() {
        return 46;
    }

    private int contentBottom() {
        return this.height - 30;
    }

    private int rowsPerPage() {
        return Math.max(1, (contentBottom() - contentTop() - ROW_H) / ROW_H);
    }

    @Override
    protected void init() {
        // Вкладки.
        int tabW = Math.min(80, (formW() - 6) / TABS.length);
        int tx = this.width / 2 - (tabW * TABS.length + 2 * (TABS.length - 1)) / 2;
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            ButtonWidget b = ButtonWidget.builder(Text.literal(TABS[i]), w -> {
                this.tab = index;
                this.page = 0;
                clearAndInit();
            }).dimensions(tx + i * (tabW + 2), 20, tabW, 18).build();
            b.active = i != this.tab;
            this.addDrawableChild(b);
        }

        switch (this.tab) {
            case 0 -> initMain();
            case 1 -> initDescription();
            case 2 -> initTasks();
            default -> initRewards();
        }

        int by = this.height - 25;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить"), b -> save())
                .dimensions(this.width / 2 - 102, by, 100, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Отмена"), b -> close())
                .dimensions(this.width / 2 + 2, by, 100, 20).build());
    }

    // ------------------------------------------------------------------ вкладки

    private void initMain() {
        int x = formX() + LABEL_W;
        int w = formW() - LABEL_W;
        int y = contentTop();
        field(x, y, w, this.quest.id, v -> this.quest.id = v.trim());
        y += ROW_H;
        field(x, y, w, this.quest.title, v -> this.quest.title = v);
        y += ROW_H;
        field(x, y, w, this.quest.subtitle, v -> this.quest.subtitle = v);
        y += ROW_H;
        TextFieldWidget icon = field(x, y, w - 54, this.quest.icon, v -> this.quest.icon = v.trim());
        handButton(x + w - 50, y, 50, icon);
        y += ROW_H;
        ButtonWidget shape = ButtonWidget.builder(Text.literal(shapeName(this.quest.shape)), b -> {
            this.quest.shape = switch (this.quest.shape) {
                case "square" -> "circle";
                case "circle" -> "diamond";
                default -> "square";
            };
            b.setMessage(Text.literal(shapeName(this.quest.shape)));
        }).dimensions(x, y, 70, 18).build();
        this.addDrawableChild(shape);
        field(x + 130, y, 40, num(this.quest.size), v -> this.quest.size = parse(v, this.quest.size));
        y += ROW_H;
        field(x, y, 50, num(this.quest.x), v -> this.quest.x = parse(v, this.quest.x));
        field(x + 80, y, 50, num(this.quest.y), v -> this.quest.y = parse(v, this.quest.y));
    }

    private void initDescription() {
        int x = formX();
        int w = formW();
        int h = contentBottom() - contentTop() - 4;
        EditBoxWidget box = EditBoxWidget.builder()
                .x(x).y(contentTop())
                .placeholder(Text.literal("Текст квеста. Пустая строка - новый абзац."))
                .build(this.textRenderer, w, h, Text.literal("Описание"));
        box.setMaxLength(8000);
        box.setText(String.join("\n", this.quest.description));
        box.setChangeListener(text -> this.quest.description = new ArrayList<>(Arrays.asList(text.split("\n", -1))));
        this.addDrawableChild(box);
    }

    private void initTasks() {
        List<QuestBook.Task> tasks = this.quest.tasks;
        int x = formX();
        int w = formW();
        int rows = rowsPerPage();
        clampPage(tasks.size(), rows);
        int y = contentTop();

        int typeW = 58;
        int countW = 28;
        int flagW = 40;
        int smallW = 16;
        int gap = 2;
        int rest = w - typeW - countW - flagW - smallW * 2 - gap * 6;
        int targetW = Math.max(60, rest * 2 / 5);
        int titleW = Math.max(40, rest - targetW);

        for (int i = this.page * rows; i < Math.min(tasks.size(), (this.page + 1) * rows); i++) {
            QuestBook.Task task = tasks.get(i);
            int cx = x;

            ButtonWidget type = ButtonWidget.builder(Text.literal(taskTypeName(task.type)), b -> {
                int next = (Arrays.asList(TASK_TYPES).indexOf(task.type) + 1) % TASK_TYPES.length;
                task.type = TASK_TYPES[next];
                clearAndInit();
            }).dimensions(cx, y, typeW, 18).build();
            type.setTooltip(Tooltip.of(Text.literal("Тип задачи: отметка, предмет, убийство, место")));
            this.addDrawableChild(type);
            cx += typeW + gap;

            TextFieldWidget target;
            switch (task.type) {
                case "item" -> target = field(cx, y, targetW - smallW - gap, task.item == null ? "" : task.item,
                        v -> task.item = v.trim());
                case "kill" -> target = field(cx, y, targetW - smallW - gap, task.entity == null ? "minecraft:zombie" : task.entity,
                        v -> task.entity = v.trim());
                case "location" -> target = field(cx, y, targetW - smallW - gap, locationText(task),
                        v -> parseLocation(task, v));
                default -> target = field(cx, y, targetW - smallW - gap, task.icon == null ? "" : task.icon,
                        v -> task.icon = v.trim().isEmpty() ? null : v.trim());
            }
            target.setTooltip(Tooltip.of(Text.literal(switch (task.type) {
                case "item" -> "id предмета, например minecraft:chest";
                case "kill" -> "id существа, например minecraft:zombie";
                case "location" -> "x y z радиус измерение, например: 100 64 -20 8 minecraft:overworld";
                default -> "иконка задачи (необязательно)";
            })));
            if ("location".equals(task.type) || "kill".equals(task.type)) {
                if ("location".equals(task.type)) {
                    ButtonWidget here = ButtonWidget.builder(Text.literal("⌖"), b -> {
                        if (this.client != null && this.client.player != null) {
                            task.x = Math.floor(this.client.player.getX());
                            task.y = Math.floor(this.client.player.getY());
                            task.z = Math.floor(this.client.player.getZ());
                            task.dimension = this.client.player.getEntityWorld().getRegistryKey().getValue().toString();
                            target.setText(locationText(task));
                        }
                    }).dimensions(cx + targetW - smallW, y, smallW, 18).build();
                    here.setTooltip(Tooltip.of(Text.literal("Взять ваши текущие координаты")));
                    this.addDrawableChild(here);
                }
            } else {
                handButton(cx + targetW - smallW, y, smallW, target);
            }
            cx += targetW + gap;

            if ("item".equals(task.type) || "kill".equals(task.type)) {
                field(cx, y, countW, String.valueOf(task.count), v -> task.count = Math.max(1, (int) parse(v, task.count)));
            }
            cx += countW + gap;

            if ("item".equals(task.type)) {
                ButtonWidget flag = ButtonWidget.builder(Text.literal(task.consume ? "сдать" : "иметь"), b -> {
                    task.consume = !task.consume;
                    b.setMessage(Text.literal(task.consume ? "сдать" : "иметь"));
                }).dimensions(cx, y, flagW, 18).build();
                flag.setTooltip(Tooltip.of(Text.literal("сдать - предметы забираются кнопкой; иметь - достаточно держать в инвентаре")));
                this.addDrawableChild(flag);
            }
            cx += flagW + gap;

            TextFieldWidget title = field(cx, y, titleW, task.title, v -> task.title = v);
            title.setPlaceholder(Text.literal("текст (пусто - авто)"));
            cx += titleW + gap;

            final int index = i;
            ButtonWidget del = ButtonWidget.builder(Text.literal("x"), b -> {
                tasks.remove(index);
                clearAndInit();
            }).dimensions(cx, y, smallW, 18).build();
            del.setTooltip(Tooltip.of(Text.literal("Удалить задачу")));
            this.addDrawableChild(del);
            y += ROW_H;
        }

        listFooter(y, tasks.size(), rows, "+ Задача", () -> {
            QuestBook.Task task = new QuestBook.Task();
            task.type = "checkmark";
            tasks.add(task);
            this.page = (tasks.size() - 1) / rows;
        });
    }

    private void initRewards() {
        List<QuestBook.Reward> rewards = this.quest.rewards;
        int x = formX();
        int w = formW();
        int rows = rowsPerPage();
        clampPage(rewards.size(), rows);
        int y = contentTop();
        int typeW = 60;
        int countW = 44;
        int smallW = 16;
        int gap = 2;
        int targetW = w - typeW - countW - smallW * 2 - gap * 4;

        for (int i = this.page * rows; i < Math.min(rewards.size(), (this.page + 1) * rows); i++) {
            QuestBook.Reward reward = rewards.get(i);
            int cx = x;
            ButtonWidget type = ButtonWidget.builder(Text.literal("xp".equals(reward.type) ? "опыт" : "предмет"), b -> {
                reward.type = "xp".equals(reward.type) ? "item" : "xp";
                clearAndInit();
            }).dimensions(cx, y, typeW, 18).build();
            this.addDrawableChild(type);
            cx += typeW + gap;

            if ("xp".equals(reward.type)) {
                field(cx, y, countW, String.valueOf(reward.amount), v -> reward.amount = Math.max(0, (int) parse(v, reward.amount)));
                cx += countW + gap + targetW + smallW + gap * 2;
            } else {
                TextFieldWidget item = field(cx, y, targetW, reward.item == null ? "" : reward.item, v -> reward.item = v.trim());
                item.setPlaceholder(Text.literal("minecraft:bread"));
                cx += targetW + gap;
                handButton(cx, y, smallW, item);
                cx += smallW + gap;
                field(cx, y, countW, String.valueOf(reward.count), v -> reward.count = Math.max(1, (int) parse(v, reward.count)));
                cx += countW + gap;
            }

            final int index = i;
            this.addDrawableChild(ButtonWidget.builder(Text.literal("x"), b -> {
                rewards.remove(index);
                clearAndInit();
            }).dimensions(cx, y, smallW, 18).build());
            y += ROW_H;
        }

        listFooter(y, rewards.size(), rows, "+ Награда", () -> {
            QuestBook.Reward reward = new QuestBook.Reward();
            reward.type = "item";
            reward.item = "minecraft:bread";
            rewards.add(reward);
            this.page = (rewards.size() - 1) / rows;
        });
    }

    private void listFooter(int y, int size, int rows, String addLabel, Runnable add) {
        int x = formX();
        this.addDrawableChild(ButtonWidget.builder(Text.literal(addLabel), b -> {
            add.run();
            clearAndInit();
        }).dimensions(x, y + 2, 90, 18).build());
        int pages = Math.max(1, (size + rows - 1) / rows);
        if (pages > 1) {
            int px = x + formW() - 60;
            ButtonWidget prev = ButtonWidget.builder(Text.literal("<"), b -> {
                this.page--;
                clearAndInit();
            }).dimensions(px, y + 2, 20, 18).build();
            prev.active = this.page > 0;
            ButtonWidget next = ButtonWidget.builder(Text.literal(">"), b -> {
                this.page++;
                clearAndInit();
            }).dimensions(px + 40, y + 2, 20, 18).build();
            next.active = this.page < pages - 1;
            this.addDrawableChild(prev);
            this.addDrawableChild(next);
        }
    }

    private void clampPage(int size, int rows) {
        int pages = Math.max(1, (size + rows - 1) / rows);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
    }

    // ------------------------------------------------------------------ поля

    private TextFieldWidget field(int x, int y, int w, String value, Consumer<String> onChange) {
        TextFieldWidget f = new TextFieldWidget(this.textRenderer, x, y, w, 18, Text.empty());
        f.setMaxLength(512);
        f.setText(value == null ? "" : value);
        f.setChangedListener(onChange);
        this.addDrawableChild(f);
        return f;
    }

    private void handButton(int x, int y, int w, TextFieldWidget target) {
        ButtonWidget b = ButtonWidget.builder(Text.literal(w >= 40 ? "Из руки" : "✋"), btn -> {
            if (this.client != null && this.client.player != null) {
                ItemStack stack = this.client.player.getMainHandStack();
                if (!stack.isEmpty()) {
                    target.setText(Registries.ITEM.getId(stack.getItem()).toString());
                }
            }
        }).dimensions(x, y, w, 18).build();
        b.setTooltip(Tooltip.of(Text.literal("Взять предмет из главной руки")));
        this.addDrawableChild(b);
    }

    private static String num(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static double parse(String text, double fallback) {
        try {
            return Double.parseDouble(text.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String locationText(QuestBook.Task task) {
        return num(task.x) + " " + num(task.y) + " " + num(task.z) + " " + num(task.radius) + " " + task.dimension;
    }

    private static void parseLocation(QuestBook.Task task, String text) {
        String[] parts = text.trim().split("\\s+");
        if (parts.length >= 3) {
            task.x = parse(parts[0], task.x);
            task.y = parse(parts[1], task.y);
            task.z = parse(parts[2], task.z);
        }
        if (parts.length >= 4) {
            task.radius = Math.max(1, parse(parts[3], task.radius));
        }
        if (parts.length >= 5) {
            task.dimension = parts[4];
        }
    }

    private static String shapeName(String shape) {
        return switch (shape == null ? "square" : shape) {
            case "circle" -> "круг";
            case "diamond" -> "ромб";
            default -> "квадрат";
        };
    }

    private static String taskTypeName(String type) {
        return switch (type) {
            case "item" -> "предмет";
            case "kill" -> "убийство";
            case "location" -> "место";
            default -> "отметка";
        };
    }

    // ------------------------------------------------------------------ сохранение

    private void save() {
        String id = this.quest.id == null ? "" : this.quest.id.trim();
        if (id.isEmpty()) {
            this.error = "Пустой id квеста";
            return;
        }
        for (QuestBook.Quest q : this.chapter.quests) {
            if (q != this.quest && q.id.equals(id)) {
                this.error = "id уже занят в этой главе";
                return;
            }
        }
        if (!id.equals(this.originalId) && EuphoriaRealmClient.book.findQuest(id) != null) {
            this.error = "id уже занят в другой главе";
            return;
        }
        this.quest.id = id;
        if (!id.equals(this.originalId)) {
            // Переименование: обновляем ссылки других квестов главы.
            for (QuestBook.Quest q : this.chapter.quests) {
                q.dependencies.replaceAll(d -> d.equals(this.originalId) ? id : d);
            }
        }
        // Убираем пустой хвост описания.
        while (!this.quest.description.isEmpty()
                && this.quest.description.get(this.quest.description.size() - 1).isBlank()) {
            this.quest.description.remove(this.quest.description.size() - 1);
        }
        EuphoriaRealmClient.sendEdit("save_chapter", QuestBook.GSON.toJson(this.chapter));
        close();
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Квест: " + (this.quest.title.isEmpty() ? this.quest.id : this.quest.title)),
                this.width / 2, 6, Rpg.GOLD_LIGHT);
        int x = formX();
        int y = contentTop();
        int label = 0xFFE0D6F0;
        int muted = 0xFF9D8DB5;
        switch (this.tab) {
            case 0 -> {
                String[] labels = {"ID", "Название", "Подзаголовок", "Иконка", "Форма", "X / Y"};
                for (int i = 0; i < labels.length; i++) {
                    context.drawTextWithShadow(this.textRenderer, labels[i], x, y + i * ROW_H + 5, label);
                }
                context.drawTextWithShadow(this.textRenderer, "размер", x + LABEL_W + 80, y + 4 * ROW_H + 5, muted);
                context.drawTextWithShadow(this.textRenderer, "Y", x + LABEL_W + 64, y + 5 * ROW_H + 5, muted);
                context.drawTextWithShadow(this.textRenderer,
                        "Смена ID сбрасывает прогресс игроков по этому квесту.", x, y + 6 * ROW_H + 5, muted);
            }
            case 2 -> {
                if (this.quest.tasks.isEmpty()) {
                    context.drawTextWithShadow(this.textRenderer,
                            "Квест без задач не выполнится. Добавьте хотя бы одну.", x + 96, y + 7, muted);
                }
            }
            default -> {
            }
        }
        if (this.error != null) {
            context.drawCenteredTextWithShadow(this.textRenderer, this.error, this.width / 2, this.height - 38, 0xFFFF8A8A);
        }
    }
}
