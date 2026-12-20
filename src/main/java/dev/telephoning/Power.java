package dev.telephoning;

import com.george_vi.electroenergetics.devices.device.*;
import com.george_vi.electroenergetics.foundation.device.SimpleElectricalDevice;
import com.george_vi.electroenergetics.simulation.*;
import com.george_vi.electroenergetics.simulation.electrical_properties.ElectricalProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class Power extends SimpleElectricalDevice {
    private int watts = -1;
    volatile double volts;
    Power(SimulatedDeviceType<Power> type, Level level, BlockPos pos, DevicesSavedData storage) {
        super(level,pos,storage,type);
    }
    @Override public void preTick(BridgeCollector bridges) {
        if (watts < 0 && level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof LineBlock b)
            watts = b.kind.watts;
        if (watts > 0) bridges.builder(pos).connect(0,1,ElectricalProperties.resistor(14400d/watts));
    }
    @Override public void postTick(SimulationResults results) {
        volts = watts>0 ? Math.sqrt(results.getVoltageAtSqr(pos,0,1)) : 0;
    }
}
