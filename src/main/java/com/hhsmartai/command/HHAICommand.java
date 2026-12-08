package com.hhsmartai.command;

import com.hhsmartai.config.HHAIConfig;
import com.hhsmartai.item.NetheritePvpSpawnEggItem;
import com.hhsmartai.util.HumanInventoryHelper;
import com.hhsmartai.util.TempBlockManager;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class HHAICommand {
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("hhai")
                .requires(src -> src.hasPermission(2))
                .then(Commands.literal("status").executes(ctx -> {
                    String msg = String.format(
                            "[HH Smart AI v1.2.5] Active=%s | Shield=%s | JumpCrits=%s | Cleanup=%ds | TrackedBlocks=%d",
                            HHAIConfig.ENABLE_SMART_AI.get(),
                            HHAIConfig.ENABLE_SHIELD_TIMING.get(),
                            HHAIConfig.ENABLE_JUMP_CRITS.get(),
                            HHAIConfig.BLOCK_CLEANUP_SECONDS.get(),
                            TempBlockManager.getActiveCount()
                    );
                    ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                    return 1;
                }))
                .then(Commands.literal("spawn").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    Vec3 pos = ctx.getSource().getPosition();
                    PathfinderMob mob = NetheritePvpSpawnEggItem.spawnNetheritePvpHuman(level, pos.x + 2.0, pos.y, pos.z);
                    if (mob == null) {
                        ctx.getSource().sendFailure(Component.literal("[HH Smart AI] Hostile Humans mod not found!"));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("[HH Smart AI] Spawned Full Netherite PvP Human!"), true);
                    return 1;
                }))
                .then(Commands.literal("debug").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getLevel();
                    Vec3 pos = ctx.getSource().getPosition();
                    List<PathfinderMob> humans = level.getEntitiesOfClass(
                            PathfinderMob.class,
                            new AABB(pos.x - 32, pos.y - 16, pos.z - 32, pos.x + 32, pos.y + 16, pos.z + 32),
                            HumanInventoryHelper::isHostileHuman
                    );
                    if (humans.isEmpty()) {
                        ctx.getSource().sendSuccess(() -> Component.literal("[HH Smart AI] No Hostile Humans within 32 blocks."), false);
                        return 0;
                    }
                    int shown = 0;
                    for (PathfinderMob h : humans) {
                        if (++shown > 5) break;
                        String targetName = h.getTarget() != null ? h.getTarget().getName().getString() : "NONE";
                        String info = String.format(
                                "Human #%d | Blocks=%d | Shield=%s | Shift=%s | Target=%s | Action=%s",
                                h.getId(),
                                HumanInventoryHelper.getBlockCount(h),
                                HumanInventoryHelper.hasShieldReady(h),
                                h.isShiftKeyDown(),
                                targetName,
                                h.getPersistentData().getString(HumanInventoryHelper.TAG_LAST_ACTION)
                        );
                        ctx.getSource().sendSuccess(() -> Component.literal(info), false);
                    }
                    return humans.size();
                }))
                .then(Commands.literal("cleanup").executes(ctx -> {
                    int cleared = TempBlockManager.clearAllNow(ctx.getSource().getServer());
                    ctx.getSource().sendSuccess(() -> Component.literal("[HH Smart AI] Cleared " + cleared + " temporary blocks."), true);
                    return cleared;
                }))
        );
    }
}
