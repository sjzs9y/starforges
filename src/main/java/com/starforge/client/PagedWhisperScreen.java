package com.starforge.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 「分页列表」界面基类：标题 + 若干行 + 底部「返回 / 添加 / 翻页」。
 *
 * <p>子类只需要说「一共几条」「每一行放什么按钮、画什么字」，分页和翻页按钮都由这里处理。</p>
 */
public abstract class PagedWhisperScreen extends Screen {

    protected static final int ROW_HEIGHT = 20;
    protected static final int ROW_STEP = 22;
    protected static final int PAGE_SIZE = 7;

    protected final Screen parent;
    protected int page;
    protected int panelLeft;
    protected int panelWidth;
    protected int listTop = 46;

    protected PagedWhisperScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    /** 当前列表一共有多少条。 */
    protected abstract int itemCount();

    /** 为第 index 行添加控件；(x, y) 是这一行的左上角。 */
    protected abstract void buildRow(int index, int x, int y, int width);

    /** 画第 index 行的文字。 */
    protected abstract void renderRow(GuiGraphics guiGraphics, int index, int x, int y, int width);

    protected int pageCount() {
        return Math.max(1, (itemCount() + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    protected int firstIndex() {
        return this.page * PAGE_SIZE;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        this.panelLeft = 20;
        this.panelWidth = Math.max(140, this.width - 40);
        this.page = Math.min(this.page, pageCount() - 1);

        int first = firstIndex();
        int last = Math.min(itemCount(), first + PAGE_SIZE);
        for (int i = first; i < last; i++) {
            this.buildRow(i, this.panelLeft, this.listTop + (i - first) * ROW_STEP, this.panelWidth);
        }
        this.buildFooter();
    }

    protected void buildFooter() {
        int y = this.height - 26;
        this.addRenderableWidget(Button.builder(Component.translatable("gui.starforge.back"), b -> this.back())
                .bounds(this.width / 2 - 104, y, 100, ROW_HEIGHT)
                .build());
        this.addRenderableWidget(Button.builder(Component.translatable("gui.starforge.add"), b -> this.addNew())
                .bounds(this.width / 2 + 4, y, 100, ROW_HEIGHT)
                .build());
        if (pageCount() > 1) {
            this.addRenderableWidget(Button.builder(Component.literal("<"), b -> this.changePage(-1))
                    .bounds(this.panelLeft, y, 20, ROW_HEIGHT)
                    .build());
            this.addRenderableWidget(Button.builder(Component.literal(">"), b -> this.changePage(1))
                    .bounds(this.panelLeft + this.panelWidth - 20, y, 20, ROW_HEIGHT)
                    .build());
        }
    }

    /** 点「添加」时的行为；默认什么也不做。 */
    protected void addNew() {
    }

    protected void changePage(int delta) {
        this.page = Math.floorMod(this.page + delta, pageCount());
        this.init();
    }

    protected void back() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, 20, 0xFFFFFF);

        int first = firstIndex();
        int last = Math.min(itemCount(), first + PAGE_SIZE);
        for (int i = first; i < last; i++) {
            this.renderRow(guiGraphics, i, this.panelLeft, this.listTop + (i - first) * ROW_STEP, this.panelWidth);
        }
        if (itemCount() == 0) {
            guiGraphics.drawCenteredString(this.font, Component.translatable("gui.starforge.empty"),
                    this.width / 2, this.listTop + 20, 0x909090);
        }
        if (pageCount() > 1) {
            guiGraphics.drawCenteredString(this.font, Component.literal((this.page + 1) + " / " + pageCount()),
                    this.width / 2, this.height - 42, 0xA0A0A0);
        }
    }
}
