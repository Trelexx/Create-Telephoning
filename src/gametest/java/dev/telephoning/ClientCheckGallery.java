package dev.telephoning;

import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.registry.CCEERegistries;
import com.newclear.ccceaddon.registry.CCEEWireTypes;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static dev.telephoning.ClientCheckWorld.*;

/** Optional publication shoot in a new single-player test world, excluded from the mod jar. */
final class ClientCheckGallery {
    static final boolean active=Boolean.getBoolean("telephoning.gallery");
    private static int frame;
    private static int oldFov,oldGui;
    static void run(Minecraft mc) throws Exception {
        if(mc.getOverlay()!=null)return;
        if(frame<16) {
            if(mc.screen==null)return;
            frame++;
            if(frame==4){
                oldGui=mc.options.guiScale().get();oldFov=mc.options.fov().get();
                mc.getWindow().setWindowed(1920,1080);
            }
            if(frame==16) {
                mc.options.guiScale().set(4);mc.resizeDisplay();
                ClientCheckWorld.start(mc);
            }
            return;
        }
        ClientCheckWorld.tick(mc);
    }

    private static void at(ServerLevel w,int x,int y,int z,BlockState b) {
        w.setBlock(pos.offset(x,y,z),b,2);
    }
    private static void at(ServerLevel w,int x,int y,int z,Block b){at(w,x,y,z,b.defaultBlockState());}
    private static Block create(String name){
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create",name));
    }
    private static void gear(ServerLevel w,int x,int y,int z,String type){
        var b=create(type).defaultBlockState();
        if(b.hasProperty(BlockStateProperties.AXIS)) b=b.setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        at(w,x,y,z,b);
    }

    static final BlockPos peer=pos.south(3);
    static boolean hasPeerNodes(InfrastructureSavedData net){
        for(int pin:new int[]{0,1,2,3,32,33,34}) if(!net.hasNode(new InWorldNode(pin,peer)))return false;
        return true;
    }
    static void route(InfrastructureSavedData net) {
        for(int i=0;i<2;i++) for(int pin=0;pin<2;pin++)
            net.connect(new InWorldNode(1-pin,pos.south(2)),new InWorldNode(i*32+pin,peer),CEEWireTypes.COPPER.get());
        net.connect(new InWorldNode(2,peer),new InWorldNode(34,peer),CCEEWireTypes.PERIPHERAL_CABLE.get());
        net.connect(new InWorldNode(3,peer),new InWorldNode(99,pos),CCEEWireTypes.PERIPHERAL_CABLE.get());
    }
    static void studio(ServerLevel w){
        w.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,w.getServer());
        w.setDayTime(12350);
        for(int x=-8;x<=8;x++)for(int z=-7;z<=5;z++){
            at(w,x,-2,z,Blocks.DARK_OAK_PLANKS);
            at(w,x,6,z,Blocks.SPRUCE_PLANKS);
        }
        for(int x=-8;x<=8;x++)for(int y=-1;y<6;y++){
            int u=Math.abs(x);
            Block b=(u==1 || u==5)?Blocks.STRIPPED_DARK_OAK_LOG:
                (y<1?Blocks.DEEPSLATE_TILES:y==5?Blocks.POLISHED_BLACKSTONE_BRICKS:
                (u>=2 && u<=4)?Blocks.LIGHT_BLUE_STAINED_GLASS:Blocks.BRICKS);
            at(w,x,y,5,b);
            if(y==0) at(w,x,y,4,Blocks.SPRUCE_PLANKS);
            if(y>=1 && (u==1 || u==5)) at(w,x,y,4,y==1?create("brass_casing"):Blocks.WAXED_WEATHERED_CUT_COPPER);
        }
        for(int side:new int[]{-1,1}){
            for(int y=-1;y<6;y++)for(int z=-7;z<5;z++){
                at(w,side*7,y,z,z%4==0?Blocks.DARK_OAK_LOG:Blocks.BRICKS);
                if(y<=2 && z>=-1)at(w,side*6,y,z,Blocks.BOOKSHELF);
            }
            for(int y=1;y<5;y++){
                at(w,side*3,y,4,Blocks.IRON_BARS);
                at(w,side*5,y,3,Blocks.STRIPPED_DARK_OAK_LOG);
            }
            for(int x=2;x<5;x++)at(w,side*x,3,4,Blocks.IRON_BARS);
            for(int y=3;y<=5;y++)at(w,side*2,y,1,Blocks.CHAIN);
            at(w,side*2,2,1,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));
            for(int y=0;y<4;y++)at(w,side*4,y,2,Blocks.BOOKSHELF);
            gear(w,side*3,1,2,"large_cogwheel");
            gear(w,side*4,2,1,"cogwheel");
            for(int y=0;y<6;y++){
                at(w,side*6,y,0,create(y%3==0?"brass_casing":"andesite_casing"));
                at(w,side*6,y,3,Blocks.WAXED_CUT_COPPER);
            }
            at(w,side*4,0,0,Blocks.BARREL);
            at(w,side*4,1,0,Blocks.POTTED_SPRUCE_SAPLING);
            for(int x=2;x<5;x++) {
                int top=x==3?1:0;
                for(int y=-3;y<=top;y++)at(w,side*x,y,10,Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT,true));
            }
        }
        for(int x=-5;x<=5;x++)for(int z=-1;z<=1;z++){
            var plank=Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
            at(w,x,-1,z,plank);
        }
        for(int x=-5;x<=5;x++){
            at(w,x,-1,-2,Math.abs(x)==3?create("brass_casing"):Blocks.SPRUCE_PLANKS);
            for(int z=-6;z<=-3;z++)at(w,x,-1,z,Blocks.DARK_OAK_PLANKS);
        }
        for(int x:new int[]{-3,3})at(w,x,0,0,create("brass_casing"));
        at(w,2,0,0,Blocks.LANTERN);
        at(w,-2,0,0,Blocks.POTTED_FERN);
        at(w,1,0,1,Blocks.BOOKSHELF);
        at(w,-1,0,1,Blocks.BARREL);
        at(w,0,0,1,create("copper_casing"));
        at(w,-1,1,1,Blocks.LANTERN);
        at(w,1,1,1,Blocks.POTTED_AZALEA);
        for(int x=-3;x<=3;x++) at(w,x,4,-2,Blocks.SHROOMLIGHT);
        at(w,0,3,3,Blocks.SHROOMLIGHT);
        at(w,0,2,3,create("brass_casing"));
        at(w,2,1,-2,Blocks.LIGHT);
        at(w,-2,1,-2,Blocks.LIGHT);
        at(w,0,2,-1,Blocks.LIGHT);
        at(w,0,-1,3,Blocks.BRICKS);
        w.setBlockAndUpdate(peer,CCEERegistries.CEE_SERVER_RACK_BLOCK.get().defaultBlockState());
        var remote=(CEEServerRackBlockEntity)w.getBlockEntity(peer);
        remote.setBay(0,new ItemStack(Telephoning.ITEMS.get(Kind.EXCHANGE).get()));
        remote.setBay(1,new ItemStack(Telephoning.ITEMS.get(Kind.SERVER).get()));
        CEEServerRackBlock.refreshNodes(w,peer);
    }

    private static void camera(Minecraft mc,double x,double z,double targetX,double targetY,double targetZ,int fov){
        mc.options.fov().set(fov);
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        double dx=targetX-x,dz=targetZ-z;
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        float pitch=(float)Math.toDegrees(Math.atan2(82.62-targetY,Math.hypot(dx,dz)));
        server.execute(()->server.getPlayerList().getPlayer(id).connection.teleport(x,81,z,yaw,pitch));
    }
    private static void open(Minecraft mc,BlockPos block){
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        server.execute(()->{
            var p=server.getPlayerList().getPlayer(id);
            var x=Exchange.get(p.serverLevel());
            var d=block.equals(pos)?RackState.of((CEEServerRackBlockEntity)p.serverLevel().getBlockEntity(pos)).line(0)
                :x.net.devices.get(block.asLong());
            x.open(p,d);
        });
    }
    private static void close(Minecraft mc){
        if(mc.screen instanceof ConsoleScreen c) c.onClose();
    }
    private static FakePlayer first,second;
    private static void dial(ServerLevel w){
        var x=Exchange.get(w);
        first=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"OperatorA"));
        second=new FakePlayer(w,new GameProfile(UUID.randomUUID(),"OperatorB"));
        first.setPos(desk.getCenter());second.setPos(rotary.getCenter());
        x.open(first,x.net.devices.get(desk.asLong()));
        x.open(second,x.net.devices.get(rotary.asLong()));
        for(char d:x.book.lines.get(rotary.asLong()).ext().toCharArray())
            x.command(first,new Packets.Command(x.token(first),"digit",Character.toString(d)));
        x.command(first,new Packets.Command(x.token(first),"up",""));
    }
    static void shoot(Minecraft mc,int time) throws Exception {
        switch(time) {
            case 0 -> {mc.options.guiScale().set(4);mc.resizeDisplay();camera(mc,.5,-4.6,.5,81.86,-.05,34);}
            case 20 -> snapshot(mc,"station");
            case 21 -> camera(mc,1.97,-4.2,.44,81.78,-.07,36);
            case 41 -> snapshot(mc,"angle");
            case 42 -> camera(mc,2.25,-2.32,1.48,81.15,-.5,31);
            case 62 -> snapshot(mc,"modern");
            case 63 -> camera(mc,-1.42,-2.24,-.5,81.19,-.55,32);
            case 83 -> snapshot(mc,"vintage");
            case 84 -> camera(mc,-.76,-4.07,.5,81.78,.1,37);
            case 104 -> snapshot(mc,"bench");
            case 105 -> camera(mc,.5,-4.6,.5,81.86,-.05,34);
            case 118 -> open(mc,pos);
            case 133 -> snapshot(mc,"operator");
            case 134 -> {
                if(mc.screen instanceof ConsoleScreen c)c.mouseClicked(c.width/2+111,c.height/2-39,0);
            }
            case 148 -> {snapshot(mc,"controls");close(mc);}
            case 155 -> open(mc,desk);
            case 168 -> {
                var server=mc.getSingleplayerServer();var id=mc.player.getUUID();
                server.execute(()->{
                    var p=server.getPlayerList().getPlayer(id);
                    var x=Exchange.get(p.serverLevel());
                    for(char digit:x.book.lines.get(rotary.asLong()).ext().toCharArray())
                        x.command(p,new Packets.Command(x.token(p),"digit",Character.toString(digit)));
                });
            }
            case 180 -> {snapshot(mc,"keypad");close(mc);}
            case 186 -> open(mc,rotary);
            case 200 -> {snapshot(mc,"disk");close(mc);}
            case 205 -> camera(mc,.5,-2.42,.5,81.34,-.35,48);
            case 225 -> snapshot(mc,"pair");
            case 227 -> {
                camera(mc,.5,-3.75,.5,81.6,.05,38);
                var server=mc.getSingleplayerServer();
                server.execute(()->dial(server.overworld()));
            }
            case 243 -> snapshot(mc,"ringing");
            case 245 -> {
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var x=Exchange.get(server.overworld());
                    x.command(second,new Packets.Command(x.token(second),"up",""));
                });
            }
            case 261 -> snapshot(mc,"conversation");
            case 263 -> {
                camera(mc,1.64,-3.68,.46,81.61,-.08,37);
                open(mc,pos);
            }
            case 280 -> {
                if(mc.screen instanceof ConsoleScreen c)c.mouseClicked(c.width/2-57,c.height/2-39,0);
            }
            case 290 -> {
                snapshot(mc,"connections");
                close(mc);
            }
            case 298 -> snapshot(mc,"conversation-angle");
            case 303 -> {
                mc.options.fov().set(oldFov);mc.options.guiScale().set(oldGui);
                mc.options.pauseOnLostFocus=pauseOnBlur;
                System.out.println("CT gallery complete");
                mc.level.disconnect();mc.disconnect();mc.stop();
            }
        }
    }
}
