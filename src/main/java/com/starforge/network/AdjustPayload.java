package com.starforge.network;

import com.starforge.Starforge;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: "把物品上的某个数值翻一倍（direction = 1）或减半（direction = -1）".
 *
 * <p>只传「哪个参数 + 方向」，真实数值由服务端从物品本身重新读取后计算，
 * 所以客户端改数字也不会和服务端打架。</p>
 */
public record AdjustPayload(int option, int direction) implements CustomPacketPayload {

    /** 复制模式一次掉多少个。 */
    public static final int OPTION_DUPLICATE_COUNT = 0;
    /** 加速倍率的上限。 */
    public static final int OPTION_MAX_ACCEL = 1;
    /** 下一次右键加速使用的倍率。 */
    public static final int OPTION_ACCEL = 2;

    public static final Type<AdjustPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Starforge.MOD_ID, "adjust_option"));

    public static final StreamCodec<FriendlyByteBuf, AdjustPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public AdjustPayload decode(FriendlyByteBuf buffer) {
            return new AdjustPayload(buffer.readInt(), buffer.readInt());
        }

        @Override
        public void encode(FriendlyByteBuf buffer, AdjustPayload payload) {
            buffer.writeInt(payload.option());
            buffer.writeInt(payload.direction());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
