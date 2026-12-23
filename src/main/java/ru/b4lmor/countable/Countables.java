package ru.b4lmor.countable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Публичный API. Инвариант: countable-стек имеет count == 1, количество лежит в {@link Countable#AMOUNT}.
 * Единицы никогда не теряются и не создаются при переносе: всё идёт через {@link #move}.
 */
public final class Countables {
    private static final String[] SUFFIXES = {"", "k", "M", "B", "T", "Qa", "Qi"};

    private Countables() {}

    /** Предмет-наследник CountableItem или предмет с тегом countable:countable. */
    public static boolean isCountable(ItemStack stack) {
        return stack.getItem() instanceof CountableItem || stack.is(Countable.TAG);
    }

    /** Количество единиц; для обычных предметов это getCount(). */
    public static long total(ItemStack stack) {
        if (stack.isEmpty() || !isCountable(stack)) return stack.getCount();
        long amount = Math.max(1L, stack.getOrDefault(Countable.AMOUNT.get(), 1L));
        // count > 1 бывает у стеков, созданных до добавления тега, и от чужих модов; учитываем, чтобы ничего не потерять
        int count = Math.max(1, stack.getCount());
        return amount > Long.MAX_VALUE / count ? Long.MAX_VALUE : amount * count;
    }

    /** Лимит единиц в одном стеке. Отсутствие компонента означает отсутствие лимита. */
    public static long limitOf(ItemStack stack) {
        if (stack.isEmpty() || !isCountable(stack)) return stack.getMaxStackSize();
        long itemCap = StackLimits.itemLimitOf(stack.getItem());
        long component = stack.getOrDefault(Countable.LIMIT.get(), Long.MAX_VALUE);
        return Math.max(1L, Math.min(component, itemCap));
    }

    /** Жёсткий item-level лимит (JSON / register / конструктор CountableItem), не зависящий от стека. Long.MAX_VALUE = нет лимита. */
    public static long itemLimitOf(ItemStack stack) {
        return stack.isEmpty() ? Long.MAX_VALUE : StackLimits.itemLimitOf(stack.getItem());
    }

    /** Сколько единиц ещё можно добавить в стек с учётом лимита. */
    public static long space(ItemStack stack) {
        long limit = limitOf(stack);
        long total = total(stack);
        return limit > total ? limit - total : 0;
    }

    /** Задаёт количество. total <= 0 опустошает стек. Только для countable-стеков. */
    public static void setTotal(ItemStack stack, long total) {
        if (total <= 0) {
            stack.setCount(0);
            return;
        }
        long limit = limitOf(stack);
        long clamped = Math.min(total, limit);
        stack.setCount(1);
        if (clamped == 1) stack.remove(Countable.AMOUNT.get());
        else stack.set(Countable.AMOUNT.get(), clamped);
    }

    public static ItemStack of(Item item, long amount) {
        ItemStack stack = new ItemStack(item);
        setTotal(stack, amount);
        return stack;
    }

    public static ItemStack of(Item item, long amount, long limit) {
        ItemStack stack = new ItemStack(item);
        setLimit(stack, limit);
        setTotal(stack, Math.min(amount, Math.max(1L, limit)));
        return stack;
    }

    public static ItemStack copyWithTotal(ItemStack stack, long total) {
        ItemStack copy = stack.copy();
        setTotal(copy, total);
        return copy;
    }

    /** Копия с заданным количеством и лимитом (количество обрезается по лимиту). */
    public static ItemStack copyWithTotal(ItemStack stack, long total, long limit) {
        ItemStack copy = stack.copy();
        setLimit(copy, limit);
        setTotal(copy, Math.min(total, Math.max(1L, limit)));
        return copy;
    }

    public static void setLimit(ItemStack stack, long limit) {
        long cap = StackLimits.itemLimitOf(stack.getItem());
        long clamped = Math.min(Math.max(1L, limit), cap);
        if (clamped >= Long.MAX_VALUE) stack.remove(Countable.LIMIT.get());
        else stack.set(Countable.LIMIT.get(), clamped);
    }

    /** Программная регистрация жёсткого лимита предмета (минимум с уже объявленными). */
    public static void registerItemLimit(net.minecraft.world.item.Item item, long limit) {
        StackLimits.register(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item), limit);
    }

    /** Программная регистрация жёсткого лимита предмета по id ресурса. */
    public static void registerItemLimit(ResourceLocation itemId, long limit) {
        StackLimits.register(itemId, limit);
    }

    /** Один предмет и одинаковые компоненты (кроме количества и лимита). */
    public static boolean canMerge(ItemStack a, ItemStack b) {
        if (a.isEmpty() || b.isEmpty() || !isCountable(a) || !a.is(b.getItem())) return false;
        return ItemStack.isSameItemSameComponents(normalize(a), normalize(b));
    }

    private static ItemStack normalize(ItemStack stack) {
        ItemStack copy = stack.copy();
        setTotal(copy, 1);
        copy.remove(Countable.LIMIT.get());
        return copy;
    }

    /** Переносит до max единиц из from в to (стеки должны проходить canMerge). Возвращает перенесённое. */
    public static long move(ItemStack from, ItemStack to, long max) {
        long source = total(from);
        long target = total(to);
        long moved = Math.max(0, Math.min(max, Math.min(source, space(to))));
        if (moved > 0) {
            setTotal(to, target + moved);
            setTotal(from, source - moved);
        }
        return moved;
    }

    /** Сколько единиц предмета в инвентаре (сумма по всем стекам, с насыщением). */
    public static long countIn(Inventory inventory, Item item) {
        long sum = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(item)) continue;
            long total = total(stack);
            sum = total > Long.MAX_VALUE - sum ? Long.MAX_VALUE : sum + total;
        }
        return sum;
    }

    /** Списывает amount единиц целиком или не списывает ничего. Вызывать на сервере. */
    public static boolean tryTake(Inventory inventory, Item item, long amount) {
        if (amount < 0) throw new IllegalArgumentException("amount < 0: " + amount);
        if (countIn(inventory, item) < amount) return false;
        long left = amount;
        for (int i = 0; i < inventory.getContainerSize() && left > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(item)) continue;
            long have = total(stack);
            long taken = Math.min(have, left);
            if (taken == have) inventory.setItem(i, ItemStack.EMPTY);
            else setTotal(stack, have - taken);
            left -= taken;
        }
        inventory.setChanged();
        return true;
    }

    public static void give(Player player, Item item, long amount) {
        give(player, new ItemStack(item), amount);
    }

    public static void give(Player player, Item item, long amount, long limit) {
        ItemStack prototype = new ItemStack(item);
        setLimit(prototype, limit);
        give(player, prototype, amount);
    }

    /** Выдаёт amount копий образца (с его компонентами); что не поместилось, выбрасывается. Вызывать на сервере. */
    public static void give(Player player, ItemStack prototype, long amount) {
        if (amount <= 0 || !isCountable(prototype)) return;
        long left = amount;
        long limit = limitOf(prototype);
        while (left > 0) {
            long chunk = Math.min(left, limit);
            ItemStack stack = copyWithTotal(prototype, chunk);
            player.getInventory().add(stack);
            if (!stack.isEmpty()) player.drop(stack, false);
            left -= chunk;
        }
    }

    /** 999, 1.1k, 3.4M ... всегда с округлением вниз. */
    public static String format(long value) {
        if (value < 1000) return Long.toString(value);
        long unit = 1000;
        int i = 1;
        while (value / unit >= 1000) {
            unit *= 1000;
            i++;
        }
        long whole = value / unit;
        long tenth = value % unit / (unit / 10);
        return whole < 100 && tenth > 0 ? whole + "." + tenth + SUFFIXES[i] : whole + SUFFIXES[i];
    }
}
