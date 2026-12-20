package ru.b4lmor.countable.mixin;

import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.b4lmor.countable.Countable;
import ru.b4lmor.countable.Countables;

/**
 * Делает любой предмет с тегом countable. Для countable-стека "count" в ванильных вызовах означает
 * единицы: grow/shrink/consume/split/copyWithCount работают с количеством из компонента.
 * Благодаря этому съедобное, блоки, стрелы из лука/раздатчика, крафт, печь и т.п. тратят ровно столько,
 * сколько нужно, а не всю пачку.
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    @Inject(method = "getMaxStackSize", at = @At("HEAD"), cancellable = true)
    private void countable$maxStack(CallbackInfoReturnable<Integer> cir) {
        if (Countables.isCountable((ItemStack) (Object) this)) cir.setReturnValue(1);
    }

    /** shrink(n) в ваниле = grow(-n), так что перехватываем одно место. */
    @Inject(method = "grow", at = @At("HEAD"), cancellable = true)
    private void countable$grow(int amount, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isEmpty() || !Countables.isCountable(self)) return;
        long total = Countables.total(self);
        long result = total + amount;
        if (amount > 0 && result < total) result = Long.MAX_VALUE; // насыщение
        Countables.setTotal(self, result);
        ci.cancel();
    }

    @Inject(method = "split", at = @At("HEAD"), cancellable = true)
    private void countable$split(int amount, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isEmpty() || !Countables.isCountable(self)) return;
        long units = Math.min(amount, Countables.total(self));
        if (units <= 0) {
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        ItemStack part = Countables.copyWithTotal(self, units);
        Countables.setTotal(self, Countables.total(self) - units);
        cir.setReturnValue(part);
    }

    /** Копия "на n штук": без этого снаряд вроде стрелы унёс бы с собой всю пачку. */
    @Inject(method = "copyWithCount", at = @At("HEAD"), cancellable = true)
    private void countable$copyWithCount(int count, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isEmpty() || !Countables.isCountable(self)) return;
        if (count <= 0) {
            ItemStack empty = self.copy();
            empty.remove(Countable.AMOUNT.get());
            empty.setCount(0);
            cir.setReturnValue(empty);
        } else {
            cir.setReturnValue(Countables.copyWithTotal(self, count));
        }
    }

    /** Ваниль обрезала бы count до max stack = 1 и потеряла бы старые стеки (64 стрелы до добавления тега). */
    @Inject(method = "limitSize", at = @At("HEAD"), cancellable = true, require = 0)
    private void countable$limit(int max, CallbackInfo ci) {
        ItemStack self = (ItemStack) (Object) this;
        if (self.isEmpty() || !Countables.isCountable(self)) return;
        Countables.setTotal(self, Countables.total(self));
        ci.cancel();
    }
}
