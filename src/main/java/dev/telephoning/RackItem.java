package dev.telephoning;

import net.minecraft.world.item.Item;

public final class RackItem extends Item {
    final Kind kind;
    RackItem(Kind kind) {super(new Properties().stacksTo(1));this.kind=kind;}
}
