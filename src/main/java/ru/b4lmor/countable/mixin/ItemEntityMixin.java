package ru.b4lmor.countable.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.b4lmor.countable.Countables;

import java.util.Objects;
import java.util.UUID;

/** Лежащие рядом пачки объединяются в одну сущность. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {

    @Shadow private UUID target;
    @Shadow private int pickupDelay;
    @Shadow private int age;

    /** Ваниль не объединяет предметы с max stack = 1. */
    @WrapOperation(method = "isMergable",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I"))
    private int countable$mergable(ItemStack stack, Operation<Integer> original) {
        return Countables.isCountable(stack) ? Integer.MAX_VALUE : original.call(stack);
    }

    @Inject(method = "tryToMerge", at = @At("HEAD"), cancellable = true)
    private void countable$merge(ItemEntity other, CallbackInfo ci) {
        ItemEntity self = (ItemEntity) (Object) this;
        ItemStack mine = self.getItem();
        if (!Countables.isCountable(mine)) return;
        ci.cancel();

        ItemEntityMixin that = (ItemEntityMixin) (Object) other;
        if (!Objects.equals(target, that.target) || !Countables.canMerge(mine, other.getItem())
                || Countables.total(mine) > Long.MAX_VALUE - Countables.total(other.getItem())) return;

        ItemStack merged = mine.copy();
        long moved = Countables.move(other.getItem(), merged, Long.MAX_VALUE);
        if (moved <= 0) return;
        self.setItem(merged);
        pickupDelay = Math.max(pickupDelay, that.pickupDelay);
        age = Math.min(age, that.age);
        if (other.getItem().isEmpty()) other.discard();
    }
}
