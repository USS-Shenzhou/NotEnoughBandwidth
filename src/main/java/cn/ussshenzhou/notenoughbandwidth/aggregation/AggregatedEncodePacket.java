package cn.ussshenzhou.notenoughbandwidth.aggregation;

import cn.ussshenzhou.notenoughbandwidth.NotEnoughBandwidthConfig;
import com.mojang.logging.LogUtils;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.codec.IdDispatchCodec;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * @author USS_Shenzhou
 */
@SuppressWarnings("DataFlowIssue")
public class AggregatedEncodePacket {
    public final Identifier type;
    private final boolean isMinecraft;
    private final Packet<?> rawPacket;
    private final Packet<?> packet;
    private final CustomPacketPayload payload;

    public AggregatedEncodePacket(Packet<?> p, Identifier type) {
        this.rawPacket = p;
        if (p instanceof ServerboundCustomPayloadPacket(CustomPacketPayload pld)) {
            this.isMinecraft = false;
            this.packet = null;
            this.payload = pld;
        } else if (p instanceof ClientboundCustomPayloadPacket(CustomPacketPayload pld)) {
            this.isMinecraft = false;
            this.packet = null;
            this.payload = pld;
        } else {
            this.isMinecraft = true;
            this.packet = p;
            this.payload = null;
        }
        this.type = type;
    }

    public Packet<?> getRawPacket() {
        return rawPacket;
    }

    public boolean encode(ByteBuf buf, ProtocolInfo<?> protocolInfo, PacketFlow packetFlow) {
        if (isMinecraft) {
            return encodeVanilla(buf, protocolInfo);
        } else {
            return encodeCustom(buf, packetFlow);
        }
    }

    /**
     * @see IdDispatchCodec
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private boolean encodeVanilla(ByteBuf buf, ProtocolInfo<?> protocolInfo) {
        IdDispatchCodec<ByteBuf, Packet<?>, PacketType> vanillaCodec = (IdDispatchCodec) protocolInfo.codec();
        var type = vanillaCodec.typeGetter.apply(packet);
        int id = vanillaCodec.toId.getOrDefault(type, -1);
        if (id == -1) {
            LogUtils.getLogger().error("Skipped EncoderException: Sending unknown packet " + type);
            return false;
        }
        var entry = vanillaCodec.byId.get(id);
        var codec = (StreamCodec<ByteBuf, Packet<?>>) entry.serializer();
        try {
            codec.encode(buf, packet);
            return true;
        } catch (Exception e) {
            if (e instanceof IdDispatchCodec.DontDecorateException) {
                throw e;
            } else {
                LogUtils.getLogger().error("Skipped: Failed to encode packet " + type, e);
                NotEnoughBandwidthConfig.markRuntimeSkip(this.type.toString());
                return false;
            }
        }
    }

    @SuppressWarnings({"UnstableApiUsage", "unchecked"})
    private boolean encodeCustom(ByteBuf buf, PacketFlow packetFlow) {
        var codec = (StreamCodec<ByteBuf, CustomPacketPayload>) NetworkRegistry.getCodec(payload.type().id(), ConnectionProtocol.PLAY, packetFlow);
        if (codec == null) {
            LogUtils.getLogger().error("Skipped: Failed to find codec for packet " + payload.type().id());
            NotEnoughBandwidthConfig.markRuntimeSkip(this.type.toString());
            return false;
        }
        try {
            codec.encode(buf, payload);
            return true;
        } catch (Exception e) {
            if (e instanceof IdDispatchCodec.DontDecorateException) {
                throw e;
            } else {
                LogUtils.getLogger().error("Skipped: Failed to encode packet " + payload.type().id(), e);
                NotEnoughBandwidthConfig.markRuntimeSkip(this.type.toString());
                return false;
            }
        }
    }

}
