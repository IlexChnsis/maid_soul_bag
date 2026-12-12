package com.maidsoulbag.maid;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.maidsoulbag.MaidSoulBag;
import com.maidsoulbag.config.ServerConfig;
import com.maidsoulbag.network.MaidCastPayload;
import io.redspace.ironsspellbooks.api.spells.AbstractSpell;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The priest's work: keep the team alive.
 *
 * <p>Priority, highest first:</p>
 * <ol>
 *   <li><b>Cleanse</b> - only when a teammate actually carries a harmful effect, in or out of combat.</li>
 *   <li><b>Heal the worst-off teammate</b> - in or out of combat, when the lowest health fraction on
 *       the team drops below the configured threshold. Picks a random healing spell from the
 *       whitelist (single-target or circle).</li>
 *   <li><b>Combat support</b> - while fighting, occasionally shield or heal a random teammate even if
 *       nobody is critical, so the priest stays useful in a long fight.</li>
 * </ol>
 *
 * <p>Runs on the work/idle schedule, not the combat brain - that is what makes it work outside a
 * fight. One cast per activation, then the behaviour ends so the brain re-evaluates.</p>
 */
public class PriestHealBehavior extends Behavior<EntityMaid> {
    /** How often the (relatively costly) entity scan may run. */
    private static final int SCAN_INTERVAL = 20;
    /** Never look at more than this many patients per scan. */
    private static final int MAX_PATIENTS = 8;
    /** Absorption needed before an extra shield cast is considered worthwhile. */
    private static final float SHIELD_TARGET_RATIO = 0.9F;

    private final Map<UUID, Long> lastCast = new HashMap<>();

    public PriestHealBehavior() {
        // No memory requirements: a priest tends allies whether or not it has an attack target.
        super(Map.of(), 1);
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, EntityMaid maid) {
        return plan(maid, level) != null;
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        Plan plan = plan(maid, level);
        if (plan == null) {
            return;
        }
        if (PriestSpells.cast(maid, plan.patient(), plan.spell())) {
            lastCast.put(maid.getUUID(), gameTime);
            announce(maid, plan.patient(), plan.spell());
            playCastAnimation(maid, plan.spell());
            MaidSoulBag.LOGGER.debug("[MaidSoulBag] priest {} cast {} on {} ({})",
                    maid.getUUID(), plan.spell().getSpellId(),
                    plan.patient().getName().getString(), plan.reason());
        }
    }

    /** What to cast, on whom, and why - resolved once per activation. */
    private record Plan(LivingEntity patient, AbstractSpell spell, String reason) {
    }

    private Plan plan(EntityMaid maid, ServerLevel level) {
        if ((maid.tickCount % SCAN_INTERVAL) != 0) {
            return null;
        }
        long now = level.getGameTime();
        Long last = lastCast.get(maid.getUUID());
        if (last != null && now - last < ServerConfig.castCooldown()) {
            return null;
        }
        Set<String> whitelist = PriestWhitelist.spellIds(maid);
        if (!PriestSpells.hasSupportSpell(whitelist)) {
            return null;
        }
        List<LivingEntity> team = BagAllies.patients(maid);
        if (team.isEmpty()) {
            return null;
        }

        // 1) Cleanse, but only for someone who actually has something to cleanse.
        LivingEntity afflicted = firstAfflicted(team);
        if (afflicted != null) {
            AbstractSpell cleanse = PriestSpells.choose(whitelist, List.of(PriestSpells.CLEANSE));
            if (cleanse != null) {
                return new Plan(afflicted, cleanse, "cleanse");
            }
        }

        // 2) Heal the worst-off teammate once it drops below the configured threshold.
        LivingEntity worst = lowestHealth(team);
        float threshold = ServerConfig.healThreshold();
        if (worst != null && ratio(worst) <= threshold) {
            AbstractSpell heal = PriestSpells.choose(whitelist, PriestSpells.HEALING);
            if (heal != null) {
                return new Plan(worst, heal, "low health");
            }
        }

        // 3) In combat, keep contributing: random teammate, healing or shielding.
        if (inCombat(maid)) {
            LivingEntity random = team.get(randomIndex(team.size()));
            List<String> wanted = randomWantedFor(random);
            AbstractSpell spell = PriestSpells.choose(whitelist, wanted);
            if (spell != null) {
                return new Plan(random, spell, "combat support");
            }
        }
        return null;
    }

    /** Healthy teammates get a shield in a fight; hurt ones get healing. */
    private static List<String> randomWantedFor(LivingEntity teammate) {
        if (ratio(teammate) > SHIELD_TARGET_RATIO) {
            return PriestSpells.COMBAT_EXTRA;
        }
        return PriestSpells.HEALING;
    }

    private static int randomIndex(int size) {
        return size <= 1 ? 0 : (int) (Math.random() * size);
    }

    private static boolean inCombat(EntityMaid maid) {
        return maid.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).isPresent()
                || maid.getTarget() != null;
    }

    private static LivingEntity firstAfflicted(List<LivingEntity> team) {
        int checked = 0;
        for (LivingEntity member : team) {
            if (++checked > MAX_PATIENTS) {
                return null;
            }
            if (isAlive(member) && hasHarmfulEffect(member)) {
                return member;
            }
        }
        return null;
    }

    private static LivingEntity lowestHealth(List<LivingEntity> team) {
        LivingEntity worst = null;
        float worstRatio = Float.MAX_VALUE;
        int checked = 0;
        for (LivingEntity member : team) {
            if (++checked > MAX_PATIENTS) {
                break;
            }
            if (!isAlive(member)) {
                continue;
            }
            float r = ratio(member);
            if (r < worstRatio) {
                worstRatio = r;
                worst = member;
            }
        }
        return worst;
    }

    /**
     * Tells the owner who healed whom, on the action bar - the same channel and colour Iron's Spells
     * uses for its own "X cast Y on you" line (ClientboundSetActionBarTextPacket, light purple).
     */
    private void announce(EntityMaid maid, LivingEntity patient, AbstractSpell spell) {
        if (!(maid.getOwner() instanceof ServerPlayer owner)) {
            return;
        }
        MutableComponent message = patient == owner
                ? Component.translatable("message.maid_soul_bag.priest.cast_self",
                        maid.getDisplayName(), spellDisplayName(spell))
                : Component.translatable("message.maid_soul_bag.priest.cast_other",
                        maid.getDisplayName(), patient.getDisplayName(), spellDisplayName(spell));
        // true = action bar (just above the hotbar), matching Iron's own notification.
        owner.displayClientMessage(message.withStyle(ChatFormatting.LIGHT_PURPLE), true);
    }

    private static Component spellDisplayName(AbstractSpell spell) {
        return Component.translatable("spell." + spell.getSpellId().replace(':', '.'));
    }

    /** Makes nearby clients play the maid's casting pose; see {@code PriestCastingAnimations}. */
    private void playCastAnimation(EntityMaid maid, AbstractSpell spell) {
        try {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(maid,
                    new MaidCastPayload(maid.getId(), PriestSpells.castAnimationTicks(spell)));
        } catch (RuntimeException e) {
            MaidSoulBag.LOGGER.debug("[MaidSoulBag] could not notify cast animation: {}", e.toString());
        }
    }

    private static boolean isAlive(LivingEntity entity) {
        return entity.isAlive() && !entity.isRemoved();
    }

    private static boolean hasHarmfulEffect(LivingEntity entity) {
        for (MobEffectInstance instance : entity.getActiveEffects()) {
            MobEffect effect = instance.getEffect().value();
            if (effect.getCategory() == MobEffectCategory.HARMFUL) {
                return true;
            }
        }
        return false;
    }

    private static float ratio(LivingEntity entity) {
        float max = entity.getMaxHealth();
        return max <= 0.0F ? 0.0F : entity.getHealth() / max;
    }
}
