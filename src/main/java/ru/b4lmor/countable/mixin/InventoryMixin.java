package ru.b4lmor.countable.mixin;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.b4lmor.countable.Countables;

/** Подбор с земли и любая выдача через Inventory#add: доливаем существующую пачку или берём свободный слот. */
@Mixin(Inventory.class)
public abstract class InventoryMixin {

    @Inject(method = "add(ILnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void countable$add(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot != -1 || stack.isEmpty() || !Countables.isCountable(stack)) return;
        Inventory self = (Inventory) (Object) this;
        boolean moved = false;
        for (int i = 0; i < self.getContainerSize() && !stack.isEmpty(); i++) {
            if (i >= self.items.size() && i < self.items.size() + self.armor.size()) continue;
            ItemStack target = self.getItem(i);
            if (Countables.canMerge(stack, target) && Countables.move(stack, target, Long.MAX_VALUE) > 0) {
                target.setPopTime(5);
                moved = true;
            }
        }
        while (!stack.isEmpty()) {
            int free = self.getFreeSlot();
            if (free < 0) break;
            long limit = Countables.limitOf(stack);
            long placedAmount = Math.min(Countables.total(stack), limit);
            ItemStack placed = Countables.copyWithTotal(stack, placedAmount);
            placed.setPopTime(5);
            self.setItem(free, placed);
            Countables.setTotal(stack, Countables.total(stack) - placedAmount);
            moved = true;
        }
        if (stack.isEmpty() && self.player.hasInfiniteMaterials()) {
            moved = true;
        }
        if (moved) self.setChanged();
        cir.setReturnValue(moved || stack.isEmpty());
    }
}
