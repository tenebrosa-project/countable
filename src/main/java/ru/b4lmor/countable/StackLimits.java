package ru.b4lmor.countable;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/**
 * Жёсткий (item-level) лимит единиц в одном стеке, не зависящий от конкретного стека.
 *
 * <p>Источники лимита (берётся минимум — самый строгий выигрывает; повысить объявленный лимит нельзя):
 * <ul>
 *   <li>JSON-файл {@code data/<namespace>/countable/stack_limits.json} — карта "item_id": limit,
 *       перечитывается при каждом /reload сервера (клиент получает эти лимиты пакетом при входе/после /reload).</li>
 *   <li>{@link #register(ResourceLocation, long)} / {@link Countables#registerItemLimit} — программная
 *       регистрация (например, в своём моде); переживает /reload.</li>
 *   <li>{@link CountableItem#CountableItem(net.minecraft.world.item.Item.Properties, long)} — лимит из конструктора.</li>
 *   <li>Карта {@code network} — значения, полученные с сервера (на клиенте). На сервере пуста.</li>
 * </ul>
 *
 * <p>Действует только на countable-предметы (тег {@code #countable:countable} или наследник {@link CountableItem}).
 * Компонент {@code countable:limit} на конкретном стеке может лишь дополнительно ограничить лимит ниже,
 * но не выше этого жёсткого потолка.</p>
 */
public final class StackLimits implements PreparableReloadListener {
    public static final StackLimits INSTANCE = new StackLimits();

    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Countable.MODID, "stack_limits");

    private final Map<ResourceLocation, Long> registered = new HashMap<>();
    private volatile Map<ResourceLocation, Long> json = Collections.emptyMap();
    /** Полученные с сервера лимиты (клиент). На сервере пуста. */
    volatile Map<ResourceLocation, Long> network = Collections.emptyMap();

    private StackLimits() {}

    /** Снимок серверных источников (registered + json, минимум) для синхронизации клиенту. */
    static Map<ResourceLocation, Long> serverSnapshot() {
        Map<ResourceLocation, Long> snapshot = new HashMap<>(INSTANCE.registered);
        INSTANCE.json.forEach((id, limit) -> snapshot.merge(id, limit, Math::min));
        return snapshot;
    }

    /** Лимит предмета по id ... */
    public static long itemLimit(ResourceLocation itemId) {
        long limit = Long.MAX_VALUE;
        Long reg = INSTANCE.registered.get(itemId);
        if (reg != null && reg < limit) limit = reg;
        Long file = INSTANCE.json.get(itemId);
        if (file != null && file < limit) limit = file;
        Long net = INSTANCE.network.get(itemId);
        if (net != null && net < limit) limit = net;
        return limit;
    }

    /** Программная регистрация жёсткого лимита (минимум с уже объявленными). Переживает /reload. */
    public static void register(ResourceLocation itemId, long limit) {
        if (limit < 1) throw new IllegalArgumentException("stack limit must be >= 1: " + limit);
        INSTANCE.registered.merge(itemId, limit, Math::min);
    }

    /** Лимит предмета от всех источников (JSON, register, конструктор CountableItem, сеть) — минимум. */
    public static long itemLimitOf(net.minecraft.world.item.Item item) {
        long limit = Long.MAX_VALUE;
        if (item instanceof CountableItem countableItem) {
            long declared = countableItem.hardLimit();
            if (declared < limit) limit = declared;
        }
        Long reg = INSTANCE.registered.get(BuiltInRegistries.ITEM.getKey(item));
        if (reg != null && reg < limit) limit = reg;
        Long file = INSTANCE.json.get(BuiltInRegistries.ITEM.getKey(item));
        if (file != null && file < limit) limit = file;
        Long net = INSTANCE.network.get(BuiltInRegistries.ITEM.getKey(item));
        if (net != null && net < limit) limit = net;
        return limit;
    }

    @Override
    public CompletableFuture<Void> reload(PreparableReloadListener.PreparationBarrier stage, ResourceManager resourceManager,
                                          ProfilerFiller preparationsProfiler, ProfilerFiller reloadProfiler,
                                          Executor backgroundExecutor, Executor gameExecutor) {
        // Важно: дождаться stage.wait(...), иначе PreparationBarrier не завершит allPreparations
        // и загрузка ресурсов (а значит и вся игра) повиснет на экране загрузки.
        return CompletableFuture.supplyAsync(() -> {
            Map<ResourceLocation, Long> parsed = new HashMap<>();
            // data/<namespace>/countable/stack_limits.json -> resource "<namespace>:countable/stack_limits.json"
            resourceManager.listResources("countable", location -> location.getPath().equals("countable/stack_limits.json"))
                    .forEach((location, resource) -> parse(location, resource, parsed));
            return parsed;
        }, backgroundExecutor)
                .thenCompose(stage::wait)
                .thenAcceptAsync(parsed -> {
                    INSTANCE.json = Collections.unmodifiableMap(parsed);
                    Countable.LOGGER.info("Loaded {} stack limit(s) from countable/stack_limits.json", parsed.size());
                }, gameExecutor);
    }

    @Override
    public String getName() {
        return "Countable stack limits";
    }

    private static void parse(ResourceLocation file, Resource resource, Map<ResourceLocation, Long> target) {
        try (Reader reader = new InputStreamReader(resource.open(), StandardCharsets.UTF_8)) {
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonObject()) {
                Countable.LOGGER.warn("Expected JSON object in {}, got {}", file, element);
                return;
            }
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                ResourceLocation itemId = ResourceLocation.tryParse(entry.getKey());
                if (itemId == null) {
                    Countable.LOGGER.warn("Invalid item id '{}' in {}, skipping", entry.getKey(), file);
                    continue;
                }
                long limit = entry.getValue().getAsLong();
                if (limit < 1) {
                    Countable.LOGGER.warn("Invalid stack limit {} for {} in {}, skipping", limit, itemId, file);
                    continue;
                }
                target.merge(itemId, limit, Math::min);
            }
        } catch (Exception e) {
            Countable.LOGGER.warn("Failed to parse {}: {}", file, e.getMessage());
        }
    }
}