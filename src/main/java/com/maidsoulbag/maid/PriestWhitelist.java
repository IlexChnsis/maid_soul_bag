package com.maidsoulbag.maid;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.yimeng261.maidspell.api.SpellWhiteListApi;

import java.util.Set;

/**
 * Reads the 法术白名单 accessory through 万法皆通's public {@code api} package.
 *
 * <p>Like {@link PriestSpells} this class imports an optional mod, so it is only loaded after the
 * caller confirms that mod is present.</p>
 */
public final class PriestWhitelist {
    private PriestWhitelist() {
    }

    /** Spell ids the maid is allowed to cast; empty when it carries no whitelist accessory. */
    public static Set<String> spellIds(EntityMaid maid) {
        try {
            Set<String> ids = SpellWhiteListApi.getOwnerCastableSpellIds(maid);
            return ids == null ? Set.of() : ids;
        } catch (RuntimeException e) {
            return Set.of();
        }
    }
}
