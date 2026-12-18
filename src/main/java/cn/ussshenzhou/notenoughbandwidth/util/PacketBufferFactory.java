package cn.ussshenzhou.notenoughbandwidth.util;

import com.mojang.logging.LogUtils;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;

/**
 * Creates RegistryFriendlyByteBuf instances for aggregated subpackets while preserving
 * mod-provided subclasses such as CreativeCore's CreativeByteBuf (used by PlayerRevive,
 * LittleTiles, AmbientSounds, etc.) without a hard compile-time dependency.
 */
public final class PacketBufferFactory {
    private static volatile boolean initialized = false;
    @Nullable
    private static Constructor<? extends RegistryFriendlyByteBuf> creativeBufCtor = null;

    private PacketBufferFactory() {
    }

    @SuppressWarnings("unchecked")
    private static void ensureInit() {
        if (initialized) {
            return;
        }
        synchronized (PacketBufferFactory.class) {
            if (initialized) {
                return;
            }
            try {
                Class<?> cls = Class.forName("team.creative.creativecore.common.network.CreativeByteBuf");
                if (RegistryFriendlyByteBuf.class.isAssignableFrom(cls)) {
                    Constructor<?> ctor = cls.getConstructor(
                            ByteBuf.class, RegistryAccess.class, ConnectionType.class, Connection.class
                    );
                    creativeBufCtor = (Constructor<? extends RegistryFriendlyByteBuf>) ctor;
                    LogUtils.getLogger().info("NEB: Detected CreativeCore CreativeByteBuf; enabling seamless subpacket buffer wrapping.");
                }
            } catch (ClassNotFoundException ignored) {
                creativeBufCtor = null;
            } catch (Throwable t) {
                creativeBufCtor = null;
                LogUtils.getLogger().warn("NEB: Failed to bind CreativeByteBuf constructor; falling back to vanilla RegistryFriendlyByteBuf.", t);
            }
            initialized = true;
        }
    }

    public static RegistryFriendlyByteBuf wrap(ByteBuf raw, RegistryAccess registryAccess,
                                               ConnectionType connectionType, @Nullable Connection connection) {
        ensureInit();
        var ctor = creativeBufCtor;
        if (ctor != null && connection != null) {
            try {
                return ctor.newInstance(raw, registryAccess, connectionType, connection);
            } catch (Throwable t) {
                LogUtils.getLogger().error("NEB: Failed to construct CreativeByteBuf; disabling wrapper.", t);
                creativeBufCtor = null;
            }
        }
        return new RegistryFriendlyByteBuf(raw, registryAccess, connectionType);
    }
}
