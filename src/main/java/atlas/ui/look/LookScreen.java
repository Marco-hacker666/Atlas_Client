package atlas.ui.look;

import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

import java.io.IOException;

public final class LookScreen extends GuiScreen {
    public final String id;
    private boolean shown;

    private int held;
    private long opened;

    public LookScreen(String id) {
        this.id = id;
    }

    public static boolean isMenu(GuiScreen screen) {
        return screen instanceof LookScreen && (((LookScreen) screen).id.equals(App.MODULES) || ((LookScreen) screen).id.equals(App.CONFIGS));
    }

    public static boolean isOutside(GuiScreen screen) {
        return screen instanceof LookScreen && (((LookScreen) screen).id.equals(App.MENU) || ((LookScreen) screen).id.equals(App.SERVERS));
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        if (!this.shown) {
            this.shown = true;
            this.held = Keyboard.getEventKeyState() && Keyboard.isKeyDown(Keyboard.getEventKey()) ? Keyboard.getEventKey() : 0;
            this.opened = Keyboard.getEventNanoseconds();
            Looks.guard(() -> Looks.app().entered(this.id));
        }
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        this.shown = false;
        Looks.guard(() -> Looks.app().left(this.id));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if ((this.id.equals(App.PAUSE) || this.id.equals(App.STATS) || this.id.equals(App.AWARDS)) && (this.mc.thePlayer == null || this.mc.theWorld == null)) {
            this.mc.displayGuiScreen(new LookScreen(App.MENU));
            return;
        }
        Looks.guard(() -> Looks.app().frame(app -> Looks.drawer(this.id).draw(app, this.id)));
    }

    @Override
    public void handleMouseInput() throws IOException {
        Looks.guard(() -> Looks.app().mouse());
    }

    @Override
    public void handleKeyboardInput() throws IOException {
        final int key = Keyboard.getEventKey();
        if (Keyboard.getEventNanoseconds() == this.opened || this.held != 0 && key == this.held && Keyboard.getEventKeyState() && Keyboard.isRepeatEvent()
                || Keyboard.isRepeatEvent() && (key == Keyboard.KEY_ESCAPE || key == App.menuKey())) {
            this.mc.dispatchKeypresses();
            return;
        }
        if (key == this.held) {
            this.held = 0;
        }
        if (!Keyboard.getEventKeyState() && key != 0) {
            Looks.guard(() -> Looks.app().keyUp(key));
        }
        if (Keyboard.getEventKeyState() || Keyboard.getEventKey() == 0 && Keyboard.getEventCharacter() >= ' ') {
            final char typed = Keyboard.getEventCharacter();
            final int code = Keyboard.getEventKey();
            Looks.guard(() -> Looks.app().key(typed, code));
        }
        this.mc.dispatchKeypresses();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return this.id.equals(App.PAUSE) || this.id.equals(App.SETTINGS);
    }
}
