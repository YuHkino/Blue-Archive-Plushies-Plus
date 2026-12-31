package dev.bapp.probe;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.*;

public final class FabricTests implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void sample(GameTestHelper h) throws Exception {
        DollProbe.verify(h);
    }
}
