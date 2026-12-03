package com.euphoria.realm.client;

import com.euphoria.realm.quest.QuestBook;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;

/**
 * Редактор главы: id, название, группа, иконка, порядок.
 */
public class ChapterEditScreen extends Screen {

    private static final int LABEL_W = 70;

    private final QuestBookScreen parent;
    private final QuestBook.Chapter chapter;
    private final boolean isNew;
    private String error;

    private TextFieldWidget idField;
    private TextFieldWidget titleField;
    private TextFieldWidget groupField;
    private TextFieldWidget iconField;
    private TextFieldWidget orderField;

    public ChapterEditScreen(QuestBookScreen parent, QuestBook.Chapter source, boolean isNew) {
        super(Text.literal(isNew ? "Новая глава" : "Глава"));
        this.parent = parent;
        // Работаем с копией: без "Сохранить" книга не меняется.
        this.chapter = QuestBook.GSON.fromJson(QuestBook.GSON.toJson(source), QuestBook.Chapter.class);
        this.isNew = isNew;
    }

    private int formW() {
        return Math.min(300, this.width - 20);
    }

    private int formX() {
        return (this.width - formW()) / 2;
    }

    private int rowY(int i) {
        return Math.max(26, this.height / 2 - 70) + i * 22;
    }

    @Override
    protected void init() {
        int x = formX() + LABEL_W;
        int w = formW() - LABEL_W;

        this.idField = field(x, rowY(0), w, this.chapter.id);
        this.idField.setEditable(this.isNew);
        this.titleField = field(x, rowY(1), w, this.chapter.title);
        this.groupField = field(x, rowY(2), w, this.chapter.group);
        this.iconField = field(x, rowY(3), w - 54, this.chapter.icon);
        ButtonWidget hand = ButtonWidget.builder(Text.literal("Из руки"), b -> {
            String id = heldItem();
            if (id != null) {
                this.iconField.setText(id);
            }
        }).dimensions(x + w - 50, rowY(3), 50, 18).build();
        hand.setTooltip(Tooltip.of(Text.literal("Взять иконку из предмета в главной руке")));
        this.addDrawableChild(hand);
        this.orderField = field(x, rowY(4), 60, String.valueOf(this.chapter.order));

        int by = rowY(6);
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Сохранить"), b -> save())
                .dimensions(this.width / 2 - 102, by, 100, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Отмена"), b -> close())
                .dimensions(this.width / 2 + 2, by, 100, 20).build());
    }

    private TextFieldWidget field(int x, int y, int w, String value) {
        TextFieldWidget f = new TextFieldWidget(this.textRenderer, x, y, w, 18, Text.empty());
        f.setMaxLength(256);
        f.setText(value == null ? "" : value);
        this.addDrawableChild(f);
        return f;
    }

    private String heldItem() {
        if (this.client == null || this.client.player == null) {
            return null;
        }
        ItemStack stack = this.client.player.getMainHandStack();
        return stack.isEmpty() ? null : Registries.ITEM.getId(stack.getItem()).toString();
    }

    private void save() {
        String id = this.idField.getText().trim();
        if (!id.matches("[a-z0-9_./-]{1,64}")) {
            this.error = "id: латиница в нижнем регистре, цифры и _ . / -";
            return;
        }
        if (this.isNew) {
            for (QuestBook.Chapter c : EuphoriaRealmClient.book.chapters) {
                if (c.id.equals(id)) {
                    this.error = "Глава с таким id уже есть";
                    return;
                }
            }
        }
        this.chapter.id = id;
        this.chapter.title = this.titleField.getText().trim().isEmpty() ? id : this.titleField.getText().trim();
        this.chapter.group = this.groupField.getText().trim();
        this.chapter.icon = this.iconField.getText().trim();
        try {
            this.chapter.order = Integer.parseInt(this.orderField.getText().trim());
        } catch (NumberFormatException e) {
            this.error = "Порядок - целое число";
            return;
        }
        EuphoriaRealmClient.sendEdit("save_chapter", QuestBook.GSON.toJson(this.chapter));
        this.parent.selectChapterId(id);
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
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, rowY(0) - 16, Rpg.GOLD_LIGHT);
        String[] labels = {"ID", "Название", "Группа", "Иконка", "Порядок"};
        for (int i = 0; i < labels.length; i++) {
            context.drawTextWithShadow(this.textRenderer, labels[i], formX(), rowY(i) + 5, 0xFFE0D6F0);
        }
        context.drawTextWithShadow(this.textRenderer, "Меньше порядок - выше в списке", formX() + LABEL_W + 66,
                rowY(4) + 5, 0xFF9D8DB5);
        if (this.error != null) {
            context.drawCenteredTextWithShadow(this.textRenderer, this.error, this.width / 2, rowY(5) + 5, 0xFFFF8A8A);
        }
    }
}
