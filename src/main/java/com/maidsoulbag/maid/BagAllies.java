package com.maidsoulbag.maid;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidsoulbag.logic.BagUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Works out which living creatures count as "on the same team" as a priest maid.
 *
 * <p>The team is defined by the soul bag: a maid belongs to the group when the bag it carries
 * (on its owner) still has the empty soul spell that released it. That is the same set the wheel
 * uses, so the bag stays the single source of truth for "these maids are mine".</p>
 *
 * <p>Everything here is TLM + vanilla only, so it is safe to load even when the optional spell
 * mods are missing.</p>
 */
public final class BagAllies {
    private BagAllies() {
    }

    /**
     * All living maids that the given maid's bag released, in the same level, nearest first.
     * The priest itself is excluded.
     */
    public static List<EntityMaid> sameBagMaids(EntityMaid priest) {
        List<EntityMaid> out = new ArrayList<>();
        LivingEntity owner = priest.getOwner();
        if (!(owner instanceof ServerPlayer player)) {
            return out;
        }
        ItemStack bag = BagUtil.findBag(player).orElse(null);
        if (bag == null) {
            return out;
        }
        Set<UUID> released = BagUtil.releasedIds(bag);
        if (released.isEmpty()) {
            return out;
        }
        collect(priest, player, released, out);
        return out;
    }

    private static void collect(EntityMaid priest, ServerPlayer player, Set<UUID> released, List<EntityMaid> out) {
        if (!(priest.level() instanceof ServerLevel priestLevel)) {
            return;
        }
        for (ServerLevel level : priestLevel.getServer().getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof EntityMaid maid
                        && maid != priest
                        && maid.isAlive()
                        && !maid.isRemoved()
                        && released.contains(maid.getUUID())
                        && player.getUUID().equals(maid.getOwnerUUID())) {
                    out.add(maid);
                }
            }
        }
        out.sort((a, b) -> Double.compare(a.distanceToSqr(priest), b.distanceToSqr(priest)));
    }

    /**
     * Every creature the priest is allowed to look after: the owner, then the same-bag maids.
     * Duplicates are removed, and the priest itself never appears.
     */
    public static List<LivingEntity> patients(EntityMaid priest) {
        List<LivingEntity> out = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        LivingEntity owner = priest.getOwner();
        if (owner != null && owner.isAlive() && !owner.isRemoved()) {
            out.add(owner);
            seen.add(owner.getUUID());
        }
        for (EntityMaid maid : sameBagMaids(priest)) {
            if (seen.add(maid.getUUID())) {
                out.add(maid);
            }
        }
        return out;
    }
}
