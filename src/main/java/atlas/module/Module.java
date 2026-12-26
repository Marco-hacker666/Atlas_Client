package atlas.module;

import atlas.Atlas;
import atlas.module.modules.HUD;
import atlas.util.KeyBindUtil;

public abstract class Module {
    protected final String name;
    protected final String description;
    protected final boolean defaultEnabled;
    protected final int defaultKey;
    protected final boolean defaultHidden;

    protected volatile boolean enabled;
    protected int key;
    protected boolean hidden;

    public Module(String name, boolean enabled) {
        this(name, enabled, false, "");
    }

    public Module(String name, boolean enabled, boolean hidden) {
        this(name, enabled, hidden, "");
    }

    public Module(String name, boolean enabled, boolean hidden, String description) {
        this.name = name;
        this.description = description;
        this.enabled = this.defaultEnabled = enabled;
        this.key = this.defaultKey = 0;
        this.hidden = this.defaultHidden = hidden;
    }

    public String getName() {
        return this.name;
    }

    private String shownDescription;
    private String shownDescriptionEn;

    public String getDescription() {
        String shown = ModuleDocs.isEnglish() ? this.shownDescriptionEn : this.shownDescription;
        return shown != null ? shown : this.description;
    }

    public void setShownDescription(String description) {
        this.shownDescription = description;
    }

    public void setShownDescriptionEn(String description) {
        this.shownDescriptionEn = description;
    }

    public String formatModule() {
        return String.format(
                "%s%s &r(%s&r)",
                this.key == 0 ? "" : String.format("&l[%s] &r", KeyBindUtil.getKeyName(this.key)),
                this.name,
                this.enabled ? "&a&lON" : "&c&lOFF"
        );
    }

    public String[] getSuffix() {
        return new String[0];
    }

    public boolean isEnabled() {
        return this.enabled;
    }

    private java.util.function.BooleanSupplier pausedWhen;

    public void pauseWhen(java.util.function.BooleanSupplier condition) {
        this.pausedWhen = condition;
    }

    public boolean isRunning() {
        return this.enabled && (this.pausedWhen == null || !this.pausedWhen.getAsBoolean());
    }

    public void setEnabled(boolean enabled) {
        if (Thread.currentThread().getName().startsWith("Netty")) {
            net.minecraft.client.Minecraft.getMinecraft().addScheduledTask(() -> this.setEnabled(enabled));
            return;
        }
        if (this.enabled != enabled) {
            this.enabled = enabled;
            if (enabled) {
                this.onEnabled();
            } else {
                this.onDisabled();
            }
        }
    }

    public boolean toggle() {
        boolean enabled = !this.enabled;
        this.setEnabled(enabled);
        if (this.enabled == enabled) {
            if (((HUD) Atlas.moduleManager.modules.get(HUD.class)).toggleSound.getValue()) {
                Atlas.moduleManager.playSound(this.enabled);
            }

            try {
                if (Atlas.notificationManager != null) {
                    String action = this.enabled ? "was toggled successfully" : "was untoggled successfully";

                    int color = this.enabled ? 0x00FF00 : 0xFF0000;
                    Atlas.notificationManager.add(this.getName() + " " + action, color);
                }
            } catch (Exception ignored) {
            }

            if (this.enabled) {
                atlas.management.Conflicts.warnOnEnable(this);
            }

            return true;
        } else {
            return false;
        }
    }

    public int getKey() {
        return this.key;
    }

    public void setKey(int integer) {
        this.key = integer;
    }

    private volatile boolean lent;

    public void setLent(boolean lent) {
        this.lent = lent;
    }

    public boolean isLent() {
        return this.lent;
    }

    public boolean isHidden() {
        return this.hidden;
    }

    public void setHidden(boolean boolean1) {
        this.hidden = boolean1;
    }

    public void onEnabled() {
    }

    public void onDisabled() {
    }

    public void verifyValue(String string) {
    }

    public boolean shouldKeepSprint() {
        return false;
    }
}
