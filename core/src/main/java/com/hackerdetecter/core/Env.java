package com.hackerdetecter.core;

/** Blocks around a player for one tick, computed by the engine from the {@link WorldView}. */
public final class Env {
    /** A block the player could be standing on (within ~1 block below the feet or at foot level beside them). */
    public boolean support;
    public boolean liquid;
    public boolean climbable;
    public boolean web;
    public boolean ice;
    public boolean bouncy;
    public boolean sticky;
    /** Solid block directly above the head (ice-tunnel speed, cancelled jumps). */
    public boolean ceiling;

    public boolean special() {
        return liquid || climbable || web || ice || bouncy || sticky;
    }

    public static Env compute(WorldView world, PlayerSnapshot s) {
        Env env = new Env();
        if (world == null) {
            env.support = true; // unknown world: assume grounded so movement checks stay quiet
            return env;
        }
        Box b = s.box();
        int x0 = floor(b.minX - 0.3), x1 = floor(b.maxX + 0.3);
        int z0 = floor(b.minZ - 0.3), z1 = floor(b.maxZ + 0.3);
        int y0 = floor(b.minY - 1.0), y1 = floor(b.maxY + 0.5);
        int feet = floor(b.minY + 0.01);
        int head = floor(b.maxY);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = y0; y <= y1; y++) {
                    BlockKind k = world.blockAt(x, y, z);
                    if (k == null || k == BlockKind.AIR) continue;
                    boolean below = y < feet;
                    boolean body = y >= feet && y <= head;
                    if (k.isSupport() && y <= feet) env.support = true;
                    if (k.isSupport() && y > head) env.ceiling = true;
                    switch (k) {
                        case LIQUID: if (body || y == feet - 1) env.liquid = true; break;
                        case CLIMBABLE: if (body || y == feet - 1) env.climbable = true; break;
                        case WEB: if (body) env.web = true; break;
                        case ICE: if (below || y == feet) env.ice = true; break;
                        case BOUNCY: if (below || y == feet) env.bouncy = true; break;
                        case STICKY: env.sticky = true; break;
                        default: break;
                    }
                }
            }
        }
        return env;
    }

    private static int floor(double d) {
        int i = (int) d;
        return d < i ? i - 1 : i;
    }
}
