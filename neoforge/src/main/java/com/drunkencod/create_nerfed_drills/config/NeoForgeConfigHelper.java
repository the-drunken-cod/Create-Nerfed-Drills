package com.drunkencod.create_nerfed_drills.config;

import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public class NeoForgeConfigHelper {

    // -------------------------------------------------------------------------
    // Server config
    // -------------------------------------------------------------------------

    public static final ServerConfig SERVER;
    private static final ModConfigSpec SERVER_SPEC;

    static {
        Pair<ServerConfig, ModConfigSpec> specPair = new ModConfigSpec.Builder()
                .configure(ServerConfig::new);
        SERVER = specPair.getLeft();
        SERVER_SPEC = specPair.getRight();
    }

    // -------------------------------------------------------------------------
    // Registration — called from MultiLoaderTemplateMod constructor
    // -------------------------------------------------------------------------

    /**
     * Must be called in the NeoForge mod constructor with the injected
     * {@link ModContainer}
     * so that configs are registered before the world loads.
     */
    public static void register(ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.SERVER, SERVER_SPEC);
    }

    // -------------------------------------------------------------------------
    // Inner config classes
    // -------------------------------------------------------------------------

    public static class ServerConfig {
        public final ModConfigSpec.DoubleValue breakingSpeedMultiplier;
        public final ModConfigSpec.DoubleValue breakingDropChance;
        public final ModConfigSpec.BooleanValue onlyNerfDrills;
        public final ModConfigSpec.BooleanValue nerfSubLevelDrills;
        public final ModConfigSpec.ConfigValue<List<? extends String>> dimensionSpeedMultipliers;
        public final ModConfigSpec.ConfigValue<List<? extends String>> dimensionDropChances;
        public final ModConfigSpec.ConfigValue<List<? extends String>> dropNerfExclusions;
        public final ModConfigSpec.BooleanValue onlyNerfListedDrops;
        public final ModConfigSpec.ConfigValue<List<? extends String>> dropNerfOnlyList;

        ServerConfig(ModConfigSpec.Builder builder) {
            breakingSpeedMultiplier = builder
                    .comment(
                            "Multiplier for Drill Contraption breaking speed. A value of 1.0 equals the default speed and 0.0 will make breaking impossible.")
                    .comment(
                            "Note: as the breaking speed is based on calculating the next tick at which to progress mining, setting this to a low value and then back to a high value can take a lot of time to apply for contraptions that are currently actively mining, or even require a complete server restart when it was set to 0.0 before.")
                    .defineInRange("breakingSpeedMultiplier", 0.5D, 0.0D, Double.MAX_VALUE);

            breakingDropChance = builder
                    .comment(
                            "Multiplier for Drill Contraption breaking drop chance. A value of 1.0 equals the default chance and 0.0 will make breaking drop nothing.")
                    .defineInRange("breakingDropChance", 0.25D, 0.0D, Double.MAX_VALUE);

            onlyNerfDrills = builder
                    .comment(
                            "Whether to only apply the multipliers to Mechanical Drills on contraptions, or also to Mechanical Saws and other breaking blocks from addon mods that are implementing Create's BlockBreakingMovementBehaviour or BlockBreakingKineticBlockEntity.")
                    .define("onlyNerfDrills", true);

            nerfSubLevelDrills = builder
                    .comment(
                            "Whether to also apply the multipliers to Mechanical Drills (and, if onlyNerfDrills is false, other breaker blocks) placed directly on Create: Aeronautics / Sable sublevels, which aren't Create contraptions.",
                            "Has no effect if Create: Aeronautics (Sable) isn't installed. Stationary drills in the regular world are never affected.")
                    .define("nerfSubLevelDrills", true);

            String dimFormatLine = "Format: \"<dimension_id>=<multiplier>\", e.g. \"minecraft:the_nether=0.5\". Spaces are ignored.";

            dimensionSpeedMultipliers = builder
                    .comment("Per-dimension overrides for breakingSpeedMultiplier.", dimFormatLine)
                    .defineListAllowEmpty("dimensionSpeedMultipliers", List::of,
                            () -> "minecraft:the_nether=1.0", ServerConfig::isValidEntry);

            dimensionDropChances = builder
                    .comment("Per-dimension overrides for breakingDropChance.", dimFormatLine)
                    .defineListAllowEmpty("dimensionDropChances", List::of,
                            () -> "minecraft:the_nether=1.0", ServerConfig::isValidEntry);

            String blockFormatLine = "Entries are block ids (e.g. \"minecraft:diamond_ore\") or block tags with a # prefix (e.g. \"#c:ores\"). Unknown ids/tags are ignored.";

            dropNerfExclusions = builder
                    .comment(
                            "Blocks whose drops are never nerfed: they drop exactly as in vanilla + Create, regardless of breakingDropChance and dimension overrides. Only affects drop chance, not breaking speed.",
                            "Takes priority over dropNerfOnlyList.", blockFormatLine)
                    .defineListAllowEmpty("dropNerfExclusions", List::of,
                            () -> "#c:ores", ServerConfig::isValidBlockEntry);

            onlyNerfListedDrops = builder
                    .comment(
                            "If true, ONLY the blocks matching dropNerfOnlyList have their drops nerfed; everything else drops as in vanilla + Create.",
                            "An empty dropNerfOnlyList then means no drops are nerfed at all.")
                    .define("onlyNerfListedDrops", false);

            dropNerfOnlyList = builder
                    .comment("The only blocks whose drops get nerfed. Only used if onlyNerfListedDrops is true.",
                            blockFormatLine)
                    .defineListAllowEmpty("dropNerfOnlyList", List::of,
                            () -> "#c:ores", ServerConfig::isValidBlockEntry);
        }

        /**
         * Whether the drops of the given (about to be broken) block should be nerfed.
         */
        public boolean shouldNerfDropsOf(BlockState state) {
            if (matches(dropNerfExclusions.get(), state))
                return false;
            if (onlyNerfListedDrops.getAsBoolean())
                return matches(dropNerfOnlyList.get(), state);
            return true;
        }

        private static boolean matches(List<? extends String> entries, BlockState state) {
            if (entries.isEmpty())
                return false;
            ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            for (String raw : entries) {
                String entry = raw.trim();
                boolean tag = entry.startsWith("#");
                ResourceLocation id = ResourceLocation.tryParse(tag ? entry.substring(1).trim() : entry);
                if (id == null)
                    continue;
                if (tag ? state.is(TagKey.create(Registries.BLOCK, id)) : id.equals(blockId))
                    return true;
            }
            return false;
        }

        private static boolean isValidBlockEntry(Object o) {
            if (!(o instanceof String s))
                return false;
            s = s.trim();
            if (s.startsWith("#"))
                s = s.substring(1).trim();
            return ResourceLocation.tryParse(s) != null;
        }

        /**
         * Speed multiplier for the given level's dimension (falls back to the global
         * value).
         */
        public double getSpeedMultiplier(Level level) {
            return lookup(dimensionSpeedMultipliers.get(), level, breakingSpeedMultiplier.getAsDouble());
        }

        /**
         * Drop chance for the given level's dimension (falls back to the global value).
         */
        public double getDropChance(Level level) {
            return lookup(dimensionDropChances.get(), level, breakingDropChance.getAsDouble());
        }

        /** Resolves and parses a dimension-bound config entry. */
        private static double lookup(List<? extends String> entries, Level level, double fallback) {
            String dim = level.dimension().location().toString();
            for (String entry : entries) {
                int eq = entry.indexOf('=');
                if (entry.substring(0, eq).trim().equals(dim))
                    return Double.parseDouble(entry.substring(eq + 1).trim());
            }
            return fallback;
        }

        private static boolean isValidEntry(Object o) {
            if (!(o instanceof String s))
                return false;
            int eq = s.indexOf('=');
            if (eq <= 0 || ResourceLocation.tryParse(s.substring(0, eq).trim()) == null)
                return false;
            try {
                return Double.parseDouble(s.substring(eq + 1).trim()) >= 0.0D;
            } catch (NumberFormatException e) {
                return false;
            }
        }
    }
}
