package atlas.module.modules;

public class BlockColors extends ThemeStyle {
    public BlockColors() {
        super("BlockColors", false, 39, 100, 2.0F);
    }

    @Override
    protected boolean spreads() {
        return false;
    }
}
