package atlas.util.player;

import atlas.Atlas;
import atlas.util.ServerUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.scoreboard.ScorePlayerTeam;

import java.awt.*;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public class TeamUtil {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final java.util.regex.Pattern TRAILING_CODE = java.util.regex.Pattern.compile("§\\S$");
    private static final java.util.regex.Pattern RESET_CODE = java.util.regex.Pattern.compile("(?i)§r");

    public static boolean isEntityLoaded(Entity entity) {
        if (entity == null || TeamUtil.mc.theWorld == null) return false;
        return TeamUtil.mc.theWorld.loadedEntityList.contains(entity);
    }

    public static List<Entity> getLoadedEntitiesSorted() {
        if (TeamUtil.mc.theWorld == null || TeamUtil.mc.getRenderManager() == null) {
            return Collections.emptyList();
        }
        return atlas.util.EntitySort.farFirst(TeamUtil.mc.theWorld.loadedEntityList, TeamUtil.mc.getRenderManager());
    }

    public static float getHealthScore(EntityLivingBase entityLivingBase) {
        if (entityLivingBase == null) return 0.0f;
        int armor = Math.max(1, entityLivingBase.getTotalArmorValue());
        return entityLivingBase.getHealth() * (20.0f / (float) armor);
    }

    public static String stripName(Entity entity) {
        if (entity == null || entity.getDisplayName() == null) {
            return "";
        }
        String text = entity.getDisplayName().getFormattedText();
        text = TRAILING_CODE.matcher(text).replaceAll("");
        return RESET_CODE.matcher(text).replaceAll("§f").trim();
    }

    public static Color getTeamColor(EntityPlayer player, float alpha) {
        if (player == null || TeamUtil.mc.fontRendererObj == null) {
            return new Color(0xFFFFFF | (int)(alpha * 255) << 24, true);
        }
        int colorCode = 0xFFFFFF;
        ScorePlayerTeam playerTeam = (ScorePlayerTeam) player.getTeam();
        if (playerTeam != null) {
            String colorPrefix = FontRenderer.getFormatFromString(playerTeam.getColorPrefix());
            if (colorPrefix.length() >= 2) {
                colorCode = TeamUtil.mc.fontRendererObj.getColorCode(colorPrefix.charAt(1));
            }
        }
        return new Color(colorCode & 0xFFFFFF | (int)(alpha * 255) << 24, true);
    }

    public static boolean isBot(EntityPlayer player) {
        if (player == null || TeamUtil.mc.thePlayer == null || TeamUtil.mc.getNetHandler() == null) {
            return false;
        }
        if (player == TeamUtil.mc.thePlayer) {
            return false;
        }
        if (!ServerUtil.isHypixel()) return false;
        NetworkPlayerInfo playerInfo = mc.getNetHandler().getPlayerInfo(player.getName());
        if (playerInfo == null) {
            return true;
        }
        if (player.getName().startsWith("§k")) {
            return player.isInvisible();
        }
        if (playerInfo.getResponseTime() < 1) {
            return true;
        }
        ScorePlayerTeam playerTeam = playerInfo.getPlayerTeam();
        if (playerTeam == null) return false;
        if (!playerTeam.getTeamName().isEmpty()) return false;
        return playerTeam.getColorPrefix().equals("§c");
    }

    public static boolean isSameTeam(EntityPlayer player) {
        if (player == null || TeamUtil.mc.thePlayer == null || TeamUtil.mc.getNetHandler() == null) {
            return false;
        }
        if (player == TeamUtil.mc.thePlayer) {
            return true;
        }
        NetworkPlayerInfo selfInfo = mc.getNetHandler().getPlayerInfo(TeamUtil.mc.thePlayer.getUniqueID());
        if (selfInfo == null) {
            return false;
        }
        ScorePlayerTeam selfTeam = selfInfo.getPlayerTeam();
        if (selfTeam == null) {
            return false;
        }
        NetworkPlayerInfo targetInfo = mc.getNetHandler().getPlayerInfo(player.getUniqueID());
        if (targetInfo == null) {
            return false;
        }
        ScorePlayerTeam targetTeam = targetInfo.getPlayerTeam();
        if (targetTeam == null) {
            return false;
        }
        return selfTeam.getColorPrefix().equals(targetTeam.getColorPrefix());
    }

    public static boolean hasTeamColor(EntityLivingBase entity) {
        if (entity == null || TeamUtil.mc.thePlayer == null || TeamUtil.mc.theWorld == null || TeamUtil.mc.getNetHandler() == null) {
            return false;
        }
        if (entity == TeamUtil.mc.thePlayer) {
            return true;
        }
        NetworkPlayerInfo selfInfo = mc.getNetHandler().getPlayerInfo(TeamUtil.mc.thePlayer.getUniqueID());
        if (selfInfo == null) {
            return false;
        }
        ScorePlayerTeam selfTeam = selfInfo.getPlayerTeam();
        if (selfTeam == null) {
            return false;
        }
        if (selfTeam.getColorPrefix().length() < 2) {
            return false;
        }
        EntityLivingBase nearestArmorStand = TeamUtil.mc.theWorld.findNearestEntityWithinAABB(EntityArmorStand.class, entity.getEntityBoundingBox(), entity);
        if (nearestArmorStand != null) {
            return nearestArmorStand.getName().contains(selfTeam.getColorPrefix().substring(0, 2));
        }
        return false;
    }

    public static boolean isShop(EntityLivingBase entity) {
        if (entity == null || TeamUtil.mc.thePlayer == null || TeamUtil.mc.theWorld == null) {
            return false;
        }
        if (entity == TeamUtil.mc.thePlayer) {
            return false;
        }
        EntityLivingBase armorStand = TeamUtil.mc.theWorld.findNearestEntityWithinAABB(EntityArmorStand.class, entity.getEntityBoundingBox(), entity);
        if (armorStand == null) return false;
        String displayName = armorStand.getName();
        if (displayName.contains("RIGHT CLICK")) return true;
        if (displayName.contains("ITEM SHOP")) return true;
        if (displayName.contains("UPGRADES")) return true;
        if (displayName.contains("BANKER")) return true;
        return displayName.contains("STREAK POWERS");
    }

    public static boolean isFriend(EntityPlayer player) {
        return player != null && Atlas.friendManager != null && Atlas.friendManager.isFriend(player.getName());
    }

    public static boolean isTarget(EntityPlayer player) {
        return player != null && Atlas.targetManager != null && Atlas.targetManager.isFriend(player.getName());
    }
}
