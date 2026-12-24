package ru.b4lmor.countable.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.b4lmor.countable.Countables;

import java.util.Set;

/** Shift-клик, перетаскивание по слотам и двойной клик. */
@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Shadow private int quickcraftType;
    @Shadow private int quickcraftStatus;
    @Shadow @Final private Set<Slot> quickcraftSlots;

    @Shadow protected abstract void resetQuickCraft();

    /** Shift-клик: доливаем в существующие пачки, остаток раскладываем по пустым слотам с учётом лимита. */
    @Inject(method = "moveItemStackTo", at = @At("HEAD"), cancellable = true)
    private void countable$move(ItemStack stack, int start, int end, boolean reverse,
                                CallbackInfoReturnable<Boolean> cir) {
        if (stack.isEmpty() || !Countables.isCountable(stack)) return;
        AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
        boolean moved = false;
        for (int n = 0; n < end - start && !stack.isEmpty(); n++) {
            Slot slot = self.slots.get(reverse ? end - 1 - n : start + n);
            ItemStack target = slot.getItem();
            if (Countables.canMerge(stack, target) && slot.mayPlace(stack)
                    && Countables.move(stack, target, Long.MAX_VALUE) > 0) {
                slot.setChanged();
                moved = true;
            }
        }
        for (int n = 0; n < end - start && !stack.isEmpty(); n++) {
            Slot slot = self.slots.get(reverse ? end - 1 - n : start + n);
            if (!slot.hasItem() && slot.mayPlace(stack)) {
                long placed = Math.min(Countables.total(stack), Countables.limitOf(stack));
                slot.setByPlayer(Countables.copyWithTotal(stack, placed));
                slot.setChanged();
                Countables.setTotal(stack, Countables.total(stack) - placed);
                moved = true;
            }
        }
        cir.setReturnValue(moved);
    }

    @Inject(method = "canItemQuickReplace", at = @At("HEAD"), cancellable = true)
    private static void countable$quickReplace(@Nullable Slot slot, ItemStack stack, boolean sizeMatters,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (Countables.isCountable(stack)) {
            cir.setReturnValue(slot == null || !slot.hasItem()
                    || (Countables.canMerge(stack, slot.getItem()) && Countables.space(slot.getItem()) > 0));
        }
    }

    @Inject(method = "doClick", at = @At("HEAD"), cancellable = true)
    private void countable$click(int slotId, int button, ClickType type, Player player, CallbackInfo ci) {
        AbstractContainerMenu self = (AbstractContainerMenu) (Object) this;
        ItemStack carried = self.getCarried();
        if (!Countables.isCountable(carried)) return;

        if (type == ClickType.PICKUP_ALL) {
            if (slotId >= 0) countable$collect(self, slotId, player);
            ci.cancel();
            return;
        }

        // status 1 = drag идёт; type 2 = творческое клонирование, его оставляем ванили
        if (type != ClickType.QUICK_CRAFT || quickcraftStatus != 1 || quickcraftType == 2) return;

        int header = AbstractContainerMenu.getQuickcraftHeader(button);
        if (header == 1) {
            Slot slot = self.slots.get(slotId);
            if (AbstractContainerMenu.canItemQuickReplace(slot, carried, true) && slot.mayPlace(carried)
                    && Countables.total(carried) > quickcraftSlots.size() && self.canDragTo(slot)) {
                quickcraftSlots.add(slot);
            }
            ci.cancel();
        } else if (header == 2) {
            countable$finishDrag(self, carried, player);
            ci.cancel();
        }
    }

    @Unique
    private static void countable$collect(AbstractContainerMenu self, int slotId, Player player) {
        ItemStack carried = self.getCarried();
        Slot clicked = self.slots.get(slotId);
        if (clicked.hasItem() && clicked.mayPickup(player)) return;

        for (Slot slot : self.slots) {
            long free = Countables.space(carried);
            if (free <= 0) break;
            ItemStack stack = slot.getItem();
            if (!Countables.canMerge(carried, stack) || !slot.mayPickup(player)
                    || !self.canTakeItemForPickAll(carried, slot)) continue;
            long moved = Math.min(free, Countables.total(stack));
            if (moved <= 0) continue;
            ItemStack taken = Countables.copyWithTotal(stack, moved);
            Countables.move(stack, carried, moved);
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            slot.setChanged();
            slot.onTake(player, taken);
        }
    }

    @Unique
    private void countable$finishDrag(AbstractContainerMenu self, ItemStack carried, Player player) {
        if (quickcraftSlots.size() == 1) { // как в ванили: один слот = обычный клик
            int index = quickcraftSlots.iterator().next().index;
            int button = quickcraftType;
            resetQuickCraft();
            self.clicked(index, button, ClickType.PICKUP, player);
            return;
        }
        if (!quickcraftSlots.isEmpty()) {
            // ЛКМ: поровну, ПКМ: по одной
            long per = quickcraftType == 0 ? Countables.total(carried) / quickcraftSlots.size() : 1;
            ItemStack rest = carried.copy();
            for (Slot slot : quickcraftSlots) {
                if (per < 1 || rest.isEmpty()) break;
                if (!AbstractContainerMenu.canItemQuickReplace(slot, carried, true)
                        || !slot.mayPlace(carried) || !self.canDragTo(slot)) continue;
                if (slot.hasItem()) {
                    ItemStack merged = slot.getItem().copy();
                    Countables.move(rest, merged, per);
                    slot.setByPlayer(merged);
                } else {
                    long placed = Math.min(per, Math.min(Countables.total(rest), Countables.limitOf(rest)));
                    if (placed <= 0) continue;
                    slot.setByPlayer(Countables.copyWithTotal(rest, placed));
                    Countables.setTotal(rest, Countables.total(rest) - placed);
                }
            }
            self.setCarried(rest);
        }
        resetQuickCraft();
    }
}
