package atlas.command.commands;

import atlas.Atlas;
import atlas.command.Command;
import atlas.util.ChatUtil;
import net.minecraft.client.Minecraft;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

public class VclipCommand extends Command {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final DecimalFormat df = new DecimalFormat("#.##", new DecimalFormatSymbols(Locale.US));

    private static final int FARTHEST = 512;

    public VclipCommand() {
        super(new ArrayList<>(Collections.singletonList("vclip")));
    }

    @Override
    public void runCommand(ArrayList<String> args) {
        if (args.size() >= 2) {
            double distance;
            try {
                distance = Double.parseDouble(args.get(1));
            } catch (NumberFormatException e) {
                distance = Double.NaN;
            }
            if (Double.isNaN(distance) || Double.isInfinite(distance)) {
                ChatUtil.sendFormatted(String.format("%sInvalid distance (&o%s&r)&r", Atlas.clientName, args.get(1)));
                return;
            }
            if (Math.abs(distance) > FARTHEST) {
                ChatUtil.sendFormatted(String.format("%sToo far: up to %d blocks", Atlas.clientName, FARTHEST));
                return;
            }
            if (mc.thePlayer == null) {
                return;
            }
            mc.thePlayer.setPositionAndUpdate(mc.thePlayer.posX, mc.thePlayer.posY + distance, mc.thePlayer.posZ);
            ChatUtil.sendFormatted(String.format("%sClipped (%s blocks)", Atlas.clientName, df.format(distance)));
            return;
        }
        ChatUtil.sendFormatted(
                String.format("%sUsage: .%s <&odistance&r>&r", Atlas.clientName, args.get(0).toLowerCase(Locale.ROOT))
        );
    }
}
