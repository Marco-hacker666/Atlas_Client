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

    public static float attackRange(float fallback) {
        KillAura old = old();
        if (old != null && old.isEnabled()) {
            return old.attackReach();
        }
        // NoiseAura's reach moves with its range mode; the timer and backtrack checks must use the same one
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(atlas.module.modules.NoiseAura.class);
        return module instanceof atlas.module.modules.NoiseAura && module.isEnabled()
                ? ((atlas.module.modules.NoiseAura) module).attackReach() : fallback;
    }
}
