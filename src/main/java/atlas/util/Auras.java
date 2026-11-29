package atlas.util;

import atlas.Atlas;
import atlas.module.Module;
import atlas.module.modules.KillAura;
import net.minecraft.entity.EntityLivingBase;

public final class Auras {
    private Auras() {
    }

    private static KillAura old() {
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(KillAura.class);
        return module instanceof KillAura ? (KillAura) module : null;
    }

    public static boolean anyEnabled() {
        KillAura old = old();
        return old != null && old.isEnabled();
    }

    public static EntityLivingBase target() {
        KillAura old = old();
        EntityLivingBase t = old != null && old.isEnabled() ? old.getTarget() : null;
        return t != null ? t : noiseTarget();
    }

    private static EntityLivingBase noiseTarget() {
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(atlas.module.modules.NoiseAura.class);
        return module instanceof atlas.module.modules.NoiseAura ? ((atlas.module.modules.NoiseAura) module).getTarget() : null;
    }

    public static EntityLivingBase attackingTarget() {
        KillAura old = old();
        return old != null && old.isEnabled() && old.isAttackAllowed() ? old.getTarget() : null;
    }

    public static boolean blocksByItself() {
        KillAura old = old();
        return old != null && old.isEnabled() && old.blocksByItself();
    }

    /**
     * The reach of the aura whose target {@link #target()} gives, so a check on that target uses its own reach
     * (NoiseAura's moves with its range mode). With no target: KillAura's if it is on, else NoiseAura's.
     */
    public static float attackRange(float fallback) {
        KillAura old = old();
        boolean oldOn = old != null && old.isEnabled();
        if (oldOn && old.getTarget() != null) {
            return old.attackReach();
        }
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(atlas.module.modules.NoiseAura.class);
        atlas.module.modules.NoiseAura noise = module instanceof atlas.module.modules.NoiseAura
                ? (atlas.module.modules.NoiseAura) module : null;
        if (noise != null && noise.getTarget() != null) {
            return noise.attackReach();
        }
        if (oldOn) {
            return old.attackReach();
        }
        return noise != null && noise.isEnabled() ? noise.attackReach() : fallback;
    }
}
