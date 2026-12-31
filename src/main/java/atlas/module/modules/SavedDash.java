package atlas.module.modules;

import atlas.Atlas;
import atlas.module.Module;
import atlas.module.extra.TimeBank;
import atlas.util.TeamUtil;
import atlas.util.TimerControl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EntityPlayer;

final class SavedDash {
    private static final int SETTLE = 10;

    private static final int HAWK_KEEPS = 4;

    private static final int STALE = 2400;
    static final long LONGEST = 40000L;
    private static final int TIRED = 100;
    private static final double NEAR = 10.0;
    private static final Minecraft mc = Minecraft.getMinecraft();

    private final CheckGaps gaps;
    private final Disabler module;
    private final TimeBank bank;
    private int still;
    private int full;
    private boolean spends;

    private int tired;

    private int owner;

    SavedDash(CheckGaps gaps, Disabler module) {
        this.gaps = gaps;
        this.module = module;
        this.bank = new TimeBank(module);
    }

    static int most(int side) {
        switch (side) {
            case CheckGaps.GRIM:
                return 18;
            case CheckGaps.INTAVE:
                return 40;
            case CheckGaps.HAWK:
                return 36;
            case CheckGaps.POLAR:
                return 15;
            default:
                return 0;
        }
    }

    private long longest(int side) {
        return side == CheckGaps.INTAVE ? LONGEST : this.module.shieldMost.getValue();
    }

    boolean spends() {
        return this.spends;
    }

    void tick(int side, long now) {
        int most = this.module.savedDash.getValue() ? most(side) : 0;
        boolean interrupted = this.gaps.interrupted();
        if (side != this.owner || interrupted) {
            if (this.owner == CheckGaps.INTAVE && this.bank.saved() > 0.0) {
                this.tired = TIRED;
            }
            this.owner = side;
            this.stop();
        }
        Object clock = TimerControl.owner();
        if (most == 0 || mc.thePlayer == null || !mc.thePlayer.isEntityAlive() || mc.thePlayer.isRiding() || on(Fly.class) || on(LongJump.class)
                || clock != null && clock != this.bank) {
            this.stop();
            return;
        }
        if (side == CheckGaps.INTAVE && (mc.thePlayer.isUsingItem() || mc.gameSettings.keyBindUseItem.isKeyDown()) && on(NoSlow.class)) {
            if (this.bank.saved() > 0.0) {
                this.tired = TIRED;
            }
            this.stop();
            return;
        }
        boolean answers = CheckGaps.shields(side);
        if (answers && this.bank.saved() > 0.0 && !this.gaps.holds()) {
            this.spends = false;
            this.bank.close();
            this.tired = side == CheckGaps.INTAVE ? TIRED : 0;
        }
        if (!walks()) {
            this.stands(side, most, answers, now);
            return;
        }
        this.still = 0;
        this.full = 0;
        this.tired = Math.max(0, this.tired - 1);
        if (this.bank.saved() <= 0.0) {
            return;
        }
        int keep = side == CheckGaps.HAWK ? HAWK_KEEPS : 0;
        this.spends = true;
        if (answers) {
            this.gaps.hold(now, longest(side));
        }
        this.bank.spend(keep);
        if (this.bank.saved() < 1.0 + keep) {
            this.stop();
        }
    }

    private void stands(int side, int most, boolean answers, long now) {
        if (this.spends) {
            this.spends = false;
            this.bank.normal();
        }
        if (++this.still < SETTLE || this.tired > 0 || !this.rests()) {
            return;
        }
        if (answers && !this.gaps.hold(now, longest(side))) {
            return;
        }
        if (++this.full > STALE && side == CheckGaps.HAWK) {
            this.full = 0;
            this.bank.close();
        }
        this.bank.most = most;
        this.bank.speed = this.module.dashSpeed.getValue();
        this.bank.save();
    }

    private boolean rests() {
        GameSettings keys = mc.gameSettings;
        if (!mc.thePlayer.onGround || Math.hypot(mc.thePlayer.motionX, mc.thePlayer.motionZ) > 0.005 || mc.thePlayer.hurtTime > 0
                || mc.thePlayer.isUsingItem() || keys.keyBindAttack.isKeyDown() || keys.keyBindUseItem.isKeyDown()
                || mc.currentScreen != null && !(mc.currentScreen instanceof GuiChat)) {
            return false;
        }
        for (EntityPlayer other : mc.theWorld.playerEntities) {
            if (other != mc.thePlayer && mc.thePlayer.getDistanceToEntity(other) < NEAR && !TeamUtil.isFriend(other)
                    && !TeamUtil.isSameTeam(other) && !TeamUtil.isBot(other)) {
                return false;
            }
        }
        return true;
    }

    private static boolean walks() {
        GameSettings keys = mc.gameSettings;
        return keys.keyBindForward.isKeyDown() || keys.keyBindBack.isKeyDown() || keys.keyBindLeft.isKeyDown() || keys.keyBindRight.isKeyDown()
                || keys.keyBindJump.isKeyDown() || keys.keyBindSneak.isKeyDown();
    }

    private static boolean on(Class<? extends Module> type) {
        Module module = Atlas.moduleManager.modules.get(type);
        return module != null && module.isEnabled();
    }

    void stop() {
        boolean kept = this.bank.saved() > 0.0;
        this.spends = false;
        this.still = 0;
        this.full = 0;
        this.bank.close();
        if (kept) {
            this.gaps.letGo();
        }
    }

    void forget() {
        this.stop();
        this.tired = 0;
    }

    int saved() {
        return (int) this.bank.saved();
    }
}
