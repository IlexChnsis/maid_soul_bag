package com.maidsoulbag.maid;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidsoulbag.MaidSoulBag;
import io.redspace.ironsspellbooks.api.magic.MagicData;
import io.redspace.ironsspellbooks.api.registry.SpellRegistry;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import io.redspace.ironsspellbooks.api.spells.CastSource;
import io.redspace.ironsspellbooks.capabilities.magic.TargetEntityCastData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Talks to Iron's Spells. This is the <em>only</em> class in the mod that imports its types, so it
 * must never be loaded unless that mod is present: every caller checks {@code ModList} first.
 *
 * <h2>Two shapes of spell, two ways to aim them</h2>
 * <ul>
 *   <li><b>Targeted</b> ({@code blessing_of_life}): reads {@code TargetEntityCastData} and heals that
 *       entity directly. Cast from the priest, aimed at the patient.</li>
 *   <li><b>Around the caster</b> ({@code fortify}, {@code cleanse},
 *       {@code cloud_of_regeneration}): never read cast data; they sweep a box around the
 *       <em>caster</em> and keep what {@code Utils.shouldHealEntity(caster, target)} accepts. A maid
 *       caster rejects another owner's maid, so these are cast from the patient instead - then
 *       {@code target == caster}, which the filter always accepts.</li>
 *   <li><b>Ground circle</b> ({@code healing_circle}): reads {@code TargetEntityCastData} and drops the
 *       ring at that entity's position; <em>without</em> it, it raycasts 32 blocks in front of the
 *       caster and snaps to the ground. So it gets both: cast by the priest (so the active cast
 *       belongs to the priest) and aimed at the patient (so the ring lands under the patient rather
 *       than wherever the patient happens to be looking).</li>
 * </ul>
 */
public final class PriestSpells {
    public static final String BLESSING = "irons_spellbooks:blessing_of_life";
    public static final String HEALING_CIRCLE = "irons_spellbooks:healing_circle";
    public static final String CLOUD_OF_REGENERATION = "irons_spellbooks:cloud_of_regeneration";
    public static final String FORTIFY = "irons_spellbooks:fortify";
    public static final String CLEANSE = "irons_spellbooks:cleanse";

    /** Spells aimed by {@code TargetEntityCastData}: land where the target is. */
    private static final List<String> AIMED = List.of(BLESSING, HEALING_CIRCLE);

    /** Spells that sweep around their caster and therefore must be cast from the patient. */
    private static final List<String> AROUND_CASTER = List.of(FORTIFY, CLOUD_OF_REGENERATION, CLEANSE);

    /** Everything a priest may cast. */
    private static final List<String> ALL = List.of(
            BLESSING, HEALING_CIRCLE, CLOUD_OF_REGENERATION, FORTIFY, CLEANSE);

    /** Healing spells, in the sense of "restores health". */
    public static final List<String> HEALING = List.of(BLESSING, HEALING_CIRCLE);

    /** Combat-only extras: a shield is pointless outside a fight. */
    public static final List<String> COMBAT_EXTRA = List.of(FORTIFY);

    private static final Random RANDOM = new Random();

    private PriestSpells() {
    }

    /**
     * Chooses a spell from {@code whitelisted} that is also in {@code wanted}, at random.
     *
     * <p>Random rather than "first match": with a fixed order the same spell was cast every time and
     * the rest of the whitelist never appeared.</p>
     *
     * @return a spell, or null when the whitelist offers nothing usable
     */
    public static AbstractSpell choose(Set<String> whitelisted, List<String> wanted) {
        if (whitelisted.isEmpty()) {
            return null;
        }
        List<AbstractSpell> pool = new ArrayList<>();
        for (String id : wanted) {
            // Wanted order is a preference, but the actual pick within the pool stays random.
            if (!whitelisted.contains(id) || !ALL.contains(id)) {
                continue;
            }
            AbstractSpell spell = SpellRegistry.getSpell(ResourceLocation.parse(id));
            if (spell != null) {
                pool.add(spell);
            }
        }
        if (pool.isEmpty()) {
            return null;
        }
        return pool.get(RANDOM.nextInt(pool.size()));
    }

    /** True when the maid's whitelist contains at least one support spell. */
    public static boolean hasSupportSpell(Set<String> whitelisted) {
        for (String id : ALL) {
            if (whitelisted.contains(id)) {
                return true;
            }
        }
        return false;
    }

    /** True when the spell is one of the support spells above (never a damage spell). */
    public static boolean isSupport(AbstractSpell spell) {
        return ALL.contains(spell.getSpellId());
    }

    /** How long the client should hold the casting pose for this spell, in ticks. */
    public static int castAnimationTicks(AbstractSpell spell) {
        return 16;
    }

    /**
     * Casts {@code spell} so that {@code patient} actually receives it.
     *
     * @return true when the cast ran without throwing
     */
    public static boolean cast(EntityMaid priest, LivingEntity patient, AbstractSpell spell) {
        if (!(priest.level() instanceof ServerLevel level)) {
            return false;
        }
        String id = spell.getSpellId();
        int spellLevel = Math.max(1, spell.getMinLevel());
        // Area spells sweep around the caster, so the patient has to be the caster for the
        // friendliness filter to accept them.
        LivingEntity caster = AROUND_CASTER.contains(id) ? patient : priest;

        MagicData data = new MagicData(true);
        if (AIMED.contains(id)) {
            // Without this, healing_circle raycasts 32 blocks in front of the caster and lands anywhere.
            data.setAdditionalCastData(new TargetEntityCastData(patient));
        }
        try {
            spell.onCast(level, spellLevel, caster, CastSource.MOB, data);
            return true;
        } catch (RuntimeException e) {
            MaidSoulBag.LOGGER.warn("[MaidSoulBag] priest cast failed for {}: {}", id, e.toString());
            return false;
        }
    }
}
