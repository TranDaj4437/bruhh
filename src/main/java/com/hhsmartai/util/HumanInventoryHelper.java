package com.hhsmartai.util;

import com.hhsmartai.config.HHAIConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Clean 3-slot PvP hotbar (Sword, Axe, Bow/Crossbow) + ready-to-use blocks, buckets & Golden Apples.
 * Never loses or overwrites weapons during swaps.
 */
public class HumanInventoryHelper {
    public enum WeaponSlot { SWORD, AXE, RANGED }

    public static final String TAG_INIT = "hhai_init_v4";
    public static final String TAG_NETHERITE_PVP = "hhai_netherite_pvp";
    public static final String TAG_NETHERITE_APPLIED = "hhai_netherite_applied";
    public static final String TAG_BLOCKS = "hhai_blocks";
    public static final String TAG_BLOCK_ID = "hhai_block_id";
    public static final String TAG_HAS_WATER = "hhai_has_water";
    public static final String TAG_HAS_LAVA = "hhai_has_lava";
    public static final String TAG_GAPPLES = "hhai_gapples";

    public static final String TAG_SLOT_SWORD = "hhai_slot_sword";
    public static final String TAG_SLOT_AXE = "hhai_slot_axe";
    public static final String TAG_SLOT_RANGED = "hhai_slot_ranged";

    public static final String TAG_SAVED_MAINHAND = "hhai_saved_mainhand";
    public static final String TAG_RESTORE_TICK = "hhai_restore_tick";
    public static final String TAG_LAST_RANGED_HIT = "hhai_last_ranged_hit";
    public static final String TAG_SHIELD_DISABLE_UNTIL = "hhai_shield_disable_until";
    public static final String TAG_LAST_ACTION = "hhai_last_action";

    public static boolean isHostileHuman(PathfinderMob mob) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        if (key == null || !"hostile_humans".equals(key.getNamespace())) {
            return false;
        }
        String path = key.getPath();
        return !path.contains("group") && !path.contains("spawner");
    }

    public static boolean isTier2(PathfinderMob mob) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(mob.getType());
        return key != null && key.getPath().contains("tier2");
    }

    public static void markAsNetheritePvp(PathfinderMob mob) {
        CompoundTag tag = mob.getPersistentData();
        tag.putBoolean(TAG_NETHERITE_PVP, true);
        tag.putBoolean(TAG_NETHERITE_APPLIED, false);
    }

    public static void applyNetheritePvpLoadout(PathfinderMob mob) {
        ItemStack helmet = new ItemStack(Items.NETHERITE_HELMET);
        helmet.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        helmet.enchant(Enchantments.UNBREAKING, 3);

        ItemStack chest = new ItemStack(Items.NETHERITE_CHESTPLATE);
        chest.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        chest.enchant(Enchantments.UNBREAKING, 3);

        ItemStack legs = new ItemStack(Items.NETHERITE_LEGGINGS);
        legs.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        legs.enchant(Enchantments.UNBREAKING, 3);

        ItemStack boots = new ItemStack(Items.NETHERITE_BOOTS);
        boots.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        boots.enchant(Enchantments.FALL_PROTECTION, 4);
        boots.enchant(Enchantments.UNBREAKING, 3);

        ItemStack sword = new ItemStack(Items.NETHERITE_SWORD);
        sword.enchant(Enchantments.SHARPNESS, 5);
        sword.enchant(Enchantments.KNOCKBACK, 1);
        sword.enchant(Enchantments.UNBREAKING, 3);

        ItemStack axe = new ItemStack(Items.NETHERITE_AXE);
        axe.enchant(Enchantments.SHARPNESS, 5);
        axe.enchant(Enchantments.BLOCK_EFFICIENCY, 5);
        axe.enchant(Enchantments.UNBREAKING, 3);

        ItemStack ranged;
        if (mob.getRandom().nextBoolean()) {
            ranged = new ItemStack(Items.BOW);
            ranged.enchant(Enchantments.POWER_ARROWS, 4);
            ranged.enchant(Enchantments.FLAMING_ARROWS, 1);
            ranged.enchant(Enchantments.UNBREAKING, 3);
        } else {
            ranged = new ItemStack(Items.CROSSBOW);
            ranged.enchant(Enchantments.QUICK_CHARGE, 3);
            ranged.enchant(Enchantments.UNBREAKING, 3);
        }

        ItemStack shield = new ItemStack(Items.SHIELD);
        shield.enchant(Enchantments.UNBREAKING, 3);

        mob.setItemSlot(EquipmentSlot.HEAD, helmet);
        mob.setItemSlot(EquipmentSlot.CHEST, chest);
        mob.setItemSlot(EquipmentSlot.LEGS, legs);
        mob.setItemSlot(EquipmentSlot.FEET, boots);
        mob.setItemSlot(EquipmentSlot.MAINHAND, sword);
        mob.setItemSlot(EquipmentSlot.OFFHAND, shield);

        CompoundTag tag = mob.getPersistentData();
        saveSlot(tag, TAG_SLOT_SWORD, sword);
        saveSlot(tag, TAG_SLOT_AXE, axe);
        saveSlot(tag, TAG_SLOT_RANGED, ranged);
        tag.putBoolean(TAG_INIT, true);
        tag.putInt(TAG_BLOCKS, Math.max(64, HHAIConfig.STARTING_BLOCKS.get()));
        tag.putString(TAG_BLOCK_ID, "minecraft:cobblestone");
        tag.putBoolean(TAG_HAS_WATER, true);
        tag.putBoolean(TAG_HAS_LAVA, true);
        tag.putInt(TAG_GAPPLES, 4);
        tag.putString(TAG_LAST_ACTION, "netherite_pvp_ready");
    }

    public static void ensureKitInitialized(PathfinderMob mob) {
        CompoundTag tag = mob.getPersistentData();

        if (tag.getBoolean(TAG_NETHERITE_PVP) && !tag.getBoolean(TAG_NETHERITE_APPLIED)) {
            applyNetheritePvpLoadout(mob);
            tag.putBoolean(TAG_NETHERITE_APPLIED, true);
            return;
        }

        if (tag.getBoolean(TAG_INIT)) {
            return;
        }
        tag.putBoolean(TAG_INIT, true);

        RandomSource rand = mob.getRandom();
        boolean tier2 = isTier2(mob);
        int startBlocks = HHAIConfig.STARTING_BLOCKS.get();
        String blockId = rand.nextBoolean() ? "minecraft:cobblestone" : "minecraft:oak_planks";

        tag.putInt(TAG_BLOCKS, startBlocks);
        tag.putString(TAG_BLOCK_ID, blockId);
        tag.putBoolean(TAG_HAS_WATER, tier2 || rand.nextFloat() < 0.85F);
        tag.putBoolean(TAG_HAS_LAVA, tier2 ? rand.nextFloat() < 0.65F : rand.nextFloat() < 0.25F);
        tag.putInt(TAG_GAPPLES, tier2 ? 2 : 1);

        // Populate 3 clean hotbar slots based on what the Human spawned with
        ItemStack main = mob.getMainHandItem();
        if (main.getItem() instanceof SwordItem) {
            saveSlot(tag, TAG_SLOT_SWORD, main);
        } else {
            saveSlot(tag, TAG_SLOT_SWORD, new ItemStack(tier2 ? Items.DIAMOND_SWORD : Items.IRON_SWORD));
        }

        if (main.getItem() instanceof AxeItem) {
            saveSlot(tag, TAG_SLOT_AXE, main);
        } else {
            saveSlot(tag, TAG_SLOT_AXE, new ItemStack(tier2 ? Items.DIAMOND_AXE : Items.IRON_AXE));
        }

        if (main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem) {
            saveSlot(tag, TAG_SLOT_RANGED, main);
        } else if (tier2 || rand.nextFloat() < 0.70F) {
            ItemStack ranged = rand.nextBoolean() ? new ItemStack(Items.BOW) : new ItemStack(Items.CROSSBOW);
            if (tier2) {
                if (ranged.getItem() instanceof BowItem) {
                    ranged.enchant(Enchantments.POWER_ARROWS, 2);
                } else {
                    ranged.enchant(Enchantments.QUICK_CHARGE, 2);
                }
            }
            saveSlot(tag, TAG_SLOT_RANGED, ranged);
        }

        tag.putString(TAG_LAST_ACTION, "ready");
    }

    public static boolean hasRangedWeapon(PathfinderMob mob) {
        Item main = mob.getMainHandItem().getItem();
        if (main instanceof BowItem || main instanceof CrossbowItem) {
            return true;
        }
        return mob.getPersistentData().contains(TAG_SLOT_RANGED);
    }

    public static boolean equipWeaponSlot(PathfinderMob mob, WeaponSlot targetSlot) {
        CompoundTag tag = mob.getPersistentData();
        if (tag.contains(TAG_SAVED_MAINHAND)) {
            return false; // Currently mid-block/bucket swap
        }
        ItemStack main = mob.getMainHandItem();
        if (matchesSlot(main, targetSlot)) {
            return true;
        }

        String key = switch (targetSlot) {
            case SWORD -> TAG_SLOT_SWORD;
            case AXE -> TAG_SLOT_AXE;
            case RANGED -> TAG_SLOT_RANGED;
        };
        if (!tag.contains(key)) {
            return false;
        }

        // Persist current weapon back to its proper slot so nothing is ever lost
        if (main.getItem() instanceof SwordItem) {
            saveSlot(tag, TAG_SLOT_SWORD, main);
        } else if (main.getItem() instanceof AxeItem) {
            saveSlot(tag, TAG_SLOT_AXE, main);
        } else if (main.getItem() instanceof BowItem || main.getItem() instanceof CrossbowItem) {
            saveSlot(tag, TAG_SLOT_RANGED, main);
        }

        ItemStack desired = ItemStack.of(tag.getCompound(key));
        if (desired.isEmpty()) {
            return false;
        }
        mob.setItemSlot(EquipmentSlot.MAINHAND, desired);
        return true;
    }

    private static boolean matchesSlot(ItemStack stack, WeaponSlot slot) {
        Item item = stack.getItem();
        return switch (slot) {
            case SWORD -> item instanceof SwordItem;
            case AXE -> item instanceof AxeItem;
            case RANGED -> item instanceof BowItem || item instanceof CrossbowItem;
        };
    }

    private static void saveSlot(CompoundTag tag, String key, ItemStack stack) {
        CompoundTag itemTag = new CompoundTag();
        stack.save(itemTag);
        tag.put(key, itemTag);
    }

    public static int getBlockCount(PathfinderMob mob) {
        if (HHAIConfig.INFINITE_BLOCKS.get()) {
            return 999;
        }
        return mob.getPersistentData().getInt(TAG_BLOCKS);
    }

    @Nullable
    public static Block peekAvailableSolidBlock(PathfinderMob mob) {
        ItemStack main = mob.getMainHandItem();
        if (isPlaceableSolidBlockItem(main)) {
            return ((BlockItem) main.getItem()).getBlock();
        }
        ItemStack off = mob.getOffhandItem();
        if (isPlaceableSolidBlockItem(off)) {
            return ((BlockItem) off.getItem()).getBlock();
        }
        if (!HHAIConfig.INFINITE_BLOCKS.get() && mob.getPersistentData().getInt(TAG_BLOCKS) <= 0) {
            return null;
        }
        String id = mob.getPersistentData().getString(TAG_BLOCK_ID);
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id.isEmpty() ? "minecraft:cobblestone" : id));
        if (item instanceof BlockItem bi) {
            return bi.getBlock();
        }
        return Blocks.COBBLESTONE;
    }

    @Nullable
    public static Block consumeSolidBlockAndAnimate(PathfinderMob mob) {
        if (!mob.getPersistentData().contains(TAG_SAVED_MAINHAND) && isPlaceableSolidBlockItem(mob.getMainHandItem())) {
            Block b = ((BlockItem) mob.getMainHandItem().getItem()).getBlock();
            if (!HHAIConfig.INFINITE_BLOCKS.get()) {
                mob.getMainHandItem().shrink(1);
            }
            mob.swing(InteractionHand.MAIN_HAND);
            return b;
        }
        if (isPlaceableSolidBlockItem(mob.getOffhandItem())) {
            Block b = ((BlockItem) mob.getOffhandItem().getItem()).getBlock();
            if (!HHAIConfig.INFINITE_BLOCKS.get()) {
                mob.getOffhandItem().shrink(1);
            }
            mob.swing(InteractionHand.OFF_HAND);
            return b;
        }

        CompoundTag tag = mob.getPersistentData();
        int count = tag.getInt(TAG_BLOCKS);
        if (!HHAIConfig.INFINITE_BLOCKS.get() && count <= 0) {
            return null;
        }

        String id = tag.getString(TAG_BLOCK_ID);
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id.isEmpty() ? "minecraft:cobblestone" : id));
        BlockItem bi = (item instanceof BlockItem b) ? b : (BlockItem) Items.COBBLESTONE;
        item = bi;

        int newCount = HHAIConfig.INFINITE_BLOCKS.get() ? Math.max(1, count) : Math.max(0, count - 1);
        tag.putInt(TAG_BLOCKS, newCount);
        tempSwapToMainHand(mob, new ItemStack(item, Math.max(1, newCount)), 10);
        mob.swing(InteractionHand.MAIN_HAND);
        return bi.getBlock();
    }

    public static boolean hasWaterBucket(PathfinderMob mob) {
        return mob.getMainHandItem().is(Items.WATER_BUCKET)
                || mob.getOffhandItem().is(Items.WATER_BUCKET)
                || mob.getPersistentData().getBoolean(TAG_HAS_WATER);
    }

    public static boolean consumeWaterBucketAndAnimate(PathfinderMob mob) {
        if (!mob.getPersistentData().contains(TAG_SAVED_MAINHAND) && mob.getMainHandItem().is(Items.WATER_BUCKET)) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BUCKET));
            mob.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        if (mob.getOffhandItem().is(Items.WATER_BUCKET)) {
            mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BUCKET));
            mob.swing(InteractionHand.OFF_HAND);
            return true;
        }
        CompoundTag tag = mob.getPersistentData();
        if (tag.getBoolean(TAG_HAS_WATER)) {
            tag.putBoolean(TAG_HAS_WATER, false);
            tempSwapToMainHand(mob, new ItemStack(Items.BUCKET), 14);
            mob.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    public static void returnWaterBucket(PathfinderMob mob) {
        mob.getPersistentData().putBoolean(TAG_HAS_WATER, true);
        tempSwapToMainHand(mob, new ItemStack(Items.WATER_BUCKET), 8);
        mob.swing(InteractionHand.MAIN_HAND);
    }

    public static boolean hasLavaBucket(PathfinderMob mob) {
        return mob.getMainHandItem().is(Items.LAVA_BUCKET)
                || mob.getOffhandItem().is(Items.LAVA_BUCKET)
                || mob.getPersistentData().getBoolean(TAG_HAS_LAVA);
    }

    public static boolean consumeLavaBucketAndAnimate(PathfinderMob mob) {
        if (!mob.getPersistentData().contains(TAG_SAVED_MAINHAND) && mob.getMainHandItem().is(Items.LAVA_BUCKET)) {
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BUCKET));
            mob.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        if (mob.getOffhandItem().is(Items.LAVA_BUCKET)) {
            mob.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.BUCKET));
            mob.swing(InteractionHand.OFF_HAND);
            return true;
        }
        CompoundTag tag = mob.getPersistentData();
        if (tag.getBoolean(TAG_HAS_LAVA)) {
            tag.putBoolean(TAG_HAS_LAVA, false);
            tempSwapToMainHand(mob, new ItemStack(Items.LAVA_BUCKET), 12);
            mob.swing(InteractionHand.MAIN_HAND);
            return true;
        }
        return false;
    }

    public static boolean hasShieldReady(PathfinderMob mob) {
        if (!mob.getOffhandItem().is(Items.SHIELD)) {
            return false;
        }
        long disabledUntil = mob.getPersistentData().getLong(TAG_SHIELD_DISABLE_UNTIL);
        return mob.level().getGameTime() >= disabledUntil;
    }

    public static void disableShield(PathfinderMob mob, int ticks) {
        mob.stopUsingItem();
        mob.getPersistentData().putLong(TAG_SHIELD_DISABLE_UNTIL, mob.level().getGameTime() + ticks);
    }

    public static void tempSwapToMainHand(PathfinderMob mob, ItemStack visualStack, int durationTicks) {
        CompoundTag tag = mob.getPersistentData();
        if (!tag.contains(TAG_SAVED_MAINHAND)) {
            CompoundTag saved = new CompoundTag();
            mob.getMainHandItem().save(saved);
            tag.put(TAG_SAVED_MAINHAND, saved);
        }
        mob.setItemSlot(EquipmentSlot.MAINHAND, visualStack);
        tag.putLong(TAG_RESTORE_TICK, mob.level().getGameTime() + durationTicks);
    }

    public static void tickHandRestore(PathfinderMob mob, boolean force) {
        CompoundTag tag = mob.getPersistentData();
        if (!tag.contains(TAG_SAVED_MAINHAND)) {
            return;
        }
        if (force || mob.level().getGameTime() >= tag.getLong(TAG_RESTORE_TICK)) {
            ItemStack restored = ItemStack.of(tag.getCompound(TAG_SAVED_MAINHAND));
            mob.setItemSlot(EquipmentSlot.MAINHAND, restored);
            tag.remove(TAG_SAVED_MAINHAND);
            tag.remove(TAG_RESTORE_TICK);
        }
    }


    public enum ToolTier { WOOD, STONE, GOLD, IRON, DIAMOND, NETHERITE }

    /**
     * Maps the Human's worn armor material to the matching tool tier:
     * Leather -> Wood | Chainmail -> Stone | Gold -> Gold | Iron -> Iron | Diamond -> Diamond | Netherite -> Netherite
     */
    public static ToolTier getToolTierFromArmor(PathfinderMob mob) {
        EquipmentSlot[] armorSlots = { EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET };
        for (EquipmentSlot slot : armorSlots) {
            ItemStack stack = mob.getItemBySlot(slot);
            if (stack.getItem() instanceof ArmorItem armor) {
                ArmorMaterial mat = armor.getMaterial();
                if (mat == ArmorMaterials.NETHERITE) return ToolTier.NETHERITE;
                if (mat == ArmorMaterials.DIAMOND) return ToolTier.DIAMOND;
                if (mat == ArmorMaterials.IRON) return ToolTier.IRON;
                if (mat == ArmorMaterials.GOLD) return ToolTier.GOLD;
                if (mat == ArmorMaterials.CHAIN) return ToolTier.STONE;
                if (mat == ArmorMaterials.LEATHER) return ToolTier.WOOD;
            }
        }
        return isTier2(mob) ? ToolTier.DIAMOND : ToolTier.STONE;
    }

    public static ItemStack getMatchingToolForBlock(PathfinderMob mob, BlockState state) {
        ToolTier tier = getToolTierFromArmor(mob);
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) {
            return switch (tier) {
                case WOOD -> new ItemStack(Items.WOODEN_AXE);
                case STONE -> new ItemStack(Items.STONE_AXE);
                case GOLD -> new ItemStack(Items.GOLDEN_AXE);
                case IRON -> new ItemStack(Items.IRON_AXE);
                case DIAMOND -> new ItemStack(Items.DIAMOND_AXE);
                case NETHERITE -> new ItemStack(Items.NETHERITE_AXE);
            };
        }
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) {
            return switch (tier) {
                case WOOD -> new ItemStack(Items.WOODEN_SHOVEL);
                case STONE -> new ItemStack(Items.STONE_SHOVEL);
                case GOLD -> new ItemStack(Items.GOLDEN_SHOVEL);
                case IRON -> new ItemStack(Items.IRON_SHOVEL);
                case DIAMOND -> new ItemStack(Items.DIAMOND_SHOVEL);
                case NETHERITE -> new ItemStack(Items.NETHERITE_SHOVEL);
            };
        }
        // Default / MINEABLE_WITH_PICKAXE -> Pickaxe
        return switch (tier) {
            case WOOD -> new ItemStack(Items.WOODEN_PICKAXE);
            case STONE -> new ItemStack(Items.STONE_PICKAXE);
            case GOLD -> new ItemStack(Items.GOLDEN_PICKAXE);
            case IRON -> new ItemStack(Items.IRON_PICKAXE);
            case DIAMOND -> new ItemStack(Items.DIAMOND_PICKAXE);
            case NETHERITE -> new ItemStack(Items.NETHERITE_PICKAXE);
        };
    }

    public static float getToolMiningSpeed(PathfinderMob mob) {
        return switch (getToolTierFromArmor(mob)) {
            case WOOD -> 2.0F;
            case STONE -> 4.0F;
            case IRON -> 6.0F;
            case DIAMOND -> 8.0F;
            case NETHERITE -> 9.5F;
            case GOLD -> 12.0F;
        };
    }

    private static boolean isPlaceableSolidBlockItem(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem bi)) {
            return false;
        }
        Block b = bi.getBlock();
        return b != Blocks.TNT && b != Blocks.SAND && b != Blocks.GRAVEL && b != Blocks.TORCH;
    }
}
