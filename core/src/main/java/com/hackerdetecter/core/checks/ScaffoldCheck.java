package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.Box;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.MathUtil;
import com.hackerdetecter.core.PlayerSnapshot;
import com.hackerdetecter.core.TrackedPlayer;

import java.util.Locale;

/** Placing blocks under your feet requires the crosshair to be on (a neighbour face of) that block. */
public final class ScaffoldCheck extends Check {
    public ScaffoldCheck(Engine engine) {
        super(engine, "Scaffold", 4.0, 0.15);
        setting("maxAngle", 30, "Degrees between crosshair and the placed block (or its neighbours) to count as not looking.");
    }

    @Override
    public void onBlockPlacedUnder(TrackedPlayer p, int x, int y, int z) {
        // the clicked face belongs to a neighbouring block, so accept the crosshair anywhere on a 3x2x3 region
        Box region = new Box(x - 1, y - 1, z - 1, x + 2, y + 1, z + 2);
        Box block = new Box(x, y, z, x + 1, y + 1, z + 1);
        double bestRegion = Double.MAX_VALUE, bestBlock = Double.MAX_VALUE;
        for (int k = 0; k <= 3; k++) {
            PlayerSnapshot s = p.snap(k);
            if (s == null) break;
            bestRegion = Math.min(bestRegion, MathUtil.angleOffBox(s, region));
            bestBlock = Math.min(bestBlock, MathUtil.angleOffBox(s, block));
        }
        if (bestRegion == Double.MAX_VALUE) return;
        if (bestRegion > cfg().getDouble("scaffold.maxAngle")) {
            flag(p, 1, String.format(Locale.ROOT, "placed a block %.0f\u00b0 away from crosshair", bestBlock));
        }
    }
}
