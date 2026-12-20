package dev.telephoning.mixin;

import dev.telephoning.TabBands;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeInventoryScreen.class)
abstract class CreativeScreenMixin {
    @Shadow private static CreativeModeTab selectedTab;
    @Shadow private float scrollOffs;
    @Unique private TabBands telephoning$bands;

    @Inject(method={"selectTab","refreshCurrentTabContents"},at=@At("RETURN"))
    private void telephoning$arrange(CallbackInfo ci) {
        telephoning$bands=TabBands.arrange(selectedTab,((CreativeModeInventoryScreen)(Object)this).getMenu(),scrollOffs);
    }
    @Inject(method="renderLabels",at=@At("TAIL"))
    private void telephoning$draw(GuiGraphics graphics,int x,int y,CallbackInfo ci) {
        if(telephoning$bands!=null) telephoning$bands.draw(graphics,scrollOffs);
    }
    @Inject(method="slotClicked",at=@At("HEAD"),cancellable=true)
    private void telephoning$skip(Slot slot,int id,int button,ClickType type,CallbackInfo ci) {
        if(telephoning$bands!=null && slot!=null && telephoning$bands.header(slot.index,scrollOffs)) ci.cancel();
    }
}
