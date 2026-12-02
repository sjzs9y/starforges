package com.starforge.client;

import com.starforge.network.ModNetwork;
import com.starforge.network.WhisperListPayload;
import com.starforge.whisper.WhisperData;
import com.starforge.whisper.WhisperItem;
import java.util.List;
import net.minecraft.client.Minecraft;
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
 * 「自定义 Buff」列表：显示当前物品上配置的效果，可以加减等级或删除。
 *
 * <p>这里只管展示和发请求，真正的写入由服务端完成（和 G 键界面的开关一样，客户端先改一份做即时反馈）。</p>
 */
public class WhisperEffectScreen extends PagedWhisperScreen {

    public WhisperEffectScreen(Screen parent) {
        super(Component.translatable("screen.starforge.effects"), parent);
    }

    static ItemStack heldWhisper() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = minecraft.player.getMainHandItem();
        return stack.getItem() instanceof WhisperItem ? stack : ItemStack.EMPTY;
    }

    private List<WhisperData.Entry> entries() {
        ItemStack stack = heldWhisper();
        return stack.isEmpty() ? List.of() : WhisperData.getEffects(stack);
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

        // 只捕获 id，等级在点击时现读：捕获 Entry 的话第二次点击会拿旧等级做加法，永远只加一级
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
        guiGraphics.drawString(this.font, label(list.get(index)), x + 6, y + 6, 0xFFFFFF);
    }

    @Override
    protected void addNew() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new WhisperEffectPickerScreen(this));
        }
    }

    private Component label(WhisperData.Entry entry) {
        ResourceLocation id = ResourceLocation.tryParse(entry.id());
        MobEffect effect = id == null ? null : BuiltInRegistries.MOB_EFFECT.get(id);
        Component name = effect == null ? Component.literal(entry.id()) : effect.getDisplayName();
        return Component.empty().append(name).append(Component.literal("  Lv." + entry.level()));
    }

    private void step(String id, int direction) {
        int current = WhisperData.getEffectLevel(heldWhisper(), id);
        if (current <= 0) {
            return;
        }
        int level = Math.max(1, Math.min(WhisperData.MAX_ENTRY_LEVEL, current + direction));
        send(WhisperListPayload.ACTION_SET, id, level);
    }

    private void remove(String id) {
        send(WhisperListPayload.ACTION_REMOVE, id, 0);
        // 行数变了，重新铺一遍控件
        this.init();
    }

    private void send(int action, String id, int level) {
        ItemStack stack = heldWhisper();
        if (stack.isEmpty()) {
            return;
        }
        ModNetwork.applyListChange(stack, WhisperListPayload.KIND_EFFECT, action, id, level);
        PacketDistributor.sendToServer(
                new WhisperListPayload(WhisperListPayload.KIND_EFFECT, action, id, level));
    }
}
