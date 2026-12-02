package com.starforge.network;

import com.starforge.whisper.WhisperAbility;
import com.starforge.whisper.WhisperData;
import com.starforge.uncrafting.UncraftingMenu;
import com.starforge.whisper.WhisperItem;
import com.starforge.whisper.WhisperMode;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the mod's network payloads.
 */
public final class ModNetwork {

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(TogglePayload.TYPE, TogglePayload.STREAM_CODEC, ModNetwork::handleToggle);
        registrar.playToServer(CycleModePayload.TYPE, CycleModePayload.STREAM_CODEC, ModNetwork::handleCycleMode);
        registrar.playToServer(CycleUncraftPayload.TYPE, CycleUncraftPayload.STREAM_CODEC,
                ModNetwork::handleCycleUncraft);
        registrar.playToServer(AdjustPayload.TYPE, AdjustPayload.STREAM_CODEC, ModNetwork::handleAdjust);
    }

    /** 界面按钮 / 滚轮改数值：统一在这里落到物品 NBT 上。 */
    public static void applyAdjust(ItemStack stack, int option, int direction) {
        switch (option) {
            case AdjustPayload.OPTION_DUPLICATE_COUNT -> WhisperData.stepDuplicateCount(stack, direction);
            case AdjustPayload.OPTION_MAX_ACCEL -> WhisperData.stepMaxAccel(stack, direction);
            case AdjustPayload.OPTION_ACCEL -> WhisperData.stepAccelMultiplier(stack, direction);
            default -> {
                // 未知参数直接忽略
            }
        }
    }

    private static void handleAdjust(AdjustPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof WhisperItem)) {
                return;
            }

            applyAdjust(stack, payload.option(), payload.direction());

            if (payload.option() == AdjustPayload.OPTION_ACCEL) {
                player.displayClientMessage(Component.translatable("message.starforge.accel",
                        WhisperData.getAccelMultiplier(stack)), true);
            }
            player.inventoryMenu.broadcastChanges();
        });
    }

    /** 拆解台界面：切换匹配到的配方。 */
    private static void handleCycleUncraft(CycleUncraftPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player
                    && player.containerMenu instanceof UncraftingMenu menu) {
                menu.cycleRecipe(payload.delta());
            }
        });
    }

    /** Z 键：把主手物品的右键模式切到下一个，并在动作栏提示。 */
    private static void handleCycleMode(CycleModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof WhisperItem)) {
                return;
            }
            WhisperMode mode = WhisperData.cycleMode(stack);
            player.displayClientMessage(Component.translatable("message.starforge.mode",
                    Component.translatable(mode.getTranslationKey())), true);
            player.inventoryMenu.broadcastChanges();
        });
    }

    private static void handleToggle(TogglePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof WhisperItem)) {
                return;
            }

            WhisperAbility ability = WhisperAbility.byIndex(payload.ability());

            // 精准模式 / 幸运模式互斥：打开一个就把另一个关掉
            if (payload.value()) {
                WhisperAbility exclusive = ability.getExclusive();
                if (exclusive != null) {
                    WhisperData.setEnabled(stack, exclusive, false);
                }
            }

            WhisperData.setEnabled(stack, ability, payload.value());

            // push the new custom data to the client so the GUI shows the real state
            player.inventoryMenu.broadcastChanges();
        });
    }

    private ModNetwork() {
    }
}
