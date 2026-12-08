package com.hhsmartai.ai;

import com.hhsmartai.config.HHAIConfig;
import com.hhsmartai.util.HumanInventoryHelper;
import com.hhsmartai.util.TempBlockManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Full player-like PvP AI controller for Hostile Humans:
 * - Timed shield blocking against incoming swings & bows/crossbows
 * - Axe shield-breaker swap + Sword/Axe jump-crit hops
 * - Shift crouching (sneak-bridging, cover crouch, tactical crouch)
 * - Clean centered pillar-up & bridge-over
 * - Barricade + Golden Apple heal when low HP
 * - MLG water clutch & tactical lava
 */
public class SmartAIController {
    private int placeCooldown = 0;
    private int barricadeCooldown = 0;
    private int lavaCooldown = 0;
    private int fireCooldown = 0;
    private int gappleCooldown = 0;
    private int pillarCount = 0;
    private int stuckTicks = 0;
    private int strafeDir = 1;
    private int strafeFlipTimer = 18;
    private int jumpCritCooldown = 0;
    private int shieldHoldTicks = 0;
    private int shieldCooldown = 0;
    private int crouchTicks = 0;
    private int rangedDrawTicks = 0;
    private int rangedCooldown = 0;
    private int targetCheckCooldown = 0;
    private int chaseRefreshCooldown = 0;
    private BlockPos breakingPos = null;
    private int breakTicks = 0;
    private int breakNeededTicks = 20;
    private int lastBreakStage = -1;
    private Vec3 lastPos = Vec3.ZERO;

    public void tick(PathfinderMob mob, ServerLevel level) {
        HumanInventoryHelper.ensureKitInitialized(mob);
        HumanInventoryHelper.tickHandRestore(mob, false);

        if (!HHAIConfig.ENABLE_SMART_AI.get() || !mob.isAlive()) {
            setCrouching(mob, false);
            return;
        }

        if (placeCooldown > 0) placeCooldown--;
        if (barricadeCooldown > 0) barricadeCooldown--;
        if (lavaCooldown > 0) lavaCooldown--;
        if (fireCooldown > 0) fireCooldown--;
        if (gappleCooldown > 0) gappleCooldown--;
        if (jumpCritCooldown > 0) jumpCritCooldown--;
        if (shieldCooldown > 0) shieldCooldown--;
        if (rangedCooldown > 0) rangedCooldown--;

        // Manage Shift crouching timer
        if (crouchTicks > 0) {
            crouchTicks--;
            setCrouching(mob, true);
        } else {
            setCrouching(mob, false);
        }

        // Manage active shield raise timer
        if (shieldHoldTicks > 0) {
            shieldHoldTicks--;
            if (!HumanInventoryHelper.hasShieldReady(mob)) {
                shieldHoldTicks = 0;
                mob.stopUsingItem();
            } else if (!mob.isUsingItem()) {
                mob.startUsingItem(InteractionHand.OFF_HAND);
            }
            if (shieldHoldTicks == 0 && mob.isUsingItem() && mob.getUseItem().is(Items.SHIELD)) {
                mob.stopUsingItem();
                shieldCooldown = 14;
            }
        }

        // 1. Always-active survival reflexes (MLG water & fire extinguish)
        if (HHAIConfig.ENABLE_MLG_WATER.get() && tickMlgAndFire(mob, level)) {
            return;
        }

        // Ensure FOLLOW_RANGE matches configured chase range (default 64 blocks)
        double chaseRange = HHAIConfig.CHASE_RANGE.get();
        AttributeInstance followAttr = mob.getAttribute(Attributes.FOLLOW_RANGE);
        if (followAttr != null && followAttr.getBaseValue() < chaseRange) {
            followAttr.setBaseValue(chaseRange);
        }

        // Always prioritize nearby Survival/Adventure Players over other mobs (unless tamed)
        if (--targetCheckCooldown <= 0) {
            targetCheckCooldown = 8;
            boolean isTamed = (mob instanceof TamableAnimal ta) && ta.isTame();
            if (!isTamed) {
                LivingEntity curTarget = mob.getTarget();
                if (!(curTarget instanceof Player) || !curTarget.isAlive()) {
                    Player nearestPlayer = level.getNearestPlayer(
                            mob.getX(), mob.getY(), mob.getZ(), chaseRange,
                            e -> e instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator()
                    );
                    if (nearestPlayer != null) {
                        mob.setTarget(nearestPlayer);
                    }
                }
            }
        }

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive()) {
            pillarCount = 0;
            stuckTicks = 0;
            resetBreaking(mob, level);
            if (shieldHoldTicks > 0) {
                shieldHoldTicks = 0;
                mob.stopUsingItem();
            }
            return;
        }

        Vec3 curPos = mob.position();
        if (curPos.distanceToSqr(lastPos) < 0.025) {
            stuckTicks++;
        } else {
            stuckTicks = 0;
        }
        lastPos = curPos;

        double dx = target.getX() - mob.getX();
        double dy = target.getY() - mob.getY();
        double dz = target.getZ() - mob.getZ();
        double horizDist = Math.sqrt(dx * dx + dz * dz);

        if (dy < 1.2 && mob.onGround()) {
            pillarCount = 0;
        }

        // 2. Timed Shield Blocking (like a real PvP player!)
        if (HHAIConfig.ENABLE_SHIELD_TIMING.get()) {
            tickTimedShield(mob, target, horizDist);
        }

        // 3. Golden Apple heal behind cover when low HP
        if (gappleCooldown == 0 && mob.getHealth() < mob.getMaxHealth() * 0.5F && mob.getPersistentData().getInt(HumanInventoryHelper.TAG_GAPPLES) > 0) {
            if (tryEatGoldenApple(mob, level)) {
                gappleCooldown = 180;
                crouchTicks = Math.max(crouchTicks, 20);
            }
        }

        // 4. Relentless chase up to 64 blocks when target is far or out of line of sight
        if (--chaseRefreshCooldown <= 0) {
            chaseRefreshCooldown = 12;
            if (horizDist > 16.0 && horizDist <= chaseRange && (!mob.getSensing().hasLineOfSight(target) || !mob.getNavigation().isInProgress())) {
                mob.getNavigation().moveTo(target, 1.18);
            }
        }

        // 4b. Smart Block Breaking when trapped or when player boxes themselves in!
        if (HHAIConfig.ENABLE_BLOCK_BREAKING.get() && shieldHoldTicks == 0 && tickSmartBlockBreaking(mob, level, target, dx, dy, dz, horizDist)) {
            return;
        }

        // 4c. Player-like PvP Combat: Axe shield-breaker swap, Jump-Crit hops, Strafing, Ranged Kiting
        if (HHAIConfig.ENABLE_SMART_COMBAT.get()) {
            tickSmartPvpCombat(mob, level, target, horizDist, dy);
        }

        if (placeCooldown > 0 || shieldHoldTicks > 0) {
            return;
        }

        // 5. Tactical Barricade + Shift crouch when shot or low HP
        if (HHAIConfig.ENABLE_BARRICADE.get() && barricadeCooldown == 0 && tryBuildBarricade(mob, level, target, horizDist)) {
            barricadeCooldown = 100;
            placeCooldown = HHAIConfig.BUILD_COOLDOWN_TICKS.get();
            crouchTicks = 24;
            mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "barricade_crouch");
            return;
        }

        // 6. Tactical Lava at close range
        if (HHAIConfig.ENABLE_TACTICAL_LAVA.get() && lavaCooldown == 0 && tryPlaceTacticalLava(mob, level, target, horizDist, dy)) {
            lavaCooldown = 260;
            placeCooldown = 12;
            mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "lava");
            return;
        }

        // 7. Fast Player-Speed Pillar-Up when target is higher
        if (HHAIConfig.ENABLE_PILLAR.get() && tryCleanPillarUp(mob, level, target, dx, dz, horizDist, dy)) {
            placeCooldown = HHAIConfig.BUILD_COOLDOWN_TICKS.get();
            mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "fast_pillar");
            return;
        }

        // 8. Shift Sneak-Bridging across gaps, water, or lava
        if (HHAIConfig.ENABLE_BRIDGE.get() && trySneakBridgeForward(mob, level, target, dx, dz, horizDist, dy)) {
            placeCooldown = HHAIConfig.BUILD_COOLDOWN_TICKS.get();
            crouchTicks = 10; // Hold shift briefly while bridging like a player
            mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "shift_bridge");
        }
    }


    private void resetBreaking(PathfinderMob mob, ServerLevel level) {
        if (breakingPos != null) {
            level.destroyBlockProgress(mob.getId(), breakingPos, -1);
            breakingPos = null;
        }
        breakTicks = 0;
        lastBreakStage = -1;
    }

    /**
     * Mines through obstructing blocks using the Pickaxe/Axe/Shovel matching the Human's armor tier
     * whenever the Human is boxed/trapped or the player has boxed themselves in.
     */
    private boolean tickSmartBlockBreaking(PathfinderMob mob, ServerLevel level, LivingEntity target, double dx, double dy, double dz, double horizDist) {
        // Continue active mining if still in reach and valid
        if (breakingPos != null) {
            BlockState state = level.getBlockState(breakingPos);
            double distSqr = mob.distanceToSqr(breakingPos.getX() + 0.5, breakingPos.getY() + 0.5, breakingPos.getZ() + 0.5);
            if (state.isAir() || state.canBeReplaced() || state.getDestroySpeed(level, breakingPos) < 0.0F || distSqr > 20.25) {
                resetBreaking(mob, level);
                return false;
            }

            mob.getNavigation().stop();
            mob.getLookControl().setLookAt(breakingPos.getX() + 0.5, breakingPos.getY() + 0.5, breakingPos.getZ() + 0.5);

            // Hold matching Pickaxe/Axe/Shovel visibly in mainhand
            ItemStack tool = HumanInventoryHelper.getMatchingToolForBlock(mob, state);
            HumanInventoryHelper.tempSwapToMainHand(mob, tool, 8);

            breakTicks++;
            if (breakTicks % 5 == 0) {
                mob.swing(InteractionHand.MAIN_HAND);
                SoundType sound = state.getSoundType(level, breakingPos, mob);
                level.playSound(null, breakingPos, sound.getHitSound(), SoundSource.BLOCKS, 0.7F, sound.getPitch() * 0.9F);
            }

            int stage = Math.min(9, (int) ((breakTicks / (float) Math.max(1, breakNeededTicks)) * 10.0F));
            if (stage != lastBreakStage) {
                lastBreakStage = stage;
                level.destroyBlockProgress(mob.getId(), breakingPos, stage);
            }

            if (breakTicks >= breakNeededTicks) {
                BlockPos done = breakingPos;
                resetBreaking(mob, level);
                level.destroyBlock(done, true, mob);
                mob.swing(InteractionHand.MAIN_HAND);
                mob.getNavigation().moveTo(target, 1.15);
                mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "break_block");
            }
            return true;
        }

        // Only trigger mining when blocked/trapped OR target is boxed in nearby without line of sight
        boolean noSight = !mob.getSensing().hasLineOfSight(target);
        boolean trappedOrBlocked = (stuckTicks >= 10)
                || (mob.horizontalCollision && stuckTicks >= 4)
                || (noSight && horizDist <= 10.0 && !mob.getNavigation().isInProgress());
        if (!trappedOrBlocked || horizDist > 20.0) {
            return false;
        }

        BlockPos candidate = findObstructingBlock(mob, level, dx, dy, dz, horizDist);
        if (candidate == null) {
            return false;
        }

        BlockState state = level.getBlockState(candidate);
        float hardness = state.getDestroySpeed(level, candidate);
        if (hardness < 0.0F) {
            return false; // Unbreakable (Bedrock, Barrier, etc.)
        }

        float speed = HumanInventoryHelper.getToolMiningSpeed(mob);
        // Realistic player-like break duration in ticks (clamped 6..120 ticks)
        int ticks = Math.round((hardness * 30.0F) / Math.max(1.0F, speed));
        breakNeededTicks = Math.max(6, Math.min(120, ticks));
        breakingPos = candidate.immutable();
        breakTicks = 0;
        lastBreakStage = -1;
        return true;
    }

    private BlockPos findObstructingBlock(PathfinderMob mob, ServerLevel level, double dx, double dy, double dz, double horizDist) {
        BlockPos feet = mob.blockPosition();
        Direction dir = Direction.getNearest(dx, 0, dz);

        // 1. If target is above and mob's head is blocked by a ceiling (trapped in a box/hole), break ceiling!
        if (dy > 1.2) {
            BlockPos ceiling = feet.above(2);
            if (isBreakableObstruction(level, ceiling)) {
                return ceiling;
            }
        }

        // 2. Check directly ahead at eye level then foot level (breaks a 2-high doorway through walls/boxes)
        BlockPos aheadEye = feet.relative(dir).above();
        if (isBreakableObstruction(level, aheadEye)) {
            return aheadEye;
        }
        BlockPos aheadFoot = feet.relative(dir);
        if (isBreakableObstruction(level, aheadFoot)) {
            return aheadFoot;
        }

        // 3. If target is directly below (e.g. boxed under floor), break floor block toward target
        if (dy < -1.5 && horizDist <= 3.5) {
            BlockPos below = feet.below();
            if (isBreakableObstruction(level, below)) {
                return below;
            }
        }

        // 4. Fallback: check 2 blocks ahead at eye/foot level if mob is wedged against a diagonal corner
        if (horizDist > 0.5) {
            double nx = dx / horizDist;
            double nz = dz / horizDist;
            BlockPos diagEye = BlockPos.containing(mob.getX() + nx * 1.15, mob.getY() + 1.2, mob.getZ() + nz * 1.15);
            if (isBreakableObstruction(level, diagEye)) {
                return diagEye;
            }
            BlockPos diagFoot = BlockPos.containing(mob.getX() + nx * 1.15, mob.getY() + 0.3, mob.getZ() + nz * 1.15);
            if (isBreakableObstruction(level, diagFoot)) {
                return diagFoot;
            }
        }
        return null;
    }

    private boolean isBreakableObstruction(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.canBeReplaced() || state.is(Blocks.WATER) || state.is(Blocks.LAVA)) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0.0F && hardness <= 50.0F;
    }

    private void tickTimedShield(PathfinderMob mob, LivingEntity target, double horizDist) {
        if (shieldHoldTicks > 0 || shieldCooldown > 0 || !HumanInventoryHelper.hasShieldReady(mob)) {
            return;
        }
        if (!mob.getSensing().hasLineOfSight(target)) {
            return;
        }

        boolean targetAimingRanged = target.isUsingItem()
                && (target.getUseItem().getItem() instanceof BowItem || target.getUseItem().getItem() instanceof CrossbowItem);
        boolean targetSwingingClose = horizDist <= 4.3 && target.swinging && isLookingAt(target, mob);
        boolean suddenCloseThreat = horizDist <= 3.2 && mob.getHealth() < mob.getMaxHealth() * 0.7F && mob.getRandom().nextFloat() < 0.08F;

        if (targetAimingRanged || targetSwingingClose || suddenCloseThreat) {
            mob.getLookControl().setLookAt(target, 45.0F, 45.0F);
            mob.startUsingItem(InteractionHand.OFF_HAND);
            shieldHoldTicks = targetAimingRanged ? 22 : 14;
            crouchTicks = Math.max(crouchTicks, 8); // Brief crouch-block stance
            mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "shield_block");
        }
    }

    private void tickSmartPvpCombat(PathfinderMob mob, ServerLevel level, LivingEntity target, double horizDist, double dy) {
        if (!mob.getSensing().hasLineOfSight(target)) {
            rangedDrawTicks = 0;
            return;
        }
        if (--strafeFlipTimer <= 0) {
            strafeDir = -strafeDir;
            strafeFlipTimer = 14 + mob.getRandom().nextInt(18);
        }

        // Smart Ranged/Melee Weapon Swapping using clean 3-slot hotbar:
        // > 6.0 blocks -> pull out Bow/Crossbow, pause melee rush, aim & fire arrows!
        // <= 5.5 blocks -> instantly swap to Axe (if target shields) or Sword for melee jump-crits!
        if (HumanInventoryHelper.hasRangedWeapon(mob) && shieldHoldTicks == 0) {
            if (horizDist > 6.0 && horizDist <= 32.0 && !(dy >= 2.0 && horizDist <= 12.0)) {
                if (HumanInventoryHelper.equipWeaponSlot(mob, HumanInventoryHelper.WeaponSlot.RANGED)) {
                    tickPouchRangedAttack(mob, level, target, horizDist);
                    return;
                }
            } else if (horizDist <= 5.5) {
                rangedDrawTicks = 0;
                if (mob.isUsingItem() && (mob.getUseItem().getItem() instanceof BowItem || mob.getUseItem().getItem() instanceof CrossbowItem)) {
                    mob.stopUsingItem();
                }
                HumanInventoryHelper.equipWeaponSlot(
                        mob,
                        target.isBlocking() ? HumanInventoryHelper.WeaponSlot.AXE : HumanInventoryHelper.WeaponSlot.SWORD
                );
            }
        }

        Item held = mob.getMainHandItem().getItem();
        boolean isRanged = held instanceof BowItem || held instanceof CrossbowItem;
        if (isRanged) {
            tickPouchRangedAttack(mob, level, target, horizDist);
            return;
        }

        if (horizDist <= 5.5) {
            if (target.isBlocking()) {
                HumanInventoryHelper.equipWeaponSlot(mob, HumanInventoryHelper.WeaponSlot.AXE);
                mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "axe_break_shield");
            } else {
                HumanInventoryHelper.equipWeaponSlot(mob, HumanInventoryHelper.WeaponSlot.SWORD);
            }
        }

        // PvP Strafing & Timed Jump-Crit Hops
        if (horizDist >= 1.8 && horizDist <= 6.2 && shieldHoldTicks == 0) {
            mob.getLookControl().setLookAt(target, 35.0F, 35.0F);

            if (mob.onGround()) {
                if (isSafeToStrafe(mob, strafeDir)) {
                    mob.getMoveControl().strafe(0.82F, 0.58F * strafeDir);
                } else {
                    strafeDir = -strafeDir;
                }

                // Jump-Crit timing: hop when entering 2.2 - 4.4 block strike zone so the mob lands its swing while falling!
                if (HHAIConfig.ENABLE_JUMP_CRITS.get()
                        && horizDist >= 2.1 && horizDist <= 4.5
                        && Math.abs(dy) <= 1.5
                        && jumpCritCooldown == 0) {
                    mob.getJumpControl().jump();
                    // Slight forward burst like a sprint-jump crit
                    Vec3 toTarget = new Vec3(target.getX() - mob.getX(), 0, target.getZ() - mob.getZ()).normalize().scale(0.16);
                    mob.setDeltaMovement(mob.getDeltaMovement().x + toTarget.x, 0.42, mob.getDeltaMovement().z + toTarget.z);
                    jumpCritCooldown = 22;
                    mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "jump_crit");
                }
            }
        }
    }


    private void tickPouchRangedAttack(PathfinderMob mob, ServerLevel level, LivingEntity target, double horizDist) {
        // Pause melee rush navigation so the mob actually holds range and fires its Bow/Crossbow!
        if (horizDist <= 18.0) {
            mob.getNavigation().stop();
        }
        mob.getLookControl().setLookAt(target, 45.0F, 45.0F);
        float side = isSafeToStrafe(mob, strafeDir) ? 0.50F * strafeDir : 0.0F;
        float forward = horizDist > 18.0 ? 0.65F : (horizDist < 9.5 ? -0.45F : 0.0F);
        mob.getMoveControl().strafe(forward, side);

        if (rangedCooldown > 0) {
            return;
        }

        ItemStack weapon = mob.getMainHandItem();
        boolean isCrossbow = weapon.getItem() instanceof CrossbowItem;
        int neededDraw = isCrossbow ? 14 : 18;

        if (rangedDrawTicks == 0) {
            mob.startUsingItem(InteractionHand.MAIN_HAND);
        }
        rangedDrawTicks++;

        if (rangedDrawTicks >= neededDraw) {
            rangedDrawTicks = 0;
            mob.stopUsingItem();

            Arrow arrow = new Arrow(level, mob);
            int power = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.POWER_ARROWS, weapon);
            arrow.setBaseDamage(2.4 + power * 0.5);
            arrow.setCritArrow(true);
            if (EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FLAMING_ARROWS, weapon) > 0) {
                arrow.setSecondsOnFire(100);
            }
            double dx = target.getX() - mob.getX();
            double dy = target.getY(0.3333333333333333D) - arrow.getY();
            double dz = target.getZ() - mob.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            arrow.shoot(dx, dy + dist * 0.2D, dz, 1.85F, 2.0F);
            level.addFreshEntity(arrow);

            level.playSound(null, mob.blockPosition(),
                    isCrossbow ? SoundEvents.CROSSBOW_SHOOT : SoundEvents.ARROW_SHOOT,
                    SoundSource.HOSTILE, 1.0F, 1.0F / (mob.getRandom().nextFloat() * 0.4F + 0.8F));
            mob.swing(InteractionHand.MAIN_HAND);
            rangedCooldown = isCrossbow ? 24 : 16;
            mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, isCrossbow ? "crossbow_shot" : "bow_shot");
        }
    }

    private boolean tryEatGoldenApple(PathfinderMob mob, ServerLevel level) {
        int count = mob.getPersistentData().getInt(HumanInventoryHelper.TAG_GAPPLES);
        if (count <= 0) {
            return false;
        }
        mob.getPersistentData().putInt(HumanInventoryHelper.TAG_GAPPLES, count - 1);
        HumanInventoryHelper.tempSwapToMainHand(mob, new ItemStack(Items.GOLDEN_APPLE), 18);
        mob.swing(InteractionHand.MAIN_HAND);
        level.playSound(null, mob.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 1.0F, 1.0F);
        mob.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
        mob.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
        mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "eat_gapple");
        return true;
    }

    private boolean tickMlgAndFire(PathfinderMob mob, ServerLevel level) {
        if (!HumanInventoryHelper.hasWaterBucket(mob)) {
            return false;
        }

        if (!mob.onGround() && !mob.isInWater() && mob.fallDistance >= 3.5F && mob.getDeltaMovement().y < -0.35) {
            BlockPos feet = mob.blockPosition();
            for (int dy = 0; dy <= 4; dy++) {
                BlockPos airPos = feet.below(dy);
                BlockPos groundPos = airPos.below();
                if (level.getBlockState(airPos).canBeReplaced() && level.getBlockState(groundPos).isSolid()) {
                    if (HumanInventoryHelper.consumeWaterBucketAndAnimate(mob)) {
                        mob.getLookControl().setLookAt(airPos.getX() + 0.5, airPos.getY(), airPos.getZ() + 0.5);
                        level.setBlock(airPos, Blocks.WATER.defaultBlockState(), 3);
                        level.playSound(null, airPos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
                        mob.resetFallDistance();
                        TempBlockManager.trackWaterWithScoop(level, airPos, mob, 18);
                        mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "mlg_water");
                        return true;
                    }
                    break;
                }
            }
        }

        if (fireCooldown == 0 && mob.isOnFire() && !mob.isInWater() && mob.onGround()) {
            BlockPos feet = mob.blockPosition();
            if (level.getBlockState(feet).canBeReplaced() && HumanInventoryHelper.consumeWaterBucketAndAnimate(mob)) {
                mob.getLookControl().setLookAt(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
                level.setBlock(feet, Blocks.WATER.defaultBlockState(), 3);
                level.playSound(null, feet, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.9F, 1.0F);
                mob.clearFire();
                fireCooldown = 80;
                TempBlockManager.trackWaterWithScoop(level, feet, mob, 15);
                mob.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "extinguish");
                return true;
            }
        }

        return false;
    }

    private boolean tryBuildBarricade(PathfinderMob mob, ServerLevel level, LivingEntity target, double horizDist) {
        if (horizDist < 3.5 || horizDist > 28.0 || !mob.getSensing().hasLineOfSight(target)) {
            return false;
        }
        long lastRanged = mob.getPersistentData().getLong(HumanInventoryHelper.TAG_LAST_RANGED_HIT);
        boolean recentlyShot = (level.getGameTime() - lastRanged) <= 80L;
        boolean lowHealth = mob.getHealth() < mob.getMaxHealth() * 0.55F;

        if (!recentlyShot && !lowHealth) {
            return false;
        }
        if (HumanInventoryHelper.peekAvailableSolidBlock(mob) == null) {
            return false;
        }

        Direction toward = Direction.getNearest(target.getX() - mob.getX(), 0, target.getZ() - mob.getZ());
        BlockPos base = mob.blockPosition().relative(toward);
        boolean placedAny = false;

        if (canPlaceSolidAt(level, base, false)) {
            placedAny |= placeSolidBlock(mob, level, base);
        }
        BlockPos upper = base.above();
        if (canPlaceSolidAt(level, upper, false)) {
            placedAny |= placeSolidBlock(mob, level, upper);
        }

        if (placedAny) {
            Vec3 away = mob.position().subtract(target.position()).normalize().scale(0.28);
            mob.setDeltaMovement(away.x, mob.getDeltaMovement().y, away.z);
        }
        return placedAny;
    }

    /**
     * Clean, centered player-style Pillar-Up:
     * Centers the mob onto the block column, checks 2-block headroom, jumps cleanly straight up,
     * and places the block underneath without falling off the edge.
     */
    private boolean tryCleanPillarUp(PathfinderMob mob, ServerLevel level, LivingEntity target, double dx, double dz, double horizDist, double dy) {
        if (dy < 1.4 || horizDist > 14.0) {
            return false;
        }
        BlockPos feet = mob.blockPosition();
        boolean nearGround = mob.onGround() || (mob.getDeltaMovement().y <= 0.14 && level.getBlockState(feet.below()).isSolid());
        if (!nearGround) {
            return false;
        }
        if (pillarCount >= HHAIConfig.MAX_PILLAR_HEIGHT.get()) {
            return false;
        }
        boolean shouldClimb = horizDist <= 9.0 || mob.horizontalCollision || stuckTicks >= 3 || !mob.getNavigation().isInProgress();
        if (!shouldClimb) {
            return false;
        }
        if (HumanInventoryHelper.peekAvailableSolidBlock(mob) == null) {
            return false;
        }
        if (!level.getBlockState(feet.above(2)).canBeReplaced() || !level.getBlockState(feet).canBeReplaced()) {
            return false;
        }

        Block block = HumanInventoryHelper.consumeSolidBlockAndAnimate(mob);
        if (block == null) {
            return false;
        }

        double centerX = feet.getX() + 0.5;
        double centerZ = feet.getZ() + 0.5;
        mob.getLookControl().setLookAt(centerX, feet.getY(), centerZ);
        mob.setPos(centerX, feet.getY() + 1.02, centerZ);
        // Snappy player-like speed-pillar hop so mob lands immediately for rapid consecutive placement
        mob.setDeltaMovement(0.0, 0.12, 0.0);

        BlockState state = block.defaultBlockState();
        level.setBlock(feet, state, 3);
        playPlaceSound(mob, level, feet, state);
        TempBlockManager.trackSolidBlock(level, feet, block);
        pillarCount++;
        return true;
    }

    /**
     * Shift Sneak-Bridging across gaps, water, lava, or from top of a pillar toward the target.
     */
    private boolean trySneakBridgeForward(PathfinderMob mob, ServerLevel level, LivingEntity target, double dx, double dz, double horizDist, double dy) {
        if (horizDist < 1.8 || horizDist > 26.0 || Math.abs(dy) > 4.5) {
            return false;
        }
        if (!mob.onGround() && !mob.isInWater()) {
            return false;
        }
        if (HumanInventoryHelper.peekAvailableSolidBlock(mob) == null) {
            return false;
        }

        double nx = dx / horizDist;
        double nz = dz / horizDist;
        int floorY = (int) Math.floor(mob.getY()) - 1;

        BlockPos bridgePos = new BlockPos(
                (int) Math.floor(mob.getX() + nx * 1.05),
                floorY,
                (int) Math.floor(mob.getZ() + nz * 1.05)
        );

        BlockState targetState = level.getBlockState(bridgePos);
        boolean isLiquid = targetState.is(Blocks.WATER) || targetState.is(Blocks.LAVA);
        boolean isReplaceableAir = targetState.isAir() || targetState.canBeReplaced();
        if (!isLiquid && !isReplaceableAir) {
            return false;
        }

        boolean deepDrop = level.getBlockState(bridgePos.below()).canBeReplaced();
        if (!isLiquid && !deepDrop) {
            return false;
        }

        if (!canPlaceSolidAt(level, bridgePos, true)) {
            return false;
        }

        setCrouching(mob, true);
        if (placeSolidBlock(mob, level, bridgePos)) {
            mob.getNavigation().moveTo(bridgePos.getX() + 0.5, bridgePos.getY() + 1.0, bridgePos.getZ() + 0.5, 1.15);
            return true;
        }
        return false;
    }

    private boolean tryPlaceTacticalLava(PathfinderMob mob, ServerLevel level, LivingEntity target, double horizDist, double dy) {
        if (horizDist < 2.2 || horizDist > 4.8 || Math.abs(dy) > 1.8) {
            return false;
        }
        if (!target.onGround() || target.isInLava() || target.fireImmune()) {
            return false;
        }
        if (!HumanInventoryHelper.hasLavaBucket(mob)) {
            return false;
        }

        BlockPos targetFeet = target.blockPosition();
        if (!level.getBlockState(targetFeet).canBeReplaced()) {
            return false;
        }

        if (HumanInventoryHelper.consumeLavaBucketAndAnimate(mob)) {
            mob.getLookControl().setLookAt(targetFeet.getX() + 0.5, targetFeet.getY(), targetFeet.getZ() + 0.5);
            level.setBlock(targetFeet, Blocks.LAVA.defaultBlockState(), 3);
            level.playSound(null, targetFeet, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 1.0F, 1.0F);
            TempBlockManager.trackLava(level, targetFeet);

            Vec3 away = mob.position().subtract(target.position()).normalize().scale(0.35);
            mob.setDeltaMovement(away.x, 0.2, away.z);
            return true;
        }
        return false;
    }

    private void setCrouching(PathfinderMob mob, boolean crouch) {
        if (mob.isShiftKeyDown() != crouch) {
            mob.setShiftKeyDown(crouch);
            mob.setPose(crouch ? Pose.CROUCHING : Pose.STANDING);
        }
    }

    private boolean isLookingAt(LivingEntity looker, LivingEntity target) {
        Vec3 look = looker.getLookAngle().normalize();
        Vec3 toTarget = target.position().subtract(looker.position()).normalize();
        return look.dot(toTarget) > 0.5;
    }

    private boolean isSafeToStrafe(PathfinderMob mob, int dir) {
        Vec3 look = mob.getLookAngle();
        double sx = -look.z * dir;
        double sz = look.x * dir;
        BlockPos check = BlockPos.containing(mob.getX() + sx * 1.2, mob.getY() - 1.0, mob.getZ() + sz * 1.2);
        return !mob.level().getBlockState(check).is(Blocks.LAVA)
                && (!mob.level().getBlockState(check).isAir() || !mob.level().getBlockState(check.below()).isAir());
    }

    private boolean canPlaceSolidAt(ServerLevel level, BlockPos pos, boolean allowLiquid) {
        BlockState cur = level.getBlockState(pos);
        if (!cur.canBeReplaced()) {
            return false;
        }
        if (!allowLiquid && (cur.is(Blocks.WATER) || cur.is(Blocks.LAVA))) {
            return false;
        }
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos)).isEmpty();
    }

    private boolean placeSolidBlock(PathfinderMob mob, ServerLevel level, BlockPos pos) {
        Block block = HumanInventoryHelper.consumeSolidBlockAndAnimate(mob);
        if (block == null) {
            return false;
        }
        mob.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        BlockState state = block.defaultBlockState();
        level.setBlock(pos, state, 3);
        playPlaceSound(mob, level, pos, state);
        TempBlockManager.trackSolidBlock(level, pos, block);
        return true;
    }

    private void playPlaceSound(PathfinderMob mob, ServerLevel level, BlockPos pos, BlockState state) {
        SoundType sound = state.getSoundType(level, pos, mob);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
    }
}
