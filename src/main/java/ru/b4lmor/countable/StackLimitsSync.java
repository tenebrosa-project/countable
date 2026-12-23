package ru.b4lmor.countable;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.HashMap;
import java.util.Map;

/**
 * Синхронизация жёстких item-лимитов с сервера на клиентов (JSON + программная регистрация
 * живут только в данных сервера; клиенту они нужны для подсказок и предсказания интерфейса).
 */
public final class StackLimitsSync {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Countable.MODID, "limits_sync");

    public record Payload(Map<ResourceLocation, Long> limits) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Payload> TYPE = new CustomPacketPayload.Type<>(ID);

        @Override
        public CustomPacketPayload.Type<Payload> type() {
            return TYPE;
        }

        public static final net.minecraft.network.codec.StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.limits().size());
                    p.limits().forEach((id, limit) -> {
                        ResourceLocation.STREAM_CODEC.encode(buf, id);
                        buf.writeVarLong(limit);
                    });
                },
                buf -> {
                    int n = buf.readVarInt();
                    Map<ResourceLocation, Long> map = new HashMap<>();
                    for (int i = 0; i < n; i++) {
                        ResourceLocation id = ResourceLocation.STREAM_CODEC.decode(buf);
                        map.put(id, buf.readVarLong());
                    }
                    return new Payload(map);
                });
    }

    private StackLimitsSync() {}

    @SubscribeEvent
    public static void onRegisterPayloadHandlers(RegisterPayloadHandlersEvent event) {
        event.registrar("1.0").playToClient(Payload.TYPE, Payload.CODEC, StackLimitsSync::receive);
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        event.getRelevantPlayers().forEach(player -> {
            Map<ResourceLocation, Long> snapshot = StackLimits.serverSnapshot();
            if (snapshot.isEmpty()) return;
            player.connection.send(new Payload(snapshot).toVanillaClientbound());
        });
    }

    private static void receive(Payload payload, IPayloadContext context) {
        Map<ResourceLocation, Long> merged = new HashMap<>();
        payload.limits().forEach((id, limit) -> {
            if (limit >= 1) merged.merge(id, limit, Math::min);
        });
        StackLimits.INSTANCE.network = java.util.Collections.unmodifiableMap(merged);
        Countable.LOGGER.info("Received {} stack limit(s) from server", merged.size());
    }
}