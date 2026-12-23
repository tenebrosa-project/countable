package ru.b4lmor.countable;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import ru.b4lmor.countable.client.CountableClient;

@Mod(Countable.MODID)
public class Countable {
    public static final String MODID = "countable";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Любой предмет с этим тегом становится countable (в том числе ванильный). */
    public static final TagKey<Item> TAG =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(MODID, "countable"));

    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, MODID);

    /** Количество единиц в стеке. Отсутствие компонента означает 1. Значение всегда >= 1. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> AMOUNT =
            COMPONENTS.registerComponentType("amount", b -> b
                    .persistent(Codec.LONG.validate(v -> v >= 1
                            ? DataResult.success(v)
                            : DataResult.error(() -> "amount must be >= 1: " + v)))
                    .networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** Максимальное количество единиц в одном стеке. Отсутствие компонента означает "без лимита" (или лимит по умолчанию). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> LIMIT =
            COMPONENTS.registerComponentType("limit", b -> b
                    .persistent(Codec.LONG.validate(v -> v >= 1
                            ? DataResult.success(v)
                            : DataResult.error(() -> "limit must be >= 1: " + v)))
                    .networkSynchronized(ByteBufCodecs.VAR_LONG));

    public Countable(IEventBus modBus) {
        COMPONENTS.register(modBus);
        modBus.addListener(StackLimitsSync::onRegisterPayloadHandlers);
        NeoForge.EVENT_BUS.addListener(StackLimitsSync::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(CountableEvents::onStackedOn);
        NeoForge.EVENT_BUS.addListener(CountableEvents::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(CountableEvents::registerCommands);
        NeoForge.EVENT_BUS.addListener(Countable::onAddReloadListener);
        modBus.addListener(Countable::onRegisterClientReloadListeners);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modBus.addListener(CountableClient::registerDecorations);
            NeoForge.EVENT_BUS.addListener(CountableClient::tooltip);
        }
    }

    private static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(StackLimits.INSTANCE);
    }

    private static void onRegisterClientReloadListeners(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(StackLimits.INSTANCE);
    }
}
