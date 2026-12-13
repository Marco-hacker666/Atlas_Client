package atlas.module.modules;

import atlas.Atlas;
import atlas.enums.ChatColors;
import atlas.event.EventTarget;
import atlas.event.types.Priority;
import atlas.events.Render2DEvent;
import atlas.events.Render3DEvent;
import atlas.events.ResizeEvent;
import atlas.mixin.IAccessorEntityRenderer;
import atlas.mixin.IAccessorRenderManager;
import atlas.module.Module;
import atlas.util.ColorUtil;
import atlas.util.RenderUtil;
import atlas.util.TeamUtil;
import atlas.util.shader.GlowShader;
import atlas.util.shader.OutlineShader;
import atlas.property.properties.BooleanProperty;
import atlas.property.properties.ModeProperty;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayer;

import javax.vecmath.Vector4d;
import java.awt.*;
import java.util.List;
import java.util.stream.Collectors;

public class ESP extends Module {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private final OutlineShader outlineRenderer = new OutlineShader();
    private final GlowShader glowShader = new GlowShader();
    private Framebuffer framebuffer = null;
    private boolean outline = true;
    private boolean glow = true;
    public final ModeProperty mode = new ModeProperty("mode", 2, new String[]{"NONE", "2D", "3D", "OUTLINE", "FAKECORNER", "FAKE2D"});
    public final ModeProperty color = new ModeProperty("color", 0, new String[]{"DEFAULT", "TEAMS", "HUD"});
    public final ModeProperty healthBar = new ModeProperty("health-bar", 0, new String[]{"NONE", "2D", "RAVEN"});
    public final BooleanProperty players = new BooleanProperty("players", true);
    public final BooleanProperty friends = new BooleanProperty("friends", true);
    public final BooleanProperty enemies = new BooleanProperty("enemies", true);
    public final BooleanProperty self = new BooleanProperty("self", false);
    public final BooleanProperty bots = new BooleanProperty("bots", false);

    private boolean shouldRenderPlayer(EntityPlayer entityPlayer) {
        if (entityPlayer.deathTime > 0) {
            return false;
        } else if (mc.getRenderViewEntity().getDistanceToEntity(entityPlayer) > 512.0F) {
            return false;
        } else if (!entityPlayer.ignoreFrustumCheck && !RenderUtil.isInViewFrustum(entityPlayer.getEntityBoundingBox(), 0.1F)) {
            return false;
        } else if (entityPlayer != mc.thePlayer && entityPlayer != mc.getRenderViewEntity()) {
            if (TeamUtil.isBot(entityPlayer)) {
                return this.bots.getValue();
            } else if (TeamUtil.isFriend(entityPlayer)) {
                return this.friends.getValue();
            } else {
                return TeamUtil.isTarget(entityPlayer) ? this.enemies.getValue() : this.players.getValue();
            }
        } else {
            return this.self.getValue() && mc.gameSettings.thirdPersonView != 0;
        }
    }

    private Color getEntityColor(EntityPlayer entityPlayer) {
        Color own = this.ownEntityColor(entityPlayer);
        if (TeamUtil.isFriend(entityPlayer) || TeamUtil.isTarget(entityPlayer)) {
            return own;
        }
        ThemeStyle style = ThemeStyle.active(PlayerColors.class);
        return style == null ? own : style.line(own, entityPlayer, -1);
    }

    private static float lineWidth(float own) {
        ThemeStyle style = ThemeStyle.active(PlayerColors.class);
        return style == null ? own : style.width();
    }

    private Color ownEntityColor(EntityPlayer entityPlayer) {
        if (TeamUtil.isFriend(entityPlayer)) {
            return Atlas.friendManager.getColor();
        } else if (TeamUtil.isTarget(entityPlayer)) {
            return Atlas.targetManager.getColor();
        } else {
            switch (this.color.getValue()) {
                case 0:
                    return TeamUtil.getTeamColor(entityPlayer, 1.0F);
                case 1:
                    int teamColor = TeamUtil.isSameTeam(entityPlayer) ? ChatColors.BLUE.toAwtColor() : ChatColors.RED.toAwtColor();
                    return new Color(teamColor);
                case 2:
                    int hudColor = ((HUD) Atlas.moduleManager.modules.get(HUD.class)).getColor(System.currentTimeMillis()).getRGB();
                    return new Color(hudColor);
                default:
                    return new Color(-1);
            }
        }
    }

    public ESP() {
        super("ESP", false);
    }

    public boolean isOutlineEnabled() {
        return this.outline;
    }

    public boolean isGlowEnabled() {
        return this.glow;
    }

    @EventTarget(whenDisabled = true)
    public void onResize(ResizeEvent event) {
        if (this.framebuffer != null) {
            this.framebuffer.deleteFramebuffer();
        }

        this.framebuffer = atlas.util.render.MobileSafe.active()
                ? null : new Framebuffer(mc.displayWidth, mc.displayHeight, false);
    }

    private int drawMode() {
        int value = this.mode.getValue();
        return value == 3 && atlas.util.render.MobileSafe.active() ? 2 : value;
    }

    @EventTarget(Priority.HIGH)
    public void onRender(Render2DEvent event) {
        if (this.isEnabled() && (this.drawMode() == 1 || this.drawMode() == 3 || this.healthBar.getValue() == 1)) {
            List<EntityPlayer> renderedEntities = TeamUtil.getLoadedEntitiesSorted().stream().filter(entity -> entity instanceof EntityPlayer && this.shouldRenderPlayer((EntityPlayer) entity)).map(EntityPlayer.class::cast).collect(Collectors.toList());
            if (!renderedEntities.isEmpty()) {
                if (this.drawMode() == 3) {
                    GlStateManager.pushMatrix();
                    GlStateManager.pushAttrib();
                    if (this.framebuffer == null) {
                        this.framebuffer = new Framebuffer(mc.displayWidth, mc.displayHeight, false);
                    }
                    boolean shadow = mc.gameSettings.entityShadows;
                    try {
                        this.framebuffer.bindFramebuffer(false);
                        ((IAccessorEntityRenderer) mc.entityRenderer).callSetupCameraTransform(event.getPartialTicks(), 0);
                        mc.gameSettings.entityShadows = false;
                        this.outline = false;
                        this.glow = false;
                        this.glowShader.use();
                        for (EntityPlayer player : renderedEntities) {
                            Color entityColor = this.getEntityColor(player);
                            this.glowShader.W(entityColor);
                            boolean invisible = player.isInvisible();
                            player.setInvisible(false);
                            try {
                                mc.getRenderManager().renderEntityStatic(player, event.getPartialTicks(), true);
                            } finally {
                                player.setInvisible(invisible);
                            }
                        }
                        this.glowShader.stop();
                        this.glow = true;
                        this.outline = true;
                        mc.gameSettings.entityShadows = shadow;
                        mc.entityRenderer.disableLightmap();
                        mc.entityRenderer.setupOverlayRendering();
                        mc.getFramebuffer().bindFramebuffer(false);
                        this.outlineRenderer.use();
                        RenderUtil.drawFramebuffer(this.framebuffer);
                        this.outlineRenderer.stop();
                        this.framebuffer.framebufferClear();
                    } finally {
                        this.glowShader.stop();
                        this.glow = true;
                        this.outline = true;
                        mc.gameSettings.entityShadows = shadow;
                        mc.getFramebuffer().bindFramebuffer(false);
                        GlStateManager.popAttrib();
                        atlas.util.render.GlSync.afterPopAttrib();
                        GlStateManager.popMatrix();
                    }
                }
                if (this.drawMode() == 1 || this.healthBar.getValue() == 1) {
                    RenderUtil.enableRenderState();
                    double scaleFactor = new ScaledResolution(mc).getScaleFactor();
                    double scale = scaleFactor / Math.pow(scaleFactor, 2.0);
                    GlStateManager.pushMatrix();
                    GlStateManager.scale(scale, scale, scale);
                    // The camera is the same for every player in this frame, so it is set up once and every box is
                    // projected with it; then the 2D overlay is set up once and the boxes are drawn. Before, both
                    // were set up again for each player, and the drawing always happened in the 2D overlay anyway.
                    ((IAccessorEntityRenderer) mc.entityRenderer).callSetupCameraTransform(event.getPartialTicks(), 0);
                    Vector4d[] screenPositions = new Vector4d[renderedEntities.size()];
                    for (int i = 0; i < screenPositions.length; i++) {
                        screenPositions[i] = RenderUtil.projectToScreen(renderedEntities.get(i), scaleFactor);
                    }
                    mc.entityRenderer.setupOverlayRendering();
                    for (int i = 0; i < screenPositions.length; i++) {
                        EntityPlayer player = renderedEntities.get(i);
                        Vector4d screenPosition = screenPositions[i];
                        if (screenPosition != null) {
                            float x = (float) screenPosition.x;
                            float y = (float) screenPosition.y;
                            float z = (float) screenPosition.z;
                            float w = (float) screenPosition.w;
                            if (this.drawMode() == 1) {
                                int color = this.getEntityColor(player).getRGB();
                                RenderUtil.drawOutlineRect(x, y, z, w, lineWidth(1.5F) * 2.0F, 0, (color & 16579836) >> 2 | color & 0xFF000000);
                                RenderUtil.drawOutlineRect(x, y, z, w, lineWidth(1.5F), 0, color);
                            }
                            if (this.healthBar.getValue() == 1) {
                                float heal = player.getHealth() + player.getAbsorptionAmount();
                                float percent = Math.min(Math.max(heal / player.getMaxHealth(), 0.0F), 1.0F);
                                float box = (z - x) * 0.08F;
                                Color healthColor = ColorUtil.getHealthBlend(percent);
                                RenderUtil.drawLine(x - box, y, x - box, w, 3.0F, ColorUtil.darker(healthColor, 0.2F).getRGB());
                                RenderUtil.drawLine(x - box, w, x - box, w + (y - w) * percent, 1.5F, healthColor.getRGB());
                            }
                        }
                    }
                    GlStateManager.popMatrix();
                    RenderUtil.disableRenderState();
                }
            }
        }
    }

    @EventTarget
    public void onRender(Render3DEvent event) {
        if (this.isEnabled() && (this.drawMode() == 2 || this.drawMode() == 4 || this.drawMode() == 5 || this.healthBar.getValue() == 2)) {
            RenderUtil.enableRenderState();
            for (EntityPlayer player : TeamUtil.getLoadedEntitiesSorted().stream().filter(entity -> entity instanceof EntityPlayer && this.shouldRenderPlayer((EntityPlayer) entity)).map(EntityPlayer.class::cast).collect(Collectors.toList())) {
                if (player.ignoreFrustumCheck || RenderUtil.isInViewFrustum(player.getEntityBoundingBox(), 0.1F)) {
                    if (this.drawMode() == 2) {
                        Color color = this.getEntityColor(player);
                        RenderUtil.drawEntityBoundingBox(player, color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha(), lineWidth(1.5F), 0.1F);
                        GlStateManager.resetColor();
                    }
                    if (this.drawMode() == 4) {
                        Color color = this.getEntityColor(player);

                        RenderUtil.drawCornerESP(player, color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F);
                    }
                    if (this.drawMode() == 5) {
                        Color color = this.getEntityColor(player);
                        RenderUtil.drawFake2DESP(player, color.getRed() / 255.0F, color.getGreen() / 255.0F, color.getBlue() / 255.0F);
                    }
                    if (this.healthBar.getValue() == 2) {
                        double x = RenderUtil.lerpDouble(player.posX, player.lastTickPosX, event.getPartialTicks())
                                - ((IAccessorRenderManager) mc.getRenderManager()).getRenderPosX();
                        double y = RenderUtil.lerpDouble(player.posY, player.lastTickPosY, event.getPartialTicks())
                                - ((IAccessorRenderManager) mc.getRenderManager()).getRenderPosY()
                                - 0.1F;
                        double z = RenderUtil.lerpDouble(player.posZ, player.lastTickPosZ, event.getPartialTicks())
                                - ((IAccessorRenderManager) mc.getRenderManager()).getRenderPosZ();
                        GlStateManager.pushMatrix();
                        GlStateManager.translate(x, y, z);
                        GlStateManager.rotate(mc.getRenderManager().playerViewY * -1.0F, 0.0F, 1.0F, 0.0F);
                        float heal = player.getHealth() + player.getAbsorptionAmount();
                        float percent = Math.min(Math.max(heal / player.getMaxHealth(), 0.0F), 1.0F);
                        Color healthColor = ColorUtil.getHealthBlend(percent);
                        float height = player.height + 0.2F;
                        RenderUtil.drawRect3D(0.57250005F, -0.027500002F, 0.7275F, height + 0.027500002F, Color.black.getRGB());
                        RenderUtil.drawRect3D(0.6F, 0.0F, 0.70000005F, height, Color.darkGray.getRGB());
                        RenderUtil.drawRect3D(0.6F, 0.0F, 0.70000005F, height * percent, healthColor.getRGB());
                        GlStateManager.popMatrix();
                    }
                }
            }
            RenderUtil.disableRenderState();
        }
    }

    public final atlas.module.ModuleBundle mobsMerged = atlas.module.ModuleBundle.withSwitch(this, new atlas.module.modules.MobESP(), "mobs", "Mobs", false);
}
