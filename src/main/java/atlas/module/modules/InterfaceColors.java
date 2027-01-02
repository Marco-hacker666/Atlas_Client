package atlas.module.modules;

public class InterfaceColors extends ThemeStyle {
    public InterfaceColors() {
        super("InterfaceColors", false, 100, 100, 1.0F);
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
