package com.starforge.whisper;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Reads and writes the on/off switches of the Whisper item, and locates the item in a player's
 * inventory.
 *
 * <p>The switches live in the item stack's {@code minecraft:custom_data} component, which is part
 * of the stack's data component map and is therefore automatically synchronised to the client.
 * That is why the GUI can read the current state without an extra request.</p>
 */
public final class WhisperData {

    private static final String ROOT = "Whisper";

    public static boolean isEnabled(ItemStack stack, WhisperAbility ability) {
        if (!(stack.getItem() instanceof WhisperItem)) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return false;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(ROOT)) {
            return false;
        }
        return tag.getCompound(ROOT).getBoolean(ability.getKey());
    }

    public static void setEnabled(ItemStack stack, WhisperAbility ability, boolean value) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        CompoundTag root = tag.getCompound(ROOT);
        root.putBoolean(ability.getKey(), value);
        tag.put(ROOT, root);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static void toggle(ItemStack stack, WhisperAbility ability) {
        setEnabled(stack, ability, !isEnabled(stack, ability));
    }

    // ------------------------------------------------------------------ 右键模式

    private static final String MODE_KEY = "Mode";

    public static WhisperMode getMode(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return WhisperMode.ATTACK;
        }
        CompoundTag tag = data.copyTag();
        if (!tag.contains(ROOT)) {
            return WhisperMode.ATTACK;
        }
        return WhisperMode.byKey(tag.getCompound(ROOT).getString(MODE_KEY));
    }

    public static void setMode(ItemStack stack, WhisperMode mode) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        CompoundTag root = tag.getCompound(ROOT);
        root.putString(MODE_KEY, mode.getKey());
        tag.put(ROOT, root);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Z 键：切到下一个模式。模式本身就是开关。 */
    public static WhisperMode cycleMode(ItemStack stack) {
        WhisperMode next = getMode(stack).next();
        setMode(stack, next);
        return next;
    }

    /**
     * 找出玩家身上的轻语轻扬：主手 → 副手 → 背包 36 格。
     *
     * <p>注意 {@code getInventory().items} 只有主背包那 36 格，不含副手，所以副手要单独判断。</p>
     *
     * @return 找到的物品栈，没找到返回 {@link ItemStack#EMPTY}
     */
    public static ItemStack findWhisper(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof WhisperItem) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof WhisperItem) {
            return off;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof WhisperItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** 玩家身上带着的物品里，某个被动开关是否处于打开状态。 */
    public static boolean isPassiveEnabled(Player player, WhisperAbility ability) {
        return isEnabled(findWhisper(player), ability);
    }

    /**
     * 这个生物是否「持有」轻语轻扬。
     *
     * <p>玩家查主手 / 副手 / 背包；其它生物只查装备栏（主手、副手、头盔、胸甲、护腿、靴子），
     * 不查它们的容器背包（马箱、狐狸叼着的东西之类）。</p>
     */
    public static boolean holdsWhisper(LivingEntity entity) {
        if (entity instanceof Player player) {
            return !findWhisper(player).isEmpty();
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (entity.getItemBySlot(slot).getItem() instanceof WhisperItem) {
                return true;
            }
        }
        return false;
    }

    /**
     * 秒杀白名单：创造模式玩家、旁观模式玩家、以及任何持有轻语轻扬的生物。
     *
     * <p>命中白名单时一击必杀不生效，改为固定伤害；范围攻击同理。</p>
     */
    public static boolean isProtectedTarget(LivingEntity target) {
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return true;
        }
        return holdsWhisper(target);
    }

    // ------------------------------------------------------------------ 可调参数（存在物品里，不进配置文件）

    /** 复制模式一次掉多少个的默认值。 */
    public static final int DEFAULT_DUPLICATE_COUNT = 64;
    /** 加速倍率上限的默认值。 */
    public static final int DEFAULT_MAX_ACCEL = 64;
    /** 复制数量的可调范围。 */
    public static final int MIN_DUPLICATE_COUNT = 1;
    public static final int MAX_DUPLICATE_COUNT = 512;
    /** 加速倍率的可调范围；上限本身也落在这个区间里。 */
    public static final int MIN_ACCEL = 1;
    public static final int MAX_ACCEL = 4096;

    private static final String DUPLICATE_COUNT_KEY = "DuplicateCount";
    private static final String MAX_ACCEL_KEY = "MaxAccel";
    private static final String ACCEL_KEY = "AccelMultiplier";

    public static int getDuplicateCount(ItemStack stack) {
        return readInt(stack, DUPLICATE_COUNT_KEY, DEFAULT_DUPLICATE_COUNT, MIN_DUPLICATE_COUNT, MAX_DUPLICATE_COUNT);
    }

    public static void setDuplicateCount(ItemStack stack, int value) {
        writeInt(stack, DUPLICATE_COUNT_KEY, clamp(value, MIN_DUPLICATE_COUNT, MAX_DUPLICATE_COUNT));
    }

    public static int getMaxAccel(ItemStack stack) {
        return readInt(stack, MAX_ACCEL_KEY, DEFAULT_MAX_ACCEL, MIN_ACCEL, MAX_ACCEL);
    }

    public static void setMaxAccel(ItemStack stack, int value) {
        writeInt(stack, MAX_ACCEL_KEY, clamp(value, MIN_ACCEL, MAX_ACCEL));
    }

    /** 下一次右键加速要用的倍率（潜行 + 滚轮调整）。 */
    public static int getAccelMultiplier(ItemStack stack) {
        int value = readInt(stack, ACCEL_KEY, MIN_ACCEL, MIN_ACCEL, MAX_ACCEL);
        return Math.min(value, getMaxAccel(stack));
    }

    public static void setAccelMultiplier(ItemStack stack, int value) {
        writeInt(stack, ACCEL_KEY, clamp(value, MIN_ACCEL, getMaxAccel(stack)));
    }

    /** 界面按钮 / 滚轮：往上翻一倍，或往下减半。 */
    public static void stepDuplicateCount(ItemStack stack, int direction) {
        int current = getDuplicateCount(stack);
        setDuplicateCount(stack, direction > 0 ? current * 2 : Math.max(MIN_DUPLICATE_COUNT, current / 2));
    }

    public static void stepMaxAccel(ItemStack stack, int direction) {
        int current = getMaxAccel(stack);
        setMaxAccel(stack, direction > 0 ? current * 2 : Math.max(MIN_ACCEL, current / 2));
        if (getAccelMultiplier(stack) > getMaxAccel(stack)) {
            writeInt(stack, ACCEL_KEY, getMaxAccel(stack));
        }
    }

    public static void stepAccelMultiplier(ItemStack stack, int direction) {
        int current = getAccelMultiplier(stack);
        setAccelMultiplier(stack, direction > 0 ? current * 2 : Math.max(MIN_ACCEL, current / 2));
    }

    private static int readInt(ItemStack stack, String key, int fallback, int min, int max) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return fallback;
        }
        CompoundTag root = data.copyTag().getCompound(ROOT);
        if (!root.contains(key)) {
            return fallback;
        }
        return clamp(root.getInt(key), min, max);
    }

    private static void writeInt(ItemStack stack, String key, int value) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        CompoundTag root = tag.getCompound(ROOT);
        root.putInt(key, value);
        tag.put(ROOT, root);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    // ------------------------------------------------------------------ 自定义 Buff / 附魔

    /** 一条自定义条目：注册名 + 等级（从 1 开始）。 */
    public record Entry(String id, int level) {
    }

    private static final String EFFECTS_KEY = "Effects";
    private static final String ENCHANTS_KEY = "Enchants";
    private static final String ENTRY_ID = "Id";
    private static final String ENTRY_LEVEL = "Level";
    /** 等级上限；255 已经远超原版，够玩。 */
    public static final int MAX_ENTRY_LEVEL = 255;

    public static List<Entry> getEffects(ItemStack stack) {
        return readEntries(stack, EFFECTS_KEY);
    }

    public static List<Entry> getEnchants(ItemStack stack) {
        return readEntries(stack, ENCHANTS_KEY);
    }

    public static boolean hasEffect(ItemStack stack, String id) {
        return findLevel(getEffects(stack), id) > 0;
    }

    /** 当前列表里的等级；没有这一条时返回 0。 */
    public static int getEffectLevel(ItemStack stack, String id) {
        return findLevel(getEffects(stack), id);
    }

    public static int getEnchantLevel(ItemStack stack, String id) {
        return findLevel(getEnchants(stack), id);
    }

    public static void setEffect(ItemStack stack, String id, int level) {
        writeEntries(stack, EFFECTS_KEY, withEntry(getEffects(stack), id, level));
    }

    public static void removeEffect(ItemStack stack, String id) {
        writeEntries(stack, EFFECTS_KEY, withoutEntry(getEffects(stack), id));
    }

    public static void setEnchant(ItemStack stack, String id, int level) {
        writeEntries(stack, ENCHANTS_KEY, withEntry(getEnchants(stack), id, level));
    }

    public static void removeEnchant(ItemStack stack, String id) {
        writeEntries(stack, ENCHANTS_KEY, withoutEntry(getEnchants(stack), id));
    }

    private static int findLevel(List<Entry> entries, String id) {
        for (Entry entry : entries) {
            if (entry.id().equals(id)) {
                return entry.level();
            }
        }
        return 0;
    }

    private static List<Entry> withEntry(List<Entry> entries, String id, int level) {
        int clamped = clamp(level, 1, MAX_ENTRY_LEVEL);
        List<Entry> result = new ArrayList<>();
        boolean replaced = false;
        for (Entry entry : entries) {
            if (entry.id().equals(id)) {
                result.add(new Entry(id, clamped));
                replaced = true;
            } else {
                result.add(entry);
            }
        }
        if (!replaced) {
            result.add(new Entry(id, clamped));
        }
        return result;
    }

    private static List<Entry> withoutEntry(List<Entry> entries, String id) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries) {
            if (!entry.id().equals(id)) {
                result.add(entry);
            }
        }
        return result;
    }

    private static List<Entry> readEntries(ItemStack stack, String key) {
        List<Entry> result = new ArrayList<>();
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return result;
        }
        ListTag list = data.copyTag().getCompound(ROOT).getList(key, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag tag = list.getCompound(i);
            String id = tag.getString(ENTRY_ID);
            if (id.isEmpty()) {
                continue;
            }
            result.add(new Entry(id, clamp(tag.getInt(ENTRY_LEVEL), 1, MAX_ENTRY_LEVEL)));
        }
        return result;
    }

    private static void writeEntries(ItemStack stack, String key, List<Entry> entries) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        CompoundTag root = tag.getCompound(ROOT);
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag one = new CompoundTag();
            one.putString(ENTRY_ID, entry.id());
            one.putInt(ENTRY_LEVEL, entry.level());
            list.add(one);
        }
        root.put(key, list);
        tag.put(ROOT, root);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private WhisperData() {
    }
}
