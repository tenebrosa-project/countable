package ru.b4lmor.countable;

import net.minecraft.world.item.Item;

/**
 * Удобство для своих предметов: countable без тега. Вся логика общая и живёт в {@link Countables},
 * миксинах и {@link CountableEvents}, так что ванильный предмет с тегом ведёт себя так же.
 */
public class CountableItem extends Item {
    private final long hardLimit;

    /** Без жёсткого лимита (только тег/компонент countable:limit на конкретном стеке). */
    public CountableItem(Properties properties) {
        this(properties, Long.MAX_VALUE);
    }

    /** Жёсткий лимит единиц в одном стеке: не зависит от стека и не может быть превышен компонентом/командой. */
    public CountableItem(Properties properties, long hardLimit) {
        super(properties.stacksTo(1));
        if (hardLimit < 1) throw new IllegalArgumentException("hard stack limit must be >= 1: " + hardLimit);
        this.hardLimit = hardLimit;
    }

    public long hardLimit() {
        return hardLimit;
    }
}
