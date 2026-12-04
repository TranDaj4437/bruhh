package com.hhsmartai.util;

import com.hhsmartai.config.HHAIConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.UUID;

public class TempBlockManager {
    private static final List<Entry> ENTRIES = new LinkedList<>();

    private static class Entry {
        final ResourceKey<Level> dimension;
        final BlockPos pos;
        final Block expectedBlock;
        final long expireTick;
        @Nullable final UUID scoopMobId;
        final long scoopTick;
        boolean scooped = false;

        Entry(ResourceKey<Level> dimension, BlockPos pos, Block expectedBlock, long expireTick, @Nullable UUID scoopMobId, long scoopTick) {
            this.dimension = dimension;
            this.pos = pos.immutable();
            this.expectedBlock = expectedBlock;
            this.expireTick = expireTick;
            this.scoopMobId = scoopMobId;
            this.scoopTick = scoopTick;
        }
    }

    public static void trackSolidBlock(ServerLevel level, BlockPos pos, Block block) {
        int secs = HHAIConfig.BLOCK_CLEANUP_SECONDS.get();
        if (secs <= 0) {
            return;
        }
        long expire = level.getGameTime() + (secs * 20L);
        ENTRIES.add(new Entry(level.dimension(), pos, block, expire, null, -1L));
    }

    public static void trackWaterWithScoop(ServerLevel level, BlockPos pos, PathfinderMob mob, int scoopDelayTicks) {
        long now = level.getGameTime();
        long expire = now + (HHAIConfig.WATER_CLEANUP_SECONDS.get() * 20L);
        ENTRIES.add(new Entry(level.dimension(), pos, Blocks.WATER, expire, mob.getUUID(), now + scoopDelayTicks));
    }

    public static void trackLava(ServerLevel level, BlockPos pos) {
        int secs = HHAIConfig.LAVA_CLEANUP_SECONDS.get();
        if (secs <= 0) {
            return;
        }
        long expire = level.getGameTime() + (secs * 20L);
        ENTRIES.add(new Entry(level.dimension(), pos, Blocks.LAVA, expire, null, -1L));
    }

    public static void tick(MinecraftServer server) {
        if (ENTRIES.isEmpty()) {
            return;
        }
        Iterator<Entry> it = ENTRIES.iterator();
        while (it.hasNext()) {
            Entry e = it.next();
            ServerLevel level = server.getLevel(e.dimension);
            if (level == null) {
                it.remove();
                continue;
            }
            long now = level.getGameTime();

            if (e.scoopMobId != null && !e.scooped && now >= e.scoopTick) {
                e.scooped = true;
                if (level.isLoaded(e.pos) && level.getBlockState(e.pos).is(Blocks.WATER)) {
                    Entity ent = level.getEntity(e.scoopMobId);
                    if (ent instanceof PathfinderMob mob && mob.isAlive() && mob.distanceToSqr(e.pos.getX() + 0.5, e.pos.getY() + 0.5, e.pos.getZ() + 0.5) <= 49.0) {
                        level.setBlock(e.pos, Blocks.AIR.defaultBlockState(), 3);
                        level.playSound(null, e.pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.8F, 1.0F);
                        HumanInventoryHelper.returnWaterBucket(mob);
                        it.remove();
                        continue;
                    }
                }
            }

            if (now >= e.expireTick) {
                if (level.isLoaded(e.pos)) {
                    BlockState current = level.getBlockState(e.pos);
                    if (current.is(e.expectedBlock)) {
                        level.setBlock(e.pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                it.remove();
            }
        }
    }

    public static int clearAllNow(MinecraftServer server) {
        int removed = 0;
        for (Entry e : ENTRIES) {
            ServerLevel level = server.getLevel(e.dimension);
            if (level != null && level.isLoaded(e.pos) && level.getBlockState(e.pos).is(e.expectedBlock)) {
                level.setBlock(e.pos, Blocks.AIR.defaultBlockState(), 3);
                removed++;
            }
        }
        ENTRIES.clear();
        return removed;
    }

    public static int getActiveCount() {
        return ENTRIES.size();
    }
}
