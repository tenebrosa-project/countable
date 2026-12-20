package ru.b4lmor.countable.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.b4lmor.countable.Countables;

import java.util.Set;

/** Только клиент: выбор слотов и превью при перетаскивании. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {

    @Shadow protected boolean isQuickCrafting;
    @Shadow @Final protected Set<Slot> quickCraftSlots;
    @Shadow private int quickCraftingType;

    /** Ваниль добавляет слот, пока getCount() > числа слотов. */
    @ModifyExpressionValue(method = "mouseDragged",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getCount()I"))
    private int countable$dragCount(int original) {
        ItemStack stack = ((AbstractContainerScreen<?>) (Object) this).getMenu().getCarried();
        return Countables.isCountable(stack)
                ? (int) Math.min(Integer.MAX_VALUE, Countables.total(stack))
                : original;
    }

    /** Остаток на курсоре во время drag. */
    @WrapOperation(method = "render",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;copyWithCount(I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack countable$cursor(ItemStack stack, int count, Operation<ItemStack> original) {
        if (!Countables.isCountable(stack) || !isQuickCrafting || quickCraftSlots.size() <= 1) {
            return original.call(stack, count);
        }
        long left = Countables.total(stack) - countable$perSlot(stack) * quickCraftSlots.size();
        return Countables.copyWithTotal(stack, left);
    }

    /** Превью в слотах: ваниль обрезала бы его по max stack = 1. */
    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void countable$preview(GuiGraphics graphics, Slot slot, CallbackInfo ci) {
        if (!isQuickCrafting || quickCraftSlots.size() <= 1 || !quickCraftSlots.contains(slot)
                || quickCraftingType == 2) return;
        AbstractContainerMenu menu = ((AbstractContainerScreen<?>) (Object) this).getMenu();
        ItemStack carried = menu.getCarried();
        if (!Countables.isCountable(carried)
                || !AbstractContainerMenu.canItemQuickReplace(slot, carried, true)) return;

        long present = slot.hasItem() ? Countables.total(slot.getItem()) : 0;
        long per = countable$perSlot(carried);
        ItemStack preview = Countables.copyWithTotal(carried,
                per > Long.MAX_VALUE - present ? Long.MAX_VALUE : present + per);

        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 100);
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, 0x80FFFFFF);
        graphics.renderItem(preview, slot.x, slot.y);
        graphics.renderItemDecorations(Minecraft.getInstance().font, preview, slot.x, slot.y);
        graphics.pose().popPose();
        ci.cancel();
    }

    @Unique
    private long countable$perSlot(ItemStack carried) {
        return quickCraftingType == 0 ? Countables.total(carried) / Math.max(1, quickCraftSlots.size()) : 1;
    }
}
