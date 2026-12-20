package com.hackerdetecter.core.checks;

import com.hackerdetecter.core.AttackEvent;
import com.hackerdetecter.core.Check;
import com.hackerdetecter.core.Engine;
import com.hackerdetecter.core.PlayerSnapshot;

import java.util.List;
import java.util.Locale;

/**
 * Melee hits from further away than vanilla allows. Distance is measured from the attacker's eyes
 * to the closest point of the victim's hitbox, taking the most favourable position over the last
 * few ticks to absorb interpolation and latency.
 */
public final class ReachCheck extends Check {
    public ReachCheck(Engine engine) {
        super(engine, "Reach", 3.0, 0.1);
        setting("max", 3.3, "Survival/adventure melee reach limit in blocks (vanilla 3.0 + latency margin).");
        setting("creativeMax", 6.2, "Creative melee reach limit in blocks.");
        setting("inferredMargin", 0.25, "Extra blocks allowed when the attacker had to be inferred (pre-1.19.4 servers).");
    }

    @Override
    public void onAttack(AttackEvent primary, List<AttackEvent> all) {
        PlayerSnapshot a = primary.attacker.current();
        // unknown mode (not in the tab list, common on minigame servers) is judged as survival
        if (a.gameMode == PlayerSnapshot.SPECTATOR) return;
        if (a.heldItem.contains("spear")) return; // spears (1.21.11+) have extended reach
        double max = a.gameMode == PlayerSnapshot.CREATIVE ? cfg().getDouble("reach.creativeMax") : cfg().getDouble("reach.max");
        if (!primary.exact) max += cfg().getDouble("reach.inferredMargin");
        double r = primary.reach();
        if (r > max) {
            flag(primary.attacker, 1 + (r - max) * 2, String.format(Locale.ROOT, "%.2f blocks", r));
        }
    }
}
