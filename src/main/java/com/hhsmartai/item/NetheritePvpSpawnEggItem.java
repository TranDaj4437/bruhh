package com.hhsmartai.item;

import com.hhsmartai.util.HumanInventoryHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Objects;

/**
 * Custom Spawn Egg that spawns a Hostile Human (Tier 2) via vanilla EntityType.spawn(MobSpawnType.SPAWN_EGG)
 * so Human.finalizeSpawn() runs properly, then equips Full Enchanted Netherite Armor,
 * Netherite Sword, Netherite Axe, Enchanted Bow/Crossbow, Shield, Golden Apples, Blocks & MLG Water/Lava.
 */
public class NetheritePvpSpawnEggItem extends Item {
    public NetheritePvpSpawnEggItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }

        BlockPos clickedPos = context.getClickedPos();
        Direction face = context.getClickedFace();
        BlockState state = serverLevel.getBlockState(clickedPos);
        BlockPos spawnPos = state.getCollisionShape(serverLevel, clickedPos).isEmpty()
                ? clickedPos
                : clickedPos.relative(face);

        boolean extraYOffset = !Objects.equals(clickedPos, spawnPos) && face == Direction.UP;
        PathfinderMob spawned = spawnNetheritePvpHuman(
                serverLevel,
                context.getItemInHand(),
                context.getPlayer(),
                spawnPos,
                extraYOffset
        );

        if (spawned == null) {
            if (context.getPlayer() != null) {
                context.getPlayer().displayClientMessage(Component.literal("[HH Smart AI] Could not spawn Hostile Human!"), true);
            }
            return InteractionResult.FAIL;
        }

        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    @Nullable
    public static PathfinderMob spawnNetheritePvpHuman(ServerLevel level, double x, double y, double z) {
        return spawnNetheritePvpHuman(level, null, null, BlockPos.containing(x, y, z), false);
    }

    @Nullable
    public static PathfinderMob spawnNetheritePvpHuman(
            ServerLevel level,
            @Nullable ItemStack stack,
            @Nullable Player player,
            BlockPos spawnPos,
            boolean extraYOffset
    ) {
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("hostile_humans", "human_tier2"));
        if (type == null) {
            type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation("hostile_humans", "human_roamer"));
        }
        if (type == null) {
            return null;
        }

        Entity entity = type.spawn(
                level,
                stack,
                player,
                spawnPos,
                MobSpawnType.SPAWN_EGG,
                true,
                extraYOffset
        );
        if (!(entity instanceof PathfinderMob mob)) {
            return null;
        }

        HumanInventoryHelper.markAsNetheritePvp(mob);
        HumanInventoryHelper.applyNetheritePvpLoadout(mob);
        return mob;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("Full Netherite Armor + Sword + Axe + Bow/Crossbow + Shield + Pro PvP AI"));
    }
}
