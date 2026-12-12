package com.maidsoulbag.maid;

import com.github.tartaricacid.touhoulittlemaid.api.ILittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.LittleMaidExtension;
import com.github.tartaricacid.touhoulittlemaid.entity.task.TaskManager;
import com.maidsoulbag.MaidSoulBag;
import net.neoforged.fml.ModList;

/**
 * TLM plugin entry point. Registered by annotation scan (see TLM's {@code AnnotatedInstanceUtil}),
 * so it is loaded very early - everything optional must be checked with {@link ModList} before the
 * matching feature classes are touched.
 */
@LittleMaidExtension
public class MaidSoulBagExtension implements ILittleMaid {
    public static final String IRONS = "irons_spellbooks";
    public static final String MAIDSPELL = "touhou_little_maid_spell";

    /** Both optional mods are needed before the priest job makes sense. */
    public static boolean priestAvailable() {
        return ModList.get().isLoaded(IRONS) && ModList.get().isLoaded(MAIDSPELL);
    }

    /**
     * Client-only: supplies the casting pose for maids the priest made cast. Registered even when the
     * optional mods are absent - the provider simply never reports a state, because nothing ever sends
     * it a cast.
     */
    @Override
    public void registerMagicCastingAnimation(
            com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.magic.MagicCastingAnimationManager manager) {
        try {
            manager.register(new com.maidsoulbag.client.PriestCastingAnimations());
        } catch (RuntimeException e) {
            MaidSoulBag.LOGGER.warn("[MaidSoulBag] could not register casting animation: {}", e.toString());
        }
    }

    @Override
    public void addMaidTask(TaskManager manager) {
        if (!priestAvailable()) {
            MaidSoulBag.LOGGER.info("[MaidSoulBag] priest job disabled (missing {} / {})", IRONS, MAIDSPELL);
            return;
        }
        try {
            manager.add(new PriestTask());
            MaidSoulBag.LOGGER.info("[MaidSoulBag] priest job registered");
        } catch (RuntimeException e) {
            MaidSoulBag.LOGGER.warn("[MaidSoulBag] failed to register priest job: {}", e.toString());
        }
    }
}
