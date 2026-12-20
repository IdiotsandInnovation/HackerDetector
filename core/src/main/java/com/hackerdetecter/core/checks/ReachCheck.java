package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.AttackEvent;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.PlayerSnapshot;

import java.util.List;
import java.util.Locale;

/**
 * Melee hits from too far away. Distance is measured from the attacker's eyes to the closest point of the
 * victim's hitbox (the same way vanilla measures its 3.0 block limit), taking the most favourable position
 * over the last few ticks to absorb interpolation and latency.
 * <p>
 * Only hits where the victim's hitbox was within {@code reach.maxAngle} degrees of the attacker's crosshair
 * count as attacks, so stray damage (fall, arrows, a teammate's hit) is never blamed on someone looking elsewhere.
 */
public final class ReachCheck extends Check {
    public ReachCheck(Engine engine) {
        super(engine, "Reach", 3.0, 0.1);
        setting("max", 2.9, "Melee reach limit in blocks (eyes to hitbox). Vanilla allows 3.0, so hits between this and 3.0 can be legit.");
        setting("maxAngle", 5, "A hit only counts as an attack if the victim's hitbox was within this many degrees of the attacker's crosshair.");
        setting("creativeMax", 6.2, "Creative melee reach limit in blocks.");
        setting("inferredMargin", 0.0, "Extra blocks allowed when the attacker had to be inferred (pre-1.19.4 servers, Hypixel).");
    }

    @Override
    public void onAttack(AttackEvent primary, List<AttackEvent> all) {
        PlayerSnapshot a = primary.attacker.current();
        // unknown mode (not in the tab list, common on minigame servers) is judged as survival
        if (a.gameMode == PlayerSnapshot.SPECTATOR) return;
        if (a.heldItem.contains("spear")) return; // spears (1.21.11+) have extended reach
        double angle = primary.angleOff();
        if (angle > cfg().getDouble("reach.maxAngle")) return;
        double max = a.gameMode == PlayerSnapshot.CREATIVE ? cfg().getDouble("reach.creativeMax") : cfg().getDouble("reach.max");
        if (!primary.exact) max += cfg().getDouble("reach.inferredMargin");
        double r = primary.reach();
        if (r > max) {
            flag(primary.attacker, 1 + (r - max) * 2, String.format(Locale.ROOT, "%.2f blocks, %.1f\u00b0 off crosshair", r, angle));
        }
    }
}
