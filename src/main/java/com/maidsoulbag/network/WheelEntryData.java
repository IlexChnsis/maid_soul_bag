package com.maidsoulbag.network;

/**
 * One row of the maid wheel, sent from the server to the client.
 *
 * @param stored        true when the maid is inside a soul spell of the bag
 * @param bagSlot       bag slot index when {@code stored}, otherwise -1
 * @param entityId      entity id when {@code !stored}, otherwise -1
 * @param nameJson      custom name as a JSON component (empty when the maid has no custom name)
 * @param modelId       TLM model id, used for the fallback model name
 * @param favorability  raw TLM favorability points (0 - 384)
 * @param favorLevel    favorability level 0 - 3, using TLM's own thresholds
 * @param favorInLevel  points inside the current level (0 for level 3, which has no next level)
 * @param health        current health (from NBT for stored maids)
 * @param maxHealth     max health (parsed from the attribute NBT for stored maids)
 * @param status        {@link #STATUS_STORED} / {@link #STATUS_RELEASED} / {@link #STATUS_RIDING}
 * @param dimensionId   dimension id of a released maid (empty for stored maids)
 * @param taskNameJson  current maid task display name as a JSON component (empty when stored)
 */
public record WheelEntryData(
        boolean stored,
        int bagSlot,
        int entityId,
        String nameJson,
        String modelId,
        int favorability,
        int favorLevel,
        int favorInLevel,
        float health,
        float maxHealth,
        int status,
        String dimensionId,
        String taskNameJson) {

    public static final int STATUS_STORED = 0;
    public static final int STATUS_RELEASED = 1;
    public static final int STATUS_RIDING = 2;

    /** Favorability thresholds taken from TLM's FavorabilityManager (1.21 branch, 1.5.3 jar). */
    public static final int LEVEL_1_POINT = 64;
    public static final int LEVEL_2_POINT = 192;
    public static final int LEVEL_3_POINT = 384;

    public static int levelOf(int favorability) {
        if (favorability < LEVEL_1_POINT) {
            return 0;
        } else if (favorability < LEVEL_2_POINT) {
            return 1;
        } else if (favorability < LEVEL_3_POINT) {
            return 2;
        }
        return 3;
    }

    public static int pointInLevel(int favorability) {
        int level = levelOf(favorability);
        return switch (level) {
            case 0 -> Math.max(0, favorability);
            case 1 -> favorability - LEVEL_1_POINT;
            case 2 -> favorability - LEVEL_2_POINT;
            default -> 0;
        };
    }
}
