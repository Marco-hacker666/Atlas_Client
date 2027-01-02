package atlas.module.modules;

import atlas.Atlas;

public class TargetColors extends ThemeStyle {
    public TargetColors() {
        super("TargetColors", false, 85, 100, 1.5F);
    }

    /** TargetOrbit stands in for TargetESP while it is on and has an opacity of its own. */
    private static boolean espDraws() {
        Object esp = Atlas.moduleManager.modules.get(TargetESP.class);
        return esp instanceof TargetESP && ((TargetESP) esp).isEnabled() && !TargetOrbit.active();
    }

    private static boolean aimMarkDraws() {
        Object aura = Atlas.moduleManager.modules.get(KillAura.class);
        return aura instanceof KillAura && ((KillAura) aura).rotations.getValue() == 4
                && ((KillAura) aura).visualizeAim.getValue();
    }

    @Override
    protected boolean fills() {
        return Atlas.moduleManager == null || espDraws();
    }

    @Override
    protected boolean lines() {
        return Atlas.moduleManager == null || espDraws() || aimMarkDraws();
    }
}
