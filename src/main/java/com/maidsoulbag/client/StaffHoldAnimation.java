package com.maidsoulbag.client;

import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionalHold;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.Animation;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.keyframe.BoneAnimation;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.keyframe.bone.BoneKeyFrame;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.keyframe.bone.LinearKeyFrame;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.keyframe.bone.Vector3v;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.keyframe.event.EventKeyFrame;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.molang.value.DoubleValue;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.molang.value.IValue;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.resource.GeckoLibCache;
import com.maidsoulbag.MaidSoulBag;
import com.maidsoulbag.maid.MaidSoulBagExtension;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gives Iron's Spells staves the same pose a sword/bow gets on gecko models.
 *
 * <p>On models such as 星之魔女 the {@code hold_mainhand:bow} animation does two things: it scales the
 * real hand item down to zero (bone {@code RightHandLocator}) and reveals the staff geometry the
 * model ships with. So the fix is not a new pose - it is making the staff resolve to that same
 * animation name.</p>
 *
 * <p>A staff cannot reach it by classification: {@code InnerClassify} only knows vanilla item
 * classes, {@code StaffItem} is a plain {@code Item}, and its {@code UseAnim} is {@code NONE}
 * (which {@code ConditionalHold.addTest} refuses outright). What <em>does</em> work is a tag
 * condition: {@code hold_mainhand#irons_spellbooks:staff}, a tag Iron's Spells ships. This class
 * registers that condition per model and plants a copy of the bow animation under the matching
 * name, because the condition's result is looked up in the animation table by name.</p>
 *
 * <h2>Why the copy is not always verbatim</h2>
 * <p>Some models reveal the staff with a <em>timed</em> scale ramp. On 魔法酒狐
 * ({@code geckolib:winefox_magical}) the bone {@code mofazhang} is 0 until 1.0s and only reaches 1
 * at 1.25s, while {@code mofazhang2} fades the other way. A held-item animation restarts constantly,
 * so that ramp never completes and the staff stays invisible forever - while models that use a
 * constant ({@code MagicStick: scale 1}, 圣女酒狐) look right immediately. That is exactly why some
 * winefox models show a staff and others do not.</p>
 *
 * <p>So for staff bones whose scale is a timed curve, this class replaces the curve with a single
 * constant keyframe equal to the value the curve would have ended on. The real hand item is still
 * hidden (that comes from {@code RightHandLocator}, whose constant 0 is preserved untouched), and
 * the staff now appears the moment the staff is held.</p>
 */
public final class StaffHoldAnimation {
    /** Condition name and animation name; identical, because the condition result is a table key. */
    public static final String TAG = "hold_mainhand#irons_spellbooks:staff";
    private static final String SOURCE = "hold_mainhand:bow";
    /** Condition prefix that matches a single item id (as used for the mace in the packs). */
    private static final String ID_PREFIX = "hold_mainhand$";
    /**
     * Every item in Iron's {@code #irons_spellbooks:staff} tag. Listed explicitly because an id
     * condition does not depend on the client having synced that tag, which the tag condition does.
     */
    private static final String[] STAFF_ITEMS = {
            "irons_spellbooks:graybeard_staff",
            "irons_spellbooks:artificer_cane",
            "irons_spellbooks:ice_staff",
            "irons_spellbooks:lightning_rod",
            "irons_spellbooks:blood_staff",
            "irons_spellbooks:pyrium_staff",
    };
    /** Bones whose name ends with this carry the real hand item; their constant 0 must never change. */
    private static final String HAND_LOCATOR = "Locator";

    /** Model id -> the animation file instance we last installed into. */
    private static final Map<ResourceLocation, AnimationFile> INSTALLED = new HashMap<>();
    /** Model id -> the condition object we already added our tests to, so we never double-add. */
    private static final Map<ResourceLocation, ConditionalHold> REGISTERED = new HashMap<>();

    private StaffHoldAnimation() {
    }

    /**
     * Makes sure every loaded maid model can resolve {@link #TAG}. Cheap once installed: a resource
     * reload replaces the animation files, at which point the new instances are processed again.
     */
    public static void ensureInstalled() {
        if (!ModList.get().isLoaded(MaidSoulBagExtension.IRONS)) {
            return;
        }
        Map<ResourceLocation, AnimationFile> animations;
        try {
            animations = GeckoLibCache.getInstance().getAnimations();
        } catch (RuntimeException e) {
            return;
        }
        if (animations == null || animations.isEmpty()) {
            return;
        }
        for (Map.Entry<ResourceLocation, AnimationFile> entry : animations.entrySet()) {
            try {
                install(entry.getKey(), entry.getValue());
                // Separate from install(): the condition table can be cleared while the animation
                // file instances survive, so re-check it every pass.
                registerTests(entry.getKey());
            } catch (RuntimeException e) {
                MaidSoulBag.LOGGER.debug("[MaidSoulBag] staff animation install skipped for {}: {}",
                        entry.getKey(), e.toString());
            }
        }
    }

    private static void install(ResourceLocation modelId, AnimationFile file) {
        if (file == null || INSTALLED.get(modelId) == file) {
            return;
        }
        Map<String, Animation> map = file.animations();
        if (map == null) {
            return;
        }
        // Rebuild when a previous install is missing (a reload replaces the animation files).
        if (!map.containsKey(TAG)) {
            Animation bow = file.getAnimation(SOURCE);
            if (bow == null) {
                // This model has no bow pose to copy; leave it untouched rather than inventing one.
                return;
            }
            Animation copy = copyForStaff(bow);
            if (copy == null) {
                MaidSoulBag.LOGGER.warn("[MaidSoulBag] could not build staff pose for {}", modelId);
                return;
            }
            file.putAnimation(TAG, copy);
            // One animation per staff item id as well: an id condition is resolved straight from the
            // registry, while a tag condition depends on the client having synced that tag. The pack
            // already uses id conditions for the mace, so this is the proven path.
            for (String id : STAFF_ITEMS) {
                file.putAnimation(idConditionName(id), copy);
            }
            MaidSoulBag.LOGGER.debug("[MaidSoulBag] staff pose baked for {} from {} bones",
                    modelId, bow.boneAnimations.size());
        }
        registerTests(modelId);
        INSTALLED.put(modelId, file);
        MaidSoulBag.LOGGER.debug("[MaidSoulBag] staff hold animation installed for {}", modelId);
    }

    /** The animation name an id condition resolves to; identical to the condition string. */
    private static String idConditionName(String itemId) {
        return ID_PREFIX + itemId;
    }

    /**
     * Registers the conditions for a model, unless they are already in place.
     *
     * <p>Kept separate from baking because the condition table and the animation files are cleared
     * by <em>different</em> events: a condition-table clear leaves the file instances untouched, so a
     * guard keyed on the animation file would never re-register and the staff would silently stop
     * working. Checking the table itself makes the two independent.</p>
     */
    private static void registerTests(ResourceLocation modelId) {
        ConditionalHold current = ConditionManager.getHoldMainhand(modelId);
        // A condition object for the model already exists - TLM builds it from the pack's
        // condition animation file - so a null check never fires and nothing would be registered.
        // Compare identity instead: a rebuild replaces the object, our tests then need re-adding,
        // while an unchanged object must not be appended to again (addTest accumulates).
        if (current != null && current == REGISTERED.get(modelId)) {
            return;
        }
        ConditionManager.addTest(modelId, TAG);
        for (String id : STAFF_ITEMS) {
            ConditionManager.addTest(modelId, idConditionName(id));
        }
        REGISTERED.put(modelId, ConditionManager.getHoldMainhand(modelId));
        MaidSoulBag.LOGGER.debug("[MaidSoulBag] staff conditions registered for {}", modelId);
    }

    /** Copy of the bow pose under the tag name, with timed staff scales replaced by their end value. */
    private static Animation copyForStaff(Animation source) {
        try {
            ReferenceArrayList<BoneAnimation> bones = new ReferenceArrayList<>(source.boneAnimations.size());
            for (BoneAnimation bone : source.boneAnimations) {
                bones.add(bakeStaffScale(bone, source.animationLength));
            }
            ReferenceArrayList<EventKeyFrame<IValue[]>> events =
                    new ReferenceArrayList<>(source.customInstructionKeyframes);
            return new Animation(TAG, source.animationLength, source.loop, bones, events);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * A staff bone whose scale animates over time gets a single constant keyframe instead, so the
     * staff is visible from the first tick rather than after a ramp a looping hold never completes.
     * The end value of the ramp is preserved: bones that fade in end visible, their {@code ...2}
     * counterparts fade out and end hidden.
     */
    private static BoneAnimation bakeStaffScale(BoneAnimation bone, double animationLength) {
        List<BoneKeyFrame> scale = bone.scaleKeyFrames;
        if (scale == null || scale.isEmpty() || bone.boneName.endsWith(HAND_LOCATOR)) {
            return bone;
        }
        Vector3f vector = endValueOf(scale);
        if (vector == null) {
            // Evaluation needs a molang context that a keyframe may not survive; fall back to the
            // rule the models actually follow: the reveal bone ends visible, its numbered stand-in
            // (mofazhang2) ends hidden. Logged so a wrong guess is visible in the log.
            float fallback = bone.boneName.endsWith("2") ? 0.0F : 1.0F;
            vector = new Vector3f(fallback, fallback, fallback);
            MaidSoulBag.LOGGER.debug("[MaidSoulBag] staff scale for {} could not be evaluated; using {}",
                    bone.boneName, fallback);
        }
        Vector3v constant = new Vector3v(
                new DoubleValue(vector.x), new DoubleValue(vector.y), new DoubleValue(vector.z));
        ReferenceArrayList<BoneKeyFrame> baked = new ReferenceArrayList<>(1);
        // One frame spanning the whole animation, with identical begin/end points: the channel is
        // then constant at every tick instead of ramping towards a value it never reaches.
        double span = animationLength > 0.0D ? animationLength : 1.0D;
        baked.add(new LinearKeyFrame(0.0D, span, constant, constant, constant));
        return new BoneAnimation(bone.boneName, bone.rotationKeyFrames, bone.positionKeyFrames, baked);
    }

    /**
     * The value the scale curve ends on, so the flattened keyframe matches what the model intended:
     * reveal bones end at 1, their pre-reveal stand-ins end at 0.
     *
     * <p>Read from the last keyframe rather than guessed from the bone name. Keyframes built purely
     * from numeric literals evaluate without a molang context, which covers every staff bone in the
     * packs seen so far; anything molang-driven is left untouched instead of guessed at.</p>
     */
    private static Vector3f endValueOf(List<BoneKeyFrame> scale) {
        try {
            // Progress is normalised to 0..1 (BoneKeyFrame.isEnd tests > 0.99999), so 1.0 asks for
            // the frame's final value.
            return scale.get(scale.size() - 1).getLerpPoint(null, 1.0D);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
