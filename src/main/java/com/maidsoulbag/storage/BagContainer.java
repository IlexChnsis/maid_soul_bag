package com.maidsoulbag.storage;

import com.maidsoulbag.logic.BagUtil;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import top.theillusivec4.curios.api.SlotResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A 27 slot container that reads/writes the soul bag item's data component.
 * The GUI itself is the vanilla three-row chest menu (no custom screen code).
 * <p>
 * The bag can also be written by the server while the GUI is open (the broom automation recalls a
 * maid on the same tick the player opens the bag, for example). To keep that from being rolled
 * back, the container remembers which bag it was built from plus the exact stacks it read, and on
 * save only pushes back the slots the player actually changed - and only while the live bag still
 * matches what the GUI started from.
 */
public class BagContainer extends SimpleContainer {
    private final Player player;
    /** Slot identifier of the worn bag when the GUI was opened ("charm" and so on). */
    private final String slotId;
    /** Index of the worn bag inside that slot. */
    private final int slotIndex;
    /** What the bag contained when the GUI opened; used to detect external writes. */
    private final List<ItemStack> synced;
    private boolean ready;

    public BagContainer(Player player) {
        super(BagUtil.CAPACITY);
        this.player = player;
        SlotResult found = player instanceof ServerPlayer serverPlayer
                ? BagUtil.findBagSlot(serverPlayer).orElse(null)
                : null;
        this.slotId = found == null ? null : found.slotContext().identifier();
        this.slotIndex = found == null ? -1 : found.slotContext().index();
        this.synced = new ArrayList<>(BagUtil.CAPACITY);
        if (found != null) {
            List<ItemStack> contents = BagUtil.readContents(found.stack());
            for (int i = 0; i < BagUtil.CAPACITY; i++) {
                super.setItem(i, contents.get(i));
                this.synced.add(contents.get(i).copy());
            }
        } else {
            for (int i = 0; i < BagUtil.CAPACITY; i++) {
                this.synced.add(ItemStack.EMPTY);
            }
        }
        this.ready = true;
    }

    public static ChestMenu createMenu(int id, Inventory inventory) {
        return ChestMenu.threeRows(id, inventory, new BagContainer(inventory.player));
    }

    @Override
    public void setChanged() {
        if (!this.ready || !(this.player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        SlotResult current = BagUtil.findBagSlot(serverPlayer).orElse(null);
        if (current == null) {
            // The bag is gone (unequipped while the GUI was open): never write into another bag.
            return;
        }
        if (this.slotId != null && (!this.slotId.equals(current.slotContext().identifier())
                || this.slotIndex != current.slotContext().index())) {
            // A different bag is worn now; keep its contents instead of overwriting them.
            return;
        }
        ItemStack bag = current.stack();
        List<ItemStack> live = BagUtil.readContents(bag);
        List<ItemStack> merged = new ArrayList<>(BagUtil.CAPACITY);
        for (int i = 0; i < BagUtil.CAPACITY; i++) {
            ItemStack gui = getItem(i);
            ItemStack base = i < this.synced.size() ? this.synced.get(i) : ItemStack.EMPTY;
            ItemStack now = live.get(i);
            boolean guiChanged = !ItemStack.matches(gui, base);
            boolean serverChanged = !ItemStack.matches(now, base);
            if (guiChanged && !serverChanged) {
                merged.add(gui.copy());
            } else {
                // Keep the server value (either untouched or changed behind the GUI's back).
                merged.add(now.copy());
            }
        }
        BagUtil.writeContents(bag, merged);
        BagUtil.saveBag(serverPlayer, bag);
        // Adopt the merged state so a second click does not re-apply stale data.
        for (int i = 0; i < BagUtil.CAPACITY; i++) {
            this.synced.set(i, merged.get(i).copy());
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return BagUtil.isSoulSlab(stack) || BagUtil.isBroom(stack);
    }

    private List<ItemStack> snapshot() {
        List<ItemStack> list = new ArrayList<>(BagUtil.CAPACITY);
        for (int i = 0; i < BagUtil.CAPACITY; i++) {
            list.add(getItem(i));
        }
        return list;
    }
}
