package com.starforge.client;

import com.starforge.network.ModNetwork;
import com.starforge.network.WhisperListPayload;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 选择要添加的附魔：列出当前世界的附魔注册表，模组附魔也在里面。
 */
public class WhisperEnchantPickerScreen extends PagedWhisperScreen {

    private final List<ResourceLocation> ids;

    public WhisperEnchantPickerScreen(Screen parent) {
        super(Component.translatable("screen.starforge.enchants.pick"), parent);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            this.ids = List.of();
        } else {
            this.ids = minecraft.level.registryAccess()
                    .lookupOrThrow(Registries.ENCHANTMENT)
                    .listElements()
                    .map(holder -> holder.key().location())
                    .sorted(Comparator.comparing(ResourceLocation::toString))
                    .toList();
        }
    }

    @Override
    protected int itemCount() {
        return this.ids.size();
    }

    @Override
    protected void buildRow(int index, int x, int y, int width) {
        ResourceLocation id = this.ids.get(index);
        Component label = Component.empty()
                .append(WhisperEnchantScreen.enchantName(id.toString()))
                .append(Component.literal("  (" + id + ")"));
        this.addRenderableWidget(Button.builder(label, b -> pick(id))
                .bounds(x, y, width, ROW_HEIGHT)
                .build());
    }

    @Override
    protected void renderRow(GuiGraphics guiGraphics, int index, int x, int y, int width) {
        // 这一行整个就是一个按钮
    }

    private void pick(ResourceLocation id) {
        ItemStack stack = WhisperEffectScreen.heldWhisper();
        if (!stack.isEmpty()) {
            ModNetwork.applyListChange(stack, WhisperListPayload.KIND_ENCHANT,
                    WhisperListPayload.ACTION_SET, id.toString(), 1);
            PacketDistributor.sendToServer(new WhisperListPayload(WhisperListPayload.KIND_ENCHANT,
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
