package ru.b4lmor.countable;

import net.minecraft.world.item.Item;

/**
 * Удобство для своих предметов: countable без тега. Вся логика общая и живёт в {@link Countables},
 * миксинах и {@link CountableEvents}, так что ванильный предмет с тегом ведёт себя так же.
 */
public class CountableItem extends Item {
    public CountableItem(Properties properties) {
        super(properties.stacksTo(1));
    }
}
