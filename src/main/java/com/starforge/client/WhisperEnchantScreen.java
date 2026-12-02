package com.starforge.client;

import com.starforge.network.ModNetwork;
import com.starforge.network.WhisperListPayload;
import com.starforge.whisper.WhisperData;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 「自定义附魔」列表：显示当前物品上配置的附魔，可以加减等级或删除。
 */
public class WhisperEnchantScreen extends PagedWhisperScreen {

    public WhisperEnchantScreen(Screen parent) {
        super(Component.translatable("screen.starforge.enchants"), parent);
    }

    private List<WhisperData.Entry> entries() {
        ItemStack stack = WhisperEffectScreen.heldWhisper();
        return stack.isEmpty() ? List.of() : WhisperData.getEnchants(stack);
    }

    /** 把注册名翻译成附魔名字；拿不到就退回显示注册名。 */
    static Component enchantName(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Minecraft minecraft = Minecraft.getInstance();
        if (rl == null || minecraft.level == null) {
            return Component.literal(id);
        }
        return minecraft.level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .get(ResourceKey.create(Registries.ENCHANTMENT, rl))
                .map(holder -> holder.value().description())
                .orElse(Component.literal(id));
    }

    @Override
    protected int itemCount() {
        return entries().size();
    }

    @Override
    protected void buildRow(int index, int x, int y, int width) {
        List<WhisperData.Entry> list = entries();
        if (index >= list.size()) {
            return;
        }
        WhisperData.Entry entry = list.get(index);
        int buttonX = x + width - 68;

        // 只捕获 id，等级点击时现读，否则第二次点击会拿旧等级做加法
        this.addRenderableWidget(Button.builder(Component.literal("-"), b -> step(entry.id(), -1))
                .bounds(buttonX, y, 20, ROW_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.literal("+"), b -> step(entry.id(), 1))
                .bounds(buttonX + 22, y, 20, ROW_HEIGHT).build());
        this.addRenderableWidget(Button.builder(Component.literal("x"), b -> remove(entry.id()))
                .bounds(buttonX + 44, y, 20, ROW_HEIGHT).build());
    }

    @Override
    protected void renderRow(GuiGraphics guiGraphics, int index, int x, int y, int width) {
        List<WhisperData.Entry> list = entries();
        if (index >= list.size()) {
            return;
        }
        WhisperData.Entry entry = list.get(index);
        Component label = Component.empty()
                .append(enchantName(entry.id()))
                .append(Component.literal("  Lv." + entry.level()));
        guiGraphics.drawString(this.font, label, x + 6, y + 6, 0xFFFFFF);
    }

    @Override
    protected void addNew() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new WhisperEnchantPickerScreen(this));
        }
    }

    private void step(String id, int direction) {
        int current = WhisperData.getEnchantLevel(WhisperEffectScreen.heldWhisper(), id);
        if (current <= 0) {
            return;
        }
        int level = Math.max(1, Math.min(WhisperData.MAX_ENTRY_LEVEL, current + direction));
        send(WhisperListPayload.ACTION_SET, id, level);
    }

    private void remove(String id) {
        send(WhisperListPayload.ACTION_REMOVE, id, 0);
        this.init();
    }

    private void send(int action, String id, int level) {
        ItemStack stack = WhisperEffectScreen.heldWhisper();
        if (stack.isEmpty()) {
            return;
        }
        ModNetwork.applyListChange(stack, WhisperListPayload.KIND_ENCHANT, action, id, level);
        PacketDistributor.sendToServer(
                new WhisperListPayload(WhisperListPayload.KIND_ENCHANT, action, id, level));
    }
}
