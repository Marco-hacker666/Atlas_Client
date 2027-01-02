package atlas.module.modules;

public class EffectColors extends ThemeStyle {
    public EffectColors() {
        super("EffectColors", false, 100, 100, 1.0F);
    }

    @Override
    protected boolean fills() {
        return false;
    }

    @Override
    protected boolean lines() {
        return false;
    }
}
