package ru.b4lmor.countable;

import com.mojang.brigadier.arguments.LongArgumentType;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.ItemStackedOnOtherEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Collection;

/**
 * Клики мышью по слотам. Ванильная логика (split/safeInsert по count) для пачек с count = 1 работала бы
 * по одной единице, поэтому все клики с участием countable-стека обрабатываем здесь. Срабатывает и на
 * клиенте (предсказание), и на сервере.
 */
public final class CountableEvents {
    private CountableEvents() {}

    public static void onStackedOn(ItemStackedOnOtherEvent event) {
        ItemStack carried = event.getCarriedItem();
        ItemStack inSlot = event.getStackedOnItem();
        boolean carriedCountable = !carried.isEmpty() && Countables.isCountable(carried);
        boolean slotCountable = !inSlot.isEmpty() && Countables.isCountable(inSlot);
        if (!carriedCountable && !slotCountable) return;

        Slot slot = event.getSlot();
        Player player = event.getPlayer();
        ClickAction action = event.getClickAction();
        SlotAccess cursor = event.getCarriedSlotAccess();
        // Slot#allowModification = mayPickup && mayPlace(item), for output/result slots it is always false,
        // but taking the result onto the cursor is exactly the click we need to handle.
        boolean output = !slot.mayPlace(carriedCountable ? carried : inSlot);
        if (!output && !slot.allowModification(player)) return;

        boolean handled = carriedCountable
                ? clickWithPile(carried, inSlot, slot, action, player, cursor)
                : carried.isEmpty() && clickOnPile(inSlot, slot, action, player, cursor);
        if (handled) event.setCanceled(true);
    }

    /** На курсоре пачка. */
    private static boolean clickWithPile(ItemStack carried, ItemStack inSlot, Slot slot, ClickAction action,
                                         Player player, SlotAccess cursor) {
        boolean primary = action == ClickAction.PRIMARY;
        long total = Countables.total(carried);

        if (inSlot.isEmpty()) {
            if (!slot.mayPlace(carried)) return false;
            long limit = Countables.limitOf(carried);
            if (primary) {
                long placed = Math.min(total, limit);
                slot.setByPlayer(Countables.copyWithTotal(carried, placed));
                cursor.set(rest(carried, total - placed));
            } else {
                slot.setByPlayer(Countables.copyWithTotal(carried, 1));
                cursor.set(rest(carried, total - 1));
            }
            return true;
        }
        if (!Countables.canMerge(carried, inSlot)) return false; // разные стеки: ванильный обмен

        if (slot.mayPlace(carried)) {
            ItemStack merged = inSlot.copy();
            ItemStack rest = carried.copy();
            Countables.move(rest, merged, primary ? Long.MAX_VALUE : 1);
            slot.setByPlayer(merged);
            cursor.set(rest);
        } else if (slot.mayPickup(player)) {
            // слот только на выдачу (результат крафта): забираем содержимое на курсор
            ItemStack taken = slot.safeTake((int) Math.min(Integer.MAX_VALUE, Countables.total(inSlot)),
                    Integer.MAX_VALUE, player);
            ItemStack rest = carried.copy();
            Countables.move(taken, rest, Long.MAX_VALUE);
            cursor.set(rest);
        }
        return true;
    }

    /** Курсор пуст, кликнули по пачке в слоте. */
    private static boolean clickOnPile(ItemStack inSlot, Slot slot, ClickAction action, Player player,
                                       SlotAccess cursor) {
        if (!slot.mayPickup(player)) return false;
        if (!slot.mayPlace(inSlot)) return false; // слот выдачи: ваниль, количество там обычное

        long total = Countables.total(inSlot);
        if (action == ClickAction.SECONDARY && total > 1) {
            long half = total - total / 2;
            cursor.set(Countables.copyWithTotal(inSlot, half));
            slot.setByPlayer(Countables.copyWithTotal(inSlot, total - half));
            slot.onTake(player, cursor.get());
        } else {
            ItemStack whole = inSlot.copy();
            slot.setByPlayer(ItemStack.EMPTY);
            cursor.set(whole);
            slot.onTake(player, whole);
        }
        return true;
    }

    private static ItemStack rest(ItemStack stack, long total) {
        return total <= 0 ? ItemStack.EMPTY : Countables.copyWithTotal(stack, total);
    }

    /**
     * Раз в секунду приводим инвентарь игрока к инварианту count == 1: так нормализуются стеки,
     * созданные до добавления тега (например 64 стрелы).
     */
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && stack.getCount() != 1 && Countables.isCountable(stack)) {
                Countables.setTotal(stack, Countables.total(stack));
            }
        }
    }

    /** /countable give: ванильный /give ограничен 100 единицами для предметов с max stack = 1. */
    public static void registerCommands(RegisterCommandsEvent event) {
        CommandBuildContext context = event.getBuildContext();
        event.getDispatcher().register(Commands.literal("countable")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("give")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("item", ItemArgument.item(context))
                                        .then(Commands.argument("amount", LongArgumentType.longArg(1))
                                                .executes(ctx -> give(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                                        ItemArgument.getItem(ctx, "item").createItemStack(1, false),
                                                        LongArgumentType.getLong(ctx, "amount"), Long.MAX_VALUE))
                                                .then(Commands.argument("limit", LongArgumentType.longArg(1))
                                                        .executes(ctx -> give(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                                                ItemArgument.getItem(ctx, "item").createItemStack(1, false),
                                                                LongArgumentType.getLong(ctx, "amount"),
                                                                LongArgumentType.getLong(ctx, "limit")))))))));
    }

    private static int give(net.minecraft.commands.CommandSourceStack source, Collection<ServerPlayer> targets,
                            ItemStack prototype, long amount, long limit) {
        if (!Countables.isCountable(prototype)) {
            source.sendFailure(Component.literal("Item is not countable (add it to #countable:countable)"));
            return 0;
        }
        Countables.setLimit(prototype, limit);
        long effectiveLimit = Countables.limitOf(prototype);
        for (ServerPlayer target : targets) {
            Countables.give(target, prototype, amount);
        }
        source.sendSuccess(() -> Component.literal(
                "Gave " + amount + " to " + targets.size() + " player(s)"
                        + (effectiveLimit < Long.MAX_VALUE ? " (hard stack limit " + effectiveLimit + ")" : "")), true);
        return targets.size();
    }
}
