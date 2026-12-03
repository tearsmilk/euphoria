package com.euphoria.realm.client;

import com.euphoria.realm.quest.PlayerProgress;
import com.euphoria.realm.quest.QuestBook;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Книга квестов в духе FTB Quests: слева список глав по группам,
 * справа холст с квестами и линиями зависимостей. Холст двигается
 * перетаскиванием и масштабируется колесом. Клик по квесту открывает
 * окно с описанием, задачами и наградами.
 */
public class QuestBookScreen extends Screen {

    // --- палитра (фиолетовая, как у EuphoriaClient)
    private static final int BG = 0xF0100A18;
    private static final int PANEL = 0xF0180F26;
    private static final int PANEL_LINE = 0xFF3A2556;
    private static final int ROW_HOVER = 0x40B884F5;
    private static final int ROW_SELECTED = 0x709A5CE6;
    private static final int TEXT = 0xFFF2EAFF;
    private static final int TEXT_MUTED = 0xFF9D8DB5;
    private static final int TEXT_DONE = 0xFF7EE69A;
    private static final int ACCENT = 0xFFB884F5;
    private static final int GRID_DOT = 0x22FFFFFF;

    private static final int NODE_LOCKED_BORDER = 0xFF3E3550;
    private static final int NODE_LOCKED_FILL = 0xFF1C1626;
    private static final int NODE_OPEN_BORDER = 0xFF9A5CE6;
    private static final int NODE_OPEN_FILL = 0xFF2A1A40;
    private static final int NODE_PROGRESS_BORDER = 0xFFE6C35C;
    private static final int NODE_DONE_BORDER = 0xFF5CE67A;
    private static final int NODE_DONE_FILL = 0xFF17331F;

    private static final int LINE_LOCKED = 0xFF4A4060;
    private static final int LINE_OPEN = 0xFF9A5CE6;
    private static final int LINE_DONE = 0xFF5CE67A;

    private static final int BUTTON = 0xFF6A2FB8;
    private static final int BUTTON_HOVER = 0xFF8748D6;
    private static final int BUTTON_BORDER = 0xFF1C0A30;

    /** Шаг сетки холста при масштабе 1. */
    private static final int GRID = 30;
    private static final int NODE = 24;
    private static final int ROW = 18;
    private static final int STATUS_H = 14;

    // --- состояние
    private String chapterId;
    private double panX;
    private double panY;
    private float zoom = 1.0F;
    private int listScroll;

    private QuestBook.Quest openQuest;
    private int detailScroll;
    private int detailContentH;

    private double mouseX;
    private double mouseY;
    private boolean pressed;
    private boolean dragged;
    private double pressX;
    private double pressY;

    /** Кликабельные области, собираются заново каждый кадр. */
    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
        }
    }

    public QuestBookScreen() {
        super(Text.translatable("screen.euphoriarealm.quests"));
    }

    @Override
    protected void init() {
        if (this.chapterId == null || chapter() == null) {
            List<QuestBook.Chapter> chapters = EuphoriaRealmClient.book.chapters;
            if (!chapters.isEmpty()) {
                selectChapter(firstUnfinishedChapter(chapters));
            }
        }
    }

    /** Новые данные с сервера. */
    public void onDataChanged() {
        if (this.openQuest != null) {
            this.openQuest = EuphoriaRealmClient.book.findQuest(this.openQuest.id);
        }
        if (this.chapterId == null || chapter() == null) {
            this.chapterId = null;
            init();
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ================================================================== данные

    private static QuestBook.Chapter firstUnfinishedChapter(List<QuestBook.Chapter> chapters) {
        PlayerProgress p = EuphoriaRealmClient.progress;
        for (QuestBook.Chapter chapter : chapters) {
            for (QuestBook.Quest quest : chapter.quests) {
                if (!p.isCompleted(quest)) {
                    return chapter;
                }
            }
        }
        return chapters.get(0);
    }

    private QuestBook.Chapter chapter() {
        for (QuestBook.Chapter chapter : EuphoriaRealmClient.book.chapters) {
            if (chapter.id.equals(this.chapterId)) {
                return chapter;
            }
        }
        return null;
    }

    private void selectChapter(QuestBook.Chapter chapter) {
        this.chapterId = chapter.id;
        this.openQuest = null;
        this.zoom = 1.0F;
        // Центрируем холст по квестам главы.
        if (chapter.quests.isEmpty()) {
            this.panX = 0;
            this.panY = 0;
            return;
        }
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (QuestBook.Quest q : chapter.quests) {
            minX = Math.min(minX, q.x);
            maxX = Math.max(maxX, q.x);
            minY = Math.min(minY, q.y);
            maxY = Math.max(maxY, q.y);
        }
        this.panX = -(minX + maxX) / 2.0 * GRID;
        this.panY = -(minY + maxY) / 2.0 * GRID;
    }

    private enum State { LOCKED, OPEN, PROGRESS, DONE, CLAIM }

    private static State state(QuestBook.Quest quest) {
        PlayerProgress p = EuphoriaRealmClient.progress;
        if (p.isCompleted(quest)) {
            return p.canClaim(quest) ? State.CLAIM : State.DONE;
        }
        if (!p.isUnlocked(quest)) {
            return State.LOCKED;
        }
        for (int i = 0; i < quest.tasks.size(); i++) {
            if (p.get(quest.id, i) > 0) {
                return State.PROGRESS;
            }
        }
        return State.OPEN;
    }

    private static ItemStack icon(String id) {
        Identifier identifier = id == null ? null : Identifier.tryParse(id);
        if (identifier == null) {
            return new ItemStack(Items.PAPER);
        }
        Item item = Registries.ITEM.get(identifier);
        return new ItemStack(item == Items.AIR ? Items.BARRIER : item);
    }

    // ================================================================== раскладка

    private int panelW() {
        return Math.max(110, Math.min(170, this.width / 4));
    }

    private int canvasX() {
        return panelW();
    }

    private int canvasCenterX() {
        return canvasX() + (this.width - canvasX()) / 2;
    }

    private int canvasCenterY() {
        return (this.height - STATUS_H) / 2;
    }

    private int nodeScreenX(QuestBook.Quest q) {
        return (int) Math.round(canvasCenterX() + (q.x * GRID + this.panX) * this.zoom);
    }

    private int nodeScreenY(QuestBook.Quest q) {
        return (int) Math.round(canvasCenterY() + (q.y * GRID + this.panY) * this.zoom);
    }

    private int nodeRadius(QuestBook.Quest q) {
        return Math.max(6, Math.round(NODE * (float) q.size * this.zoom / 2.0F));
    }

    // ================================================================== отрисовка

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, BG);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.hits.clear();

        if (EuphoriaRealmClient.book.chapters.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Нет данных о квестах. На сервере не установлен EuphoriaRealm?"),
                    this.width / 2, this.height / 2 - 4, TEXT_MUTED);
            return;
        }

        QuestBook.Quest hovered = renderCanvas(context, mouseX, mouseY);
        renderChapterList(context, mouseX, mouseY);
        renderStatusBar(context);

        if (this.openQuest != null) {
            context.createNewRootLayer();
            renderDetail(context, mouseX, mouseY);
        } else if (hovered != null) {
            List<Text> lines = new ArrayList<>();
            lines.add(Text.literal(hovered.title).withColor(TEXT));
            if (!hovered.subtitle.isEmpty()) {
                lines.add(Text.literal(hovered.subtitle).withColor(TEXT_MUTED));
            }
            lines.add(Text.literal(stateLabel(state(hovered))).withColor(stateColor(state(hovered))));
            context.drawTooltip(this.textRenderer, lines, mouseX, mouseY);
        }
    }

    private static String stateLabel(State s) {
        return switch (s) {
            case LOCKED -> "Закрыт: сначала выполните предыдущие квесты";
            case OPEN -> "Доступен";
            case PROGRESS -> "В процессе";
            case DONE -> "Выполнен";
            case CLAIM -> "Выполнен, награда не получена";
        };
    }

    private static int stateColor(State s) {
        return switch (s) {
            case LOCKED -> TEXT_MUTED;
            case OPEN -> ACCENT;
            case PROGRESS -> NODE_PROGRESS_BORDER;
            case DONE, CLAIM -> TEXT_DONE;
        };
    }

    // ------------------------------------------------------------------ холст

    private QuestBook.Quest renderCanvas(DrawContext context, int mouseX, int mouseY) {
        QuestBook.Chapter chapter = chapter();
        int x0 = canvasX();
        int y1 = this.height - STATUS_H;
        context.enableScissor(x0, 0, this.width, y1);

        // Сетка из точек.
        int step = Math.max(8, Math.round(GRID * this.zoom));
        int offX = Math.floorMod((int) Math.round(canvasCenterX() + this.panX * this.zoom), step);
        int offY = Math.floorMod((int) Math.round(canvasCenterY() + this.panY * this.zoom), step);
        for (int gx = x0 - step + offX; gx < this.width; gx += step) {
            for (int gy = -step + offY; gy < y1; gy += step) {
                context.fill(gx, gy, gx + 1, gy + 1, GRID_DOT);
            }
        }

        QuestBook.Quest hovered = null;
        if (chapter != null) {
            // Название главы крупно и бледно, как в FTB Quests.
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(x0 + 10, 10);
            context.getMatrices().scale(2.0F, 2.0F);
            context.drawText(this.textRenderer, chapter.title, 0, 0, 0x40FFFFFF, false);
            context.getMatrices().popMatrix();

            // Линии зависимостей под квестами.
            Map<String, QuestBook.Quest> byId = new LinkedHashMap<>();
            for (QuestBook.Quest q : chapter.quests) {
                byId.put(q.id, q);
            }
            PlayerProgress p = EuphoriaRealmClient.progress;
            int thickness = Math.max(2, Math.round(3 * this.zoom));
            for (QuestBook.Quest q : chapter.quests) {
                for (String depId : q.dependencies) {
                    QuestBook.Quest dep = byId.get(depId);
                    if (dep == null) {
                        continue;
                    }
                    int color = !p.completed.contains(depId) ? LINE_LOCKED
                            : p.isCompleted(q) ? LINE_DONE : LINE_OPEN;
                    drawLine(context, nodeScreenX(dep), nodeScreenY(dep), nodeScreenX(q), nodeScreenY(q),
                            thickness, color);
                }
            }

            boolean canHover = this.openQuest == null && mouseX >= x0 && mouseY < y1;
            for (QuestBook.Quest q : chapter.quests) {
                boolean over = canHover && isOverNode(q, mouseX, mouseY);
                drawNode(context, q, over);
                if (over) {
                    hovered = q;
                }
            }
        }

        context.disableScissor();
        return hovered;
    }

    private boolean isOverNode(QuestBook.Quest q, double mx, double my) {
        int r = nodeRadius(q);
        return Math.abs(mx - nodeScreenX(q)) <= r && Math.abs(my - nodeScreenY(q)) <= r;
    }

    private void drawNode(DrawContext context, QuestBook.Quest q, boolean hovered) {
        State s = state(q);
        int cx = nodeScreenX(q);
        int cy = nodeScreenY(q);
        int r = nodeRadius(q);

        int border = switch (s) {
            case LOCKED -> NODE_LOCKED_BORDER;
            case OPEN -> NODE_OPEN_BORDER;
            case PROGRESS -> NODE_PROGRESS_BORDER;
            case DONE, CLAIM -> NODE_DONE_BORDER;
        };
        int fill = switch (s) {
            case LOCKED -> NODE_LOCKED_FILL;
            case DONE, CLAIM -> NODE_DONE_FILL;
            default -> NODE_OPEN_FILL;
        };
        if (hovered) {
            border = 0xFFFFFFFF;
        }
        // Награда ждёт: рамка мигает.
        if (s == State.CLAIM && (System.currentTimeMillis() / 400) % 2 == 0) {
            border = 0xFFFFE680;
        }

        fillShape(context, q.shape, cx, cy, r, border);
        fillShape(context, q.shape, cx, cy, r - Math.max(2, r / 8), fill);

        float itemScale = Math.max(0.5F, (r * 2 - 6) / 16.0F * 0.85F);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(itemScale, itemScale);
        context.drawItem(icon(q.icon), -8, -8);
        context.getMatrices().popMatrix();

        if (s == State.LOCKED) {
            // Затемнение закрытого квеста поверх иконки.
            fillShape(context, q.shape, cx, cy, r - Math.max(2, r / 8), 0x9910081A);
        }
        if (s == State.DONE || s == State.CLAIM) {
            context.drawText(this.textRenderer, "✔", cx + r - 6, cy - r - 1, TEXT_DONE, true);
        }
        if (s == State.CLAIM) {
            context.drawText(this.textRenderer, "!", cx - r + 1, cy - r - 1, 0xFFFFE680, true);
        }
    }

    /** Заливка фигуры построчно: квадрат, круг или ромб. */
    private static void fillShape(DrawContext context, String shape, int cx, int cy, int r, int color) {
        if (r <= 0) {
            return;
        }
        switch (shape == null ? "square" : shape) {
            case "circle" -> {
                for (int dy = -r; dy < r; dy++) {
                    double yy = dy + 0.5;
                    int half = (int) Math.round(Math.sqrt(Math.max(0, r * r - yy * yy)));
                    context.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
                }
            }
            case "diamond" -> {
                for (int dy = -r; dy < r; dy++) {
                    int half = r - Math.abs(dy < 0 ? dy + 1 : dy);
                    context.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
                }
            }
            default -> context.fill(cx - r, cy - r, cx + r, cy + r, color);
        }
    }

    /** Толстая линия из квадратиков. */
    private static void drawLine(DrawContext context, int x1, int y1, int x2, int y2, int thickness, int color) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double length = Math.sqrt(dx * dx + dy * dy);
        if (length < 1) {
            return;
        }
        int steps = (int) Math.ceil(length);
        int h = thickness / 2;
        for (int i = 0; i <= steps; i++) {
            int px = (int) Math.round(x1 + dx * i / steps);
            int py = (int) Math.round(y1 + dy * i / steps);
            context.fill(px - h, py - h, px - h + thickness, py - h + thickness, color);
        }
    }

    // ------------------------------------------------------------------ список глав

    private void renderChapterList(DrawContext context, int mouseX, int mouseY) {
        int w = panelW();
        context.fill(0, 0, w, this.height, PANEL);
        context.fill(w - 1, 0, w, this.height, PANEL_LINE);

        context.drawText(this.textRenderer, Text.literal("Книга квестов"), 8, 8, ACCENT, true);
        context.fill(6, 21, w - 6, 22, PANEL_LINE);

        int top = 26;
        context.enableScissor(0, top, w - 1, this.height);
        int y = top - this.listScroll;
        String group = null;
        PlayerProgress p = EuphoriaRealmClient.progress;
        for (QuestBook.Chapter chapter : EuphoriaRealmClient.book.chapters) {
            if (!chapter.group.isEmpty() && !chapter.group.equals(group)) {
                group = chapter.group;
                context.drawText(this.textRenderer,
                        this.textRenderer.trimToWidth(group, w - 12), 6, y + 5, TEXT_MUTED, false);
                y += ROW;
            }
            boolean selected = chapter.id.equals(this.chapterId);
            boolean over = this.openQuest == null && mouseX < w - 1 && mouseY >= top
                    && mouseY >= y && mouseY < y + ROW;
            if (selected) {
                context.fill(2, y, w - 3, y + ROW, ROW_SELECTED);
            } else if (over) {
                context.fill(2, y, w - 3, y + ROW, ROW_HOVER);
            }
            context.drawItem(icon(chapter.icon), 6, y + 1);

            int done = 0;
            for (QuestBook.Quest q : chapter.quests) {
                if (p.isCompleted(q)) {
                    done++;
                }
            }
            boolean finished = !chapter.quests.isEmpty() && done == chapter.quests.size();
            String title = this.textRenderer.trimToWidth(chapter.title, w - 34);
            context.drawText(this.textRenderer, title, 26, y + 5, finished ? TEXT_DONE : TEXT, true);

            int rowY = y;
            this.hits.add(new Hit(0, Math.max(rowY, top), w - 1, ROW - Math.max(0, top - rowY), () -> {
                click();
                selectChapter(chapter);
            }));
            y += ROW;
        }
        context.disableScissor();

        int contentH = y + this.listScroll - top;
        int maxScroll = Math.max(0, contentH - (this.height - top));
        this.listScroll = Math.max(0, Math.min(this.listScroll, maxScroll));
    }

    private void renderStatusBar(DrawContext context) {
        int x0 = canvasX();
        int y0 = this.height - STATUS_H;
        context.fill(x0, y0, this.width, this.height, PANEL);
        context.fill(x0, y0, this.width, y0 + 1, PANEL_LINE);
        QuestBook.Chapter chapter = chapter();
        if (chapter == null) {
            return;
        }
        int done = 0;
        for (QuestBook.Quest q : chapter.quests) {
            if (EuphoriaRealmClient.progress.isCompleted(q)) {
                done++;
            }
        }
        String left = "Выполнено: " + done + "/" + chapter.quests.size();
        context.drawText(this.textRenderer, left, x0 + 6, y0 + 3, TEXT_MUTED, false);
        String hint = "ЛКМ - квест, перетаскивание - сдвиг, колесо - масштаб";
        int hw = this.textRenderer.getWidth(hint);
        if (x0 + 6 + this.textRenderer.getWidth(left) + 12 + hw < this.width - 6) {
            context.drawText(this.textRenderer, hint, this.width - 6 - hw, y0 + 3, TEXT_MUTED, false);
        }
    }

    // ------------------------------------------------------------------ окно квеста

    private int detailW() {
        return Math.min(320, this.width - 24);
    }

    private int detailH() {
        return Math.min(230, this.height - 20);
    }

    private void renderDetail(DrawContext context, int mouseX, int mouseY) {
        QuestBook.Quest q = this.openQuest;
        PlayerProgress p = EuphoriaRealmClient.progress;
        int w = detailW();
        int h = detailH();
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        context.fill(0, 0, this.width, this.height, 0x88000000);
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, NODE_OPEN_BORDER);
        context.fill(x, y, x + w, y + h, 0xFA160D22);

        // Заголовок.
        context.drawItem(icon(q.icon), x + 6, y + 6);
        int titleW = w - 44;
        context.drawText(this.textRenderer, this.textRenderer.trimToWidth(q.title, titleW), x + 26, y + 6, TEXT, true);
        if (!q.subtitle.isEmpty()) {
            context.drawText(this.textRenderer, this.textRenderer.trimToWidth(q.subtitle, titleW),
                    x + 26, y + 16, TEXT_MUTED, false);
        }
        // Закрыть.
        int cx = x + w - 14;
        int cy = y + 4;
        boolean overClose = mouseX >= cx && mouseX < cx + 10 && mouseY >= cy && mouseY < cy + 10;
        context.drawText(this.textRenderer, "x", cx + 2, cy + 1, overClose ? 0xFFFFFFFF : TEXT_MUTED, false);
        this.hits.add(new Hit(cx, cy, 10, 10, () -> {
            click();
            this.openQuest = null;
        }));
        context.fill(x + 4, y + 27, x + w - 4, y + 28, PANEL_LINE);

        // Кнопка награды внизу.
        boolean claim = p.canClaim(q);
        int footer = claim ? 24 : 0;

        int bodyTop = y + 31;
        int bodyBottom = y + h - 4 - footer;
        int bodyX = x + 8;
        int bodyW = w - 16;

        context.enableScissor(x, bodyTop, x + w, bodyBottom);
        int cyBody = bodyTop - this.detailScroll;

        // Описание.
        for (String paragraph : q.description) {
            if (paragraph.isEmpty()) {
                cyBody += 5;
                continue;
            }
            for (OrderedText line : this.textRenderer.wrapLines(Text.literal(paragraph), bodyW)) {
                context.drawText(this.textRenderer, line, bodyX, cyBody, 0xFFD9CCEC, false);
                cyBody += 10;
            }
            cyBody += 3;
        }

        // Задачи.
        cyBody += 4;
        context.drawText(this.textRenderer, Text.literal("Задачи"), bodyX, cyBody, ACCENT, true);
        cyBody += 13;
        boolean unlocked = p.isUnlocked(q);
        boolean completed = p.isCompleted(q);
        for (int i = 0; i < q.tasks.size(); i++) {
            QuestBook.Task task = q.tasks.get(i);
            int value = Math.min(p.get(q.id, i), task.target());
            boolean done = completed || value >= task.target();
            context.drawItem(taskIcon(task), bodyX, cyBody);

            String status = done ? "✔" : value + "/" + task.target();
            int statusW = this.textRenderer.getWidth(status);

            String action = null;
            if (!done && unlocked) {
                if ("checkmark".equals(task.type)) {
                    action = "Отметить";
                } else if ("item".equals(task.type) && task.consume) {
                    action = "Сдать";
                }
            }
            int buttonW = action == null ? 0 : this.textRenderer.getWidth(action) + 10;

            int textW = bodyW - 22 - statusW - 6 - (buttonW > 0 ? buttonW + 4 : 0);
            List<OrderedText> lines = this.textRenderer.wrapLines(Text.literal(taskTitle(task)), Math.max(40, textW));
            int lineY = cyBody + (lines.size() == 1 ? 4 : 0);
            for (OrderedText line : lines) {
                context.drawText(this.textRenderer, line, bodyX + 20, lineY, done ? TEXT_DONE : TEXT, false);
                lineY += 10;
            }
            int rowH = Math.max(18, lines.size() * 10 + 2);

            int sx = bodyX + bodyW - statusW - (buttonW > 0 ? buttonW + 4 : 0);
            context.drawText(this.textRenderer, status, sx, cyBody + 4, done ? TEXT_DONE : TEXT_MUTED, false);

            if (action != null) {
                int bx = bodyX + bodyW - buttonW;
                int by = cyBody + 1;
                final int taskIndex = i;
                final String act = "checkmark".equals(task.type) ? "check" : "submit";
                drawButton(context, bx, by, buttonW, 14, action, mouseX, mouseY,
                        by >= bodyTop && by + 14 <= bodyBottom, () -> EuphoriaRealmClient.sendAction(act, q.id, taskIndex));
            }
            cyBody += rowH + 2;
        }
        if (!unlocked) {
            context.drawText(this.textRenderer, Text.literal("Квест закрыт: сначала выполните предыдущие."),
                    bodyX, cyBody, TEXT_MUTED, false);
            cyBody += 12;
        }

        // Награды.
        if (!q.rewards.isEmpty()) {
            cyBody += 4;
            context.drawText(this.textRenderer, Text.literal("Награды"), bodyX, cyBody, ACCENT, true);
            cyBody += 13;
            for (QuestBook.Reward reward : q.rewards) {
                if ("xp".equals(reward.type)) {
                    context.drawItem(new ItemStack(Items.EXPERIENCE_BOTTLE), bodyX, cyBody);
                    context.drawText(this.textRenderer, reward.amount + " опыта", bodyX + 20, cyBody + 4, TEXT, false);
                } else {
                    ItemStack stack = icon(reward.item);
                    context.drawItem(stack, bodyX, cyBody);
                    Text name = stack.getName().copy().append(Text.literal(reward.count > 1 ? " x" + reward.count : ""));
                    context.drawText(this.textRenderer, name, bodyX + 20, cyBody + 4, TEXT, false);
                }
                cyBody += 18;
            }
            if (p.claimed.contains(q.id)) {
                context.drawText(this.textRenderer, Text.literal("Награда получена"), bodyX, cyBody + 2, TEXT_DONE, false);
                cyBody += 14;
            }
        }
        context.disableScissor();

        this.detailContentH = cyBody + this.detailScroll - bodyTop;
        int maxScroll = Math.max(0, this.detailContentH - (bodyBottom - bodyTop));
        this.detailScroll = Math.max(0, Math.min(this.detailScroll, maxScroll));
        if (maxScroll > 0) {
            // Полоса прокрутки.
            int trackH = bodyBottom - bodyTop;
            int thumbH = Math.max(10, trackH * trackH / this.detailContentH);
            int thumbY = bodyTop + (trackH - thumbH) * this.detailScroll / maxScroll;
            context.fill(x + w - 4, bodyTop, x + w - 2, bodyBottom, 0x40FFFFFF);
            context.fill(x + w - 4, thumbY, x + w - 2, thumbY + thumbH, ACCENT);
        }

        if (claim) {
            int bw = 120;
            drawButton(context, x + (w - bw) / 2, y + h - 22, bw, 16, "Получить награду", mouseX, mouseY, true,
                    () -> EuphoriaRealmClient.sendAction("claim", q.id, 0));
        }
    }

    private void drawButton(DrawContext context, int x, int y, int w, int h, String label,
                            int mouseX, int mouseY, boolean clickable, Runnable action) {
        boolean over = clickable && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        context.fill(x, y, x + w, y + h, BUTTON_BORDER);
        context.fill(x + 1, y + 1, x + w - 1, y + h - 1, over ? BUTTON_HOVER : BUTTON);
        context.fill(x + 1, y + 1, x + w - 1, y + 2, 0x60FFFFFF);
        int tw = this.textRenderer.getWidth(label);
        context.drawText(this.textRenderer, label, x + (w - tw) / 2, y + (h - 8) / 2, 0xFFFFFFFF, true);
        if (clickable) {
            this.hits.add(new Hit(x, y, w, h, () -> {
                click();
                action.run();
            }));
        }
    }

    private static ItemStack taskIcon(QuestBook.Task task) {
        if (task.icon != null) {
            return icon(task.icon);
        }
        return switch (task.type) {
            case "item" -> icon(task.item);
            case "kill" -> new ItemStack(Items.IRON_SWORD);
            case "location" -> new ItemStack(Items.COMPASS);
            default -> new ItemStack(Items.WRITABLE_BOOK);
        };
    }

    private static String taskTitle(QuestBook.Task task) {
        if (task.title != null && !task.title.isEmpty()) {
            return task.title;
        }
        return switch (task.type) {
            case "item" -> (task.consume ? "Сдать: " : "Добыть: ") + icon(task.item).getName().getString()
                    + (task.count > 1 ? " x" + task.count : "");
            case "kill" -> {
                Identifier id = task.entity == null ? null : Identifier.tryParse(task.entity);
                String name = id == null ? "?" : Registries.ENTITY_TYPE.getOptionalValue(id)
                        .map(EntityType::getName).map(Text::getString).orElse(task.entity);
                yield "Победить: " + name + (task.count > 1 ? " x" + task.count : "");
            }
            case "location" -> "Добраться до места";
            default -> "Отметить выполнение";
        };
    }

    private void click() {
        if (this.client != null) {
            this.client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    // ================================================================== ввод

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        this.pressed = true;
        this.dragged = false;
        this.pressX = this.mouseX;
        this.pressY = this.mouseY;
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (!this.pressed || this.openQuest != null) {
            return true;
        }
        if (Math.abs(this.mouseX - this.pressX) + Math.abs(this.mouseY - this.pressY) > 3) {
            this.dragged = true;
        }
        if (this.dragged && this.pressX >= canvasX()) {
            this.panX += deltaX / this.zoom;
            this.panY += deltaY / this.zoom;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        boolean wasDrag = this.dragged;
        this.pressed = false;
        this.dragged = false;
        if (wasDrag) {
            return true;
        }
        double mx = this.mouseX;
        double my = this.mouseY;

        // Сначала кнопки и строки (последние добавленные - сверху).
        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit hit = this.hits.get(i);
            if (hit.contains(mx, my)) {
                hit.action().run();
                return true;
            }
        }

        if (this.openQuest != null) {
            // Клик вне окна закрывает его.
            int w = detailW();
            int h = detailH();
            int x = (this.width - w) / 2;
            int y = (this.height - h) / 2;
            if (mx < x || mx >= x + w || my < y || my >= y + h) {
                this.openQuest = null;
            }
            return true;
        }

        QuestBook.Chapter chapter = chapter();
        if (chapter != null && mx >= canvasX() && my < this.height - STATUS_H) {
            for (int i = chapter.quests.size() - 1; i >= 0; i--) {
                QuestBook.Quest q = chapter.quests.get(i);
                if (isOverNode(q, mx, my)) {
                    click();
                    this.openQuest = q;
                    this.detailScroll = 0;
                    return true;
                }
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.openQuest != null) {
            this.detailScroll -= (int) Math.round(verticalAmount * 12);
            this.detailScroll = Math.max(0, this.detailScroll);
            return true;
        }
        if (mouseX < panelW()) {
            this.listScroll -= (int) Math.round(verticalAmount * ROW);
            this.listScroll = Math.max(0, this.listScroll);
            return true;
        }
        // Масштаб вокруг курсора.
        float old = this.zoom;
        float next = (float) Math.max(0.5, Math.min(2.0, old * (verticalAmount > 0 ? 1.15 : 1 / 1.15)));
        if (next != old) {
            double wx = (mouseX - canvasCenterX()) / old - this.panX;
            double wy = (mouseY - canvasCenterY()) / old - this.panY;
            this.zoom = next;
            this.panX = (mouseX - canvasCenterX()) / next - wx;
            this.panY = (mouseY - canvasCenterY()) / next - wy;
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (EuphoriaRealmClient.openQuests.matchesKey(input)) {
            if (this.openQuest != null) {
                this.openQuest = null;
            } else {
                this.close();
            }
            return true;
        }
        return super.keyPressed(input);
    }
}
