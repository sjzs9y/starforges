package com.starforge.whisper;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 「轻语轻扬」的防缴械 / 防强制丢失。
 *
 * <p>防缴械分三层，对应三种不同的抢东西方式：</p>
 * <ol>
 *   <li><b>丢出去</b>：{@link ItemTossEvent} 里把物品放回原槽位并强制同步给客户端
 *       （不能靠 {@code onDroppedByPlayer} 返回 false，那样客户端会留着一个空槽位）；</li>
 *   <li><b>死亡掉落</b>：从 {@link LivingDropsEvent} 里摘掉，重生后由快照补回；</li>
 *   <li><b>直接从背包里抹掉</b>（清背包、换槽位、销毁物品、被别的模组换成占位物）：每 tick 记录一份快照，
 *       发现物品没了就放回去。这一层没有任何事件可拦，只能靠补。</li>
 * </ol>
 *
 * <p>另外死亡掉落里的轻语会被过滤掉，重生后再由快照补回，相当于天生带「不掉落」。</p>
 *
 * <p>唯一的例外是玩家主动「潜行 + 丢弃」：这时会解除保护并把物品真正丢出去，
 * 直到再次捡起来为止。</p>
 */
public final class WhisperGuard {

    /** 背包主格子数（不含盔甲和副手）。 */
    private static final int MAIN_SLOTS = 36;
    /** {@code Inventory#getItem(int)} 里的副手槽位号。 */
    private static final int OFFHAND_SLOT = 40;

    /** 物品消失后等几 tick 再补，给其它模组的「收走 → 再放回」逻辑一点时间，避免重复补。 */
    private static final int RESTORE_DELAY_TICKS = 2;

    /** 每个玩家最近一次看到的轻语（快照，含 NBT）。 */
    private static final Map<UUID, Saved> SAVED = new HashMap<>();
    /** 玩家主动潜行丢出后，暂时不要补回来。 */
    private static final Set<UUID> RELEASED = new HashSet<>();
    /** 已经连续多少 tick 找不到物品。 */
    private static final Map<UUID, Integer> MISSING_TICKS = new HashMap<>();

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();

        Located found = locate(player);
        if (found != null) {
            RELEASED.remove(id);
            MISSING_TICKS.remove(id);
            Saved saved = SAVED.get(id);
            if (saved == null || saved.slot != found.slot || !ItemStack.matches(saved.stack, found.stack)) {
                SAVED.put(id, new Saved(found.stack.copy(), found.slot));
            }
            return;
        }

        // 死亡过程中不补：死亡掉落已经被过滤，等重生后再补到新身体里。
        if (player.isDeadOrDying()) {
            return;
        }

        Saved saved = SAVED.get(id);
        if (saved == null || RELEASED.contains(id)) {
            return;
        }

        int missing = MISSING_TICKS.merge(id, 1, Integer::sum);
        if (missing < RESTORE_DELAY_TICKS) {
            return;
        }
        if (restore(player, saved)) {
            MISSING_TICKS.remove(id);
        }
    }

    /**
     * 物品已经被 {@code drop} 从背包里拿出来了，这里把它放回原来的槽位并强制同步给客户端。
     *
     * <p>不能靠 {@code onDroppedByPlayer} 返回 false 来拦：服务端确实不会移除物品，
     * 但客户端是先在本地删掉再发请求的，服务端拒绝后不会补发槽位，玩家就会看到物品「消失」，
     * 点一下格子才回来。所以这里让掉落正常发生，再在事件里撤销并重发槽位。</p>
     */
    public static void onItemToss(ItemTossEvent event) {
        ItemEntity entity = event.getEntity();
        ItemStack tossed = entity.getItem();
        if (!(tossed.getItem() instanceof WhisperItem)) {
            return;
        }
        Player player = event.getPlayer();
        if (player == null || player.level().isClientSide()) {
            return;
        }

        if (player.isShiftKeyDown()) {
            // 玩家主动潜行丢弃：允许，并解除保护
            RELEASED.add(player.getUUID());
            SAVED.remove(player.getUUID());
            MISSING_TICKS.remove(player.getUUID());
            return;
        }

        event.setCanceled(true);
        entity.discard();

        ItemStack copy = tossed.copy();
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        if (inventory.getItem(slot).isEmpty()) {
            inventory.setItem(slot, copy);
        } else if (!inventory.add(copy)) {
            // 背包满了才真的丢出去，至少不会凭空消失
            player.drop(copy, false, false);
        }

        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.inventoryMenu.broadcastChanges();
        }
    }

    /** 死亡掉落里把轻语摘掉，重生后由快照补回。 */
    public static void onLivingDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        event.getDrops().removeIf(drop -> drop.getItem().getItem() instanceof WhisperItem);
    }

    /** 被耐久 / 消失诅咒之类销毁时，原样还给玩家。 */
    public static void onPlayerDestroyItem(PlayerDestroyItemEvent event) {
        if (!(event.getOriginal().getItem() instanceof WhisperItem)) {
            return;
        }
        event.getEntity().getInventory().add(event.getOriginal().copy());
    }

    /** 下线时清掉记录，避免换存档 / 换服时把旧快照带过去。 */
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        SAVED.remove(id);
        RELEASED.remove(id);
        MISSING_TICKS.remove(id);
    }

    // ------------------------------------------------------------------ 内部

    private static Located locate(Player player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < MAIN_SLOTS; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof WhisperItem) {
                return new Located(stack, slot);
            }
        }
        ItemStack offhand = player.getOffhandItem();
        if (offhand.getItem() instanceof WhisperItem) {
            return new Located(offhand, OFFHAND_SLOT);
        }
        return null;
    }

    private static boolean restore(ServerPlayer player, Saved saved) {
        Inventory inventory = player.getInventory();
        ItemStack stack = saved.stack.copy();

        if (saved.slot == OFFHAND_SLOT) {
            ItemStack offhand = player.getItemInHand(InteractionHand.OFF_HAND);
            if (offhand.isEmpty() || isSealedPlaceholder(offhand)) {
                player.setItemInHand(InteractionHand.OFF_HAND, stack);
                return true;
            }
            return inventory.add(stack);
        }

        if (saved.slot >= 0 && saved.slot < MAIN_SLOTS) {
            ItemStack occupant = inventory.getItem(saved.slot);
            if (occupant.isEmpty() || isSealedPlaceholder(occupant)) {
                inventory.setItem(saved.slot, stack);
                return true;
            }
        }
        return inventory.add(stack);
    }

    /**
     * 强占槽位的「封印物品」（L2Hostility 的 Ragnarok 会把槽位换成 {@code l2hostility:seal}）。
     *
     * <p>这类占位物里包着的就是被抢走的那件东西，直接覆盖掉它不会真的损失物品，
     * 因为我们的快照里本来就有完整的一份。</p>
     */
    private static boolean isSealedPlaceholder(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && "l2hostility".equals(id.getNamespace()) && "seal".equals(id.getPath());
    }

    private record Located(ItemStack stack, int slot) {
    }

    private static final class Saved {
        private final ItemStack stack;
        private final int slot;

        private Saved(ItemStack stack, int slot) {
            this.stack = stack;
            this.slot = slot;
        }
    }

    private WhisperGuard() {
    }
}
