package com.nosaki.apochacks.modules.misc;

import com.nosaki.apochacks.core.Category;
import com.nosaki.apochacks.core.Module;
import com.nosaki.apochacks.core.settings.BoolSetting;
import com.nosaki.apochacks.core.settings.NumberSetting;
import net.minecraft.world.item.BlockItem;

public class FastPlace extends Module {
    public final NumberSetting delayTicks = addSetting(new NumberSetting(
            "Delay Ticks", "Right-click delay to retain", 0.0, 0.0, 4.0, 1.0, "t"
    ));
    public final BoolSetting onlyBlocks = addSetting(new BoolSetting(
            "Only Blocks", "Only reduce delay while holding a block item", true
    ));

    public FastPlace() {
        super("FastPlace", "Reduces the client right-click delay", Category.MISC);
    }

    public boolean shouldReduceDelay() {
        if (!isEnabled() || !inGame() || MC.screen != null) {
            return false;
        }
        return !onlyBlocks.get()
                || MC.player.getMainHandItem().getItem() instanceof BlockItem
                || MC.player.getOffhandItem().getItem() instanceof BlockItem;
    }
}
