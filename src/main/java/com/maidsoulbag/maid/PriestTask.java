package com.maidsoulbag.maid;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidsoulbag.MaidSoulBag;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * The priest job. Keeps the maid's own brain tasks empty except for the healing behaviour, so a
 * priest never wanders off to fight: it stands by its owner and tops people up.
 *
 * <p>The job is only registered when both optional mods are present (see
 * {@link MaidSoulBagExtension}).</p>
 */
public final class PriestTask implements IMaidTask {
    public static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(MaidSoulBag.MODID, "priest");

    /** Behaviour priority; low numbers run first, matching the values TLM uses for support work. */
    private static final int HEAL_PRIORITY = 2;

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.GLISTERING_MELON_SLICE);
    }

    @Override
    public SoundEvent getAmbientSound(EntityMaid maid) {
        return SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    public List<Pair<Integer, BehaviorControl<? super EntityMaid>>> createBrainTasks(EntityMaid maid) {
        List<Pair<Integer, BehaviorControl<? super EntityMaid>>> tasks = new ArrayList<>();
        tasks.add(Pair.of(HEAL_PRIORITY, new PriestHealBehavior()));
        return tasks;
    }

    @Override
    public String getMaidActionSummary() {
        return "Heal and shield nearby allies";
    }
}
