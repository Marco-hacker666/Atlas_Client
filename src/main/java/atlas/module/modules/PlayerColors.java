package atlas.module.modules;

public class PlayerColors extends ThemeStyle {
    public PlayerColors() {
        super("PlayerColors", false, 25, 100, 1.5F);
    }

    @Override
    protected boolean fills() {
        return false;
    }
}
