package ru.b4lmor.countable.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import ru.b4lmor.countable.Countables;

public final class CountableClient {
    private CountableClient() {}

    /** Теги на момент регистрации ещё не известны, поэтому вешаем на все предметы и проверяем при отрисовке. */
    public static void registerDecorations(RegisterItemDecorationsEvent event) {
        for (Item item : BuiltInRegistries.ITEM) {
            event.register(item, CountableClient::drawAmount);
        }
    }

    private static boolean drawAmount(GuiGraphics graphics, Font font, ItemStack stack, int x, int y) {
        if (!Countables.isCountable(stack)) return false;
        long total = Countables.total(stack);
        if (total <= 1) return false;
        String text = Countables.format(total);
        int width = font.width(text);
        float scale = Math.min(1f, 16f / width); // длинное число сжимаем до ширины слота

        graphics.pose().pushPose();
        graphics.pose().translate(x + 17, y + 16, 200);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, -width, -font.lineHeight + 2, 0xFFFFFF, true);
        graphics.pose().popPose();
        return true;
    }

    public static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!Countables.isCountable(stack)) return;
        long total = Countables.total(stack);
        if (total >= 1000) event.getToolTip().add(Component.literal("× " + String.format("%,d", total)));
    }
}
