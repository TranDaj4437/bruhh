package com.hhsmartai.config;

import net.minecraftforge.common.ForgeConfigSpec;

public class HHAIConfig {
    public static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue ENABLE_SMART_AI;
    public static final ForgeConfigSpec.IntValue STARTING_BLOCKS;
    public static final ForgeConfigSpec.BooleanValue INFINITE_BLOCKS;

    public static final ForgeConfigSpec.BooleanValue ENABLE_PILLAR;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BRIDGE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BARRICADE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MLG_WATER;
    public static final ForgeConfigSpec.BooleanValue ENABLE_TACTICAL_LAVA;
    public static final ForgeConfigSpec.BooleanValue ENABLE_SMART_COMBAT;
    public static final ForgeConfigSpec.BooleanValue ENABLE_SHIELD_TIMING;
    public static final ForgeConfigSpec.BooleanValue ENABLE_JUMP_CRITS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BLOCK_BREAKING;
    public static final ForgeConfigSpec.IntValue CHASE_RANGE;

    public static final ForgeConfigSpec.IntValue MAX_PILLAR_HEIGHT;
    public static final ForgeConfigSpec.IntValue BLOCK_CLEANUP_SECONDS;
    public static final ForgeConfigSpec.IntValue LAVA_CLEANUP_SECONDS;
    public static final ForgeConfigSpec.IntValue WATER_CLEANUP_SECONDS;
    public static final ForgeConfigSpec.IntValue BUILD_COOLDOWN_TICKS;

    static {
        BUILDER.push("General");
        ENABLE_SMART_AI = BUILDER
                .comment("Enable all Smart PvP AI & block-placing behaviors for Hostile Humans.")
                .define("enable_smart_ai", true);
        STARTING_BLOCKS = BUILDER
                .comment("Number of ready-to-use building blocks every Hostile Human spawns with.")
                .defineInRange("starting_blocks", 64, 0, 512);
        INFINITE_BLOCKS = BUILDER
                .comment("If true, Hostile Humans never run out of building blocks.")
                .define("infinite_blocks", false);
        BUILDER.pop();

        BUILDER.push("Abilities");
        ENABLE_PILLAR = BUILDER
                .comment("Humans jump and pillar up cleanly when target is higher up.")
                .define("enable_pillar", true);
        ENABLE_BRIDGE = BUILDER
                .comment("Humans shift sneak-bridge across gaps, water, or lava while chasing targets.")
                .define("enable_bridge", true);
        ENABLE_BARRICADE = BUILDER
                .comment("Humans build quick 2-block cover walls and crouch behind them when shot or low HP.")
                .define("enable_barricade", true);
        ENABLE_MLG_WATER = BUILDER
                .comment("Humans perform MLG water bucket clutches when falling and extinguish fire.")
                .define("enable_mlg_water", true);
        ENABLE_TACTICAL_LAVA = BUILDER
                .comment("Humans with a lava bucket occasionally place lava at close range then step back.")
                .define("enable_tactical_lava", true);
        ENABLE_SMART_COMBAT = BUILDER
                .comment("Player-like PvP strafing, shift crouching, axe shield-break swapping, and ranged kiting.")
                .define("enable_smart_combat", true);
        ENABLE_SHIELD_TIMING = BUILDER
                .comment("Timed shield blocking against incoming melee swings and projectiles.")
                .define("enable_shield_timing", true);
        ENABLE_JUMP_CRITS = BUILDER
                .comment("Jumping sword/axe attacks deal true 1.5x critical hit damage with crit particles.")
                .define("enable_jump_crits", true);
        ENABLE_BLOCK_BREAKING = BUILDER
                .comment("Humans pull out matching Pickaxe/Axe/Shovel (based on their armor tier) to mine through blocks when trapped or when player boxes in.")
                .define("enable_block_breaking", true);
        CHASE_RANGE = BUILDER
                .comment("Follow & player-priority chase range in blocks.")
                .defineInRange("chase_range", 64, 16, 128);
        BUILDER.pop();

        BUILDER.push("Cleanup & Limits");
        MAX_PILLAR_HEIGHT = BUILDER
                .comment("Maximum blocks a Human can pillar upwards in a single climb.")
                .defineInRange("max_pillar_height", 14, 2, 32);
        BLOCK_CLEANUP_SECONDS = BUILDER
                .comment("Seconds before solid blocks placed by Humans automatically vanish (0 = never vanish).")
                .defineInRange("block_cleanup_seconds", 60, 0, 600);
        LAVA_CLEANUP_SECONDS = BUILDER
                .comment("Seconds before lava placed by Humans automatically vanishes (0 = never vanish).")
                .defineInRange("lava_cleanup_seconds", 60, 0, 300);
        WATER_CLEANUP_SECONDS = BUILDER
                .comment("Fallback seconds before water placed by Humans vanishes if not scooped back.")
                .defineInRange("water_cleanup_seconds", 10, 1, 120);
        BUILD_COOLDOWN_TICKS = BUILDER
                .comment("Minimum ticks between solid block placements (20 ticks = 1 second).")
                .defineInRange("build_cooldown_ticks", 4, 2, 40);
        BUILDER.pop();

        SPEC = BUILDER.build();
    }
}
