package dev.telephoning;

import mezz.jei.api.*;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class JeiNotes implements IModPlugin {
    @Override public ResourceLocation getPluginUid() { return Telephoning.id("guide"); }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        Telephoning.ITEMS.forEach((kind,block)->registration.addItemStackInfo(
            new ItemStack(block.get()),Component.translatable("tel.guide."+kind.id())));
    }
}
