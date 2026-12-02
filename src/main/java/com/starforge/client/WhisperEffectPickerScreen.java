package com.starforge.client;

import com.starforge.network.ModNetwork;
import com.starforge.network.WhisperListPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 选择要添加的 Buff：列出所有已注册的效果，包括其它模组添加的。
 */
public class WhisperEffectPickerScreen extends PagedWhisperScreen {

    private final List<ResourceLocation> ids;

    public WhisperEffectPickerScreen(Screen parent) {
        super(Component.translatable("screen.starforge.effects.pick"), parent);
        List<ResourceLocation> list = new ArrayList<>(BuiltInRegistries.MOB_EFFECT.keySet());
        list.sort(Comparator.comparing(this::nameOf));
        this.ids = list;
    }

    private String nameOf(ResourceLocation id) {
        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id);
        return effect == null ? id.toString() : effect.getDisplayName().getString();
    }

    @Override
    protected int itemCount() {
        return this.ids.size();
    }

    @Override
    protected void buildRow(int index, int x, int y, int width) {
        ResourceLocation id = this.ids.get(index);
        this.addRenderableWidget(Button.builder(rowLabel(id), b -> pick(id))
                .bounds(x, y, width, ROW_HEIGHT)
                .build());
    }

    @Override
    protected void renderRow(GuiGraphics guiGraphics, int index, int x, int y, int width) {
        // 这一行整个就是一个按钮，文字由按钮自己画
    }

    private Component rowLabel(ResourceLocation id) {
        MobEffect effect = BuiltInRegistries.MOB_EFFECT.get(id);
        Component name = effect == null ? Component.literal(id.toString()) : effect.getDisplayName();
        return Component.empty().append(name).append(Component.literal("  (" + id + ")"));
    }

    private void pick(ResourceLocation id) {
        ItemStack stack = WhisperEffectScreen.heldWhisper();
        if (!stack.isEmpty()) {
            ModNetwork.applyListChange(stack, WhisperListPayload.KIND_EFFECT,
                    WhisperListPayload.ACTION_SET, id.toString(), 1);
            PacketDistributor.sendToServer(new WhisperListPayload(WhisperListPayload.KIND_EFFECT,
                    WhisperListPayload.ACTION_SET, id.toString(), 1));
        }
        this.back();
    }

    @Override
    protected void buildFooter() {
        this.addRenderableWidget(Button.builder(Component.translatable("gui.starforge.back"), b -> this.back())
                .bounds(this.width / 2 - 104, this.height - 26, 100, ROW_HEIGHT)
                .build());
        if (pageCount() > 1) {
            this.addRenderableWidget(Button.builder(Component.literal("<"), b -> this.changePage(-1))
                    .bounds(this.panelLeft, this.height - 26, 20, ROW_HEIGHT)
                    .build());
            this.addRenderableWidget(Button.builder(Component.literal(">"), b -> this.changePage(1))
                    .bounds(this.panelLeft + this.panelWidth - 20, this.height - 26, 20, ROW_HEIGHT)
                    .build());
        }
    }
}
