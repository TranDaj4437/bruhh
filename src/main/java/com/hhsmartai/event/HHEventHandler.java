package com.hhsmartai.event;

import com.hhsmartai.ai.SmartAIController;
import com.hhsmartai.config.HHAIConfig;
import com.hhsmartai.util.HumanInventoryHelper;
import com.hhsmartai.util.TempBlockManager;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Map;
import java.util.WeakHashMap;

public class HHEventHandler {
    private static final Map<PathfinderMob, SmartAIController> CONTROLLERS = new WeakHashMap<>();

    @SubscribeEvent
    public void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof PathfinderMob mob)) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel level)) {
            return;
        }
        if (!HumanInventoryHelper.isHostileHuman(mob)) {
            return;
        }

        SmartAIController controller = CONTROLLERS.computeIfAbsent(mob, m -> new SmartAIController());
        controller.tick(mob, level);
    }

    /**
     * Real front-cone Shield Blocking for Hostile Humans (with vanilla Axe shield-disable!).
     */
    @SubscribeEvent
    public void onLivingAttack(LivingAttackEvent event) {
        if (!HHAIConfig.ENABLE_SMART_AI.get() || !HHAIConfig.ENABLE_SHIELD_TIMING.get()) {
            return;
        }
        if (!(event.getEntity() instanceof PathfinderMob mob) || !(mob.level() instanceof ServerLevel level)) {
            return;
        }
        if (!HumanInventoryHelper.isHostileHuman(mob)) {
            return;
        }
        if (!mob.isUsingItem() || !mob.getUseItem().is(Items.SHIELD) || !HumanInventoryHelper.hasShieldReady(mob)) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_SHIELD)) {
            return;
        }

        Vec3 sourcePos = event.getSource().getSourcePosition();
        if (sourcePos != null) {
            Vec3 look = mob.getLookAngle().normalize();
            Vec3 toSource = sourcePos.subtract(mob.position()).normalize();
            if (look.dot(toSource) < 0.0) {
                return; // Hit from behind -> cannot block
            }
        }

        // Block the attack!
        event.setCanceled(true);
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity livingAttacker && livingAttacker.getMainHandItem().getItem() instanceof AxeItem) {
            // Axe breaks the Human's shield for 5 seconds (100 ticks) just like a player!
            HumanInventoryHelper.disableShield(mob, 100);
            level.playSound(null, mob.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.HOSTILE, 1.0F, 0.9F);
        } else {
            level.playSound(null, mob.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 1.0F, 0.95F);
            if (attacker instanceof LivingEntity livingAttacker && !event.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
                Vec3 push = livingAttacker.position().subtract(mob.position()).normalize().scale(0.35);
                livingAttacker.push(push.x, 0.1, push.z);
            }
        }
    }

    /**
     * 1) Tracks ranged hits for Barricade trigger.
     * 2) Applies true 1.5x Jump-Crit damage + CRIT particles when a Human hits while falling with Sword or Axe!
     */
    @SubscribeEvent
    public void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }

        // Victim is a Hostile Human -> record projectile hit
        if (event.getEntity() instanceof PathfinderMob victim && HumanInventoryHelper.isHostileHuman(victim)) {
            if (event.getSource().is(DamageTypeTags.IS_PROJECTILE)) {
                victim.getPersistentData().putLong(HumanInventoryHelper.TAG_LAST_RANGED_HIT, victim.level().getGameTime());
            }
        }

        // Attacker is a Hostile Human -> apply true 1.5x Jump-Crit damage with Sword or Axe!
        if (HHAIConfig.ENABLE_SMART_AI.get() && HHAIConfig.ENABLE_JUMP_CRITS.get()
                && event.getSource().getEntity() instanceof PathfinderMob attacker
                && HumanInventoryHelper.isHostileHuman(attacker)
                && attacker.level() instanceof ServerLevel serverLevel) {
            boolean isMeleeWeapon = attacker.getMainHandItem().getItem() instanceof SwordItem
                    || attacker.getMainHandItem().getItem() instanceof AxeItem;
            boolean isFallingCrit = !attacker.onGround()
                    && attacker.getDeltaMovement().y < -0.04
                    && attacker.fallDistance > 0.0F
                    && !attacker.isInWater();

            if (isMeleeWeapon && isFallingCrit) {
                event.setAmount(event.getAmount() * 1.5F);
                LivingEntity target = event.getEntity();
                serverLevel.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.0F, 1.0F);
                serverLevel.sendParticles(
                        ParticleTypes.CRIT,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                        12, 0.3, 0.4, 0.3, 0.15
                );
                attacker.getPersistentData().putString(HumanInventoryHelper.TAG_LAST_ACTION, "crit_hit");
            }
        }
    }

    @SubscribeEvent
    public void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof PathfinderMob mob && HumanInventoryHelper.isHostileHuman(mob)) {
            HumanInventoryHelper.tickHandRestore(mob, true);
            CONTROLLERS.remove(mob);
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && HHAIConfig.ENABLE_SMART_AI.get()) {
            TempBlockManager.tick(event.getServer());
        }
    }
}
