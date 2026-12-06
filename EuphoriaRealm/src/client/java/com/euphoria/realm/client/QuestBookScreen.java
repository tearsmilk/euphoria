package com.euphoria.realm.client;

import com.euphoria.realm.quest.PlayerProgress;
import com.euphoria.realm.quest.QuestBook;
import net.minecraft.client.gl.RenderPipelines;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Книга квестов в духе FTB Quests, оформленная в RPG-стиле.
 *
 * <p>Книга рисуется в собственном масштабе (на одну ступень мельче масштаба
 * интерфейса игры), поэтому вся отрисовка и ввод идут в "виртуальных"
 * координатах: экранные делятся на {@link #uiScale()}.
 *
 * <p>Режим редактора (кнопка с пером в шапке): ПКМ по полю - новый квест,
 * ПКМ по квесту или главе - меню, квесты перетаскиваются мышью.
 */
public class QuestBookScreen extends Screen {

    private static final int TEXT = 0xFFF2EAFF;
    private static final int TEXT_MUTED = 0xFFA898BE;
    private static final int TEXT_DONE = 0xFF8BE6A2;
    private static final int TITLE = 0xFFF2D27E;
    private static final int GRID_DOT = 0x18FFFFFF;
    private static final int ROW_HOVER = 0x30F2D27E;
    private static final int ROW_SELECTED = 0x60804AC8;

    private static final int LINE_LOCKED = 0xFF3A3346;
    private static final int LINE_OPEN = 0xFFC9A24A;
    private static final int LINE_DONE = 0xFF6FCF7F;

    private static final int GRID = 26;
    private static final int NODE = 20;
    private static final int ROW = 16;
    private static final int STATUS_H = 12;
    private static final int MARGIN = 6;
    private static final int FRAME = 5;
    /** Отступ перед заголовком новой группы глав. */
    private static final int GROUP_GAP = 6;
    /** Высота строки-заголовка группы. */
    private static final int GROUP_H = 13;

    // ------------------------------------------------------------------ состояние

    private String chapterId;
    private double panX;
    private double panY;
    private float zoom = 1.0F;
    private int listScroll;
    private int listMaxScroll;
    /** Свёрнутые группы глав (по тексту группы). */
    private final java.util.Set<String> collapsedGroups = new java.util.HashSet<>();

    private QuestBook.Quest openQuest;
    private int detailScroll;
    private int detailMaxScroll;

    /** Координаты мыши в виртуальном масштабе книги. */
    private double mouseX;
    private double mouseY;
    private boolean pressed;
    private int pressButton;
    private boolean dragged;
    private double pressX;
    private double pressY;

    // редактор
    private boolean editMode;
    private QuestBook.Quest movingQuest;
    private double movingStartX;
    private double movingStartY;
    /** Квест, которому сейчас добавляется зависимость (ждём клик по другому квесту). */
    private QuestBook.Quest linkFrom;
    private Menu menu;
    private String confirmKey;

    private final List<Hit> hits = new ArrayList<>();

    private record Hit(int x, int y, int w, int h, Runnable action) {
        boolean contains(double mx, double my) {
            return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
        }
    }

    private record MenuItem(String label, Runnable action) {
    }

    private record Menu(int x, int y, List<MenuItem> items) {
    }

    public QuestBookScreen() {
        super(Text.translatable("screen.euphoriarealm.quests"));
    }

    /** Глава, созданная в редакторе и ещё не пришедшая с сервера. */
    private String pendingChapterId;

    @Override
    protected void init() {
        if (this.pendingChapterId != null) {
            return;
        }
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
        if (this.linkFrom != null) {
            this.linkFrom = EuphoriaRealmClient.book.findQuest(this.linkFrom.id);
        }
        this.movingQuest = null;
        if (this.pendingChapterId != null) {
            for (QuestBook.Chapter c : EuphoriaRealmClient.book.chapters) {
                if (c.id.equals(this.pendingChapterId)) {
                    this.pendingChapterId = null;
                    selectChapter(c);
                    return;
                }
            }
            return;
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

    // ================================================================== масштаб и раскладка

    /** Книга на одну ступень мельче масштаба интерфейса (но не мельче 2). */
    private float uiScale() {
        if (this.client == null) {
            return 1.0F;
        }
        int actual = Math.max(1, this.client.getWindow().getScaleFactor());
        int target = actual <= 2 ? actual : Math.max(2, actual - 1);
        return target / (float) actual;
    }

    private int vw() {
        return (int) (this.width / uiScale());
    }

    private int vh() {
        return (int) (this.height / uiScale());
    }

    private int left() {
        return MARGIN + FRAME;
    }

    private int top() {
        return MARGIN + FRAME;
    }

    private int right() {
        return vw() - MARGIN - FRAME;
    }

    private int bottom() {
        return vh() - MARGIN - FRAME;
    }

    private int panelW() {
        return Math.max(96, Math.min(140, (right() - left()) / 4));
    }

    private int canvasX0() {
        return left() + panelW() + 2;
    }

    private int canvasY1() {
        return bottom() - STATUS_H;
    }

    private int canvasCenterX() {
        return (canvasX0() + right()) / 2;
    }

    private int canvasCenterY() {
        return (top() + canvasY1()) / 2;
    }

    private int nodeX(QuestBook.Quest q) {
        return (int) Math.round(canvasCenterX() + (q.x * GRID + this.panX) * this.zoom);
    }

    private int nodeY(QuestBook.Quest q) {
        return (int) Math.round(canvasCenterY() + (q.y * GRID + this.panY) * this.zoom);
    }

    private int nodeR(QuestBook.Quest q) {
        return Math.max(5, Math.round(NODE * (float) q.size * this.zoom / 2.0F));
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

    QuestBook.Chapter chapter() {
        for (QuestBook.Chapter chapter : EuphoriaRealmClient.book.chapters) {
            if (chapter.id.equals(this.chapterId)) {
                return chapter;
            }
        }
        return null;
    }

    void selectChapter(QuestBook.Chapter chapter) {
        this.chapterId = chapter.id;
        this.openQuest = null;
        this.linkFrom = null;
        this.zoom = 1.0F;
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

    /** Выбрать главу после сохранения в редакторе (она может прийти с сервера позже). */
    void selectChapterId(String id) {
        for (QuestBook.Chapter c : EuphoriaRealmClient.book.chapters) {
            if (c.id.equals(id)) {
                this.chapterId = id;
                return;
            }
        }
        this.pendingChapterId = id;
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

    static ItemStack icon(String id) {
        Identifier identifier = id == null ? null : Identifier.tryParse(id);
        if (identifier == null) {
            return new ItemStack(Items.PAPER);
        }
        Item item = Registries.ITEM.get(identifier);
        return new ItemStack(item == Items.AIR ? Items.BARRIER : item);
    }

    // ================================================================== отрисовка

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(0, 0, this.width, this.height, 0xA0000000);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        float s = uiScale();
        int mx = (int) (mouseX / s);
        int my = (int) (mouseY / s);
        this.mouseX = mouseX / s;
        this.mouseY = mouseY / s;
        this.hits.clear();

        context.getMatrices().pushMatrix();
        context.getMatrices().scale(s, s);
        renderBook(context, mx, my);
        context.getMatrices().popMatrix();
    }

    private void renderBook(DrawContext context, int mx, int my) {
        Rpg.frame(context, MARGIN, MARGIN, vw() - MARGIN * 2, vh() - MARGIN * 2);

        if (EuphoriaRealmClient.book.chapters.isEmpty() && !this.editMode) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Нет данных о квестах. На сервере не установлен EuphoriaRealm?"),
                    vw() / 2, vh() / 2 - 4, TEXT_MUTED);
            renderChapterList(context, mx, my);
            return;
        }

        QuestBook.Quest hovered = renderCanvas(context, mx, my);
        renderChapterList(context, mx, my);
        renderStatusBar(context);

        if (this.openQuest != null) {
            context.createNewRootLayer();
            renderDetail(context, mx, my);
        } else if (this.menu != null) {
            context.createNewRootLayer();
            renderMenu(context, mx, my);
        } else if (hovered != null) {
            context.createNewRootLayer();
            List<Text> lines = new ArrayList<>();
            lines.add(Text.literal(hovered.title.isEmpty() ? hovered.id : hovered.title));
            if (!hovered.subtitle.isEmpty()) {
                lines.add(Text.literal(hovered.subtitle));
            }
            State st = state(hovered);
            lines.add(Text.literal(stateLabel(st)));
            if (this.editMode) {
                lines.add(Text.literal(hovered.id));
            }
            renderTooltip(context, lines, new int[]{TITLE, TEXT_MUTED, stateColor(st), TEXT_MUTED}, mx, my);
        }
    }

    private void renderTooltip(DrawContext context, List<Text> lines, int[] colors, int mx, int my) {
        int w = 0;
        for (Text line : lines) {
            w = Math.max(w, this.textRenderer.getWidth(line));
        }
        w += 10;
        int h = lines.size() * 10 + 6;
        int x = Math.min(mx + 10, vw() - w - 2);
        int y = Math.min(my + 4, vh() - h - 2);
        Rpg.smallFrame(context, x, y, w, h);
        int ty = y + 4;
        for (int i = 0; i < lines.size(); i++) {
            int color = i < colors.length ? colors[i] : TEXT;
            context.drawText(this.textRenderer, lines.get(i), x + 5, ty, color, true);
            ty += 10;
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
            case OPEN -> TITLE;
            case PROGRESS -> 0xFFE6C35C;
            case DONE, CLAIM -> TEXT_DONE;
        };
    }

    // ------------------------------------------------------------------ холст

    private QuestBook.Quest renderCanvas(DrawContext context, int mx, int my) {
        QuestBook.Chapter chapter = chapter();
        int x0 = canvasX0();
        int y0 = top();
        int x1 = right();
        int y1 = canvasY1();
        context.enableScissor(x0, y0, x1, y1);

        int step = Math.max(8, Math.round(GRID * this.zoom));
        int offX = Math.floorMod((int) Math.round(canvasCenterX() + this.panX * this.zoom), step);
        int offY = Math.floorMod((int) Math.round(canvasCenterY() + this.panY * this.zoom), step);
        for (int gx = x0 - step + offX; gx < x1; gx += step) {
            for (int gy = y0 - step + offY; gy < y1; gy += step) {
                context.fill(gx, gy, gx + 1, gy + 1, GRID_DOT);
            }
        }

        QuestBook.Quest hovered = null;
        if (chapter != null) {
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(x0 + 8, y0 + 6);
            context.getMatrices().scale(2.0F, 2.0F);
            context.drawText(this.textRenderer, chapter.title, 0, 0, 0x30F2D27E, false);
            context.getMatrices().popMatrix();

            renderDecor(context, chapter);

            Map<String, QuestBook.Quest> byId = new HashMap<>();
            for (QuestBook.Quest q : chapter.quests) {
                byId.put(q.id, q);
            }
            PlayerProgress p = EuphoriaRealmClient.progress;
            int thickness = Math.max(2, Math.round(2.5F * this.zoom));
            for (QuestBook.Quest q : chapter.quests) {
                for (String depId : q.dependencies) {
                    QuestBook.Quest dep = byId.get(depId);
                    if (dep == null) {
                        continue;
                    }
                    int color = !p.completed.contains(depId) ? LINE_LOCKED
                            : p.isCompleted(q) ? LINE_DONE : LINE_OPEN;
                    drawLine(context, nodeX(dep), nodeY(dep), nodeX(q), nodeY(q), thickness + 2, Rpg.OUTLINE);
                    drawLine(context, nodeX(dep), nodeY(dep), nodeX(q), nodeY(q), thickness, color);
                }
            }
            // Линия-подсказка при добавлении зависимости.
            if (this.linkFrom != null && byId.containsKey(this.linkFrom.id)) {
                drawLine(context, nodeX(this.linkFrom), nodeY(this.linkFrom), mx, my, 2, 0xAAF2D27E);
            }

            boolean canHover = this.openQuest == null && this.menu == null
                    && mx >= x0 && mx < x1 && my >= y0 && my < y1;
            for (QuestBook.Quest q : chapter.quests) {
                boolean over = canHover && isOverNode(q, mx, my);
                drawNode(context, q, over || q == this.linkFrom);
                if (over) {
                    hovered = q;
                }
            }

            if (chapter.quests.isEmpty() && this.editMode) {
                context.drawCenteredTextWithShadow(this.textRenderer,
                        Text.literal("ПКМ по полю - создать квест"), canvasCenterX(), canvasCenterY() - 4, TEXT_MUTED);
            }
        }

        context.disableScissor();
        return hovered;
    }

    private boolean isOverNode(QuestBook.Quest q, double mx, double my) {
        int r = nodeR(q);
        return Math.abs(mx - nodeX(q)) <= r && Math.abs(my - nodeY(q)) <= r;
    }

    private QuestBook.Quest nodeAt(double mx, double my) {
        QuestBook.Chapter chapter = chapter();
        if (chapter == null || mx < canvasX0() || mx >= right() || my < top() || my >= canvasY1()) {
            return null;
        }
        for (int i = chapter.quests.size() - 1; i >= 0; i--) {
            QuestBook.Quest q = chapter.quests.get(i);
            if (isOverNode(q, mx, my)) {
                return q;
            }
        }
        return null;
    }

    private void drawNode(DrawContext context, QuestBook.Quest q, boolean hovered) {
        State s = state(q);
        int cx = nodeX(q);
        int cy = nodeY(q);
        int r = nodeR(q);

        Rpg.Metal metal = switch (s) {
            case LOCKED -> Rpg.IRON;
            case OPEN, PROGRESS -> Rpg.BRONZE;
            case DONE, CLAIM -> Rpg.GOLDEN;
        };
        if (hovered) {
            metal = Rpg.SILVER;
        }
        int gem = switch (s) {
            case LOCKED -> 0xFF4A4458;
            case OPEN -> 0xFFB06CFF;
            case PROGRESS -> 0xFFFFB13C;
            case DONE -> 0xFF5CE67A;
            case CLAIM -> (System.currentTimeMillis() / 350) % 2 == 0 ? 0xFFFFF08A : 0xFF5CE67A;
        };
        int fillTop = s == State.LOCKED ? 0xFF1C1626 : s == State.DONE || s == State.CLAIM ? 0xFF1F3A26 : 0xFF2E1D48;
        int fillBottom = s == State.LOCKED ? 0xFF120E1A : s == State.DONE || s == State.CLAIM ? 0xFF10200F : 0xFF1A0F2C;

        Rpg.node(context, q.shape, cx, cy, r, metal, fillTop, fillBottom, gem);

        int inner = r - Math.max(2, r / 5) - 1;
        float itemScale = Math.max(0.45F, inner * 2 / 16.0F * 0.8F);
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(cx, cy);
        context.getMatrices().scale(itemScale, itemScale);
        context.drawItem(icon(q.icon), -8, -8);
        context.getMatrices().popMatrix();

        if (s == State.LOCKED) {
            Rpg.shape(context, q.shape, cx, cy, inner, 0x9910081A);
        }
    }

    // ------------------------------------------------------------------ фон и зоны

    /** Экранные координаты точки сетки (как {@link #nodeX}, но для любой клетки). */
    private int gridX(double gx) {
        return (int) Math.round(canvasCenterX() + (gx * GRID + this.panX) * this.zoom);
    }

    private int gridY(double gy) {
        return (int) Math.round(canvasCenterY() + (gy * GRID + this.panY) * this.zoom);
    }

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    private static int parseColor(String s) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        String t = s.startsWith("#") ? s.substring(1) : s;
        try {
            long v = Long.parseLong(t, 16);
            return t.length() <= 6 ? (0xFF000000 | (int) v) : (int) v;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Фон холста главы и оформленные зоны. Рисуется под связями и узлами. */
    private void renderDecor(DrawContext ctx, QuestBook.Chapter ch) {
        int cx0 = canvasX0();
        int cy0 = top();
        int cx1 = right();
        int cy1 = canvasY1();
        if (ch.background != null) {
            QuestBook.Background bg = ch.background;
            if ("texture".equals(bg.type) && bg.texture != null && !bg.texture.isEmpty()) {
                drawTextureFaint(ctx, bg.texture, cx0, cy0, cx1, cy1, bg.alpha);
            } else if (bg.item != null && !bg.item.isEmpty()) {
                drawItemWatermark(ctx, bg.item, cx0, cy0, cx1, cy1, bg.alpha, bg.tile);
            }
        }
        for (QuestBook.Region reg : ch.regions) {
            int rx0 = gridX(reg.x);
            int ry0 = gridY(reg.y);
            int rx1 = gridX(reg.x + reg.w);
            int ry1 = gridY(reg.y + reg.h);
            if (rx1 <= cx0 || rx0 >= cx1 || ry1 <= cy0 || ry0 >= cy1) {
                continue; // зона вне видимой области
            }
            int fill = parseColor(reg.fill);
            if ((fill >>> 24) != 0) {
                ctx.fill(rx0, ry0, rx1, ry1, fill);
            }
            if (reg.bgTexture != null && !reg.bgTexture.isEmpty()) {
                drawTextureFaint(ctx, reg.bgTexture, rx0, ry0, rx1, ry1, reg.alpha);
            } else if (reg.bgItem != null && !reg.bgItem.isEmpty()) {
                drawItemWatermark(ctx, reg.bgItem, rx0, ry0, rx1, ry1, reg.alpha, 2.0);
            }
            if (reg.borderItem != null && !reg.borderItem.isEmpty()) {
                drawItemBorder(ctx, reg.borderItem, rx0, ry0, rx1, ry1);
            }
            if (reg.title != null && !reg.title.isEmpty()) {
                ctx.drawText(this.textRenderer, Text.literal(reg.title), rx0 + 6, ry0 + 4, 0xC0F2D27E, true);
            }
        }
    }

    private void drawItemAt(DrawContext ctx, ItemStack st, int cx, int cy, float scale) {
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(cx, cy);
        ctx.getMatrices().scale(scale, scale);
        ctx.drawItem(st, -8, -8);
        ctx.getMatrices().popMatrix();
    }

    /** Замостить область айтемом и притушить вуалью - водяной знак. */
    private void drawItemWatermark(DrawContext ctx, String itemId, int x0, int y0, int x1, int y1,
                                   float alpha, double tileCells) {
        if (x1 <= x0 || y1 <= y0) {
            return;
        }
        ItemStack st = icon(itemId);
        if (st.isEmpty()) {
            return;
        }
        int clipX0 = Math.max(canvasX0(), x0);
        int clipY0 = Math.max(top(), y0);
        int clipX1 = Math.min(right(), x1);
        int clipY1 = Math.min(canvasY1(), y1);
        if (clipX1 <= clipX0 || clipY1 <= clipY0) {
            return;
        }
        int tile = Math.max(16, (int) Math.round(tileCells * GRID * this.zoom));
        float sc = tile / 16.0F;
        ctx.enableScissor(clipX0, clipY0, clipX1, clipY1);
        for (int yy = y0; yy < y1; yy += tile) {
            for (int xx = x0; xx < x1; xx += tile) {
                drawItemAt(ctx, st, xx + tile / 2, yy + tile / 2, sc);
            }
        }
        ctx.disableScissor();
        int veilA = Math.round((1.0F - clamp01(alpha)) * 255.0F) & 0xFF;
        ctx.fill(clipX0, clipY0, clipX1, clipY1, (veilA << 24) | 0x120A1E);
    }

    /** Рамка из айтема по периметру зоны (например, пшеница вокруг «пивной» ветки). */
    private void drawItemBorder(DrawContext ctx, String itemId, int x0, int y0, int x1, int y1) {
        ItemStack st = icon(itemId);
        if (st.isEmpty() || x1 <= x0 || y1 <= y0) {
            return;
        }
        int size = Math.max(10, (int) Math.round(0.9 * GRID * this.zoom));
        float sc = size / 16.0F;
        for (int x = x0; x <= x1 - size; x += size) {
            drawItemAt(ctx, st, x + size / 2, y0 + size / 2, sc);
            drawItemAt(ctx, st, x + size / 2, y1 - size / 2, sc);
        }
        for (int y = y0 + size; y <= y1 - size; y += size) {
            drawItemAt(ctx, st, x0 + size / 2, y + size / 2, sc);
            drawItemAt(ctx, st, x1 - size / 2, y + size / 2, sc);
        }
    }

    private void drawTextureFaint(DrawContext ctx, String texId, int x0, int y0, int x1, int y1, float alpha) {
        Identifier id = Identifier.tryParse(texId);
        if (id == null || x1 <= x0 || y1 <= y0) {
            return;
        }
        int a = Math.round(clamp01(alpha) * 255.0F) & 0xFF;
        int color = (a << 24) | 0xFFFFFF;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, x0, y0, 0.0F, 0.0F,
                x1 - x0, y1 - y0, 128, 128, 128, 128, color);
    }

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

    private int listTop() {
        return top() + 18;
    }

    private void renderChapterList(DrawContext context, int mx, int my) {
        int x0 = left();
        int w = panelW();
        context.fill(x0, top(), x0 + w, bottom(), 0x40000000);
        Rpg.vline(context, x0 + w, top(), bottom());

        context.drawText(this.textRenderer, Text.literal("Книга квестов"), x0 + 4, top() + 5, TITLE, true);

        // Кнопка режима редактора.
        int bx = x0 + w - 16;
        int by = top() + 2;
        boolean overEdit = this.menu == null && this.openQuest == null
                && mx >= bx && mx < bx + 14 && my >= by && my < by + 13;
        Rpg.button(context, bx, by, 14, 13, overEdit || this.editMode, true);
        context.drawText(this.textRenderer, "✎", bx + 4, by + 3, this.editMode ? TITLE : TEXT, true);
        if (this.menu == null && this.openQuest == null) {
            this.hits.add(new Hit(bx, by, 14, 13, () -> {
                click();
                this.editMode = !this.editMode;
                this.linkFrom = null;
            }));
        }
        Rpg.hline(context, x0 + 2, x0 + w - 2, top() + 16);

        int listTop = listTop();
        int listBottom = bottom();
        context.enableScissor(x0, listTop, x0 + w, listBottom);
        int y = listTop + 2 - this.listScroll;
        String group = null;
        boolean groupCollapsed = false;
        boolean placed = false;
        PlayerProgress p = EuphoriaRealmClient.progress;
        boolean interactive = this.menu == null && this.openQuest == null;
        for (QuestBook.Chapter chapter : EuphoriaRealmClient.book.chapters) {
            boolean hasGroup = !chapter.group.isEmpty();
            if (hasGroup && !chapter.group.equals(group)) {
                group = chapter.group;
                if (placed) {
                    y += GROUP_GAP;
                }
                groupCollapsed = this.collapsedGroups.contains(group);
                boolean overHdr = interactive && mx >= x0 && mx < x0 + w
                        && my >= Math.max(y, listTop) && my < listBottom && my < y + GROUP_H;
                String caret = groupCollapsed ? "▸ " : "▾ ";
                context.drawText(this.textRenderer,
                        caret + this.textRenderer.trimToWidth(group, w - 16), x0 + 4, y + 4,
                        overHdr ? TEXT : TEXT_MUTED, false);
                if (interactive) {
                    int hy = Math.max(y, listTop);
                    int hh = Math.min(y + GROUP_H, listBottom) - hy;
                    if (hh > 0) {
                        final String g = group;
                        this.hits.add(new Hit(x0, hy, w, hh, () -> {
                            click();
                            toggleGroup(g);
                        }));
                    }
                }
                y += GROUP_H;
                placed = true;
            }
            if (hasGroup && groupCollapsed) {
                continue;
            }
            boolean selected = chapter.id.equals(this.chapterId);
            boolean over = interactive && mx >= x0 && mx < x0 + w && my >= listTop && my < listBottom
                    && my >= y && my < y + ROW;
            if (selected) {
                context.fill(x0 + 1, y, x0 + w - 1, y + ROW, ROW_SELECTED);
                context.fill(x0 + 1, y, x0 + 2, y + ROW, Rpg.GOLD);
            } else if (over) {
                context.fill(x0 + 1, y, x0 + w - 1, y + ROW, ROW_HOVER);
            }
            context.getMatrices().pushMatrix();
            context.getMatrices().translate(x0 + 4, y + 2);
            context.getMatrices().scale(0.75F, 0.75F);
            context.drawItem(icon(chapter.icon), 0, 0);
            context.getMatrices().popMatrix();

            int done = 0;
            for (QuestBook.Quest q : chapter.quests) {
                if (p.isCompleted(q)) {
                    done++;
                }
            }
            boolean finished = !chapter.quests.isEmpty() && done == chapter.quests.size();
            String title = this.textRenderer.trimToWidth(chapter.title, w - 22);
            context.drawText(this.textRenderer, title, x0 + 18, y + 4, finished ? TEXT_DONE : TEXT, true);

            if (interactive) {
                int rowTop = Math.max(y, listTop);
                int rowH = Math.min(y + ROW, listBottom) - rowTop;
                if (rowH > 0) {
                    this.hits.add(new Hit(x0, rowTop, w, rowH, () -> {
                        click();
                        selectChapter(chapter);
                    }));
                }
            }
            y += ROW;
            placed = true;
        }

        if (this.editMode) {
            y += 2;
            boolean over = interactive && mx >= x0 + 3 && mx < x0 + w - 3 && my >= y && my < y + 13
                    && my >= listTop && my < listBottom;
            Rpg.button(context, x0 + 3, y, w - 6, 13, over, true);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("+ Новая глава"),
                    x0 + w / 2, y + 3, TEXT);
            if (interactive) {
                this.hits.add(new Hit(x0 + 3, y, w - 6, 13, () -> {
                    click();
                    newChapter();
                }));
            }
            y += 15;
        }
        context.disableScissor();

        int contentH = y + this.listScroll - listTop;
        this.listMaxScroll = Math.max(0, contentH - (listBottom - listTop));
        this.listScroll = Math.max(0, Math.min(this.listScroll, this.listMaxScroll));
    }

    private void toggleGroup(String group) {
        if (!this.collapsedGroups.remove(group)) {
            this.collapsedGroups.add(group);
        }
    }

    private QuestBook.Chapter chapterAt(double mx, double my) {
        int x0 = left();
        int w = panelW();
        if (mx < x0 || mx >= x0 + w || my < listTop() || my >= bottom()) {
            return null;
        }
        int y = listTop() + 2 - this.listScroll;
        String group = null;
        boolean groupCollapsed = false;
        boolean placed = false;
        for (QuestBook.Chapter chapter : EuphoriaRealmClient.book.chapters) {
            boolean hasGroup = !chapter.group.isEmpty();
            if (hasGroup && !chapter.group.equals(group)) {
                group = chapter.group;
                if (placed) {
                    y += GROUP_GAP;
                }
                groupCollapsed = this.collapsedGroups.contains(group);
                y += GROUP_H;
                placed = true;
            }
            if (hasGroup && groupCollapsed) {
                continue;
            }
            if (my >= y && my < y + ROW) {
                return chapter;
            }
            y += ROW;
            placed = true;
        }
        return null;
    }

    private void renderStatusBar(DrawContext context) {
        int x0 = canvasX0();
        int y0 = canvasY1();
        Rpg.hline(context, x0, right(), y0);
        QuestBook.Chapter chapter = chapter();
        String left;
        String hint;
        if (this.editMode) {
            left = "Редактор";
            hint = this.linkFrom != null
                    ? "Выберите квест, который нужно выполнить раньше (ПКМ - отмена)"
                    : "ПКМ - меню, перетаскивание квеста - перенос";
        } else {
            int done = 0;
            int total = chapter == null ? 0 : chapter.quests.size();
            if (chapter != null) {
                for (QuestBook.Quest q : chapter.quests) {
                    if (EuphoriaRealmClient.progress.isCompleted(q)) {
                        done++;
                    }
                }
            }
            left = "Выполнено: " + done + "/" + total;
            hint = "ЛКМ - квест, перетаскивание - сдвиг, колесо - масштаб";
        }
        context.drawText(this.textRenderer, left, x0 + 4, y0 + 3, this.editMode ? TITLE : TEXT_MUTED, false);
        int hw = this.textRenderer.getWidth(hint);
        if (x0 + 4 + this.textRenderer.getWidth(left) + 10 + hw < right() - 4) {
            context.drawText(this.textRenderer, hint, right() - 4 - hw, y0 + 3, TEXT_MUTED, false);
        }
    }

    // ------------------------------------------------------------------ контекстное меню

    private void openMenu(double mx, double my, List<MenuItem> items) {
        this.menu = new Menu((int) mx, (int) my, items);
    }

    private void renderMenu(DrawContext context, int mx, int my) {
        Menu m = this.menu;
        int w = 0;
        for (MenuItem item : m.items()) {
            w = Math.max(w, this.textRenderer.getWidth(item.label()));
        }
        w += 14;
        int h = m.items().size() * 12 + 6;
        int x = Math.min(m.x(), vw() - w - 4);
        int y = Math.min(m.y(), vh() - h - 4);
        Rpg.smallFrame(context, x, y, w, h);
        int iy = y + 3;
        for (MenuItem item : m.items()) {
            boolean over = mx >= x + 2 && mx < x + w - 2 && my >= iy && my < iy + 12;
            if (over) {
                context.fill(x + 2, iy, x + w - 2, iy + 12, ROW_HOVER);
            }
            boolean danger = item.label().startsWith("Удалить") || item.label().startsWith("Точно");
            context.drawText(this.textRenderer, item.label(), x + 7, iy + 2,
                    danger ? 0xFFFF8A8A : over ? TITLE : TEXT, false);
            MenuItem captured = item;
            this.hits.add(new Hit(x + 2, iy, w - 4, 12, () -> {
                this.menu = null;
                click();
                captured.action().run();
            }));
            iy += 12;
        }
    }

    private void questMenu(QuestBook.Quest q, double mx, double my) {
        List<MenuItem> items = new ArrayList<>();
        items.add(new MenuItem("Изменить", () -> openQuestEditor(q)));
        items.add(new MenuItem("Добавить зависимость", () -> this.linkFrom = q));
        if (!q.dependencies.isEmpty()) {
            items.add(new MenuItem("Убрать зависимости", () -> {
                q.dependencies.clear();
                saveChapter();
            }));
        }
        items.add(new MenuItem("Форма: " + shapeName(nextShape(q.shape)), () -> {
            q.shape = nextShape(q.shape);
            saveChapter();
        }));
        items.add(new MenuItem("Размер: " + (q.size >= 1.25 ? "обычный" : "крупный"), () -> {
            q.size = q.size >= 1.25 ? 1.0 : 1.5;
            saveChapter();
        }));
        items.add(new MenuItem("Копировать", () -> copyQuest(q)));
        String key = "quest:" + q.id;
        if (key.equals(this.confirmKey)) {
            items.add(new MenuItem("Точно удалить квест?", () -> deleteQuest(q)));
        } else {
            items.add(new MenuItem("Удалить квест", () -> {
                this.confirmKey = key;
                questMenu(q, mx, my);
            }));
        }
        openMenu(mx, my, items);
    }

    private void canvasMenu(double mx, double my) {
        if (chapter() == null) {
            openMenu(mx, my, List.of(new MenuItem("Сначала создайте главу", () -> { })));
            return;
        }
        double gx = ((mx - canvasCenterX()) / this.zoom - this.panX) / GRID;
        double gy = ((my - canvasCenterY()) / this.zoom - this.panY) / GRID;
        double sx = Math.round(gx * 2) / 2.0;
        double sy = Math.round(gy * 2) / 2.0;
        openMenu(mx, my, List.of(new MenuItem("Новый квест здесь", () -> newQuest(sx, sy))));
    }

    private void chapterMenu(QuestBook.Chapter chapter, double mx, double my) {
        List<MenuItem> items = new ArrayList<>();
        items.add(new MenuItem("Изменить главу", () -> openChapterEditor(chapter, false)));
        items.add(new MenuItem("Выше", () -> moveChapter(chapter, -1)));
        items.add(new MenuItem("Ниже", () -> moveChapter(chapter, 1)));
        String key = "chapter:" + chapter.id;
        if (key.equals(this.confirmKey)) {
            items.add(new MenuItem("Точно удалить главу?", () -> {
                EuphoriaRealmClient.sendEdit("delete_chapter", chapter.id);
                this.confirmKey = null;
            }));
        } else {
            items.add(new MenuItem("Удалить главу", () -> {
                this.confirmKey = key;
                chapterMenu(chapter, mx, my);
            }));
        }
        openMenu(mx, my, items);
    }

    private static String nextShape(String shape) {
        return switch (shape == null ? "square" : shape) {
            case "square" -> "circle";
            case "circle" -> "diamond";
            default -> "square";
        };
    }

    private static String shapeName(String shape) {
        return switch (shape) {
            case "circle" -> "круг";
            case "diamond" -> "ромб";
            default -> "квадрат";
        };
    }

    // ------------------------------------------------------------------ правки

    void saveChapter() {
        QuestBook.Chapter chapter = chapter();
        if (chapter != null) {
            EuphoriaRealmClient.sendEdit("save_chapter", QuestBook.GSON.toJson(chapter));
        }
    }

    private String uniqueQuestId(QuestBook.Chapter chapter) {
        String base = chapter.id.contains(":") ? chapter.id : "euphoria:" + chapter.id;
        for (int n = chapter.quests.size() + 1; ; n++) {
            String id = String.format("%s_q%02d", base, n);
            if (EuphoriaRealmClient.book.findQuest(id) == null) {
                return id;
            }
        }
    }

    private void newQuest(double x, double y) {
        QuestBook.Chapter chapter = chapter();
        if (chapter == null) {
            return;
        }
        QuestBook.Quest q = new QuestBook.Quest();
        q.id = uniqueQuestId(chapter);
        q.title = "Новый квест";
        q.x = x;
        q.y = y;
        QuestBook.Task task = new QuestBook.Task();
        task.type = "checkmark";
        task.title = "Отметить выполнение";
        q.tasks.add(task);
        chapter.quests.add(q);
        saveChapter();
        openQuestEditor(q);
    }

    private void copyQuest(QuestBook.Quest source) {
        QuestBook.Chapter chapter = chapter();
        if (chapter == null) {
            return;
        }
        QuestBook.Quest q = QuestBook.GSON.fromJson(QuestBook.GSON.toJson(source), QuestBook.Quest.class);
        q.id = uniqueQuestId(chapter);
        q.x = source.x + 1;
        q.y = source.y + 1;
        q.dependencies = new ArrayList<>();
        chapter.quests.add(q);
        saveChapter();
    }

    private void deleteQuest(QuestBook.Quest q) {
        QuestBook.Chapter chapter = chapter();
        if (chapter == null) {
            return;
        }
        chapter.quests.remove(q);
        for (QuestBook.Quest other : chapter.quests) {
            other.dependencies.remove(q.id);
        }
        this.confirmKey = null;
        saveChapter();
    }

    private void toggleDependency(QuestBook.Quest target, QuestBook.Quest required) {
        if (target == required) {
            return;
        }
        if (target.dependencies.contains(required.id)) {
            target.dependencies.remove(required.id);
        } else if (!dependsOn(required, target.id, 0)) {
            target.dependencies.add(required.id);
        }
        saveChapter();
    }

    /** Защита от циклов: зависит ли quest (прямо или через цепочку) от id. */
    private boolean dependsOn(QuestBook.Quest quest, String id, int depth) {
        if (depth > 64) {
            return true;
        }
        for (String dep : quest.dependencies) {
            if (dep.equals(id)) {
                return true;
            }
            QuestBook.Quest next = EuphoriaRealmClient.book.findQuest(dep);
            if (next != null && dependsOn(next, id, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private void newChapter() {
        QuestBook.Chapter chapter = new QuestBook.Chapter();
        int n = EuphoriaRealmClient.book.chapters.size() + 1;
        while (true) {
            String id = "chapter_" + n;
            boolean taken = false;
            for (QuestBook.Chapter c : EuphoriaRealmClient.book.chapters) {
                if (c.id.equals(id)) {
                    taken = true;
                    break;
                }
            }
            if (!taken) {
                chapter.id = id;
                break;
            }
            n++;
        }
        chapter.title = "Новая глава";
        QuestBook.Chapter current = chapter();
        chapter.group = current != null ? current.group : "";
        int maxOrder = 0;
        for (QuestBook.Chapter c : EuphoriaRealmClient.book.chapters) {
            maxOrder = Math.max(maxOrder, c.order);
        }
        chapter.order = maxOrder + 10;
        openChapterEditor(chapter, true);
    }

    private void moveChapter(QuestBook.Chapter chapter, int dir) {
        List<QuestBook.Chapter> list = EuphoriaRealmClient.book.chapters;
        int i = list.indexOf(chapter);
        int j = i + dir;
        if (i < 0 || j < 0 || j >= list.size()) {
            return;
        }
        QuestBook.Chapter other = list.get(j);
        int a = chapter.order;
        int b = other.order;
        if (a == b) {
            b = a + dir;
        }
        chapter.order = b;
        other.order = a;
        EuphoriaRealmClient.sendEdit("save_chapter", QuestBook.GSON.toJson(chapter));
        EuphoriaRealmClient.sendEdit("save_chapter", QuestBook.GSON.toJson(other));
    }

    private void openQuestEditor(QuestBook.Quest q) {
        QuestBook.Chapter chapter = chapter();
        if (this.client != null && chapter != null) {
            this.client.setScreen(new QuestEditScreen(this, chapter, q.id));
        }
    }

    private void openChapterEditor(QuestBook.Chapter chapter, boolean isNew) {
        if (this.client != null) {
            this.client.setScreen(new ChapterEditScreen(this, chapter, isNew));
        }
    }

    // ------------------------------------------------------------------ окно квеста

    private int detailW() {
        return Math.min(250, right() - left() - 20);
    }

    private int detailH() {
        return Math.min(190, bottom() - top() - 12);
    }

    private void renderDetail(DrawContext context, int mx, int my) {
        QuestBook.Quest q = this.openQuest;
        PlayerProgress p = EuphoriaRealmClient.progress;
        int w = detailW();
        int h = detailH();
        int x = (vw() - w) / 2;
        int y = (vh() - h) / 2;

        context.fill(0, 0, vw(), vh(), 0x70000000);
        Rpg.frame(context, x, y, w, h);

        context.drawItem(icon(q.icon), x + 8, y + 7);
        int titleW = w - 46;
        context.drawText(this.textRenderer, this.textRenderer.trimToWidth(q.title, titleW), x + 28, y + 7, TITLE, true);
        if (!q.subtitle.isEmpty()) {
            context.drawText(this.textRenderer, this.textRenderer.trimToWidth(q.subtitle, titleW),
                    x + 28, y + 16, TEXT_MUTED, false);
        }
        int cx = x + w - 17;
        int cy = y + 6;
        boolean overClose = mx >= cx && mx < cx + 11 && my >= cy && my < cy + 11;
        Rpg.button(context, cx, cy, 11, 11, overClose, true);
        context.drawText(this.textRenderer, "x", cx + 3, cy + 1, 0xFFFFFFFF, false);
        this.hits.add(new Hit(cx, cy, 11, 11, () -> {
            click();
            this.openQuest = null;
        }));
        Rpg.hline(context, x + 6, x + w - 6, y + 27);

        boolean claim = p.canClaim(q);
        int footer = claim ? 22 : 0;
        int bodyTop = y + 31;
        int bodyBottom = y + h - 6 - footer;
        int bodyX = x + 9;
        int bodyW = w - 20;

        context.enableScissor(x + 4, bodyTop, x + w - 4, bodyBottom);
        int cyBody = bodyTop - this.detailScroll;

        for (String paragraph : q.description) {
            if (paragraph.isEmpty()) {
                cyBody += 4;
                continue;
            }
            for (OrderedText line : this.textRenderer.wrapLines(Text.literal(paragraph), bodyW)) {
                context.drawText(this.textRenderer, line, bodyX, cyBody, 0xFFDCD0EE, false);
                cyBody += 10;
            }
            cyBody += 2;
        }

        cyBody += 3;
        context.drawText(this.textRenderer, Text.literal("Задачи"), bodyX, cyBody, TITLE, true);
        cyBody += 12;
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
            int textW = bodyW - 20 - statusW - 6 - (buttonW > 0 ? buttonW + 4 : 0);
            List<OrderedText> lines = this.textRenderer.wrapLines(Text.literal(taskTitle(task)), Math.max(40, textW));
            int lineY = cyBody + (lines.size() == 1 ? 4 : 0);
            for (OrderedText line : lines) {
                context.drawText(this.textRenderer, line, bodyX + 20, lineY, done ? TEXT_DONE : TEXT, false);
                lineY += 10;
            }
            int rowH = Math.max(17, lines.size() * 10 + 2);
            int sx = bodyX + bodyW - statusW - (buttonW > 0 ? buttonW + 4 : 0);
            context.drawText(this.textRenderer, status, sx, cyBody + 4, done ? TEXT_DONE : TEXT_MUTED, false);
            if (action != null) {
                int bx = bodyX + bodyW - buttonW;
                int by = cyBody + 1;
                final int taskIndex = i;
                final String act = "checkmark".equals(task.type) ? "check" : "submit";
                drawButton(context, bx, by, buttonW, 14, action, mx, my,
                        by >= bodyTop && by + 14 <= bodyBottom, () -> EuphoriaRealmClient.sendAction(act, q.id, taskIndex));
            }
            cyBody += rowH + 2;
        }
        if (!unlocked) {
            for (OrderedText line : this.textRenderer.wrapLines(
                    Text.literal("Квест закрыт: сначала выполните предыдущие."), bodyW)) {
                context.drawText(this.textRenderer, line, bodyX, cyBody, TEXT_MUTED, false);
                cyBody += 10;
            }
        }

        if (!q.rewards.isEmpty()) {
            cyBody += 4;
            context.drawText(this.textRenderer, Text.literal("Награды"), bodyX, cyBody, TITLE, true);
            cyBody += 12;
            for (QuestBook.Reward reward : q.rewards) {
                if ("xp".equals(reward.type)) {
                    context.drawItem(new ItemStack(Items.EXPERIENCE_BOTTLE), bodyX, cyBody);
                    context.drawText(this.textRenderer, reward.amount + " опыта", bodyX + 20, cyBody + 4, TEXT, false);
                } else if ("zlotie".equals(reward.type)) {
                    context.drawItem(new ItemStack(com.euphoria.realm.item.ZlotieItems.ZLOTIE), bodyX, cyBody);
                    context.drawText(this.textRenderer, reward.amount + " злотых", bodyX + 20, cyBody + 4, TEXT, false);
                } else {
                    ItemStack stack = icon(reward.item);
                    context.drawItem(stack, bodyX, cyBody);
                    Text name = stack.getName().copy().append(Text.literal(reward.count > 1 ? " x" + reward.count : ""));
                    context.drawText(this.textRenderer, name, bodyX + 20, cyBody + 4, TEXT, false);
                }
                cyBody += 17;
            }
            if (p.claimed.contains(q.id)) {
                context.drawText(this.textRenderer, Text.literal("Награда получена"), bodyX, cyBody + 2, TEXT_DONE, false);
                cyBody += 13;
            }
        }
        context.disableScissor();

        int contentH = cyBody + this.detailScroll - bodyTop;
        int maxScroll = Math.max(0, contentH - (bodyBottom - bodyTop));
        this.detailMaxScroll = maxScroll;
        this.detailScroll = Math.max(0, Math.min(this.detailScroll, maxScroll));
        if (maxScroll > 0) {
            int trackH = bodyBottom - bodyTop;
            int thumbH = Math.max(10, trackH * trackH / Math.max(1, contentH));
            int thumbY = bodyTop + (trackH - thumbH) * this.detailScroll / maxScroll;
            context.fill(x + w - 7, bodyTop, x + w - 5, bodyBottom, 0x40FFFFFF);
            context.fill(x + w - 7, thumbY, x + w - 5, thumbY + thumbH, Rpg.GOLD);
        }

        if (claim) {
            int bw = 110;
            drawButton(context, x + (w - bw) / 2, y + h - 24, bw, 15, "Получить награду", mx, my, true,
                    () -> EuphoriaRealmClient.sendAction("claim", q.id, 0));
        }
        if (this.editMode) {
            int bw = 60;
            drawButton(context, x + w - bw - 22, y + 6, bw, 11, "Изменить", mx, my, true,
                    () -> openQuestEditor(q));
        }
    }

    private void drawButton(DrawContext context, int x, int y, int w, int h, String label,
                            int mx, int my, boolean clickable, Runnable action) {
        boolean over = clickable && mx >= x && mx < x + w && my >= y && my < y + h;
        Rpg.button(context, x, y, w, h, over, true);
        int tw = this.textRenderer.getWidth(label);
        context.drawText(this.textRenderer, label, x + (w - tw) / 2, y + (h - 8) / 2, 0xFFFFFFFF, true);
        if (clickable) {
            this.hits.add(new Hit(x, y, w, h, () -> {
                click();
                action.run();
            }));
        }
    }

    static ItemStack taskIcon(QuestBook.Task task) {
        if (task.icon != null && !task.icon.isEmpty()) {
            return icon(task.icon);
        }
        return switch (task.type) {
            case "item" -> icon(task.item);
            case "kill" -> new ItemStack(Items.IRON_SWORD);
            case "location" -> new ItemStack(Items.COMPASS);
            default -> new ItemStack(Items.WRITABLE_BOOK);
        };
    }

    static String taskTitle(QuestBook.Task task) {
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
        float s = uiScale();
        this.mouseX = mouseX / s;
        this.mouseY = mouseY / s;
        super.mouseMoved(mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        this.pressed = true;
        this.pressButton = click.button();
        this.dragged = false;
        this.pressX = this.mouseX;
        this.pressY = this.mouseY;
        this.movingQuest = null;
        if (this.editMode && this.pressButton == 0 && this.menu == null && this.openQuest == null
                && this.linkFrom == null) {
            QuestBook.Quest q = nodeAt(this.mouseX, this.mouseY);
            if (q != null) {
                this.movingQuest = q;
                this.movingStartX = q.x;
                this.movingStartY = q.y;
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(Click click, double deltaX, double deltaY) {
        if (!this.pressed || this.openQuest != null || this.menu != null) {
            return true;
        }
        if (Math.abs(this.mouseX - this.pressX) + Math.abs(this.mouseY - this.pressY) > 3) {
            this.dragged = true;
        }
        if (!this.dragged) {
            return true;
        }
        if (this.movingQuest != null) {
            double step = GRID * this.zoom;
            this.movingQuest.x = this.movingStartX + (this.mouseX - this.pressX) / step;
            this.movingQuest.y = this.movingStartY + (this.mouseY - this.pressY) / step;
        } else if (this.pressX >= canvasX0()) {
            float s = uiScale();
            this.panX += deltaX / s / this.zoom;
            this.panY += deltaY / s / this.zoom;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        boolean wasDrag = this.dragged;
        int button = this.pressButton;
        this.pressed = false;
        this.dragged = false;
        double mx = this.mouseX;
        double my = this.mouseY;

        if (this.movingQuest != null) {
            QuestBook.Quest q = this.movingQuest;
            this.movingQuest = null;
            if (wasDrag) {
                q.x = Math.round(q.x * 2) / 2.0;
                q.y = Math.round(q.y * 2) / 2.0;
                if (q.x != this.movingStartX || q.y != this.movingStartY) {
                    saveChapter();
                }
                return true;
            }
        }
        if (wasDrag) {
            return true;
        }

        // Правая кнопка: меню редактора или отмена.
        if (button == 1) {
            if (this.menu != null) {
                this.menu = null;
                return true;
            }
            if (this.linkFrom != null) {
                this.linkFrom = null;
                return true;
            }
            if (this.editMode && this.openQuest == null) {
                QuestBook.Quest q = nodeAt(mx, my);
                QuestBook.Chapter chapter = chapterAt(mx, my);
                if (q != null) {
                    this.confirmKey = null;
                    questMenu(q, mx, my);
                } else if (chapter != null) {
                    this.confirmKey = null;
                    chapterMenu(chapter, mx, my);
                } else if (mx >= canvasX0() && mx < right() && my >= top() && my < canvasY1()) {
                    canvasMenu(mx, my);
                }
            }
            return true;
        }
        if (button != 0) {
            return true;
        }

        for (int i = this.hits.size() - 1; i >= 0; i--) {
            Hit hit = this.hits.get(i);
            if (hit.contains(mx, my)) {
                hit.action().run();
                return true;
            }
        }

        if (this.menu != null) {
            this.menu = null;
            return true;
        }

        if (this.openQuest != null) {
            int w = detailW();
            int h = detailH();
            int x = (vw() - w) / 2;
            int y = (vh() - h) / 2;
            if (mx < x || mx >= x + w || my < y || my >= y + h) {
                this.openQuest = null;
            }
            return true;
        }

        QuestBook.Quest q = nodeAt(mx, my);
        if (this.linkFrom != null) {
            if (q != null) {
                click();
                toggleDependency(this.linkFrom, q);
            }
            this.linkFrom = null;
            return true;
        }
        if (q != null) {
            click();
            this.openQuest = q;
            this.detailScroll = 0;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        float s = uiScale();
        double mx = mouseX / s;
        double my = mouseY / s;
        if (this.menu != null) {
            return true;
        }
        if (this.openQuest != null) {
            int next = this.detailScroll - (int) Math.round(verticalAmount * 12);
            this.detailScroll = Math.max(0, Math.min(next, this.detailMaxScroll));
            return true;
        }
        if (mx < canvasX0()) {
            int next = this.listScroll - (int) Math.round(verticalAmount * ROW);
            this.listScroll = Math.max(0, Math.min(next, this.listMaxScroll));
            return true;
        }
        float old = this.zoom;
        float next = (float) Math.max(0.5, Math.min(2.5, old * (verticalAmount > 0 ? 1.15 : 1 / 1.15)));
        if (next != old) {
            double wx = (mx - canvasCenterX()) / old - this.panX;
            double wy = (my - canvasCenterY()) / old - this.panY;
            this.zoom = next;
            this.panX = (mx - canvasCenterX()) / next - wx;
            this.panY = (my - canvasCenterY()) / next - wy;
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (EuphoriaRealmClient.openQuests.matchesKey(input)) {
            if (this.menu != null) {
                this.menu = null;
            } else if (this.openQuest != null) {
                this.openQuest = null;
            } else {
                this.close();
            }
            return true;
        }
        return super.keyPressed(input);
    }
}
