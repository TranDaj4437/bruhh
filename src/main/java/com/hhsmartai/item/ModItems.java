package com.hhsmartai.item;

import com.hhsmartai.HHSmartAIMod;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, HHSmartAIMod.MOD_ID);

    public static final RegistryObject<Item> NETHERITE_PVP_SPAWN_EGG = ITEMS.register(
            "netherite_pvp_human_spawn_egg",
            () -> new NetheritePvpSpawnEggItem(new Item.Properties())
    );
}
