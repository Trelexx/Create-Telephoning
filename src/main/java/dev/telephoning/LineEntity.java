package dev.telephoning;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class LineEntity extends BlockEntity {
    final Endpoint line;
    float lift;
    long frame;
    LineEntity(BlockPos p, BlockState s) {
        super(Telephoning.ENTITY.get(),p,s);
        line=new Endpoint(this,((LineBlock)s.getBlock()).kind,p.asLong(),-1);
    }
    long key() { return getBlockPos().asLong(); }
    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel sl) Exchange.get(sl).attach(line);
    }
    @Override public void setRemoved() {
        if (level instanceof ServerLevel sl) Exchange.detach(sl,line);
        super.setRemoved();
    }
    @Override public void onChunkUnloaded() {
        if (level instanceof ServerLevel sl) Exchange.detach(sl,line);
        super.onChunkUnloaded();
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var t=new CompoundTag();
        t.putBoolean("up",line.lifted); t.putBoolean("online",line.online); t.putBoolean("ring",line.ringing);
        t.putLong("spinStart",line.spinStart); t.putInt("spin",line.spin);
        return t;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.saveAdditional(t,r);
        line.save(t);
    }
    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t,r);
        if (t.contains("up")) {
            line.lifted=t.getBoolean("up"); line.online=t.getBoolean("online"); line.ringing=t.getBoolean("ring");
            line.spinStart=t.getLong("spinStart"); line.spin=t.getInt("spin"); return;
        }
        line.load(t);
    }
}
