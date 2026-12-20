package dev.telephoning;

import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import com.george_vi.electroenergetics.foundation.base.SimpleElectricalDeviceBlock;
import com.george_vi.electroenergetics.content.wire_spool.WireSpoolItem;
import net.minecraft.core.*;
import net.minecraft.network.chat.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import java.util.*;

public final class LineBlock extends SimpleElectricalDeviceBlock<Power> implements EntityBlock {
    final Kind kind;
    private final Map<Direction,Map<Integer,Vec3>> sockets = new EnumMap<>(Direction.class);
    LineBlock(Kind kind) {
        super(BlockBehaviour.Properties.of().strength(2).sound(SoundType.COPPER).noOcclusion());
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH));
        for (var d : Direction.Plane.HORIZONTAL) {
            var map = new HashMap<Integer,Vec3>();
            if (kind.phone()) map.put(2,new Vec3(.5,2./16,14./16));
            else {
                for (int i=0;i<6;i++) map.put(i,new Vec3((1.75+2.5*i)/16,4./16,15.75/16));
            }
            map.replaceAll((id,v)->v.subtract(.5,0,.5).yRot((float)Math.toRadians(180-d.toYRot())).add(.5,0,.5));
            sockets.put(d,Map.copyOf(map));
        }
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(BlockStateProperties.HORIZONTAL_FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,c.getHorizontalDirection().getOpposite());
    }
    @Override public VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) {
        return kind.phone() ? box(1,0,1,15,kind==Kind.ROTARY?9:6,15) : box(0,0,0,16,14,16);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new LineEntity(pos,state); }
    @Override public SimulatedDeviceType<Power> getDevice() { return Telephoning.DEVICE.get(); }
    @Override public Map<Integer,Vec3> getNodePositions(Level level,BlockPos pos,BlockState s) {
        return sockets.get(s.getValue(BlockStateProperties.HORIZONTAL_FACING));
    }
    @Override public Vec3 getNodePosition(Level l,BlockPos p,BlockState s,int id) {return getNodePositions(l,p,s).get(id);}
    @Override public float getNodeSize(Level l,BlockPos p,BlockState s,int id) { return .13f; }
    @Override public MutableComponent getNodeLabel(Level l,BlockPos p,BlockState s,int id) {
        return id<2 ? Component.literal(id==0?"+ 120 V":"− 0 V"):Component.literal("DATA "+(id-1));
    }
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(l,p,s,placer,stack);
        if (placer instanceof ServerPlayer player && l.getBlockEntity(p) instanceof LineEntity be) {
            be.line.owner=player.getUUID(); be.setChanged();
        }
    }
    @Override public void onRemove(BlockState state,Level l,BlockPos p,BlockState next,boolean moving) {
        if (!state.is(next.getBlock()) && l instanceof ServerLevel sl) Exchange.get(sl).destroy(p.asLong(),kind);
        super.onRemove(state,l,p,next,moving);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level level,BlockPos p,Player player,BlockHitResult hit) {
        if (player.getMainHandItem().getItem() instanceof WireSpoolItem || player.isShiftKeyDown()) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp && level.getBlockEntity(p) instanceof LineEntity be)
            Exchange.get(sp.serverLevel()).open(sp,be.line);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
