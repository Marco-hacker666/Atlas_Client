package atlas.util;

import atlas.Atlas;
import atlas.module.Module;
import atlas.module.modules.HumanAura;
import atlas.module.modules.KillAura;
import net.minecraft.entity.EntityLivingBase;

public final class Auras {
    private Auras() {
    }

    private static KillAura old() {
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(KillAura.class);
        return module instanceof KillAura ? (KillAura) module : null;
    }

    private static HumanAura human() {
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(HumanAura.class);
        return module instanceof HumanAura && module.isEnabled() ? (HumanAura) module : null;
    }

    public static boolean anyEnabled() {
        KillAura old = old();
        return old != null && old.isEnabled() || human() != null;
    }

    public static EntityLivingBase target() {
        KillAura old = old();
        EntityLivingBase t = old != null && old.isEnabled() ? old.getTarget() : null;
        if (t == null) {
            t = noiseTarget();
        }
        return t != null ? t : humanTarget();
    }

    private static EntityLivingBase humanTarget() {
        HumanAura human = human();
        return human == null ? null : human.getTarget();
    }

    private static EntityLivingBase noiseTarget() {
        Module module = Atlas.moduleManager == null ? null : Atlas.moduleManager.modules.get(atlas.module.modules.NoiseAura.class);
        return module instanceof atlas.module.modules.NoiseAura ? ((atlas.module.modules.NoiseAura) module).getTarget() : null;
    }

    public static EntityLivingBase attackingTarget() {
        KillAura old = old();
        EntityLivingBase t = old != null && old.isEnabled() && old.isAttackAllowed() ? old.getTarget() : null;

        return t != null ? t : humanTarget();
    }

    public static boolean blocksByItself() {
        KillAura old = old();
        return old != null && old.isEnabled() && old.blocksByItself();
    }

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
        HumanAura human = human();
        if (human != null && (noise == null || !noise.isEnabled())) {
            return human.attackReach();
        }
        return noise != null && noise.isEnabled() ? noise.attackReach() : fallback;
    }
}
