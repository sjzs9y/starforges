package com.starforge.client;

import com.starforge.network.AdjustPayload;
import com.starforge.network.ModNetwork;
import com.starforge.network.TogglePayload;
import com.starforge.whisper.WhisperAbility;
import com.starforge.whisper.WhisperData;
import com.starforge.whisper.WhisperItem;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The "轻语轻扬" menu: one plain toggle button per ability, plus a few numeric options
 * (duplicate count, acceleration limit, current acceleration multiplier) that can be
 * changed in game with the - / + buttons.
 *
 * <p>The buttons read their state straight from the held item stack, which already contains the
 * synced custom data, so opening the screen needs no extra round trip.</p>
 */
public class WhisperScreen extends Screen {

    private static final int PANEL_WIDTH = 220;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ROW_STEP = 22;
    /** 每列最多放几行；超过就自动分成多列，避免界面越加越长。 */
    private static final int MAX_ROWS = 8;
    private static final int COLUMN_GAP = 6;
    private static final int SETTING_BUTTON_WIDTH = 22;

    /** 数值行的顺序，和 {@link AdjustPayload} 里的 option 一一对应。 */
    private static final int[] SETTING_OPTIONS = {
            AdjustPayload.OPTION_DUPLICATE_COUNT,
            AdjustPayload.OPTION_MAX_ACCEL,
            AdjustPayload.OPTION_ACCEL
    };

    private final Map<WhisperAbility, Button> buttons = new EnumMap<>(WhisperAbility.class);

    private int gridTop;
    private int settingsTop;
    private int panelWidth;

    public WhisperScreen() {
        super(Component.translatable("screen.starforge.whisper"));
    }

    @Override
    protected void init() {
        this.buttons.clear();

        WhisperAbility[] abilities = WhisperAbility.all();
        int count = abilities.length;

        // 自动分列：超过 MAX_ROWS 行就再开一列
        int columns = (count + MAX_ROWS - 1) / MAX_ROWS;
        int rows = (count + columns - 1) / columns;

        int buttonWidth = Math.min(PANEL_WIDTH, (this.width - 40 - (columns - 1) * COLUMN_GAP) / columns);
        this.panelWidth = columns * buttonWidth + (columns - 1) * COLUMN_GAP;

        int gridHeight = (rows - 1) * ROW_STEP + BUTTON_HEIGHT;
        int settingsHeight = (SETTING_OPTIONS.length - 1) * ROW_STEP + BUTTON_HEIGHT;
        int editorHeight = ROW_STEP;
        int totalHeight = gridHeight + 12 + settingsHeight + 6 + editorHeight;

        int left = (this.width - this.panelWidth) / 2;
        int top = Math.max(30, (this.height - totalHeight) / 2);
        this.gridTop = top;

        for (int i = 0; i < count; i++) {
            WhisperAbility ability = abilities[i];
            int column = i / rows;
            int row = i % rows;
            int x = left + column * (buttonWidth + COLUMN_GAP);
            int y = top + row * ROW_STEP;

            Button button = Button.builder(label(ability), b -> toggle(ability))
                    .bounds(x, y, buttonWidth, BUTTON_HEIGHT)
                    .build();
            this.buttons.put(ability, button);
            this.addRenderableWidget(button);
        }

        // 数值行：左边 -，右边 +，中间的「名字：数值」在 render 里画
        this.settingsTop = top + gridHeight + 12;
        for (int i = 0; i < SETTING_OPTIONS.length; i++) {
            int option = SETTING_OPTIONS[i];
            int y = this.settingsTop + i * ROW_STEP;

            this.addRenderableWidget(Button.builder(Component.literal("-"), b -> adjust(option, -1))
                    .bounds(left, y, SETTING_BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build());
            this.addRenderableWidget(Button.builder(Component.literal("+"), b -> adjust(option, 1))
                    .bounds(left + this.panelWidth - SETTING_BUTTON_WIDTH, y, SETTING_BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build());
        }

        // 底部两个入口：自定义 Buff / 自定义附魔
        int editorY = this.settingsTop + (SETTING_OPTIONS.length - 1) * ROW_STEP + BUTTON_HEIGHT + 6;
        int halfWidth = (this.panelWidth - COLUMN_GAP) / 2;
        this.addRenderableWidget(Button.builder(Component.translatable("screen.starforge.effects"),
                        b -> this.openEffects())
                .bounds(left, editorY, halfWidth, BUTTON_HEIGHT)
                .build());
        this.addRenderableWidget(Button.builder(Component.translatable("screen.starforge.enchants"),
                        b -> this.openEnchants())
                .bounds(left + halfWidth + COLUMN_GAP, editorY, halfWidth, BUTTON_HEIGHT)
                .build());
    }

    private void openEffects() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new WhisperEffectScreen(this));
        }
    }

    private void openEnchants() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(new WhisperEnchantScreen(this));
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int titleY = Math.max(6, this.gridTop - 18);
        guiGraphics.drawCenteredString(this.font, this.title, this.width / 2, titleY, 0xFFFFFF);

        ItemStack stack = heldItem();
        for (int i = 0; i < SETTING_OPTIONS.length; i++) {
            int y = this.settingsTop + i * ROW_STEP + 6;
            guiGraphics.drawCenteredString(this.font, settingLabel(SETTING_OPTIONS[i], stack),
                    this.width / 2, y, 0xFFD080);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void toggle(WhisperAbility ability) {
        ItemStack stack = heldItem();
        if (stack == null) {
            return;
        }
        boolean newValue = !WhisperData.isEnabled(stack, ability);

        // optimistic client update so the label reacts instantly
        if (newValue) {
            WhisperAbility exclusive = ability.getExclusive();
            if (exclusive != null) {
                WhisperData.setEnabled(stack, exclusive, false);
            }
        }
        WhisperData.setEnabled(stack, ability, newValue);

        PacketDistributor.sendToServer(new TogglePayload(ability.ordinal(), newValue));
        refreshLabels();
    }

    /** 数值行：本地先改一份让界面立刻有反应，再让服务端改真正的那份。 */
    private void adjust(int option, int direction) {
        ItemStack stack = heldItem();
        if (stack == null) {
            return;
        }
        ModNetwork.applyAdjust(stack, option, direction);
        PacketDistributor.sendToServer(new AdjustPayload(option, direction));
    }

    private void refreshLabels() {
        this.buttons.forEach((ability, button) -> button.setMessage(label(ability)));
    }

    private Component label(WhisperAbility ability) {
        ItemStack stack = heldItem();
        boolean on = stack != null && WhisperData.isEnabled(stack, ability);
        Component state = Component.translatable(on ? "gui.starforge.on" : "gui.starforge.off");
        return Component.translatable(ability.getTranslationKey()).append(": ").append(state);
    }

    private Component settingLabel(int option, ItemStack stack) {
        if (stack == null) {
            return Component.empty();
        }
        int value = switch (option) {
            case AdjustPayload.OPTION_MAX_ACCEL -> WhisperData.getMaxAccel(stack);
            case AdjustPayload.OPTION_ACCEL -> WhisperData.getAccelMultiplier(stack);
            default -> WhisperData.getDuplicateCount(stack);
        };
        String key = switch (option) {
            case AdjustPayload.OPTION_MAX_ACCEL -> "option.starforge.max_accel";
            case AdjustPayload.OPTION_ACCEL -> "option.starforge.accel";
            default -> "option.starforge.duplicate_count";
        };
        return Component.translatable(key, value);
    }

    private ItemStack heldItem() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return null;
        }
        ItemStack stack = minecraft.player.getMainHandItem();
        return stack.getItem() instanceof WhisperItem ? stack : null;
    }
}
