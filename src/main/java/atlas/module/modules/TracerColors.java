package atlas.module.modules;

public class TracerColors extends ThemeStyle {
    public TracerColors() {
        super("TracerColors", false, 100, 100, 1.5F);
    }

    @Override
    protected boolean fills() {
        return false;
    }
}
