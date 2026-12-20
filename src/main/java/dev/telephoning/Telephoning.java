package dev.telephoning;

import java.util.*;
import java.util.function.Supplier;
import com.george_vi.electroenergetics.CEERegistries;
import com.george_vi.electroenergetics.devices.device.SimulatedDeviceType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.server.level.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Telephoning.ID)
public final class Telephoning {
    public static final String ID = "create_telephoning";
    static ResourceLocation id(String key) { return ResourceLocation.fromNamespaceAndPath(ID,key); }
    static final Map<Kind,Supplier<LineBlock>> BLOCKS = new EnumMap<>(Kind.class);
    static final Map<Kind,Supplier<? extends Item>> ITEMS = new EnumMap<>(Kind.class);
    static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    static Supplier<CreativeModeTab> TAB;
    static final Map<String,Supplier<SoundEvent>> SOUNDS = new HashMap<>();
    static final DeferredRegister.Blocks B = DeferredRegister.createBlocks(ID);
    static final DeferredRegister.Items I = DeferredRegister.createItems(ID);
    static final DeferredRegister<SoundEvent> S = DeferredRegister.create(Registries.SOUND_EVENT,ID);
    static final DeferredRegister<BlockEntityType<?>> E = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,ID);
    static final DeferredRegister<SimulatedDeviceType<?>> D = DeferredRegister.create(CEERegistries.SIMULATED_DEVICE_TYPE,ID);
    static final Supplier<BlockEntityType<LineEntity>> ENTITY = E.register("line", () ->
        BlockEntityType.Builder.of(LineEntity::new, all().toArray(Block[]::new)).build(null));
    static final Supplier<SimulatedDeviceType<Power>> DEVICE = D.register("line", () ->
        new SimulatedDeviceType<>(id("line"),Power::new,all()));
    static List<Block> all() { return BLOCKS.values().stream().<Block>map(Supplier::get).toList(); }
    public Telephoning(IEventBus bus, ModContainer container) {
        for (var k: Kind.values()) {
            var block = B.register(k.id(), () -> new LineBlock(k));
            BLOCKS.put(k,block);
            // Existing 1.0 worlds retain their blocks. The four new items can only go into CEE bays.
            ITEMS.put(k,k.module()?I.register(k.id(),()->new RackItem(k)):I.registerSimpleBlockItem(block));
        }
        var board=I.registerSimpleItem("line_card",new Item.Properties());
        var dial=I.registerSimpleItem("dial_unit",new Item.Properties());
        TAB=TABS.register("telephoning",()->CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.create_telephoning"))
            .icon(()->new ItemStack(ITEMS.get(Kind.OFFICE).get()))
            .displayItems((params,out)->{
                for (Kind k:List.of(Kind.OFFICE,Kind.ROTARY,Kind.EXCHANGE,Kind.SWITCH,Kind.SERVER,Kind.GATEWAY,Kind.TERMINAL))
                    out.accept(ITEMS.get(k).get());
                out.accept(board.get()); out.accept(dial.get());
            }).build());
        TABS.register(bus);
        var sounds=new ArrayList<String>(List.of("rack_startup","rack_shutdown","rack_ready","rack_beep","rack_warning","rack_mechanical"));
        for(String phone:List.of("office","rotary"))
            for(String event:"lift down key dial tone busy ring error end back connect".split(" ")) sounds.add(phone+"_"+event);
        for(int i=0;i<10;i++){sounds.add("office_dtmf"+i);sounds.add("rotary_pulse"+i);}
        for(String name:sounds) SOUNDS.put(name,S.register(name,()->SoundEvent.createVariableRangeEvent(id(name))));
        B.register(bus); I.register(bus); E.register(bus); D.register(bus); S.register(bus);
        container.registerConfig(ModConfig.Type.SERVER,Settings.SPEC);
        bus.addListener(Packets::register);
        var game = NeoForge.EVENT_BUS;
        game.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel level) Exchange.tickLevel(level);
        });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> Exchange.disconnect(e.getEntity().getUUID()));
        game.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> Exchange.disconnect(e.getEntity().getUUID()));
        game.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) Exchange.unload(level);
        });
    }
}
