package atlas.module.modules;

public class ProjectileColors extends ThemeStyle {
    public ProjectileColors() {
        super("ProjectileColors", false, 100, 100, 1.5F);
    }

    @Override
    protected boolean fills() {
        return false;
    }
}
