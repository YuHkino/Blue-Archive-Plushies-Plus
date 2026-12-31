package dev.bapp.client.jei;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record BondTesterGuide(ResourceLocation id, ItemStack item, boolean increase) {}
