package dev.telephoning;
import com.george_vi.electroenergetics.CEEBlocks;
import com.george_vi.electroenergetics.CEEWireTypes;
import com.george_vi.electroenergetics.content.creative_battery.CreativeBatteryDevice;
import com.george_vi.electroenergetics.devices.device.DevicesSavedData;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import com.newclear.ccceaddon.block.CEEServerRackBlock;
import com.newclear.ccceaddon.block.entity.CEEServerRackBlockEntity;
import com.newclear.ccceaddon.registry.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.server.level.*;

final class ClientCheckWorld {
    static BlockPos pos=new BlockPos(0,81,0);
    static boolean pauseOnBlur;
    static int t;
    static final BlockPos desk=ClientCheckGallery.active?pos.east().north():pos.east(2),
                          rotary=ClientCheckGallery.active?pos.west().north():pos.west(2);
    static net.neoforged.neoforge.common.util.FakePlayer other;
    static final java.util.List<net.minecraft.client.resources.sounds.SoundInstance> loops=new java.util.ArrayList<>();
    static final java.util.Set<String> heard=new java.util.TreeSet<>();
    static void event(net.neoforged.neoforge.client.event.sound.PlaySoundEvent e) {
        var s=e.getOriginalSound();
        String id=s.getLocation().getPath();
        if(id.equals("fan") || id.equals("hum") || s.getLocation().getNamespace().equals(Telephoning.ID)){
            heard.add(id);if(s.isLooping())loops.add(s);
        }
    }
    static boolean opened,clicked,ready;
    static void start(Minecraft mc) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ClientCheckWorld::event);
        // This temporary lab must keep simulating if another window takes focus.
        pauseOnBlur=mc.options.pauseOnLostFocus;
        mc.options.pauseOnLostFocus=false;
        mc.options.hideGui=true;
        mc.options.renderDistance().set(4);
        mc.options.simulationDistance().set(5);
        var settings=new LevelSettings("Telephoning lab",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
            new GameRules(),WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel("CT-lab-"+System.currentTimeMillis(),settings,new WorldOptions(309L,false,false),
            r->r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions(),mc.screen);
    }
    static BlockHitResult hit(int i) {
        return new BlockHitResult(pos.getCenter().add(0,(i+.5)/4-.5,-.5),Direction.NORTH,pos,false);
    }
    static void place(ServerPlayer p) {
        var world=p.serverLevel();
        var state=CCEERegistries.CEE_SERVER_RACK_BLOCK.get().defaultBlockState();
        for(int x=-5;x<=5;x++) for(int z=-6;z<=3;z++) world.setBlockAndUpdate(pos.offset(x,-2,z),Blocks.SMOOTH_STONE.defaultBlockState());
        world.setBlockAndUpdate(pos.above(),state);
        world.setBlockAndUpdate(pos,state.setValue(CEEServerRackBlock.CAP,false));
        world.setBlockAndUpdate(pos.below(),Blocks.POLISHED_ANDESITE.defaultBlockState());
        world.setBlockAndUpdate(pos.south(2),CEEBlocks.CREATIVE_BATTERY.get().defaultBlockState());
        world.setBlockAndUpdate(desk.below(),Blocks.POLISHED_ANDESITE.defaultBlockState());
        world.setBlockAndUpdate(rotary.below(),Blocks.POLISHED_ANDESITE.defaultBlockState());
        var top=(CEEServerRackBlockEntity)world.getBlockEntity(pos.above());
        top.setBay(0,new ItemStack(CCEERegistries.CEE_COMPUTER_MODULE_BLOCK.get()));
        top.setBay(1,new ItemStack(CCEERegistries.CEE_DATA_HUB_BLOCK.get()));
        top.setBay(2,new ItemStack(CCEERegistries.CEE_MEMORY_MODULE_BLOCK.get()));
        CEEServerRackBlock.refreshNodes(world,pos.above());
        world.setBlockAndUpdate(desk,Telephoning.BLOCKS.get(Kind.OFFICE).get().defaultBlockState());
        world.setBlockAndUpdate(rotary,Telephoning.BLOCKS.get(Kind.ROTARY).get().defaultBlockState());
        if(ClientCheckGallery.active) ClientCheckGallery.studio(world);
        p.connection.teleport(.5,ClientCheckGallery.active?81:80,-2.05,0,2);
        for(int i=0;i<4;i++){
            var stack=new ItemStack(Telephoning.ITEMS.get(Kind.values()[i]).get());
            p.setItemInHand(InteractionHand.MAIN_HAND,stack);
            world.getBlockState(pos).useItemOn(stack,world,p,InteractionHand.MAIN_HAND,hit(i));
        }
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
    }
    static int waited;
    static volatile boolean wired,checking;
    static void wire(ServerLevel world) {
        var sd=InfrastructureSavedData.load(world);
        var battery=pos.south(2);
        var source=DevicesSavedData.load(world).getDevice(battery,CreativeBatteryDevice.class);
        if(waited%100==99)System.out.println("CT nodes "+source+" desk="+sd.hasNode(new InWorldNode(2,desk))+" rack="+sd.hasNode(new InWorldNode(98,pos)));
        if(source==null || !sd.hasNode(new InWorldNode(2,desk)) || !sd.hasNode(new InWorldNode(2,rotary))) return;
        for(int pin=0;pin<2;pin++) if(!sd.hasNode(new InWorldNode(pin,battery))) return;
        for(int i=0;i<4;i++) for(int pin=0;pin<=4;pin++)
            if(!sd.hasNode(new InWorldNode(i*32+pin,pos))) return;
        if(ClientCheckGallery.active && !ClientCheckGallery.hasPeerNodes(sd)) return;
        source.voltage=120;
        for(int i=0;i<4;i++) for(int pin=0;pin<2;pin++)
            sd.connect(new InWorldNode(1-pin,battery),new InWorldNode(i*32+pin,pos),CEEWireTypes.COPPER.get());
        sd.connect(new InWorldNode(35,pos),new InWorldNode(2,desk),CCEEWireTypes.PERIPHERAL_CABLE.get());
        sd.connect(new InWorldNode(36,pos),new InWorldNode(2,rotary),CCEEWireTypes.PERIPHERAL_CABLE.get());
        for(int[] pair:new int[][]{{2,34},{3,66},{4,98}})
            sd.connect(new InWorldNode(pair[0],pos),new InWorldNode(pair[1],pos),CCEEWireTypes.PERIPHERAL_CABLE.get());
        if(ClientCheckGallery.active) ClientCheckGallery.route(sd);
        wired=true;
    }
    static void snapshot(Minecraft mc,String name) throws Exception {
        try(var shot=Screenshot.takeScreenshot(mc.getMainRenderTarget())){shot.writeToFile(new java.io.File("live-"+name+".png"));}
    }
    static void tick(Minecraft mc) throws Exception {
        if(mc.level==null || mc.player==null || mc.getSingleplayerServer()==null || mc.getOverlay()!=null) return;
        var server=mc.getSingleplayerServer();
        var uuid=mc.player.getUUID();
        if(t==0 && mc.screen!=null)return;
        t++;
        if(t==2) server.execute(()->place(server.getPlayerList().getPlayer(uuid)));
        if(t==(ClientCheckGallery.active?15:41)) {
            var player=mc.player;
            net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(),true,mc.level.registryAccess());
            var tab=net.minecraft.world.item.CreativeModeTabs.tabs().stream()
                .filter(c->c.getDisplayName().getString().equals("Create: Telephoning")).findFirst().orElseThrow();
            if(tab.getDisplayItems().size()!=9 || !tab.getIconItem().is(Telephoning.ITEMS.get(Kind.OFFICE).get()))
                throw new AssertionError("Creative tab");
            System.out.println("CT live: creative tab contains 9 entries, office icon");
            player.setYRot(0);player.setXRot(2);
            if(!ClientCheckGallery.active) {
                var screen=new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(player,mc.level.enabledFeatures(),true);
                var select=screen.getClass().getDeclaredField("selectedTab");
                select.setAccessible(true);select.set(null,tab);
                mc.setScreen(screen);
                var items=screen.getMenu().items;
                if(items.size()!=54 || items.stream().filter(s->!s.isEmpty()).count()!=9 ||
                    !items.get(9).is(Telephoning.ITEMS.get(Kind.OFFICE).get()) || !items.get(27).is(Telephoning.ITEMS.get(Kind.EXCHANGE).get()))
                    throw new AssertionError("Creative bands "+items);
            }
        }
        if(!ClientCheckGallery.active && t==46) {
            snapshot(mc,"inventory");
            mc.screen.mouseScrolled(mc.screen.width/2.,mc.screen.height/2.,0,-1);
        }
        if(!ClientCheckGallery.active && t==52) {
            snapshot(mc,"components"); mc.screen.onClose();
        }
        if(!ClientCheckGallery.active && t==59) {
            server.execute(()->{
                var x=Exchange.get(server.overworld());var deskLine=x.net.devices.get(desk.asLong());
                deskLine.owner=uuid;x.open(server.getPlayerList().getPlayer(uuid),deskLine);
            });
        }
        if(!ClientCheckGallery.active && t==68) {
            if(!(mc.screen instanceof ConsoleScreen c) || !c.mouseClicked(c.width/2+104,c.height/2+42,0)) {
                if(++waited>900) throw new AssertionError("Phone not ready");
                t--;return;
            }
            snapshot(mc,"mailbutton");
        }
        if(!ClientCheckGallery.active && t==76) {
            var c=(ConsoleScreen)mc.screen;
            var inbox=ConsoleScreen.class.getDeclaredField("inbox");inbox.setAccessible(true);
            if(!inbox.getBoolean(c)) throw new AssertionError("No inbox");
            c.mouseClicked(c.width/2+31,c.height/2-26,0);
        }
        if(!ClientCheckGallery.active && t==88) {
            var view=ConsoleScreen.class.getDeclaredField("v");view.setAccessible(true);
            var v=(Packets.View)view.get(mc.screen);
            if(v.answerDelay!=5) {
                if(++waited>900) throw new AssertionError("Delay not saved "+Packets.JSON.toJson(v));
                t--;return;
            }
            System.out.println("CT live: owner selected 5 s voicemail delay");
            snapshot(mc,"mailbox");mc.screen.onClose();
        }
        // On slower starts the CEE simulation receives its nodes several server
        // ticks after the client enters the world. Wait for the real contacts.
        if(t==36 && !wired) {
            if(++waited>900) throw new AssertionError("CEE node registration timeout");
            t--;
            if(!checking) {
                checking=true;
                server.execute(()->{try {wire(server.overworld());} finally {checking=false;}});
            }
            return;
        }
        if(t==95 && (!(mc.level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity r)
                || RackState.of(r).light(0)!=2 || RackState.of(r).light(3)!=(ClientCheckGallery.active?2:4))) {
            if(++waited>600) throw new AssertionError("CEE power and sync timeout");
            t--;return;
        }
        if(ClientCheckGallery.active && t>=96) {ClientCheckGallery.shoot(mc,t-96);return;}
        if(t==96 && mc.level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity rack) {
            var slots=RackState.of(rack);
            System.out.println("CT live: bays "+slots.light(0)+" "+slots.light(1)+" "+slots.light(2)+" "+slots.light(3)+" running="+slots.running(0));
            ready=slots.running(0) && slots.light(0)==2 && slots.light(3)==4;
            snapshot(mc,"rack");
            mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,hit(0));
        }
        if(t==119 && mc.screen instanceof ConsoleScreen) {
            opened=true;
            mc.screen.mouseClicked(mc.screen.width/2+111,mc.screen.height/2-39,0);
        }
        if(t==130 && mc.screen instanceof ConsoleScreen)
            mc.screen.mouseClicked(mc.screen.width/2+13,mc.screen.height/2+45,0);
        if(t==154 && mc.level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity rack){
            clicked=RackState.of(rack).retro(0);
            snapshot(mc,"panel");
            if(mc.screen!=null) mc.screen.onClose();
        }
        if(t==161 || t==169 || t==183 || t==200 || t==210 || t==245) {
            int now=t;
            server.execute(()->{
                var x=Exchange.get(server.overworld());
                var p=server.getPlayerList().getPlayer(uuid);
                if(now==161) {
                    other=new net.neoforged.neoforge.common.util.FakePlayer(server.overworld(),
                        new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"Receiver"));
                    other.setPos(rotary.getCenter());
                    x.open(p,x.net.devices.get(desk.asLong()));
                    x.open(other,x.net.devices.get(rotary.asLong()));
                    String number=x.book.lines.get(rotary.asLong()).ext();
                    for(char d:number.toCharArray()) x.command(p,new Packets.Command(x.token(p),"digit",Character.toString(d)));
                }
                if(now==169) x.command(p,new Packets.Command(x.token(p),"up",""));
                if(now==183) x.command(other,new Packets.Command(x.token(other),"up",""));
                if(now==200) x.command(p,new Packets.Command(x.token(p),"down",""));
                if(now==210) x.command(other,new Packets.Command(x.token(other),"digit","0"));
                if(now==245) Exchange.disconnect(other.getUUID());
            });
        }
        if(t==253) {
            server.execute(()->DevicesSavedData.load(server.overworld()).getDevice(pos.south(2),CreativeBatteryDevice.class).voltage=0);
        }
        if(t==310) {
            boolean off=mc.level.getBlockEntity(pos) instanceof CEEServerRackBlockEntity rack && !RackState.of(rack).running(0) && RackState.of(rack).light(0)==0;
            boolean stopped=loops.stream().noneMatch(mc.getSoundManager()::isActive);
            System.out.println("CT live: heard "+heard+" loops="+loops.size()+" stopped="+stopped);
            System.out.println("CT live: powered="+ready+" menu="+opened+" retro="+clicked+" cut="+off);
            mc.options.pauseOnLostFocus=pauseOnBlur;
            mc.level.disconnect();mc.disconnect();mc.stop();
            if(!ready || !opened || !clicked || !off || !stopped || loops.size()!=2 || !heard.containsAll(java.util.Set.of("rack_ready","rack_warning","rack_startup","rack_shutdown","fan","hum","office_dtmf1","rotary_pulse0","office_connect","rotary_connect","rack_mechanical","rotary_ring","office_back","office_end"))) throw new AssertionError("Live rack test failed");
        }
    }
}
