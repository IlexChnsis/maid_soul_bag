package com.maidsoulbag.client.wheel;

import com.maidsoulbag.client.MaidNameUtil;
import com.maidsoulbag.network.WheelEntryData;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Client side view of one wheel row.
 */
final class WheelRow {
    final Component name;
    final Component favorText;
    final Component healthText;
    final Component statusText;
    final Component taskText;
    final int status;
    final boolean stored;
    final int bagSlot;
    final int entityId;

    private WheelRow(Component name, Component favorText, Component healthText, Component statusText,
                     Component taskText, int status, boolean stored, int bagSlot, int entityId) {
        this.name = name;
        this.favorText = favorText;
        this.healthText = healthText;
        this.statusText = statusText;
        this.taskText = taskText;
        this.status = status;
        this.stored = stored;
        this.bagSlot = bagSlot;
        this.entityId = entityId;
    }

    static WheelRow of(WheelEntryData entry) {
        Component name = parseName(entry);
        Component favor = favorText(entry);
        Component health = Component.literal(
                Math.max(0, Math.round(entry.health())) + "/" + Math.max(1, Math.round(entry.maxHealth())));
        Component status = statusText(entry);
        Component task = parseTask(entry);
        return new WheelRow(name, favor, health, status, task, entry.status(), entry.stored(),
                entry.bagSlot(), entry.entityId());
    }

    /**
     * "好感等级：X" plus the points earned inside that level. Level 3 is the cap, so the point
     * part is omitted there (there is no next level to progress towards).
     */
    private static Component favorText(WheelEntryData entry) {
        int level = entry.favorLevel();
        if (level >= 3) {
            return Component.translatable("gui.maid_soul_bag.favor.max", level);
        }
        return Component.translatable("gui.maid_soul_bag.favor", level, Math.max(0, entry.favorInLevel()));
    }

    private static Component parseName(WheelEntryData entry) {
        if (entry.nameJson() != null && !entry.nameJson().isBlank()) {
            Minecraft minecraft = Minecraft.getInstance();
            try {
                Component parsed = Component.Serializer.fromJson(entry.nameJson(),
                        minecraft.level == null ? net.minecraft.core.RegistryAccess.EMPTY : minecraft.level.registryAccess());
                if (parsed != null && !parsed.getString().isBlank()) {
                    return parsed;
                }
            } catch (Exception ignored) {
                // fall back to the model name
            }
        }
        return MaidNameUtil.modelName(entry.modelId());
    }

    /** Current task name, shown inline right after the maid name. */
    private static Component parseTask(WheelEntryData entry) {
        if (entry.taskNameJson() == null || entry.taskNameJson().isBlank()) {
            return Component.empty();
        }
        Minecraft minecraft = Minecraft.getInstance();
        try {
            Component parsed = Component.Serializer.fromJson(entry.taskNameJson(),
                    minecraft.level == null ? net.minecraft.core.RegistryAccess.EMPTY : minecraft.level.registryAccess());
            if (parsed != null && !parsed.getString().isBlank()) {
                return parsed;
            }
        } catch (Exception ignored) {
            // no task suffix
        }
        return Component.empty();
    }

    private static Component statusText(WheelEntryData entry) {
        String dimension = shortDimension(entry.dimensionId());
        return switch (entry.status()) {
            case WheelEntryData.STATUS_STORED -> Component.translatable("gui.maid_soul_bag.status.stored");
            case WheelEntryData.STATUS_RIDING -> dimension.isEmpty()
                    ? Component.translatable("gui.maid_soul_bag.status.riding")
                    : Component.translatable("gui.maid_soul_bag.status.riding_dim", dimension);
            default -> dimension.isEmpty()
                    ? Component.translatable("gui.maid_soul_bag.status.released")
                    : Component.translatable("gui.maid_soul_bag.status.released_dim", dimension);
        };
    }

    int statusColor() {
        return switch (status) {
            case WheelEntryData.STATUS_STORED -> 0xFF8CC6FF;
            case WheelEntryData.STATUS_RIDING -> 0xFFE8C36A;
            default -> 0xFF7FBF7F;
        };
    }

    private static String shortDimension(String dimensionId) {
        if (dimensionId == null || dimensionId.isBlank()) {
            return "";
        }
        return switch (dimensionId) {
            case "minecraft:overworld" -> Component.translatable("gui.maid_soul_bag.dim.overworld").getString();
            case "minecraft:the_nether" -> Component.translatable("gui.maid_soul_bag.dim.nether").getString();
            case "minecraft:the_end" -> Component.translatable("gui.maid_soul_bag.dim.end").getString();
            default -> {
                int colon = dimensionId.indexOf(':');
                String path = colon >= 0 ? dimensionId.substring(colon + 1) : dimensionId;
                yield path.isBlank() ? "" : path;
            }
        };
    }

    /** Name shown in the "cannot recall while riding" hint. */
    Component shortName() {
        return name;
    }
}