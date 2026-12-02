package com.starforge.network;

import com.starforge.Starforge;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: 在物品的自定义 Buff / 附魔列表里加一条、改等级或删一条。
 *
 * <p>只传注册名和等级，真正的写入还是服务端做，客户端没法塞进任意 NBT。</p>
 */
public record WhisperListPayload(int kind, int action, String id, int level) implements CustomPacketPayload {

    /** 自定义 Buff。 */
    public static final int KIND_EFFECT = 0;
    /** 自定义附魔。 */
    public static final int KIND_ENCHANT = 1;

    /** 新增或修改等级。 */
    public static final int ACTION_SET = 0;
    /** 删除。 */
    public static final int ACTION_REMOVE = 1;

    public static final Type<WhisperListPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Starforge.MOD_ID, "whisper_list"));

    public static final StreamCodec<FriendlyByteBuf, WhisperListPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public WhisperListPayload decode(FriendlyByteBuf buffer) {
            return new WhisperListPayload(buffer.readInt(), buffer.readInt(), buffer.readUtf(), buffer.readInt());
        }

        @Override
        public void encode(FriendlyByteBuf buffer, WhisperListPayload payload) {
            buffer.writeInt(payload.kind());
            buffer.writeInt(payload.action());
            buffer.writeUtf(payload.id());
            buffer.writeInt(payload.level());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
