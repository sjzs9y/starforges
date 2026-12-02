package com.starforge.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.starforge.network.AdjustPayload;
import com.starforge.network.CycleModePayload;
import com.starforge.registry.ModMenus;
import com.starforge.whisper.WhisperData;
import com.starforge.whisper.WhisperItem;
import com.starforge.whisper.WhisperMode;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client-only glue: the "G" (open menu) and "Z" (switch right-click mode) key bindings.
 *
 * <p>This class is only touched when {@code FMLEnvironment.dist.isClient()}, so a dedicated server
 * never loads it.</p>
 */
public final class ClientSetup {

    /** 71 is GLFW_KEY_G. The number is used directly to avoid depending on the LWJGL classes. */
    private static final int KEY_G = 71;
    /** 90 is GLFW_KEY_Z. */
    private static final int KEY_Z = 90;

    public static final KeyMapping OPEN_MENU = new KeyMapping(
            "key.starforge.open_whisper",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            KEY_G,
            "key.categories.starforge");

    public static final KeyMapping SWITCH_MODE = new KeyMapping(
            "key.starforge.switch_mode",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            KEY_Z,
            "key.categories.starforge");

    /** Called once during mod construction, client side only. */
    public static void init(net.neoforged.bus.api.IEventBus modEventBus) {
        NeoForge.EVENT_BUS.addListener(ClientSetup::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onMouseScroll);
        modEventBus.addListener(ClientSetup::registerRenderers);
        modEventBus.addListener(ClientSetup::registerScreens);
    }

    /**
     * 加速模式 + 潜行 + 滚轮 = 调整下一次右键加速用的倍率。
     *
     * <p>滚轮本来会切换快捷栏，所以这里必须取消事件；倍率本身交给服务端算，
     * 客户端只做一个即时反馈。</p>
     */
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null) {
            return;
        }
        if (!minecraft.player.isShiftKeyDown()) {
            return;
        }
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!(stack.getItem() instanceof WhisperItem)) {
            return;
        }
        if (WhisperData.getMode(stack) != WhisperMode.ACCELERATE) {
            return;
        }
        double delta = event.getScrollDeltaY();
        if (delta == 0.0D) {
            return;
        }

        event.setCanceled(true);
        int direction = delta > 0.0D ? 1 : -1;
        WhisperData.stepAccelMultiplier(stack, direction);
        PacketDistributor.sendToServer(new AdjustPayload(AdjustPayload.OPTION_ACCEL, direction));
    }

    /** 拆解台界面。 */
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.UNCRAFTING_TABLE.get(), UncraftingScreen::new);
    }

    /** 注册「加速」悬浮文字的渲染器。 */
    public static void registerRenderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(com.starforge.registry.ModEntities.ACCEL_DISPLAY.get(),
                WhisperAccelDisplayRenderer::new);
    }

    /** Called through the mod event bus, client side only. */
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_MENU);
        event.register(SWITCH_MODE);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();

        while (OPEN_MENU.consumeClick()) {
            if (minecraft.player == null || minecraft.screen != null) {
                continue;
            }
            if (minecraft.player.getMainHandItem().getItem() instanceof WhisperItem) {
                minecraft.setScreen(new WhisperScreen());
            }
        }

        while (SWITCH_MODE.consumeClick()) {
            if (minecraft.player == null || minecraft.screen != null) {
                continue;
            }
            if (minecraft.player.getMainHandItem().getItem() instanceof WhisperItem) {
                PacketDistributor.sendToServer(new CycleModePayload());
            }
        }
    }

    private ClientSetup() {
    }
}
