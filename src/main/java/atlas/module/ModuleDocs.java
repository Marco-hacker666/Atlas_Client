package atlas.module;

import atlas.property.Property;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ModuleDocs {
    private static final Map<String, String> DESCRIPTIONS = new HashMap<String, String>();
    private static final Map<String, String[][]> GROUPS = new HashMap<String, String[][]>();
    private static final Map<String, String> HELP = new HashMap<String, String>();
    private static final Map<String, String> MODULE_HELP = new HashMap<String, String>();

    private static final String[][] AUTO = {
            {"HUD 顯示", "hud", "tracker-hud"},
            {"提醒", "alerts"},
            {"巨集", "macro"},
            {"Raven 樣式", "raven"},
            {"背景", "bg-"},
    };

    private ModuleDocs() {
    }

    private static volatile boolean english;

    public static boolean isEnglish() {
        return true;
    }

    public static void setEnglish(boolean value) {
        english = value;
    }

    public static String heading(String group) {
        if (group == null || !isEnglish()) {
            return group;
        }
        String en = ModuleDocsEn.HEADINGS.get(group);
        if (en != null) {
            return en;
        }

        for (int i = 0; i < group.length(); i++) {
            if (group.charAt(i) >= 0x2E80) {
                return "Settings";
            }
        }
        return group;
    }

    static String bundleHeading(String title, Module child, String group) {
        if (group == null || "一般".equals(group) || !GROUPS.containsKey(child.getClass().getSimpleName())) {
            return title;
        }
        return title + " · " + heading(group);
    }

    public static List<Property<?>> apply(Module module, List<Property<?>> properties) {
        String key = module.getClass().getSimpleName();
        String description = DESCRIPTIONS.get(key);
        if (description != null) {
            module.setShownDescription(description);
        }
        String descriptionEn = ModuleDocsEn.DESCRIPTIONS.get(key);
        if (descriptionEn != null) {
            module.setShownDescriptionEn(descriptionEn);
        }
        for (Property<?> property : properties) {
            String name = norm(property.getName());
            String help = MODULE_HELP.get(key + ":" + name);
            if (help == null) {
                help = HELP.get(name);
            }
            if (help != null) {
                property.setHelp(help);
            }
            String helpEn = ModuleDocsEn.MODULE_HELP.get(key + ":" + name);
            if (helpEn == null) {
                helpEn = ModuleDocsEn.HELP.get(name);
            }
            if (helpEn != null) {
                property.setHelpEn(helpEn);
            }
        }

        List<Property<?>> own = new ArrayList<Property<?>>();
        List<Property<?>> merged = new ArrayList<Property<?>>();
        for (Property<?> property : properties) {
            (property.isGroupFixed() ? merged : own).add(property);
        }
        Basics.limit(key, own);
        String[][] spec = GROUPS.get(key);
        List<Property<?>> out = new ArrayList<Property<?>>(spec != null ? grouped(own, spec) : autoGrouped(own));
        out.addAll(merged);
        return out;
    }

    private static List<Property<?>> grouped(List<Property<?>> properties, String[][] spec) {
        List<List<Property<?>>> buckets = new ArrayList<List<Property<?>>>();
        for (int i = 0; i < spec.length; i++) {
            buckets.add(new ArrayList<Property<?>>());
        }
        List<Property<?>> rest = new ArrayList<Property<?>>();
        for (Property<?> property : properties) {
            int at = match(spec, property.getName());
            if (at < 0) {
                rest.add(property);
            } else {
                property.setGroup(spec[at][0]);
                buckets.get(at).add(property);
            }
        }
        List<Property<?>> out = new ArrayList<Property<?>>();
        for (Property<?> property : rest) {
            property.setGroup("一般");
            out.add(property);
        }
        for (List<Property<?>> bucket : buckets) {
            out.addAll(bucket);
        }
        return out;
    }

    private static List<Property<?>> autoGrouped(List<Property<?>> properties) {
        Map<String, List<Property<?>>> clusters = new LinkedHashMap<String, List<Property<?>>>();
        for (Property<?> property : properties) {
            int at = match(AUTO, property.getName(), true);
            String title = at < 0 ? null : AUTO[at][0];
            List<Property<?>> cluster = clusters.get(title);
            if (cluster == null) {
                cluster = new ArrayList<Property<?>>();
                clusters.put(title, cluster);
            }
            cluster.add(property);
        }

        List<Property<?>> plain = new ArrayList<Property<?>>();
        List<Property<?>> sections = new ArrayList<Property<?>>();
        for (Map.Entry<String, List<Property<?>>> cluster : clusters.entrySet()) {
            if (cluster.getKey() == null || cluster.getValue().size() < 2) {
                plain.addAll(cluster.getValue());
                continue;
            }
            for (Property<?> property : cluster.getValue()) {
                property.setGroup(cluster.getKey());
            }
            sections.addAll(cluster.getValue());
        }

        List<Property<?>> ordered = new ArrayList<Property<?>>();
        for (Property<?> property : properties) {
            if (plain.contains(property)) {
                ordered.add(property);
            }
        }
        if (!sections.isEmpty()) {
            for (Property<?> property : ordered) {
                property.setGroup("一般");
            }
        }
        ordered.addAll(sections);
        return ordered;
    }

    private static int match(String[][] spec, String name) {
        return match(spec, name, false);
    }

    private static int match(String[][] spec, String name, boolean prefixOnly) {
        String key = name.toLowerCase(Locale.ROOT);
        for (int i = 0; i < spec.length; i++) {
            for (int j = 1; j < spec[i].length; j++) {
                String pattern = spec[i][j].toLowerCase(Locale.ROOT);
                if (pattern.startsWith("*")) {
                    if (key.endsWith(pattern.substring(1))) {
                        return i;
                    }
                } else if (prefixOnly || pattern.endsWith("*")) {
                    String prefix = pattern.endsWith("*") ? pattern.substring(0, pattern.length() - 1) : pattern;
                    if (key.startsWith(prefix)) {
                        return i;
                    }
                } else if (key.equals(pattern)) {
                    return i;
                }
            }
        }
        return -1;
    }

    static String norm(String name) {
        return name.toLowerCase(Locale.ROOT).replace("-", "").replace("_", "").replace(" ", "");
    }

    private static void d(String module, String text) {
        DESCRIPTIONS.put(module, text);
    }

    private static void g(String module, String[]... groups) {
        GROUPS.put(module, groups);
    }

    private static String[] h(String title, String... patterns) {
        String[] out = new String[patterns.length + 1];
        out[0] = title;
        System.arraycopy(patterns, 0, out, 1, patterns.length);
        return out;
    }

    private static void help(String key, String text) {
        HELP.put(norm(key), text);
    }

    private static void help(String module, String key, String text) {
        MODULE_HELP.put(module + ":" + norm(key), text);
    }

    static {
        d("NoClickDelay", "移除兩次左鍵之間的延遲。");
        d("ViewPackets", "把收發的封包名稱記錄到聊天欄，可過濾名稱。");
        d("PearlSaver", "自動瞄準並投擲終界珍珠自救。");
        d("ProjectileAimBot", "弓箭自瞄：拉弓時（或手上拿蛋、雪球、珍珠時），伺服器收到的視角會轉向最適合的目標，並依拋物線預判提前量；畫面不動，也不會替你射，你照常拉弓放箭。目標超出射程時不瞄準。（來源：LiquidBounce）");
        help("ProjectileAimBot", "bow", "拉弓時瞄準。");
        help("ProjectileAimBot", "egg", "拿著蛋時瞄準。");
        help("ProjectileAimBot", "snowball", "拿著雪球時瞄準。");
        help("ProjectileAimBot", "ender-pearl", "拿著終界珍珠時瞄準。");
        help("ProjectileAimBot", "other-items", "拿著其他物品時也瞄準（以投擲物的彈道計算）。");
        help("ProjectileAimBot", "range", "目標的最遠距離。");
        help("ProjectileAimBot", "through-walls", "也瞄準被牆擋住的目標。");
        help("ProjectileAimBot", "through-walls-range", "隔牆目標的最遠距離。");
        help("ProjectileAimBot", "priority", "Health：血最少的；Distance：最近的；Direction：離準星最近的。");
        help("ProjectileAimBot", "teams", "排除同隊（計分板顏色相同）的玩家，跟 KillAura 的 Teams 一樣。有些伺服器（Hypixel）會讓敵人跟你同色：看得到人卻不瞄時把它關掉。");
        help("ProjectileAimBot", "bot-check", "排除像機器人的玩家（不在 Tab 名單），跟 KillAura 的 BotCheck 一樣。");
        help("ProjectileAimBot", "bow-trace", "只寫記錄（要開 Logs）：config/Atlas/bow-*.txt，拉弓時每 tick 一行（誰被排除、為什麼、算出的射擊、放箭），以及伺服器射出的每支你的箭。");
        help("ProjectileAimBot", "learn-habits", "每次射完觀察對方：多久開始動、往哪邊躲。每個人分開記（config/Atlas/dodge-habits.txt）。他自己的反應時間取代 dodge-reaction，dodge-aim 會偏向他常躲的那邊。");
        help("ProjectileAimBot", "dodge-hint", "拉弓時在目標身旁顯示一張卡片：這一箭的命中機率和結論（綠 NO ESCAPE、黃 MAY ESCAPE、紅 CAN ESCAPE），依他能怎麼躲和他的習慣算，不會擋到名字。手動射也能參考。");
        help("ProjectileAimBot", "gravity-type", "Projectile：照遊戲本身的飛行（阻力、重力、側邊出手）對準目標到時候的位置；None：直接對準身體。");
        help("ProjectileAimBot", "predict", "用走位預測（.targets 測的那個）算目標到時候在哪；關掉就瞄它現在的位置。");
        help("ProjectileAimBot", "latency-compensation", "把你的延遲也算進提前量。");
        help("ProjectileAimBot", "auto-shoot", "拉到 shoot-charge 以上、而且伺服器已經收到的角度會命中時自動放箭。關掉就自己放。");
        help("ProjectileAimBot", "shoot-charge", "自動放箭前至少拉弓幾 tick：20 是滿弓（傷害最高、爆擊）。");
        help("ProjectileAimBot", "redraw", "自動放箭後，右鍵還按著就馬上再拉下一弓（連射）。關：要放開再按才會拉下一弓，射完放開右鍵就不會多射出一支沒拉滿的弱箭。");
        help("ProjectileAimBot", "early-let-go", "開 redraw 時，自動放箭後自己開始的那一發還沒拉滿就放開：Cancel 切到下一格一個 tick 再切回來，不會射出箭；Finish 繼續拉到滿弓再射。");
        help("ProjectileAimBot", "charge-random", "自動放箭在 shoot-charge 之後再隨機多等最多幾 tick，每箭不同，不會每次都同一 tick 放。");
        help("ProjectileAimBot", "allow-lob", "低彈道會被方塊擋住時改用高拋。");
        help("ProjectileAimBot", "dodge-aim", "對付「看到箭才躲」的人：模擬他能躲的每一種方式（停下、左右、後退、衝刺、轉身衝刺、跳），在還能射中「他照原樣走」的前提下，選能蓋住最多種躲法的瞄準點。不知道他能怎麼躲時照原本的瞄法。需要開 predict。");
        help("ProjectileAimBot", "dodge-wait", "自動放箭多一個條件：等到他躲不掉（蓋住的躲法夠多）才放。最多等 dodge-wait-ticks，時間到一定放；不知道他能怎麼躲時不等。");
        help("ProjectileAimBot", "dodge-reaction", "箭射出後，對方要幾 tick 才開始動（看到、決定、加上他的延遲）。越小越保守：算他躲得快。");
        help("ProjectileAimBot", "dodge-cover", "dodge-wait 要蓋住幾成的躲法才馬上放。100% 是每一種都躲不掉。");
        help("ProjectileAimBot", "dodge-wait-ticks", "dodge-wait 最多讓一支可以放的箭等幾 tick；到了就照原本的方式放。");
        help("ProjectileAimBot", "show-path", "畫出瞄準用的飛行路徑：會命中時是綠色。");
        help("ProjectileAimBot", "move-fix", "瞄準時怎麼移動。SILENT：照瞄準方向算、按鍵自動轉過來，還是往畫面方向走，伺服器重算也對得上（走路、衝刺跳）。STRICT：照瞄準方向、按鍵不轉。NONE：照畫面方向，會被抓。");
        help("ProjectileAimBot", "turn-speed", "伺服器視角每 tick 最多轉幾度；瞄準結束後也用這個速度轉回畫面。");
        help("ProjectileAimBot", "highest-body-point", "None：瞄準範圍的最高點。");
        help("ProjectileAimBot", "lowest-body-point", "None：瞄準範圍的最低點。");
        help("ProjectileAimBot", "mark", "在目標身上畫框。");
        d("SmartClicking", "依 CPS 設定智慧調整點擊。");
        d("DelayRemover", "移除點擊與跳躍的延遲。");
        d("AutoArmor", "自動穿上與更換最佳護甲。");
        d("BedWars", "BedWars 的遊戲資訊與提醒。");
        d("BedDefender", "自動放置並防守床邊防禦。");
        d("AutoBed", "自動放置床的防護方塊。");
        d("AutoPlay", "依設定自動重新進入遊戲。");
        d("BlocksESP", "高亮顯示附近的方塊。");
        d("MobESP", "高亮顯示附近的生物。");
        d("AuraAutoBlock", "攻擊時自動舉盾格擋。");
        d("JumpReset", "受擊時自動跳躍以減少擊退。");
        d("Tower", "快速垂直向上堆疊前進，含隧道模式。");
        d("FastUse", "加快進食與格擋的完成速度。");
        d("LegitScaffold", "低調搭橋：只在邊緣潛行並放置方塊。");
        d("BlockLadder", "預測落點並自動放置梯子。");
        d("LadderClutch", "墜落時自動放置梯子自救。");
        d("WaterClutch", "墜落時自動倒水自救（MLG）。");
        d("MurderDetector", "判斷兇手與偵探身分並提醒。");
        d("MurderMystery", "謀殺之謎遊戲的輔助工具。");
        d("AutoPot", "自動投擲藥水。");
        d("AutoSoup", "血量過低時自動喝湯。");
        d("AutoRod", "準星對著敵人時自動甩竿（自己血夠、附近敵人不多、敵人不是快死時）；血少時甩竿逃跑；關掉 facing-enemy 就有機會就甩。不會自己瞄準，往你看的方向甩，過一段時間收竿再換回原本的物品。（來源：LiquidBounce）");
        help("AutoRod", "facing-enemy", "只在準星（或 activation-distance 內的視線）對著敵人時甩竿；關掉就有機會就甩。");
        help("AutoRod", "ignore-on-enemy-low-health", "敵人血量低於 enemy-health-threshold 時不甩。");
        help("AutoRod", "health-from-scoreboard", "血量從計分板讀（伺服器有顯示血量時比較準）。");
        help("AutoRod", "absorption", "血量加上吸收（黃心）。");
        help("AutoRod", "activation-distance", "準星沒對到人時，沿視線找敵人的最遠距離；也是「附近敵人」的範圍。");
        help("AutoRod", "enemies-nearby", "附近敵人超過這個數就不甩。");
        help("AutoRod", "player-health-threshold", "自己的血至少要有這麼多才主動甩竿。");
        help("AutoRod", "enemy-health-threshold", "敵人的血低於這個值就不甩。");
        help("AutoRod", "escape-health-threshold", "自己的血低於這個值時甩竿逃跑。");
        help("AutoRod", "push-delay", "收竿後要過多久才能再甩（ms）。");
        help("AutoRod", "pullback-delay", "甩出後多久收竿（ms）。");
        help("AutoRod", "on-using-item", "正在使用物品或格擋時也甩。");
        d("AutoWeapon", "攻擊時自動切換最佳武器。");
        help("AutoWeapon", "wait-ticks", "開始打一個敵人後，隔這麼多 tick（每次隨機差一點）才換武器；之前那幾下用手上的東西打。0 = 第一下的同一瞬間就換，比較不像真人。");
        help("AutoWeapon", "before-first-hit", "Silent Aura 的目標快要進到攻擊距離（差 1.5 格）時就先換好武器，不用等第一下打完。剛放過方塊的半秒內不換。");
        d("Arrows", "在畫面邊緣指示畫面外的玩家。");
        d("ModSpoofer", "偽造客戶端品牌封包。");
        d("PingSpoof", "偽造延遲以製造封包延遲效果。");
        d("KillEffect", "擊殺時播放特效與音效。");
        d("KillSounds", "擊殺時播放音效。");
        d("FallIndicator", "標記落點方便 MLG 救場。");
        d("StaffDetector", "偵測附近的工作人員與可疑行為並發出提醒。");
        d("CheatDetector", "觀察附近玩家並在聊天室回報疑似作弊行為。");
        d("BedProximityAlert", "敵人接近你的床時發出警報。");
        d("BurstClicker", "點擊時額外送出連續點擊以提升命中率。");
        d("LegitReach", "在難以察覺的範圍內微調攻擊距離。");
        d("Freecam", "讓視角離開身體自由飛行偵查。身體留在原地，伺服器看到的是你站著不動。");
        help("Freecam", "speed", "鏡頭飛行速度。按住衝刺鍵兩倍速；跳躍、蹲下往上往下。");
        help("Freecam", "camera-interact", "從鏡頭位置攻擊、使用、挖方塊。關閉時飛行中都不能做，因為從鏡頭會隔牆、超距離，伺服器會檢查。");
        help("Freecam", "leave-on-damage", "身體一受傷就回到身體。");
        help("Freecam", "reload-chunks", "開關 Freecam 時重新載入畫面上的區塊（像 F3+A）。預設關：OptiFine 下區塊要幾秒才重建完，近的先出來。");
        help("Freecam", "stay-sneaking", "開啟時正在蹲：身體繼續蹲著，不會從邊緣滑下去。");
        d("AutoPlace", "準心對準方塊面時自動放置方塊。");
        d("AutoRequeue", "遊戲結束後自動重新排隊。");
        d("ArmorBreaker", "戰鬥中自動切換斧頭以破壞對手護甲。");
        d("AutoReconnect", "被踢出或斷線後自動重新連線到同一個伺服器。");

        d("KillAura", "自動攻擊範圍內的目標：選目標、轉頭（多種模式，可靜默）、依 CPS 出手，並可自動格擋。");
        d("AimAssist", "攻擊時把準心輕微往附近目標拉，手感接近真人微調，不會自己出手。");
        help("AimAssist", "style", "Smooth：原本的（每 tick 轉剩下角度的一部分）。Regular：每幀轉，遠快近慢。Linear：固定速度。Lock On：黏住目標。後三種參考 Slinky。");
        help("AimAssist", "silent-pre-aim", "Silent：還沒點擊時，就先把伺服器看到的視角對準附近、在你前方的敵人（畫面不動），第一下就打得到。");
        help("AimAssist", "silent-pre-aim-range", "預瞄只對這個距離內的敵人。");
        help("AimAssist", "silent-sort", "Silent：先挑打得到的敵人，其中挑：Distance 最近的、Health 血最少的、Hurt time 現在打得到傷害的、Aim angle 離目前視角最近的。");
        help("AimAssist", "speed-h", "Regular / Linear：左右速度。");
        help("AimAssist", "speed-v", "Regular / Linear：上下速度。");
        help("AimAssist", "lock-vertical", "Lock On：上下也跟。");
        help("AimAssist", "predict", "往伺服器最後給的目標位置瞄（0-1）。");
        help("AimAssist", "randomization", "瞄準點飄動的幅度（0-1）。");
        help("AimAssist", "hitbox-h", "左右：把瞄準點從中間往碰撞箱最近的邊拉（0-1）。");
        help("AimAssist", "hitbox-v", "上下：把瞄準點從眼睛高度往最近點拉（0-1）。");
        help("AimAssist", "dead-zone", "最後這幾度不轉。");
        help("AimAssist", "target-mode", "Single：鎖一個目標。Switch：每 tick 依 sort-by 選最好的。");
        help("AimAssist", "max-turn", "Smooth：一個 tick 最多轉幾度。貼身時敵人從旁邊穿過去，畫面不會被猛然甩過去。");
        help("AimAssist", "switch-delay", "Smooth 和 Switch：一個目標至少瞄這麼多 tick 才能換下一個，兩個敵人並排時畫面不會來回拉。準心移到另一個敵人身上就馬上放開。0 = 關。");
        help("AimAssist", "mode", "Smooth 專用。NORMAL：轉你的畫面。SILENT：畫面不動，只有伺服器收到的視角轉向敵人；點擊照這個視角打。");
        help("AimAssist", "max-offset", "SILENT：伺服器視角最多偏離你的畫面幾度；沒有目標時會慢慢轉回畫面。");
        help("AimAssist", "sort-by", "Switch：用什麼挑目標。");
        help("AimAssist", "exceed-fov", "Single：目標超出 fov 也繼續。");
        help("AimAssist", "require-click", "要按著攻擊鍵。");
        help("AimAssist", "require-mouse-move", "每幀轉的不超過你自己手動移動的量。");
        help("AimAssist", "stop-on-block-break", "挖方塊時不轉。");
        help("AimAssist", "line-of-sight", "只瞄看得到的目標。");
        help("AimAssist", "ignore-invisible", "跳過隱形的玩家。");
        d("AutoClicker", "按住左鍵時自動連點，CPS 在設定範圍內隨機，可順便格擋或挖方塊。");
        help("AutoClicker", "randomization", "Human（建議）：CPS 在範圍內慢慢漂移再回來，每一下的間隔像手一樣偏斜（很少太快、偶爾慢一點），會重複節奏、偶爾停頓，每場一開始稍快。Normal / Extra / Extra+：舊的均勻隨機。");
        d("LongBackTrack", "打到人的那一刻把畫面停住，之後一直打他的影子，不管他真的跑到哪裡（真實距離 5.5 格內）。紅框是他真正的位置，模組名稱旁邊顯示真實距離和你真正的血量。Grim 有效；Intave 幾乎沒有好處。被打的擊退會等到放開才一起來。和 BackTrack 只開一個。");
        help("LongBackTrack", "max-freeze", "一次最多停多久（毫秒）。Grim 2000 到 10000，NCP 600，Intave 200。");
        help("LongBackTrack", "max-real-distance", "他真正的位置離你超過幾格就放開。伺服器自己的上限是 6。");
        help("LongBackTrack", "swap-image", "他真正的位置比影子近時，換成新的影子。");
        help("LongBackTrack", "show-real-position", "用紅框畫出他真正的位置。");
        help("LongBackTrack", "pause", "放開後隔多久才能再停（毫秒）。");
        d("KnockbackMerge", "連續被打時只退一次。擊退是「設定速度」，扣住之後一起放，只有最後一下算數。EDGE：只在這一下會把你打下去時才扣，走回安全的位置或收到方向安全的一下就放。和 EdgeGuard 只開一個。");
        help("KnockbackMerge", "mode", "EDGE：守邊用，平常不作用。ALWAYS：被追打時少退，但畫面會凍住，對打會少打中。");
        help("KnockbackMerge", "drop", "EDGE：腳下幾格內沒有方塊才算會掉下去。");
        help("KnockbackMerge", "max-hold", "最多扣多久（毫秒）。ALWAYS 建議 700。");
        help("KnockbackMerge", "hits", "ALWAYS：收到幾下就放開。");
        help("KnockbackMerge", "only-near-players", "附近 7 格內有玩家才扣。");
        help("KnockbackMerge", "strongest-push", "比這個大的推力不扣（百分之一格／刻），火焰彈和 TNT 才不會被吃掉。");
        d("KnockbackDelay", "把收到的擊退延後一小段時間才吃下去，讓被打飛的時機變晚。");
        help("KillAuraLB", "BlockHurtTime", "Basic/Interact：自己的受傷時間高於這個值時不舉劍。剛被打的十個 tick 內不會再受傷，這時舉劍只會減速。數字越小擋越少；10 等於關閉。每次被打都會在這個值附近隨機浮動一點，像手動一樣不固定。");
        help("KillAuraLB", "NearMiss", "偶爾讓一下點擊轉到目標側邊外一點點、只揮空，像人差一點沒打到；盡量挑目標還在無敵時間的那一下，不浪費傷害。完全沒有的話 Intave 會判定攻擊是自動的並降低你的傷害。");
        help("KillAuraLB", "NearMiss-Rate", "每 100 次攻擊有幾次差一點揮空。Intave 至少要 4 次。");
        help("KillAuraLB", "Rhythm-FreeRaise", "Rhythm：舉劍那一 tick 在 Grim 允許時不減速（不會連續兩次）。預設關；照 Grim 的規則做，Polar 沒測過。");
        help("KnockbackDelay", "Mode", "Steady：打架時伺服器送來的所有封包都照順序晚一段時間（keep-alive、交易封包也是），延遲慢慢加上去、慢慢退掉，伺服器看來就是網路比較慢，不會有哪一次擊退特別突出。Spike（預設）：只在部分擊退時，把擊退和後面所有封包一起壓住，畫面會定格一下，你自己的移動照常送出。Air：只在空中被打時壓住（地上不延遲），每次延遲在 AirMax 附近隨機，最保守。Classic：照付費客戶端原樣：5 格 90 度內有敵人、距上次超過 475 毫秒時，依機率壓住擊退和後面所有封包（含傳送、keep-alive、交易），地上不滿 3 tick 壓 50～100 毫秒、否則 200～250 毫秒，中途不提早放，到時在 tick 開頭一次放出。");
        help("KnockbackDelay", "ClassicChance", "Classic：每次擊退被延遲的機率。");
        help("KnockbackDelay", "ClassicAirMin", "Classic：在空中或落地不滿 3 tick 時，延遲的範圍（毫秒）。");
        help("KnockbackDelay", "ClassicGroundMin", "Classic：在地上滿 3 tick 時，延遲的範圍（毫秒）。");
        help("KnockbackDelay", "AirMax", "Air 模式每次大約壓多久（毫秒），實際在 0.75～1.35 倍之間隨機；也會被 ping 預算限制。");
        help("KnockbackDelay", "AirChance", "Air 模式在空中被打時有多少機率延遲。");
        help("KnockbackDelay", "SteadyDelay", "打架時所有封包晚多久（毫秒），不超過 LatencyBudget 減掉你的 ping。");
        help("KnockbackDelay", "Ramp", "Steady 延遲每 tick 最多變多少（毫秒）：開始和結束有多平順。");
        help("KnockbackDelay", "HoldTransactions", "Spike 且 HoldOthers 關掉時：壓住擊退後的交易確認封包也一起等。");
        help("KnockbackDelay", "RealtimeDamage", "自己受傷的封包照常即時到，比擊退早。關掉（預設）才像真的網路慢：受傷和擊退一起到，JumpReset 會在擊退時跳。");
        d("AutoHeal", "血量低時自動使用治療物品（湯、藥水、頭）。");
        d("BackTrack", "對手往後退時，暫時把他留在你最後看到的位置，讓攻擊還能打到伺服器記錄中的位置。");
        d("Hitflick", "把人打下虛空：先看對手附近有沒有推得下去的虛空或高處邊緣，再幫你繞到對的那一側，讓直直打就會把他推下去。如果這個伺服器的擊退會跟著視角走，也會在打之前先轉頭。");
        help("Hitflick", "push-to", "Drop：推向虛空或邊緣，會算擊退能飛多遠、有沒有牆擋住。Left／Right：每一下都往左或往右推。Pull：幾乎不推開。後三個只靠轉頭，擊退不跟視角走的伺服器沒有效果。");
        help("Hitflick", "turn", "Learnt（建議）：從你被打的擊退學這個伺服器看不看視角，確定有用才轉頭，學到的會記住，下次進同一個伺服器直接用；轉頭的攻擊明顯比平常難打中就停用。Always：每次都轉。Never：不轉頭，只走位。");
        help("Hitflick", "line-up", "打得到人、附近有虛空時，自動往左或往右平移，把你、對手和虛空對成一直線。你自己按著 A 或 D 時不會動，也不會把你帶下邊緣。");
        help("Hitflick", "drop-range", "離對手幾格以內的虛空或邊緣都算。一下就能打下去時先用那個方向；打不下去就每一下都往最近的那邊推，推到掉下去。0：只在一下就能打下去時才推。");
        help("Hitflick", "only-near-void", "只在對手靠近虛空或站在橋上時才作用，其他地方完全不插手，攻擊速度跟沒開一樣。模組清單會顯示 Idle。");
        help("Hitflick", "void-distance", "對手離能掉下去的地方幾格以內才作用。中間有牆擋住不算。");
        help("Hitflick", "bridge-width", "兩邊都是虛空、寬度不超過這個格數的路就算橋。0 = 不看橋，只看距離。");
        help("Hitflick", "push-angle", "Left／Right：把對手推離正後方幾度。視角要轉得比這個多，最多轉 80 度，轉更多容易打不中。");
        help("Hitflick", "sprint-tap", "每打中一下，伺服器就會取消你的衝刺，沒有衝刺就推得比較近，在一般伺服器也推不了方向。開著時，靠近虛空的兩下之間會放開前進鍵 1 tick，重新衝刺。需要開 Sprint 或按著衝刺鍵。");
        help("Hitflick", "hide-turn", "把轉頭的封包扣住 1 tick，讓轉頭、攻擊、轉回一起到伺服器，其他玩家看不到你甩頭，你自己用第三人稱看也不會甩。剛被擊退或剛挖放方塊時不會扣，那一下看得到。反作弊還是看得到。");
        help("Hitflick", "Keep-hitbox", "只轉到視角還打得到對手的角度，3 格外只剩 5～10 度，幾乎推不動。伺服器會取消轉頭的攻擊時才開。");
        help("Hitflick", "show-direction", "在對手身上畫箭頭，顯示這一下往哪裡推。");
        help("InvulnBlink", "max-ticks", "最多扣住幾 tick。實際會依延遲自動縮短，保證在你的無敵結束前放出。");
        help("InvulnBlink", "min-ticks", "算出來能扣的 tick 少於這個就不啟動（延遲太高時不值得）。");
        help("InvulnBlink", "margin", "保留幾 tick 的安全餘量，越大越早放出。");
        help("InvulnBlink", "range", "這個距離內有敵人才會啟動（格）。");
        help("InvulnBlink", "release-on-hit", "扣住期間一出手就立刻放出，讓攻擊最快送到。");
        help("InvulnBlink", "cooldown", "放出後至少隔幾 tick 才能再啟動。");
        help("FightBrain", "click-gate", "連段和互換時，對手還在無敵、你又正在追他，就不送這一下（不揮、不打、不減速），等他無敵結束那一下才送。開著 HitSelect 的 ACTIVE 或 KillAura 時讓給它們。");
        help("FightBrain", "max-hold", "最多連續擋掉幾下點擊，避免估錯時一直不出手。下落中可以爆擊的那一下永遠會送（無敵中爆擊仍能多打出傷害差）。");
        help("FightBrain", "force-kb-delay", "被連段時，KnockbackDelay 每一下擊退都延遲（不看它的機率），讓你留在對手攻擊範圍內反打。");
        help("FightBrain", "comboed-hits", "對手連續打中你幾下算被連段。");
        help("FightBrain", "memory", "雙方都沒打中超過這麼多 tick，這一波交手就算結束。");
        help("FightBrain", "range", "這個距離內有敵人就算接近中（格）。");
        help("FightBrain", "log", "FILE：階段變化和每場擋掉的點擊數寫進 config/Atlas/fightbrain-*.txt。");
        help("EdgeGuard", "max-hold", "擊退最多扣住幾 tick。實際還會依延遲縮短。");
        help("EdgeGuard", "latency-budget", "延遲加上扣住的時間不超過這個毫秒數；延遲越高能扣越短。");
        help("EdgeGuard", "max-drop", "落下超過這麼多格就當作掉進虛空。");
        help("EdgeGuard", "range", "這個距離內有敵人才會準備（格）。");
        help("EdgeGuard", "block-rescue", "走不回來時（例如一格寬的橋被往側邊打）原地站著，讓 Clutch 先在擊退落點放方塊。需要開著 Clutch、快捷欄有方塊。");
        help("EdgeGuard", "air-steer", "放出擊退後，在空中繼續往安全的方向按鍵。");
        help("EdgeGuard", "log", "FILE：每次判斷寫進 config/Atlas/edgeguard-*.txt。");
        d("ServerLag", "把伺服器送來的封包延後處理，模擬伺服器延遲；受傷、血量、音效、聊天照常即時。可當成 FakeLag 的「收到延遲」一起用。");
        d("FakeLag", "延後送出自己的移動，讓伺服器上的你落後於實際位置，方便先手。");
        help("FakeLag", "ramp", "PING：重置之後延遲怎麼回來。INSTANT：下一次重抽時直接跳回去；SMOOTH：照 ramp-speed 慢慢爬回去。延遲本身是 delay 到 delay + delay-random 之間隨機，每 400-600 毫秒重抽一次。");
        help("FakeLag", "ramp-speed", "PING／SMOOTH：每秒爬回多少毫秒的延遲。");
        help("FakeLag", "dash-time", "PING：重置時延遲在這麼多毫秒內降到 0，扣住的封包一口氣送出（衝刺）。");
        help("FakeLag", "reset-distance", "PING：對手離你（腳到腳）比這近就重置延遲。");
        help("FakeLag", "server-reach", "PING：對手離伺服器上的你比這近也重置。0 是關。");
        help("FakeLag", "start-delay", "PING：重置結束後等這麼多毫秒（±25）才再開始延遲。");
        help("FakeLag", "flush-time", "PING：出手、放或挖方塊、點背包、開介面、使用物品、被拉回之後，這段時間不延遲（毫秒）。");
        help("FakeLag", "dash", "PING：開著時重置那一下扣住的全部一次送出；關掉則每 tick 最多送 catch-up 個位置，比較不會被拉回。");
        d("HitSelect", "挑出手時機：只在對自己有利（例如減少吃擊退）的時候讓攻擊送出。所有模式都會管 Silent Aura 的攻擊。可用 combo、第一下、低血量、被打後反擊等條件放行。");
        d("MoreKB", "攻擊時重置衝刺，讓每一下打出更多擊退。");
        d("FastBow", "加快拉弓射箭的速度。");
        d("BlockHit", "攻擊之間自動舉劍格擋（block hit）。Slinky（預設，也就是 Crab 的 Block Hit，同一套）：按著左鍵、敵人在範圍內就舉劍一下，舉幾 tick 放下；兩次之間隔 10 tick，被打中就可以馬上再舉，而且只在受傷時間不超過 max-hurt-time 時舉；放下時可延遲封包。Manual：照你的點擊，打完舉劍一下。Predict：在你快能再被打到之前舉劍、被打到就放下。Full：照原版的擋劍節奏（放下、下一 tick 打、打完立刻舉起），只在能保護你的時候舉劍。Raven：Raven bS 的 Auto Block，按著右鍵時才作用：同時在打範圍內的敵人就舉劍、放下讓攻擊打出去再舉起，放下時可延遲封包；只按右鍵就是普通格擋。Helper / Auto / Lag：其他方式。");
        help("BlockHit", "yuri-range", "Yuri：打到這個距離內（腳到腳）的目標才會格擋。");
        help("BlockHit", "yuri-chance", "Yuri：有多少比例的攻擊會接著格擋。");
        help("BlockHit", "yuri-combo-delay", "Yuri：打完幾 ms 後舉劍（那時要按著前進）。");
        help("BlockHit", "yuri-block-delay", "Yuri：劍舉著幾 ms。");
        help("BlockHit", "block-range", "敵人在這個距離內才自動舉劍（從眼睛到對方碰撞箱）。");
        help("BlockHit", "max-hold-ticks", "劍舉著最多幾 tick，之後放下一 tick 讓下一下攻擊打出去（1.8 舉劍時攻擊點擊會被吃掉）。");
        help("BlockHit", "require-left-click", "只在按著攻擊鍵時自動舉劍；沒按攻擊、只按右鍵時就是普通的手動格擋。");
        help("BlockHit", "require-right-click", "還要同時按著右鍵才自動舉劍。");
        help("BlockHit", "require-damage", "只在受傷狀態（受傷時間大於 0）才舉劍。");
        help("BlockHit", "ping-timing", "依你的 ping 決定被打後多久舉劍，讓伺服器在你又能吃到全額傷害時看到你正在格擋（取代 max-hurt-time；測不到 ping 時才用它）。max-hold-ticks 3 以上最準。");
        help("BlockHit", "block-hit", "你打中人的同一 tick 立刻舉劍。那段時間對手本來就打不動，所以不會少打傷害；也會重置衝刺，效果像 W-tap。一被打到、對手離太遠，或輪到你打下一下就放下。不用 require-damage 也會動作。");
        help("BlockHit", "block-hit-max", "打中後最多舉幾 tick。平常會更早放下。");
        help("BlockHit", "first-hit", "擋對手的第一下。預測衝過來的人什麼時候打得到你，在那之前先舉劍一次，還沒被打也會舉，對手看起來還在 block-range 外也會舉。舉劍那幾 tick 不能攻擊。只對 1.8 的玩家算得準。");
        help("BlockHit", "first-hit-hold", "為第一下舉劍幾 tick。越久越容易擋到，但那段時間不能攻擊。");
        help("BlockHit", "first-hit-early", "比算出來的時間再提早幾 tick 舉劍。紀錄常寫「太晚」就加，常寫「太早放下」就減，或把 first-hit-hold 加長。");
        help("BlockHit", "first-hit-reach", "對手打得到多遠。正常是 3 格；對手打得比較遠時調高。");
        help("BlockHit", "first-hit-mine-first", "舉著劍不能攻擊。Always：一定先等你自己的第一下打出去，同一個 tick 再舉劍。If-possible：搶得到第一下才等；怎樣都會先被打時（站著、後退）就直接舉。Off：時間到就舉，擋得最多，但常會少打第一下。");
        help("BlockHit", "first-hit-close", "對手離你這麼近（眼睛到碰撞箱）時不等，直接舉劍。0：永遠先等自己打出去。");
        help("BlockHit", "max-hurt-time", "受傷時間（被打後從 10 tick 往下數）高於這個就不舉劍；被打中會重置 10 tick 的冷卻，所以下一次格擋剛好在你又能被打之前。");
        help("BlockHit", "fake-animation", "畫面上顯示舉劍動畫（只是本機畫面，不影響伺服器）。");
        help("BlockHit", "fake-animation-in-range", "假動畫只在敵人在範圍內時顯示。");
        help("BlockHit", "lag-chance", "放下劍時，有這個機率把之後送出的封包全部扣住。0 = 不扣。");
        help("BlockHit", "raven-range", "Raven：敵人在這個距離內才自動格擋（準心上的優先，否則最近的）。");
        help("BlockHit", "raven-max-hold-ms", "Raven：劍每次最多舉幾 ms，時間到就放下，讓下一下攻擊打出去。");
        help("BlockHit", "raven-damaged", "Raven：只在你的受傷時間降到 max-hurt-time 時舉劍（對方快能再打到你），被打中就放下。");
        help("BlockHit", "raven-max-hurt-time-ms", "Raven damaged：受傷時間剩這麼多 ms 時舉劍（換算成 tick，1 到 10）。");
        help("BlockHit", "raven-ignore-teammates", "Raven：不把隊友當成要格擋的對象。");
        help("BlockHit", "raven-lag-chance", "Raven：放下劍時，有這個機率把之後送出的封包全部扣住。0 = 不扣。");
        help("BlockHit", "raven-lag-max-ms", "Raven：封包最多扣到舉劍後這麼多 ms 就放出去。");
        help("BlockHit", "raven-prevent-delaying-attacks", "Raven：一攻擊就先把扣住的封包放出去，攻擊不會被延遲。");
        help("BlockHit", "raven-block-again-immediately", "Raven：扣住的封包放出去後（攻擊或時間到），馬上再舉劍。");
        help("BlockHit", "random-hold-ticks", "Slinky：每次舉劍隨機多舉 0 到這麼多 tick，短的比較常出現。0 = 固定。");
        help("BlockHit", "block-cooldown-ms", "Slinky：放下劍後至少隔這麼多 ms 才再舉。0 = 不等。");
        help("BlockHit", "raven-auto", "Raven：開啟後不用按滑鼠，敵人在範圍內就自動格擋。關閉時要按住右鍵。");
        help("BlockHit", "raven-auto-human", "Raven auto：像真人一樣格擋。敵人面向你才舉劍、有反應時間、被打後先放下（反正無敵）並按延遲在無敵結束前舉回、每次舉劍長短不同。會自動補上被吃掉的左鍵。關閉就是舊的固定節奏。");
        help("BlockHit", "raven-random-hold-ms", "Raven：每次舉劍隨機多舉 0 到這麼多 ms，短的比較常出現。0 = 固定。");
        help("BlockHit", "raven-cooldown-ms", "Raven：放下劍後至少隔這麼多 ms 才再舉。0 = 不等。");
        help("BlockHit", "raven-release-on-hit", "Raven：被打中時放下劍一 tick，讓你馬上反擊。");
        help("BlockHit", "raven-no-chasing", "Raven：目標正在逃開時不舉劍，追人不會被拖慢。");
        help("BlockHit", "raven-out-of-range", "Raven：範圍內沒人時按住右鍵的處理。Keep 照常格擋；Once 離開範圍時放下一次；Always 不舉劍；Fake 不舉劍但畫面顯示舉劍。箱子、門等互動不受影響。");
        help("BlockHit", "raven-force-attack", "Raven：舉劍時按左鍵不會丟掉點擊，會放下劍再打。只用於手動，開著 Aura 時不作用。");
        help("BlockHit", "raven-mobs", "Raven：沒有玩家時，範圍內的怪物也算要格擋的對象。");
        help("BlockHit", "raven-block-animation", "Raven：舉劍或扣封包時，畫面上顯示舉劍動畫。");
        help("BlockHit", "full-range", "Full：敵人在這個距離內（眼睛到碰撞箱）才會舉劍。");
        help("BlockHit", "full-style", "Full：Always＝敵人在範圍內就一直舉著（最安全、最慢）；Smart＝只在快被打到時、被盯上時、在空中時舉（減速少很多）。");
        help("BlockHit", "full-open-hurt", "Full Smart：被打之後，自己的受傷時間剩這麼多時舉劍（下一下快能打到你了）。");
        help("BlockHit", "full-ping-aware", "Full Smart：依 ping 提早舉劍，讓伺服器那邊來得及。");
        help("BlockHit", "full-hold", "Full Smart：每次至少舉幾 tick；之後一直舉著，直到被打到、敵人離開範圍或交戰結束。");
        help("BlockHit", "full-guard", "Full Smart：還沒開打時，範圍內有敵人面向你就短暫舉劍。");
        help("BlockHit", "full-air", "Full Smart：在空中時一直舉著（空中舉劍幾乎不會變慢，因為速度主要靠慣性）。");
        help("BlockHit", "full-log", "Full：寫 fullblock-*.txt（要開 Logs）：每次舉起/放下的原因、每次被打到有沒有擋到、舉劍時間佔比。");
        help("BlockHit", "lag-ticks", "扣住封包最多幾 tick，時間到就照順序全部送出。");
        help("BlockHit", "lag-flush-on-attack", "扣住期間一攻擊，就先把扣住的封包送出去，攻擊不會被延遲。");
        help("BlockHit", "lag-reblock", "扣住的封包一送出就馬上再舉劍。");
        d("AntiBounce", "卡在方塊裡時把你推出來：身體跟方塊重疊 2 tick 以上，就往最短的出口（優先你在走的方向）慢慢移出去，速度接近原版。Clutch 接方塊時不動作。");
        d("TargetOrbit", "用整齊排列、跟著敵人面向轉動的發光水晶碎片標示你正在打的人（Aura 的目標，或你最近打中、還在範圍內的玩家），身體也會發光。新目標時水晶飛入組成陣形，打中時有衝擊波並加速旋轉，擊殺時碎裂四散。選到這個模組時，選單旁邊會有即時預覽：拖曳旋轉、左鍵模擬打中、右鍵模擬擊殺。開任何 Aura 都會自動開啟；開著時不畫 TargetESP 和 Silent Aura 的方框。");
        help("TargetOrbit", "pattern", "Crown：三層水晶環＋一顆指向敵人面向的大水晶（預設）；Wings：背後的水晶翅膀；Helix：兩條沿身體往上的水晶螺旋；Shards：各自繞行的水晶；Orbit：光環＋繞行光點；Halo：腳下光環；Mark：頭上的水晶；Sigil：地上的魔法陣，前方有箭頭；Scan：全息掃描光柱，光環上下掃動；Lock：鎖定框＋血量弧。");
        help("TargetOrbit", "crystals", "Crown、Wings、Helix、Shards：水晶數量。");
        help("TargetOrbit", "crystal-size", "Crown、Wings、Helix、Shards：每顆水晶的大小。");
        help("TargetOrbit", "body-glow", "在被標示的人身上疊一層標示顏色的光。");
        help("TargetOrbit", "glow-strength", "身體發光的亮度。");
        help("TargetOrbit", "combat-range", "沒開 Aura 時：你打的人要在這距離內才會標示。");
        help("TargetOrbit", "combat-time", "沒開 Aura 時：最後一次打中後幾秒內才會標示。");
        help("TargetOrbit", "preview", "沒有其他標示對象時，標示 8 格內最近的玩家，不打架也能在遊戲裡看效果。");
        help("TargetOrbit", "color", "Theme：跟 TargetColors 主題色；Health：血量一半以下慢慢變紅；Custom：用 custom-color。");
        help("TargetOrbit", "custom-color", "Custom：標示的顏色。");
        help("TargetOrbit", "core-color", "亮點顏色：水晶和線條的中心、箭頭、掃描亮環、打中時的閃光。");
        help("TargetOrbit", "glow-color", "身體發光的顏色（不跟標示同色時）。");
        help("TargetOrbit", "glow-follows-mark", "身體發光跟標示同色；關掉就用 glow-color。");
        help("TargetOrbit", "hit-rings", "打中時往外的環：地上衝擊波、Sigil 的擴散環、Scan 往下掉的環。");
        help("TargetOrbit", "size", "標示的大小。");
        help("TargetOrbit", "speed", "旋轉的速度。");
        help("TargetOrbit", "comets", "Orbit：繞行光點的數量（0 = 只有光環）。");
        help("TargetOrbit", "trail", "Orbit：光點尾巴長度。");
        help("TargetOrbit", "opacity", "整體透明度。");
        help("Scaffold", "rotation-random", "每次放方塊時視角在幾度內緩慢飄移，不會每次都看同一個角度；飄移後放不到方塊時就用準確的角度。0 = 關。");
        help("AntiBounce", "speed", "每 tick 最多推多遠。原版自己推出方塊是 0.1；太快可能被當成穿牆。");
        help("AntiBounce", "max-escape", "最多找多遠的出口。超過就不推，只記錄。");
        help("AntiBounce", "log", "每次卡住寫一行到 config/Atlas/stuck-*.txt：卡在哪個方塊、是不是自己剛放的、離上次被拉回多久、延遲、怎麼出來的。");
        help("BlockHit", "ManualChance", "每次打中後舉劍一下的機率（每秒格擋次數 = CPS × 機率）。Silent Aura 自己有格擋時不作用。");
        d("ThrowAura", "自動把雪球、蛋等投擲物丟向敵人。");
        d("KeepSprint", "攻擊後不讓衝刺被打斷，保持移動速度。");
        d("InvulnTiming", "算準目標無敵時間結束的時機再出手，並把多餘的攻擊轉給打得動的人。");
        d("FightBrain", "判斷每一場戰鬥現在在哪個階段（接近、我在連段、互換、被連段），讓戰鬥模組照階段做事：連段和互換時，對手還在無敵的點擊不送，保住你的速度和疾跑，等無敵結束那一下才打；被連段時每一下都送（疾跑攻擊減少被擊退的距離），並讓 KnockbackDelay 每一下都延遲，留在範圍內反打。不送任何自己的封包。");
        d("EdgeGuard", "在邊緣被打、這一下擊退會把你推進虛空時，先把擊退扣住幾 tick，讓你往內走再吃擊退；一格寬的橋被往側邊打時則原地站著，讓 Clutch 先在落點放方塊。會先模擬擊退落點，落得回方塊上就不扣。只在地面、附近有敵人、旁邊有落差時準備；扣住時連後面的封包一起扣，伺服器看起來只是網路慢。");
        d("InvulnBlink", "被打中後你有約半秒無敵，這段時間把自己的封包扣住：你照常移動、出手，對手看到的你是定住的；無敵結束前一次放出，你瞬間出現在新位置，攻擊同時送到。延遲太高、附近沒敵人、腳下是虛空、在水裡或梯子上時不會啟動；伺服器拉回時立刻停止。");
        d("KeepRange", "連擊中自動放開前進（S-tap），避免貼太近浪費對手的擊退。");
        // Ported from OpenSkid
        d("KeyStrokes", "在畫面上顯示 WASD、空白鍵和滑鼠按鍵（含 CPS）。CPS 會算進每一次送進遊戲的點擊，包括 AutoClicker 的。可在 HUD 編輯器拖曳。");
        d("PotionHUD", "在畫面上列出目前的藥水效果和剩餘時間。可在 HUD 編輯器拖曳。");
        d("InventoryHUD", "在畫面上顯示身上的裝備和快捷欄物品。可在 HUD 編輯器拖曳。");
        d("PlayerList", "在畫面上顯示自訂的玩家列表（可顯示延遲、排序、篩選模式）。可在 HUD 編輯器拖曳。");
        d("ClosestPlayerHUD", "顯示每一隊離你最近的玩家：距離、人數、高低差、血量。可在 HUD 編輯器拖曳。");
        d("FKCounter", "從聊天訊息統計每一隊的最終擊殺數（Final Kill）。可在 HUD 編輯器拖曳。");
        d("BedPlates", "在床上顯示彩色標示，以及床周圍的防禦方塊。");
        d("TNTTimer", "在點燃的 TNT 上方顯示倒數秒數。");
        d("DamageTags", "打到實體時，在它上方飄出傷害數字。");
        d("ItemTags", "在掉落物上方顯示物品名稱和數量。");
        d("EntityCulling", "不繪製被擋住、看不到的實體，提高 FPS。");
        d("Notifications", "右下角顯示動畫通知（模組開關等），可設定開關音效。可在 HUD 編輯器拖曳。");
        d("ExploitFixer", "擋下你自己送出的異常封包，以及伺服器送來會讓客戶端卡死或讀取你電腦檔案的封包（防禦用）。");
        help("ExploitFixer", "fix-incoming", "擋下伺服器送來的異常封包：超量或 NaN 的粒子、爆炸、速度、傳送座標，以及假的試玩畫面和結尾畫面。真正的伺服器不會送這些。");
        help("ExploitFixer", "max-particles", "一個粒子封包最多幾顆，超過就整包丟掉。");
        help("ExploitFixer", "fix-chat-nesting", "聊天、標題、告示牌的文字巢狀太深或太多時換成一行提示，避免解析時卡死。");
        help("ExploitFixer", "fix-pack-probe", "伺服器用 level:// 或其他非網址的資源包探測你電腦上的檔案時，一律回報下載失敗，不讀檔案。");
        d("HitBox", "放大其他實體的碰撞箱，比較容易打中，可選擇顯示放大的範圍。");
        d("LagRange", "靠近對手時延遲自己的封包，讓伺服器看到的你慢一步。進到近戰距離就逐漸放出，攻擊時幾乎沒有壓著的；攻擊、被擊退或被拉回時立刻放出並暫停。");
        help("LagRange", "range", "什麼時候壓：對手在這距離內、而且你正在靠近。");
        help("LagRange", "melee-distance", "什麼時候放：最近只壓到這個距離。它會自己更早放：攻擊距離 + 接近速度 × 佇列放完要的 tick，讓第一刀能打到之前佇列就清空。");
        help("LagRange", "weapons-only", "什麼時候壓：只有拿武器時。");
        help("LagRange", "allow-tools", "什麼時候壓：工具也算武器。");
        help("LagRange", "bot-check", "忽略假人。");
        help("LagRange", "teams", "忽略隊友。");
        help("LagRange", "delay", "壓多久：伺服器看到你慢多少（毫秒，以 tick 計）。");
        help("LagRange", "let-out", "什麼時候放：Gradual 每 tick 放約兩個；At once 一次全部放出。");
        help("LagRange", "recoil-time", "什麼時候放：攻擊、挖、被擊退之後這段時間不壓（毫秒）。");
        help("LagRange", "flag-pause", "什麼時候放：被伺服器拉回之後這段時間不壓（毫秒）。");
        help("LagRange", "skip-every", "每壓這麼多次（或多一次，每次隨機）就有一次接近不壓，讓延遲不會每次接近都一樣出現。0 是關。");
        help("LagRange", "show-position", "第三人稱時畫出伺服器上你的位置。");
        help("LagRange", "log", "File：每次壓和放的原因寫進 config/Atlas/lagrange-*.txt。");
        help("LagRange", "release-on-sprint-reset", "什麼時候放：W-tap（停止疾跑）時立刻全部放出，接著的攻擊從你真正的位置算。（來源：Slinky）");
        help("BackTrack", "only-in-combat", "只在你打中這個對手後 1 秒內才拖住他（預設開），整場打架不會一直扣封包。（來源：Slinky）");
        help("BackTrack", "natural-delay", "每個封包都只晚一點點、而且一樣久，不會扣到時間到才一次全放。延遲設定變成上限：實際多久看你這條連線平常晚多少，一開始大約 75 ms，之後慢慢變長。關掉就是舊的做法。");
        help("BackTrack", "require-attack-key", "只在按著攻擊鍵時才拖住對手。（來源：Slinky）");
        help("BackTrack", "through-knockback", "你被打飛時也繼續拖住對手。這時他馬上就離開攻擊距離，拖住他才多打得到一下。需要 hold 是 ALL；新的擊退一到還是會馬上放開，被拉回後也會停。需要 natural-delay 開著，不然攻擊會被取消。如果拉回變多就關掉。");
        help("BackTrack", "knockback-range", "你被打飛時，對手真正的位置最遠可以離多遠還繼續拖住他。平常還是看 range。");
        help("KnockbackDelay", "RequireAttackKey", "只在按著攻擊鍵時才延後擊退。（來源：Slinky）");
        help("KnockbackDelay", "OnlyInAir", "只在空中時才延後擊退，在地上照常。（來源：Slinky）");
        help("Blink", "release-on-attack", "扣住時攻擊實體，先把扣住的封包全部放出再攻擊。（來源：Slinky）");
        help("Blink", "release-on-dig", "扣住時挖方塊，先把扣住的封包全部放出再挖。（來源：Slinky）");
        help("Timer", "require-attack-key", "只在按著攻擊鍵時加速，其他時候 1.0。（來源：Slinky）");
        help("Timer", "require-damage", "只在受傷時間內加速。（來源：Slinky）");
        help("Timer", "require-falling", "只在下墜時加速。（來源：Slinky）");
        help("ServerLag", "Lag ms", "收到的封包延後多久（毫秒）。最低 25，可以當成輕量的「收到延遲」，和 FakeLag（送出延遲）一起開。");
        help("ServerLag", "only-in-combat", "只在你上次出手後 1 秒內才延遲。（來源：Slinky）");
        help("ServerLag", "weapons-only", "只在拿著劍時才延遲。");
        d("NoHitDelay", "移除攻擊後的點擊冷卻（1.8 揮空延遲）。");
        d("Piercing", "準心可以穿過方塊或隊友，直接選中後面的目標。");
        d("ClickAssits", "在你點擊時額外補點，讓 CPS 更穩定。");
        d("SprintReset", "打中時自動重置衝刺（W-tap 等），增加擊退。");
        help("SprintReset", "Mode", "PACKET/SILENT：同一 tick 送停止和開始衝刺。LEGIT：放開前進一 tick。SOFT：蹲一下。CRAB：照 Crab 客戶端的 Sprint Reset 做，設定在 crab-…。ZEST：zest tap，前兩下按著 W 不重置衝刺，第 3 下在對手被打到最高點時短暫放開 W，設定在 zest-…。");
        help("SprintReset", "zest-start", "ZEST：從哪種情況開始連段。FirstHit 先手；HitSelect 被打之後回打；Trade 互相同時打中；Any 三種都算。");
        help("SprintReset", "zest-strafe", "ZEST：整個循環往一邊橫移，下一個循環換邊（你自己按著 A/D 時不動，放開 W 的那一下也不動）。");
        help("SprintReset", "zest-strafe-random", "ZEST：橫移改成一點一點點 A/D。每個循環點的次數由 zest-strafe-taps 決定，每下 1 到 3 tick，中間隔 2 到 5 tick；十次裡七次換邊；第 1 下打中後晚 0 到 3 tick 才開始。關閉就是固定每次換邊、整個循環都按住橫移。");
        help("SprintReset", "zest-clicks", "ZEST：連段開始後由它控制點擊（你要按著左鍵）。對手還在無敵時不點，能打到的瞬間爆發點 2 到 3 下（14 到 18 CPS 的人性化間隔），沒打中就再爆發一次；這段期間你和 AutoClicker 的其他點擊會被擋掉。開 aura 時不作用。建議關掉 HitSelect。");
        help("SprintReset", "zest-strafe-taps", "ZEST：每個循環最多點幾下 A/D（實際是這個數減 2 到這個數之間）。嫌少調高，嫌多調低。");
        help("SprintReset", "zest-strafe-tap-min-ticks", "ZEST：每下 A/D 最短按幾 tick。");
        help("SprintReset", "zest-strafe-tap-max-ticks", "ZEST：每下 A/D 最長按幾 tick（比最短還小時會自動對調）。");
        help("SprintReset", "zest-strafe-gap-min-ticks", "ZEST：兩下 A/D 之間最短隔幾 tick。");
        help("SprintReset", "zest-strafe-gap-max-ticks", "ZEST：兩下 A/D 之間最長隔幾 tick（比最短還小時會自動對調）。");
        help("SprintReset", "zest-strafe-delay-max-ticks", "ZEST：第 1 下打中後最多晚幾 tick 才開始橫移（0 到這個數之間隨機）。");
        help("SprintReset", "zest-strafe-swap-chance", "ZEST：每個循環換到另一邊的機率；100 就是每次都換，0 就是一直同一邊。");
        help("SprintReset", "zest-check-opponent", "ZEST：對手沒面對你、蹲下、格擋或往後退時就停止，因為這些情況 zest tap 沒用。");
        help("SprintReset", "zest-release-at", "ZEST：什麼時候放開 W。Hit（預設，照影片）：第 2 下之後，對手一能再被打到、也就是第 3 下打下去的那一刻放開，放滿設定的時間。Peak：對手被第 2 下打到最高點時放開，第 3 下打中就按回。");
        help("SprintReset", "zest-release-ms", "ZEST：放開 W 多久（每次在正負 15% 內隨機）。預設 150，是影片說的一瞬間。想停久一點用 Peak 並調到約 450（大約兩下之間）。點擊交給你自己、AutoClicker 或 zest-clicks。");
        help("SprintReset", "crab-action", "CRAB：WTap 放開前進鍵；Sneak 按住蹲下；NoStop 直接停止衝刺並放開衝刺鍵，人照樣往前走，結束時再開始衝刺。");
        help("SprintReset", "crab-delay-ms", "CRAB：打中後等多久才開始（50 ms 一個 tick）。兩次重置至少隔 0.5 秒。");
        help("SprintReset", "crab-stop-duration-ms", "CRAB：動作維持多久，之後按鍵恢復成你實際按著的狀態（你自己放開的鍵不會被按回去）。");
        help("SprintReset", "crab-randomize", "CRAB：延遲多 0 到 2 個 tick、持續少 0 到 1 個 tick，數值會慢慢飄動（延遲約 5 秒、持續約 30 秒換一個目標），不是每次獨立擲骰；另外有 5% 到 10% 的機率持續多 1 到 2 個 tick。");
        help("SprintReset", "crab-damaged", "CRAB：只在你同一個 tick 也剛被打中時才重置（換血的時候）。");
        help("SprintReset", "crab-holding-weapon", "CRAB：手上拿劍或斧頭才重置。");
        d("Reach", "增加攻擊距離（伺服器容易偵測，慎用）。");
        d("TickBase", "操控 tick 時序，在進入攻擊範圍的瞬間先跑幾個 tick 搶先手。");
        d("TimerRange", "接近目標時短暫加速遊戲時鐘，搶先進入攻擊距離。");
        help("TimerRange", "mode", "NORMAL/SMART/MODERN：原本的（先凍結，再加速一段時間）。SLINKY：OpenSlinky 的 Regular，預測準星會碰到對手時先多跑幾 tick，再停住同樣久。LEGIT：OpenSlinky 的 Legit，先停住並壓住送出的封包，再一次補跑。BANK：和 SLINKY 一樣先跑，但 tick 是事先用稍慢的速度存下來的，跑完不用還，伺服器不會看到你超前。");
        help("TimerRange", "min-dist", "SLINKY/LEGIT/BANK：離對手比這更近就不觸發。");
        help("TimerRange", "max-target-hurt", "NORMAL/SMART/MODERN：對手的受傷時間不超過這個才加速。剛被打的十 tick 內打不出傷害，那時加速只是白白冒被拉回的險。10 是關。");
        help("TimerRange", "duration", "SLINKY/BANK：最多先跑幾 tick。BANK 也最多存這麼多；ping 低能存的比較少（1 個，每 50 ms 多 1 個）。");
        help("TimerRange", "save-speed", "BANK：存 tick 時遊戲跑多快。0.8 大約四分之一秒存 1 個。越低存越快，也越容易察覺。");
        help("TimerRange", "save-in-fight", "BANK：打中後對手暫時不會再受傷時也存。預設關，只在對手打不到時存；存的時候你動得比較慢，測試中打鬥時存沒有好處。");
        help("TimerRange", "duration-legit", "LEGIT：最多停住幾 tick（1-4）。");
        help("TimerRange", "cooldown", "SLINKY/LEGIT/BANK：兩次之間的冷卻（秒）。");
        help("TimerRange", "block-while-frozen", "SLINKY：停住時舉劍格擋。");
        help("TimerRange", "require-mouse-pressed", "SLINKY/LEGIT/BANK：要按著攻擊鍵。");
        help("TimerRange", "require-weapon", "SLINKY/LEGIT/BANK：要拿劍。");
        help("TimerRange", "require-not-using-item", "SLINKY/LEGIT/BANK：使用物品時不觸發。");
        d("Velocity", "減少或改變自己吃到的擊退。");
        d("Humanization", "讓戰鬥模組像人一樣：會揮空、會瞄偏、有反應時間。全域設定，Silent Aura 等模組都能套用。");
        help("Humanization", "preset", "一次填好所有數值：Legit（40%）、Good（55%）、Tryhard（70%）。之後每項都還能改；Custom 不會覆蓋。");
        help("Humanization", "apply-hitflick", "套用到 Hitflick：轉向時加上抖動和過轉。");
        help("Humanization", "apply-scaffold", "套用到 Scaffold 和 Speed Telly：轉向方塊的途中加上抖動，接近方塊時恢復精準。");
        help("Humanization", "apply-silent-aura", "套用到 Silent Aura（LiquidBounce 和 Atlas 引擎）。");
        help("Humanization", "hit-rate", "目標命中率：點擊中真正打到的比例。真人大約 40-60%。");
        help("Humanization", "hit-rate-spread", "命中率會在目標上下慢慢漂移的幅度（百分點）。");
        help("Humanization", "correction", "實際命中率偏離目標時拉回去的力道；0 = 純擲骰。");
        help("Humanization", "streaks", "手熱、手冷：一段時間連中或連空。");
        help("Humanization", "distance-penalty", "超過 distance-start 之後，每多一格扣幾個百分點。");
        help("Humanization", "strafe-penalty", "目標每橫移 0.1 格/tick 扣幾個百分點。");
        help("Humanization", "hurt-penalty", "剛被打的 hurt-ticks 內扣的百分點（逐漸恢復）。");
        help("Humanization", "max-hits-per-second", "每秒最多打中幾下（0 = 不限）。");
        help("Humanization", "miss-aim-off", "揮空方式的權重：瞄偏（那一 tick 視角真的偏出碰撞箱）。最像真人。");
        help("Humanization", "miss-swing-only", "權重：視角對準、只揮不打。");
        help("Humanization", "miss-skip", "權重：這一下不點。");
        help("Humanization", "aim-off-min", "瞄偏時越過碰撞箱邊緣的最小距離（格）。");
        help("Humanization", "miss-cooldown", "揮空後照原版 1.8 等 10 tick 才能再點。");
        help("Humanization", "reaction-new-min", "看到新目標到開始瞄準的反應時間（ms）。");
        help("Humanization", "tracking-noise", "瞄準時手的微抖（度），目標動越快抖越大。");
        help("Humanization", "overshoot-chance", "大角度轉頭時轉過頭再拉回的機率。");
        help("Humanization", "lapse-chance", "每秒短暫走神、停止跟隨目標的機率。");
        help("Humanization", "speed-sigma", "每 tick 轉頭速度的對數常態波動。");
        help("Humanization", "human-clicks", "aura 的點擊節奏改用 AutoClicker 的 Human。");
        help("Humanization", "show-stats", "畫面上顯示最近 30 秒的命中率、揮空方式、反應時間。");
        help("Velocity", "lag-ticks", "Delay：擊退（和之後的 transaction）延後幾 tick 才交給遊戲。伺服器看到的是 ping 短暫變高、擊退晚到，就像延遲。");
        help("Velocity", "lag-chance", "Delay：幾成的擊退會延後。");
        help("Velocity", "lag-explosions", "Delay：爆炸也一起延後。");
        help("Velocity", "lag-ping-budget", "Delay：ping 加延後不超過這個值（ms）；會自動縮短，ping 太高就不延後。0＝不限制。");
        help("Velocity", "lag-cooldown", "Delay：放出後隔多久（ms）才能再延後，連段時不會一直卡著。");
        help("Velocity", "lag-only-in-fight", "Delay：6 格內有其他玩家（不是 bot、不是隊友）才延後。");
        help("Velocity", "polar-counter-chance", "Polar：被擊退時，在這一 tick 移動之前疾跑反擊的機率（需要 Silent Aura 有目標，且沿著伺服器知道的角度在 3.0 內打得到）。原版的攻擊會讓你自己的速度少 40%。");
        help("Velocity", "polar-jump-chance", "Polar：在地上被擊退時，當下那一 tick 起跳（跳躍重置）的機率。");
        help("Velocity", "polar-both-chance", "Polar：兩種都能做時，兩種一起做的機率；否則只做其中一種。");
        help("Velocity", "polar-react-min", "Polar：反擊最少等幾 tick（0 = 被打的那一 tick）。");
        help("Velocity", "polar-react-max", "Polar：反擊最多等幾 tick。");
        help("Velocity", "polar-max-rate", "Polar：最近 10 次擊退中，最多處理這個比例。");
        help("Velocity", "polar-max-streak", "Polar：連續處理的次數會在這個數的一半到這個數之間斷掉。0 = 不限。");
        help("Velocity", "polar-min-interval", "Polar：兩次處理之間最短間隔（毫秒）。");
        help("Velocity", "polar-only-in-fight", "Polar：6 格內有其他玩家（不是 bot、不是隊友）才作用。");
        d("Wtap", "打中後真的放開 W 鍵再按回去（W-tap），由遊戲自己重置衝刺，下一下擊退更大。");
        help("Wtap", "chance", "打中後有多少機率 W-tap。");
        help("Wtap", "release-delay", "打中後幾毫秒放開 W（每次隨機 ±20%）。");
        help("Wtap", "re-press-delay", "W 放開多久再按回去（毫秒，每次隨機 ±20%）。");
        help("Wtap", "select-hits", "只在這一下打得出傷害時才 W-tap（對方大部分無敵時間已過）。");
        d("AutoGapple", "血量低於設定百分比時自動吃金蘋果。");
        d("AutoTool", "挖方塊時自動切到最適合的工具。");

        d("Blink", "暫時扣住自己送出的移動封包，之後以伺服器能接受的節奏放出（瞬移般的效果）。");
        help("Blink", "long-first", "LONG：結束時一次先放幾刻的移動，其餘慢慢放。Grim 18，NCP 80 以下。Intave 不能慢慢放：設 40 並且只扣 1 秒。");
        help("Blink", "long-per-tick", "LONG：之後每刻放幾個。追上之前要站著不動。");
        help("Blink", "long-seconds", "LONG：最多扣幾秒。Grim 最多 25，NCP 10，Intave 1。");
        help("Blink", "long-end", "LONG：關掉模組時，RELEASE = 照走過的路放出去，TAKE_BACK = 當作沒走，回到開始的地方。");
        d("Clutch", "被打下橋或走到虛空邊緣時，自動轉頭放方塊把自己接住。");
        help("Clutch", "hit-settle", "被打到後等這麼多 tick 再放方塊，讓擊退先生效。0 = 不等。");
        help("Clutch", "turn-random", "轉頭速度每 2～4 tick 隨機變化的幅度（%）：快來不及接時只會更快、不會更慢；往下看很陡時，左右也會輕微飄動。0 = 關。");
        help("Clutch", "snapback-style", "轉回原本視角的方式：Even＝平均分成幾 tick 轉回去（最後一 tick 剛好對準），Speed＝每 tick 固定轉幾度（舊的）。");
        help("Clutch", "snapback-ticks", "Even：分幾 tick 轉回原本的視角。");
        help("Clutch", "snapback-delay-random", "轉回視角前，再隨機多等 0 到這麼多 tick。");
        d("NoFall", "避免摔落傷害。");
        d("AntiVoid", "快掉進虛空時自動把你拉回或接住。");
        help("AntiVoid", "mode", "BLINK：送一個假位置讓伺服器拉你回來，會留下紀錄。TAKE_BACK：離開邊緣後的移動先不送，確定會掉下去就當作沒走出去，伺服器一直以為你站在邊緣。");
        help("AntiVoid", "take-back-ticks", "TAKE_BACK：最多扣幾刻才決定。Grim 用 18 以下，Intave 和 NCP 可以到 36。");
        d("AutoSwap", "方塊、投擲物、珍珠等用完時，自動換到同類物品的格子。");
        d("InvManager", "自動整理背包：穿最好的裝備、丟垃圾、把武器工具方塊放到固定格子。");
        d("Refill", "打開背包時，自動把湯或藥水補到快捷欄。");
        d("AntiAFK", "自動做一些小動作，避免被伺服器判定掛機踢出。");
        d("AntiFireball", "自動轉頭打掉飛向你的火球。");
        d("AutoAnduril", "定時切到 Andúril 劍拿速度效果，再切回原本的物品。");
        d("InventoryClicker", "在背包畫面按住滑鼠拖過格子時，自動快速點擊。");

        d("WallClimb", "抓牆和爬牆。按 W 貼著牆就掛住，再按空白鍵往上爬。掉出島外時貼著島的側面可以停住。Grim、Intave、NCP 會拉回。");
        help("WallClimb", "jump-height", "從牆上跳的高度，0.42 是原版，0.55 一次爬兩格。");
        help("WallClimb", "lean", "身體壓進牆裡多少（萬分之一格）。");
        help("WallClimb", "only-after-falling", "平常不作用，掉下去之後才抓牆。");
        help("WallClimb", "fall-first", "掉多少格之後才抓。");
        d("HighJump", "跳上兩格高的牆，不用方塊也不用藥水。按著方向鍵朝牆跳就好。在 Intave 和 Omni 測過；Grim、Hawk、NoCheatPlus 會拉回。");
        help("HighJump", "mode", "INTAVE：貼著牆跳就能上兩格。OMNI：要從大約兩格外助跑起跳，貼著牆跳會變成普通跳，因為它不准貼著牆升高。POLAR_UNTESTED：貼著牆跳，用別的客戶端在 Pika 上用過的高度；我們沒有 Polar 可以測。");
        help("HighJump", "only-walls", "開啟 = 先算普通跳上不上得去，上不去、而且跳高剛好上得去時才跳高，其他時候是普通跳。關閉 = 每一跳都跳高，比較容易被拉回。");
        help("HighJump", "no-notes", "INTAVE：讓 Intave 一筆紀錄都不留。可以連跳 2 次，之後每 10 秒 1 次，沒額度時是普通跳。關閉就不限次數，但會留下紀錄。");
        help("Fly", "water-landing", "FIREBALL_CHAIN、FALL_PUSH、STORED_KNOCKBACK、HAWK_LEAP：快捷欄有水桶時，快落地前自動算好落點倒水，落地不扣血。不保證一定成功：開著畫面（背包、聊天）時、落點不是完整方塊時倒不了水。沒有水桶的話，一般伺服器上 2 顆火焰彈落地扣 9 顆心，3 顆會摔死。地獄不能用。");
        help("Fly", "fall-safe", "先算血量夠不夠，落地會死的話就少疊幾次。快捷欄有水桶就不算落地的傷害。");
        help("Fly", "ncp-speed", "NCP_FLY：每一段第一格時間衝幾格，之後自己慢下來。3 = 平均每秒約 13 格，9 = 約 30 格。太快會來不及轉彎。");
        help("Fly", "ncp-packets", "NCP_FLY：停在空中時每格時間多送幾個空封包。2 = 停約 1 秒，1 = 約 1.5 秒，0 = 約 3 秒。");
        help("Fly", "probe-set", "PROBE：測哪一組。MOVES = 19 種移動（約 3 分鐘）；CLOCK = 時間和延遲，例如存時間、停止回應幾秒；PACKETS = 多送、亂送、換順序的封包，最容易被當成改過的客戶端，最後再測；BLOCKS = 放方塊和挖方塊；IDEAS = 17 個概念，每個都是反作弊可能理所當然相信的事，例如「誤差小就沒關係」「安靜就是網路差」「他可能在別的環境」；SWITCHES = 找 Disabler：做了某件事（切換快捷欄、開始挖、不回答確認、剛被拉回）之後，用物品全速跑、飄、加快時間會不會就不管了，要帶一把劍；LIMITS = 量尺：跳多高、跑多快、落多慢、時間加多少還不會被拉回，由小到大各量一次（約 2 分鐘），結果可以拿來調模組；PUSHES = 用自己的火焰彈測「先不回答確認」有沒有用，不用找朋友，約 1 分鐘：快捷欄放 8 顆火焰彈，滿血、吃飽，站在平地，前方留 14 格。每次會扣幾顆心，血不夠時會自己等回血再繼續；FOLLOW_UP = 追第一次在 Polar 上過關的那幾項能做到多大：用物品全速走 3 秒、邊全速走邊吃到吃完（伺服器說吃完才算過）、存時間之後 2 倍和 3 倍速、空中停 3 秒、不回答時空中跳、在空中來回飄 3 秒、飄 11 格再放一個方塊（看伺服器知不知道你在那裡），約 2 分鐘，要帶一把劍、方塊和食物（肚子要餓，或帶金蘋果），前方留 23 格；ALL = 全部，約 19 分鐘。");
        help("Fly", "probe-again", "PROBE：打開 = 把這一組在這個伺服器的進度清掉，從頭再測一次。清掉後會自己關回去。");
        help("Fly", "probe-odd-packets", "PROBE：連一般遊戲不可能送出的封包也測（PACKETS 大部分、SWITCHES 和 IDEAS 的一部分）。有些反作弊看到一次就封鎖，例如 Intave；只用不怕被封的帳號開。預設關閉，這些項目會跳過。");
        help("Fly", "probe-only", "PROBE：只測這一組裡的第幾項，測過的也會再測一次，0 = 全部。想再確認某一項時用。");
        help("Fly", "omni-speed", "OMNI_FLY：每刻幾格。1 = 每秒 20 格，2 = 每秒 40 格。");
        help("Fly", "omni-up", "OMNI_FLY：按空白鍵上升、按蹲下鍵下降的速度，每刻幾格。");
        help("Fly", "omni-kick-safe", "OMNI_FLY：伺服器會踢「浮空」的人時保持開啟。平飛 2 秒多之後會開始輕微上下起伏，大約 20 秒後會慢慢下降，要碰一下地面。伺服器不踢的話可以關掉，就能完全平飛。");
        help("Fly", "roof-speed", "NCP_LEAP：走出屋頂的那一步走幾格，之後每一步只會少一點。3 = 約 27 格，4 = 約 35 格，6 = 約 50 格，8 = 約 65 格，都是半秒多就飛完。太快會來不及轉彎。");
        help("Fly", "roof-build", "NCP_LEAP：頭上沒有東西時，自動用快捷欄的方塊在頭上放一塊當屋頂（旁邊沒有牆的話要 4 塊）。關閉 = 只用現成的屋頂，例如樹下、橋下、門口。");
        help("Fly", "ladder-launch", "HAWK_LEAP：離開梯子的那一步往上幾格。7 = 約 33 格遠、150 格高；4 = 約 20 格遠、63 格高；2 = 約 10 格遠、20 格高。上面有東西擋住就調低。");
        help("Fly", "ladder-build", "HAWK_LEAP：腳下沒有梯子時，自動用快捷欄的梯子在旁邊放一個再走進去，沒有牆的話會先放一塊方塊。旁邊要有兩格空地。關閉 = 只用現成的梯子或藤蔓。");
        help("Fly", "ladder-safe", "HAWK_LEAP：沒有水桶、會摔死的話就不起飛。");
        help("Fly", "ladder-time-bank", "HAWK_LEAP：先站著不動存幾刻，飛的時候快轉用掉。38 = 等 2 秒，6.5 秒的路 4.7 秒飛完。網路常常卡住的話調成 28。0 = 馬上起飛，不快轉。");
        help("Fly", "leap-speed", "OMNI_LEAP：被設定的那一刻走幾格。Omni 上 1.5 是上限，1.6 就會被拉回。別的伺服器可以從 0.4 慢慢往上試。");
        help("Fly", "leap-every", "OMNI_LEAP：隔幾刻加速一次，中間都是正常的跳躍。");
        help("Fly", "leap-boosts", "OMNI_LEAP：每一段弧線加速幾次。");
        help("Fly", "leap-lifts", "OMNI_LEAP：快掉下去時在空中再跳幾次。1 = 約 25 格；0 = 約 14 格，但隔 5 分鐘就能再用。");
        help("Fly", "leap-lift", "OMNI_LEAP：空中那一跳往上多快。0.29 以下 Omni 只給一半的分數，比較穩；0.5 可以飛到 30 格，但容易被拉回。");
        help("Fly", "leap-air-jumps", "INTAVE_LEAP：空中再跳幾次，每次約 5 格，會在 Intave 留一筆紀錄。5 次約 33 格。次數少一點，下次可以早點再用。");
        help("Fly", "time-bank", "FIREBALL_CHAIN、FALL_PUSH、STORED_KNOCKBACK、GRIM_TUNNEL、INTAVE_LEAP：站著不動時少送幾刻的移動封包，伺服器以為你卡了一下，起飛後就能快轉用掉，每一步還是正常的移動。Grim 用 18，Intave 可以到 45，0 = 不用。伺服器不收的話先調成 0 再試。");
        help("Fly", "flight-speed", "存下來的時間在空中用幾倍速用掉。用完就回到正常速度。");
        help("Fly", "fall-build", "FALL_PUSH：不用道具的飛行，平地就能用。快捷欄放方塊，站在邊緣，面向你要飛的方向打開：自動往上疊、往後退一格下來、落地再跳一下，重複這麼多次。疊完的柱子變成跑道，看到提示就沿著方塊往前跑，跳出去，快掉下去時會自動一個一個用掉。5 次以上每次疊 4 塊、扣半顆心，4 次以下每次疊 3 塊、扣一顆心，每次大約 2.3 秒。4 次大約飛 16 格，7 次 24 格，10 次 32 格。沿著方塊的方向（前後左右）面對著飛才會用這種疊法，後面要有「次數 + 1」格平地、上方 7 格是空的；斜的方向會改成往旁邊跳下。Omni 最多 3 次，Intave 最多 6 次（第一個推力扣超過大約 17 秒它就會記錄）。0 = 自己收集：從 3 格高的地方往要飛的方向跳下去（2 格不夠）。");
        help("Fly", "fall-pushes", "FALL_PUSH：最多存幾個推力。被人打到、火焰彈的推力也會一起存。模組名稱旁邊顯示存了幾個、大約能飛多遠、還剩幾秒。");
        help("Fly", "fall-max-hold", "FALL_PUSH：第一個推力最多存多久（毫秒）。存的時候別人看起來會停住。有些伺服器約 20 秒收不到回應就會斷線，那就調短、疊少一點。");
        help("Fly", "chain-pushes", "FIREBALL_CHAIN：站著先丟幾顆火焰彈，1 到 8，丟完才起飛，中途全在空中。每顆大約飛 16 格。起飛前按空白鍵 = 用已經丟好的直接飛。丟的時候可以轉頭、點滑鼠、按方向鍵，都不會影響；飛的時候 W、A、S、D 可以微調方向。摔傷會累加，3 顆約 14 顆心，落地前要有水、階梯，或那個伺服器沒有摔傷。");
        help("Fly", "chain-interval", "FIREBALL_CHAIN：兩顆之間至少隔多久（毫秒）。0 = 冷卻一結束就丟。");
        help("Fly", "chain-keep-direction", "FIREBALL_CHAIN：開啟 = 全部朝第一顆的方向飛。關閉 = 每顆朝你當時看的方向，可以轉彎飛。");
        help("Fly", "chain-pitch", "FIREBALL_CHAIN：往背後丟的角度。");
        help("Fly", "chain-max-hold", "FIREBALL_CHAIN：推力最多存多久（毫秒）。8 顆大約要 11000；太短會提早起飛。");
        help("Fly", "known-cooldown", "FIREBALL_CHAIN：等冷卻結束才丟。關閉 = 靠被拒絕自己學。");
        help("Fly", "fireball-cooldown", "FIREBALL_CHAIN：伺服器的火焰彈冷卻（毫秒）。");
        help("Fly", "chain-kick-safe", "FIREBALL_CHAIN：伺服器會踢浮空的人時保持開啟，會自動少丟（大約 5 顆）。關閉 = 照設定的顆數。");
        help("Fly", "chain-most-fall-damage", "FIREBALL_CHAIN：最多接受多少摔傷（一顆心 = 2），0 = 不管。會少丟幾顆，但至少會飛 1 顆，所以第一顆本身的摔傷擋不掉。");
        help("Fly", "chain-throws", "FIREBALL_CHAIN：關閉 = 自己不丟，等別的推力（TNT、你手丟的火焰彈），這時滑鼠和方向鍵都能照常用。丟完按空白鍵就起飛，或等一下會自己起飛。");
        d("Fly", "飛行。名字有 GRIM、INTAVE、NCP 的只給那種反作弊用；GHOST_BLOCK、STORED_KNOCKBACK 給 Grim；其他舊模式只適合沒有反作弊的伺服器。");
        help("Fly", "mode", "NCP_FLY：只給 2025 年 10 月以後的新版 NoCheatPlus，不用道具也不用推力，沒有時間上限。站在地上打開：會自己跳一下，在空中停約 1 秒，然後衝出去滑一段，再停 1 秒，一直重複。停的時候按哪個方向，下一段就往哪邊飛，用滑鼠轉；什麼都不按就停在空中，空白鍵往上，蹲下往下。半空關掉會再停最多 1 秒才落下，不會被拉回。從高處落地還是會摔傷。PROBE：不是飛行，是用來找出一個不認識的反作弊會放過什麼。站在平坦空曠的地面，前方留 8 格、其他三邊各留 3 格，打開後手不要動。它會一項一項做很小的怪動作，每項都告訴你過了、被拉回、還是被擋（過了 = 沒被拉回，反作弊還是可能偷偷記了一筆），最後的 result 那幾行就是結果。伺服器對每一項怎麼回覆、隔幾毫秒，都寫在 config/Atlas/probe-日期.txt。進度會自動存：被打斷、換場、被踢或關掉遊戲都沒關係，回到同一個伺服器再打開，就從沒測完的那一項接著做，寫進同一個檔案。開聊天或背包會先暫停，關掉後繼續；測到一半被人打到，那一項會重做。快捷欄放一疊羊毛、幾個梯子、水桶、劍，缺的會先略過，下次帶了再打開就會補測。水那一項放在最後，測完會把水收回來。每一項都可能在反作弊留下紀錄，請用不怕被封的帳號。OMNI_FLY：只給 Omni，不用推力也不用道具，想飛多久就飛多久。站在地上打開，等一下就會升起來；W、A、S、D 移動，空白鍵上升，蹲下鍵下降，不按就停在空中，落地自動關閉，不會摔傷。一定要從地上開始，在空中打開沒有用。伺服器的主控台會一直出現「moved too quickly」，管理員看得到。NCP_LEAP：只給 2022 年 4 月到 9 月之間的 NoCheatPlus，不用推力；更舊和更新的都會在第一步拉回，人會掉下去，先在平地試一次。從屋頂下面跑出來那一步特別快，伺服器會讓你帶著那個速度跳出去，約 35 格、半秒多。打開就好：頭上沒東西會自己用方塊蓋一塊，然後自己跑、自己跳。屋頂外面還要有一格地面。用滑鼠轉彎，A、D 也能偏，按 S 煞車（煞車後速度就沒了），落地時按著空白鍵會用剩下的速度再跳一次。HAWK_LEAP：只給 Hawk，不用推力。站在梯子裡往上彈，再自由落下，約 33 格，W、A、S、D、滑鼠都照常用。打開就好：會自己放梯子，等 2 秒後起飛。飛得很高，快捷欄一定要有水桶，會自動倒水落地。INTAVE_LEAP：只給 Intave，不用推力也不用道具。站在邊緣 3 格內打開，會先站著不動存時間，再自己跑出去，空中再跳 5 次，約 33 格。用滑鼠轉彎，A、D 和蹲下沒有作用，按 S 煞車。飛完要走動約 65 秒才能再飛一次，站著不動不算，時間不到不會起飛。OMNI_LEAP：只給 Omni，不用推力也不用道具，跑到邊緣自己跳，約 25 格、1 秒。Omni 會記得，進伺服器後大約只能用一次；延遲抖動大的時候大約一半會被拉回。GRIM_TUNNEL：Grim 最快，每秒約 8 格。站在地上開，按 W 就飛，轉視角可以慢慢轉彎，不耗方塊；要有一組方塊和一格空格或劍，落在真的地面上放開 W 就結束，前面有東西擋住也會自己結束。GRIM：跳起來就停在空中，有 Punch 弓和箭時按 W、A、S、D 自己射自己往前飛，每箭約扣半顆心；按住跳躍上升、蹲下下降。GHOST_BLOCK：走在看不見的方塊上，可以往上爬。STORED_KNOCKBACK：先挨打存擊退，跳出去再用掉。GRIM_RESPAWN：伺服器讓你飛、再收回的那一刻（床戰復活倒數、二段跳），一口氣衝出約 100 到 150 格。INTAVE_RESPAWN：死掉復活後最多 35 秒可以自由飛，W、A、S、D、跳躍、蹲下控制，結束前要先落地；飛行被收回時也能用。INTAVE_GAP：直直跑向 10 格以內的空隙就會自己跨過去，快捷欄要有一格只放 1 塊方塊，另一格放一組。PUSH：被火焰彈、TNT 強推之後飛幾秒，給 LightAntiCheat 這類。HOVER：在空中停住不動。NCP_GLIDE（實驗）：只給 2022 年左右的舊版 NoCheatPlus，較新的會馬上拉回；連跳加慢慢下滑，從高處跳出去用。");
        help("Fly", "punch-bow-only", "GRIM：開啟 = 只用有 Punch 附魔的弓。關閉 = 什麼弓都射，但沒有 Punch 的箭會往隨機方向推，不能控制方向。");
        help("Fly", "tunnel-turn", "GRIM_TUNNEL：每刻最多轉幾度。4 度時快速甩視角也不會斷；6 度轉得快，但甩太快偶爾會被拉回。");
        help("Fly", "window-step", "GRIM_RESPAWN：每一刻衝幾格；延遲不穩時調成 5。");
        help("Fly", "window-seconds", "INTAVE_RESPAWN：最多飛幾秒。死亡復活後可到 35 秒，飛行被收回的那種不要超過 25 秒。");
        help("Fly", "window-speed", "INTAVE_RESPAWN：死亡復活後的飛行速度，每一刻幾格；1.5 = 每秒 30 格，太快會飛出載入的範圍。");
        help("Fly", "window-kick-safe", "INTAVE_RESPAWN：伺服器會踢「浮空」時保持開啟，會自動慢慢下降。");
        help("Fly", "push-step", "PUSH：每一刻幾格，1.0 = 每秒 20 格。");
        help("Fly", "push-ticks", "PUSH：最多飛幾刻，延遲 400 以上用 70。");
        help("Fly", "hover-for", "HOVER：給哪種反作弊。GRIM 最久 45 秒，INTAVE 38 秒，NCP 4 秒。");
        help("Fly", "ghost-anywhere", "GHOST_BLOCK：開啟 = 只給 Grim 用，任何地方都能走，畫面慢約一秒，不限時間。打開後第一個方塊放好之前，會讓你停在邊緣不掉下去；方塊不會真的用掉，但手上至少要有 2 個，只有 1 個時大約一半會被拉回。關閉 = 之前的做法，只能在「不能放方塊」的地方用，最久 40 秒，期間畫面會定格；在 Intave 約 7 格就會被拉回，那邊請用 INTAVE_GAP。");
        help("Fly", "max-pushes", "STORED_KNOCKBACK：最多存幾下擊退；存滿後再被打，會先吃下最早的那一下。有的反作弊存太多會把後面的作廢，發現後在那個伺服器會自動少存。");
        help("Fly", "max-hold", "STORED_KNOCKBACK：一下擊退最久存幾毫秒，超過就直接吃下去。");
        d("Speed", "加快移動速度。");
        help("Speed", "mode", "own-ceiling：按住前進跑，自己在頭上放方塊再連跳，每秒約 9 格；要一組以上方塊，10 秒約用 90 到 125 塊，Grim 和 Intave 都能用。sneak-pulse：只給 Intave，每秒約 10 格，不用方塊，要朝東西南北正方向跑（差 8 度以內），偏了就只是普通連跳。low-ceiling：在兩格高的通道裡自動連跳，每秒約 9.7 格。ncp-limit（實驗）：只給 2022 年左右的舊版 NoCheatPlus，較新的會馬上拉回；貼著它的上限連跳，每秒約 7.3 格，開 ncp-timer 約 8 格。push-hop：被火焰彈或 TNT 強推之後快跑幾秒，給 LightAntiCheat 這類。chest-side：只給 Grim，緊貼著一排箱子或鐵砧跑時每秒約 11 格。strafe：在空中可以馬上轉向，只給 NoCheatPlus 這類。");
        help("Speed", "ceiling-blocks", "own-ceiling：一次最多用幾塊方塊，放開方向鍵後重新計算。");
        help("Speed", "ceiling-ghost", "own-ceiling：只給 Grim。用伺服器看不到的方塊，不消耗；要一組方塊和一格空格或劍，畫面慢約半秒。");
        help("Speed", "ncp-timer", "ncp-limit：遊戲加快 8.7%，是 NoCheatPlus 能接受的上限。");
        help("Speed", "push-speed", "push-hop：每一刻幾格，0.7 = 每秒 14 格。");
        help("Speed", "keep-potion", "速度藥水快結束時，再多留幾秒（0 = 不用）。這幾秒其他人在畫面上不會動，只適合趕路；被打或鎖定目標時會自動停。Grim 最多 17 秒。");
        d("LongJump", "跳得更遠。");
        help("LongJump", "mode", "GRIM_FIREBALL：只給 Grim，丟一顆火焰彈，把推力重複用好幾次，約 25 到 45 格；太高會自動少用幾次，落地仍可能扣 6 顆心，血量不夠就不會起飛，窄橋上不要用。GRIM_COPY：只給 Grim，不用道具，跑起來再開，約 11 格。INTAVE_JUMP：只給 Intave，不用道具，跑著開，會先助跑再跳約 10 格，約 33 秒才能再跳滿。INTAVE_FIREBALL：只給 Intave，火焰彈加上面那招，約 23 格。FIREBALL_PLAIN：往身後丟火焰彈順勢飛，不改移動，什麼反作弊都能用。FIREBALL_DRAG：同樣丟火焰彈，速度掉得比較慢，約 18 格，給 NoCheatPlus、LightAntiCheat 這類。NCP_FIREBALL：只給舊版 NoCheatPlus，跑到邊緣自己回頭丟火焰彈起跳，約 26 格。NCP_JUMP（實驗）：舊版 NoCheatPlus，不用道具，比原版多跳約 1 格。NCP_BOW：只給舊版 NoCheatPlus，站著對自己射幾箭，再一次飛出去，8 箭約 48 格。");
        help("LongJump", "copies", "GRIM_FIREBALL、GRIM_COPY：重複幾次，越多越遠。會踢浮空的伺服器不要超過 6。");
        help("LongJump", "run-up", "INTAVE_JUMP：先助跑三跳再起跳，要朝東西南北正方向。關閉 = 馬上跳，約 8 格。");
        help("LongJump", "air-jumps", "INTAVE_JUMP、INTAVE_FIREBALL：在空中再跳幾次，6 次約 47 到 51 格。每次會在 Intave 留一筆小紀錄，所以預設 0。");
        help("LongJump", "bow-shots", "NCP_BOW：射幾箭，越多越遠，也扣越多血。");
        help("LongJump", "bow-min-health", "NCP_BOW：血量低於這個值就停止射，直接起飛。");
        d("Jesus", "可以在水面上行走。");
        d("NoSlow", "使用物品（格擋、吃東西、拉弓）時不減速。");
        help("NoSlow", "HW Open Hurt", "Hit-Window：在來回延遲之外再提前幾個 hurtTime 舉劍；舉劍時機 = 這個值 + ping 換算的 tick，讓下一刀能打到時劍剛好舉著。");
        help("NoSlow", "HW Ping Aware", "Hit-Window：依你的來回延遲提早舉劍（伺服器晚這麼久才收到）。");
        help("NoSlow", "HW Hold", "Hit-Window：每次在伺服器上舉劍幾 tick；被打中就立刻放下。只有這幾 tick 會照原版減速。");
        help("NoSlow", "HW Guard", "Hit-Window：還沒被打之前，附近有敵人面向你時，短暫舉劍防第一刀。");
        help("NoSlow", "HW Guard Range", "Hit-Window：那個敵人要多近才算。");
        help("NoSlow", "HW Log", "Hit-Window：每次舉劍和每一刀有沒有擋到，寫進 config/Atlas/noslow-*.txt。");
        help("NoSlow", "HW Aura Blocks", "Hit-Window：也接管 aura 或 AutoBlock 舉的劍（Silent Aura 的 AutoBlocking、AutoBlock 模式），不只你自己按右鍵的格擋。");
        help("NoSlow", "HW Priority", "Hit-Window 接管 Silent Aura 的格擋時誰讓誰：Hit = 只有 aura 下一下至少 3 tick 後才舉劍，並在出手前一 tick 放下（不耽誤出手）；Block = 舉劍時 aura 先不出手。");
        help("NoSlow", "NG Timing", "Reuse／Switch 送封包的時機：PreAndPost＝移動封包前放開、之後再用；Pre／Post＝都在那一邊送。");
        help("NoSlow", "NG Blink MaxTicks", "Blink 格擋時最多把移動封包扣住幾個 tick，到了就先送出去。");
        help("NoSlow", "Sword Mode", "格擋時的模式。Grim-Lock：只給 Grim 用，完全不減速。NCP-Hop（實驗）：只給舊版 NoCheatPlus，舉著劍連跳，每秒約 3.3 格（原版 0.9）。Intave-Resync：只給 Intave 用，按一次右鍵就把劍一直舉著，開頭慢約一次來回延遲，之後全速，可以邊舉邊打、邊跑邊跳。Grim-Alternate（新）：一個 tick 全速、下一個 tick 照原版減速，交替進行，不送任何封包也不扣封包。Grim 只在連續兩個 tick 速度不對才判定 NoSlow，所以交替不會被抓；速度約為正常的 60%（原版只有 20%）。這個模式不吃 Motion 設定：Grim 的 Simulation 只模擬「全速」和「原版減速」兩種，中間值每個 tick 都會被 Simulation 抓。");
        help("NoSlow", "Guard Hold", "Intave-Resync：最後一次按右鍵、打人或被打之後，隔多久（毫秒）才把劍放下。");
        help("NoSlow", "Food Mode", "吃東西、喝藥水時的模式。Grim-Lock：同劍的說明。Intave-Resync：只給 Intave 用，開頭慢約一次來回延遲，之後全速。Grim-Alternate：同劍的說明，全速和減速 tick 交替。");
        help("NoSlow", "Bow Mode", "拉弓時的模式。Grim-Lock：同劍的說明。Intave-Resync：同吃東西的說明。Grim-Alternate：同劍的說明，全速和減速 tick 交替。");
        help("HUD", "hud-theme", "所有 HUD 的外觀。JELLO：LiquidBounce JelloBounce 主題（黑 45%、柔和陰影、圓角卡片、模組清單貼齊）。CLASSIC：各 HUD 原本的畫法。");

        help("HUD", "blur", "背景模糊。手機安全模式（Client Settings > Performance > mobile-safe，手機 gl4es / Krypton Wrapper 自動開啟）下不畫。");
        help("HUD", "glow", "背景光暈。手機安全模式下不畫。");

        help("HUD", "interface", "模組清單的畫法。ATLAS：原本的清單（hud-theme 決定 JELLO 或 CLASSIC）。CREIDA：Creida 的清單。CUSTOM：照「自訂模組清單」的設定畫，先選現成樣式再細調。");
        help("HUD", "list-style", "現成樣式：一次設定背景、線條、圓角、間距、文字顏色和模糊。自己改了其中一項就顯示 CUSTOM（或剛好相同的樣式）；顏色、排序、動畫和光暈不受影響。");
        help("HUD", "list-color", "每一列的顏色。HUD：跟 HUD 的顏色；THEME：跟 Theme 模組；STATIC 單色；GRADIENT 兩色、TRIPLE 三色、PALETTE 四色循環；RAINBOW；ASTOLFO；PULSE 整個清單一起變；FADE 單色明暗；CATEGORY 依模組分類；RANDOM 每個模組固定一色。");
        help("HUD", "list-speed", "顏色流動的速度。負數往上流，0 不動。");
        help("HUD", "list-spread", "相鄰兩列的顏色差多少。");
        help("HUD", "list-text", "模組名稱的顏色。COLOR：該列的顏色。DARK：給整列填色的樣式（SOLID）。");
        help("HUD", "list-suffix", "名稱後面模式文字的顏色。DIM：名稱顏色的淡色。");
        help("HUD", "list-background", "背景。ROW：每列一塊。BLOCK：整個清單一塊。");
        help("HUD", "list-bg-tint", "背景混入該列顏色的比例；100% 就是整列填滿顏色。");
        help("HUD", "list-corners", "圓角。OUTER：只圓突出來的角（階梯狀）。EACH：每列四角都圓。");
        help("HUD", "list-bar", "線條。SIDE：貼螢幕邊的側條。INNER：列的另一端。CAP：第一列外側。UNDERLINE：每列底線。OUTLINE：整個清單的外框。");
        help("HUD", "list-gap", "列與列的間距；大於 0 時每列分開。");
        help("HUD", "list-sort", "排序。WIDTH：最寬在前。WIDTH_REVERSED：最窄在前。ALPHABET：字母。CATEGORY：依分類。NONE：照模組順序。");
        help("HUD", "list-animation", "模組開關時的動畫：滑入滑出、淡入淡出、兩者或沒有。");
        help("HUD", "list-blur", "背景後面的畫面模糊。手機安全模式下不畫。");
        help("HUD", "list-glow", "每列發出自己顏色的光暈。手機安全模式下不畫。");
        help("HUD", "list-color-1", "第一個顏色。STATIC、GRADIENT、TRIPLE、PALETTE、PULSE、FADE 用。");
        help("HUD", "list-color-2", "第二個顏色。GRADIENT、TRIPLE、PALETTE、PULSE 用。");
        help("HUD", "list-color-3", "第三個顏色。TRIPLE、PALETTE 用。");
        help("HUD", "list-color-4", "第四個顏色。PALETTE 用。");
        help("HUD", "list-saturation", "列顏色的飽和度；0% 是灰色。HUD、THEME 顏色有自己的設定。");
        help("HUD", "list-brightness", "列顏色的亮度。HUD、THEME 顏色有自己的設定。");
        help("HUD", "list-text-shadow", "文字下面的陰影。DARK 文字不畫陰影。");
        help("HUD", "list-bg-color", "背景的顏色。");
        help("HUD", "list-bg-opacity", "背景的不透明度。");
        help("HUD", "list-radius", "圓角的大小；不會超過列高的一半。");
        help("HUD", "list-bar-width", "線條的粗細。");
        help("HUD", "list-pad-x", "文字左右留的空間。");
        help("HUD", "list-pad-y", "文字上下留的空間；決定列的高度。");
        help("HUD", "list-anim-time", "一列出現或消失要幾秒。");
        help("HUD", "list-blur-size", "模糊的程度。");
        help("HUD", "list-glow-strength", "光暈有多亮。");
        help("HUD", "list-glow-size", "光暈擴散多遠。");
        help("Theme", "next-theme-key", "按下就換到下一個存好的主題（Theme 視窗 Saved 裡的，依字母順序）。也可以用 .theme next。");
        help("Theme", "previous-theme-key", "按下就換到上一個存好的主題。也可以用 .theme prev。");
        help("ESP", "mode", "畫法。OUTLINE 用著色器和額外畫面緩衝；手機安全模式（Client Settings > Performance > mobile-safe）下改畫 3D 框。");
        d("NoDelay", "移除各種延遲：攻擊、點擊、跳躍。");
        d("MLG", "墜落時用水或梯子自救。");
        d("BlockESP", "標出箱子、床或自訂方塊的位置。");
        d("NoItemRelease", "放開右鍵時不送出「停止使用物品」封包，伺服器仍當你在使用；本機照常停止。照 Slinky 的做法：看實際送出的封包，使用物品後的下一個放開封包不送。");
        d("FastAccel", "起步更快：在地上時，把速度往「按著這些鍵最後會達到的速度」推近一部分。不會超過正常按鍵能到的速度，只是更快到。（來源：Slinky）");
        help("FastAccel", "boost", "每 tick 把剩下的差距補上多少。0% = 原版，100% = 一步到位。");
        help("FastAccel", "require-not-damaged", "受傷（擊退中）時不作用。");
        help("FastAccel", "require-weapon", "只在拿著劍或斧時作用。");
        d("InstantStop", "放開 W 時立刻停下：在地上放開前進鍵的那一 tick，自動點一下後退（或後左／後右）把剩下的速度抵銷，下一 tick 還給你。（來源：Slinky）");
        d("NullMove", "相反方向鍵以最新按的為準（snap tap）：按著 A 再按 D 會往右走，不會停住；放開 D 若還按著 A 就回到往左。W/S 也一樣。（來源：Slinky）");
        d("Pointers", "準心周圍的箭頭，指向附近玩家所在的方向；可依距離、名牌顏色或自訂顏色上色，3D 模式會隨你的俯仰角傾斜。（來源：Slinky）");
        help("Pointers", "range", "多遠內的玩家才顯示箭頭（格）。");
        help("Pointers", "ignore-within-fov", "在準心這個角度內的玩家不顯示（已經看得到的人）。0 = 全部顯示。");
        help("Pointers", "hide-friendlies", "不顯示好友和隊友。");
        help("Pointers", "style", "2D：平面圓圈。3D：圓圈像平放在地上，隨你的視角傾斜。");
        help("Pointers", "colors", "Distance：近的用近色、遠的用遠色、中間漸變。Name tag：用對方名牌（隊伍）顏色。Manual：敵人／友方各一色。");
        help("Pointers", "near", "Distance 模式：這個距離內是近色。");
        help("Pointers", "far", "Distance 模式：這個距離外是遠色。");
        help("Pointers", "scale", "箭頭大小。");
        help("Pointers", "radius", "圓圈半徑。");
        help("Pointers", "distance-radius", "越遠的人箭頭離準心越遠。");
        d("TellyRecorder", "錄製真人的數據（模組名稱：Recorder）：疊橋和打架。錄下真人怎麼疊橋（Telly），之後用來讓 Speed Telly 更像真人。開著就會錄，關掉就存檔，檔案在 config/Atlas/recordings。會錄你自己（視角、位置、按鍵、放方塊；開著 Scaffold、Clutch 或 BridgeAssist 的 tick 會標記起來；BridgeAssist 只會自動蹲，不影響視角和點擊，所以開著它錄也可以用；AimAssist、Silent Aura 的 Legit／LockView 轉頭等會自己動視角的功能開著時也會標記，那些 tick 不會拿來用）和附近的其他玩家（伺服器傳來的原始視角和位置，以及他們腳下出現的方塊）。資料只存在你電腦裡；其他玩家只記成編號，不記名字、UUID 或伺服器位址。");
        help("TellyRecorder", "record-self", "錄你自己。錄的時候請關掉 Scaffold 和 Clutch，自己疊；BridgeAssist 可以開。");
        help("TellyRecorder", "record-others", "錄附近的其他玩家。");
        help("TellyRecorder", "range", "多遠內的玩家才錄（格）。");
        help("TellyRecorder", "only-bridging", "只錄正在疊橋的人：他們腳下出現方塊前 2 秒到最後一個方塊後 3 秒。關掉就錄範圍內所有人。");
        help("TellyRecorder", "max-file-mb", "檔案到這個大小就自動停止。");
        help("TellyRecorder", "record-combat", "打架時另外存一個 aim-時間.csv：敵人在 combat-range 內時，每個 tick 記錄你的視角、你看得最接近的那個敵人、你的準星離他身體中心差幾度、兩邊的位置、受傷時間，以及你這個 tick 揮了幾下、打到幾下。這是訓練 ML 轉頭用的數據。");
        help("TellyRecorder", "combat-range", "敵人在幾格內才算在打架、開始記錄。");
        help("TellyRecorder", "record-hand", "另外存一個 hand-時間.csv，給 HumanAura 學你的手：敵人在 combat-range 內時，每個 tick 記錄你看到的敵人位置和你的視角。停止錄製時會說錄到多少、夠不夠。檔案只留在你的電腦。");
        help("TellyRecorder", "clean-recording", "開始錄的時候，自動關掉所有會讓數據不是你自己手的模組（會動視角、改點擊、扣或延遲封包、改戰鬥走位、透視玩家的），停止錄的時候再打開回來。錄的時候如果又開了其中一個，那些 tick 會被標記。");
        d("PingFix", "延遲類功能扣住封包時，Keep-Alive 封包照常立刻送出／處理，Tab 顯示的 ping 維持你的真實 ping，不會跟著暴增。會讓 PingSpoof 和 Disabler 扣不住 Keep-Alive。（來源：Slinky）");
        d("ItemUseFix", "挖方塊時也能使用物品（吃東西、舉劍、丟東西）：原版挖方塊時右鍵會被忽略。（來源：Slinky）");
        help("KeepSprint", "motion-min", "打中人時保留多少速度（%，每下從 min～max 之間隨機）。100＝完全不減速，60＝原版。參考 LiquidBounce NextGen。");
        help("KeepSprint", "motion-max", "同上，範圍的上限。");
        help("KeepSprint", "motion-when-hurt-min", "自己在被打狀態（hurt-time 範圍內）時，打中人保留多少速度（%）。");
        help("KeepSprint", "motion-when-hurt-max", "同上，範圍的上限。");
        help("KeepSprint", "hurt-time-min", "自己的受傷 tick 在這個範圍內時，改用 motion-when-hurt。");
        help("KeepSprint", "hurt-time-max", "同上，範圍的上限。");
        help("KeepSprint", "chance", "KeepSprint 生效的機率；沒生效的那一下就是原版（減速、斷衝刺）。");
        help("KeepSprint", "hit-control", "進階：打中人的那個 tick 額外調整速度與衝刺（下面幾個 Hit 選項）。預設關；舊版這段每個 tick 都在跑，會一直減速、斷衝刺。");
        help("NoItemRelease", "safe-release", "一移動或疾跑，就在該 tick 的移動封包前補送放開封包（避免 Grim NoSlow）；預設關閉，照 Slinky 一直不送。");
        help("NoItemRelease", "mode", "SWORD：只擋劍的放開（預設，同 Slinky）。CONSUMABLE：只擋食物、藥水等。ALL：兩者都擋。弓和釣竿永遠不擋。");
        help("NoItemRelease", "let-module-releases", "開：其他模組刻意送的放開（Silent Aura 打之前放下劍、NoSlow）照常送出，只擋你自己放開右鍵的那個。關：全部都擋，完全照 Slinky。");
        d("NoJumpDelay", "移除連續跳躍之間的延遲。");
        d("SafeWalk", "走到方塊邊緣時不會掉下去（像一直按著潛行）。");
        d("Eagle", "BridgeAssist：走到邊緣時自動潛行，用來後退搭橋（原名 Eagle）。");
        d("InvWalk", "開著背包或選單時也能移動。");
        d("TargetStrafe", "繞著目標轉圈移動。");
        d("MoveFix", "靜默轉頭時修正移動方向，讓移動跟伺服器看到的視角一致。");
        d("Stasis", "短暫凍結自己的動量，之後再放開。");
        d("Timer", "改變遊戲時鐘速度（整體加速或減速）。");

        d("Scaffold", "自動在腳下放方塊搭橋，支援疊高（tower）、保持高度與多種轉頭模式。");
        d("AutoBlockIn", "自動用方塊把自己圍起來：先圍身體一圈，再補屋頂。");
        d("SpeedBlocker", "在衝向你的敵人腳前放方塊，撞掉它的衝刺動量，方便起手連擊；棍戰也好用。");
        help("SpeedBlocker", "lead", "在 ping 算出的時機之外再多提前幾 tick；方塊常常晚一步就調高。");
        help("SpeedBlocker", "lead-ping", "照你的 ping 算時機：你看到的對方位置晚了半個來回，方塊送到伺服器又要半個來回，所以選對方在那之後才會踩到的格子（再加 lead）。關掉就是一 tick 加 lead。");
        help("SpeedBlocker", "contact-ticks", "往前預測幾 tick 的路線；比這更遠的人先不擋。");
        help("SpeedBlocker", "blocks-per-run", "每次對方衝過來最多放幾格（DOUBLE 是幾組兩格）；放完之後，那個人停下來前不再放。");
        help("SpeedBlocker", "record-runs", "記錄預測準不準：附近每個在移動的玩家先預測、之後對照他實際跑到哪，寫進 config/Atlas/speedblock-runs-*.csv。關掉時在聊天欄顯示平均誤差（跟直線預測比）。");
        help("SpeedBlocker", "trigger", "Auto：有人衝過來就自動擋。Press：按一下 press-key 立刻擋住衝過來的人，被繞過就再放，直到對方進到 stop-distance 內或 press-time 用完；按住會一直有效。");
        help("SpeedBlocker", "press-key", "Press 模式：按下就開始擋的按鍵（預設 R）。");
        help("SpeedBlocker", "press-time", "Press 模式：按一下之後有效幾秒（從放開按鍵算起）。");
        help("SpeedBlocker", "stop-distance", "Press 模式：對方離你小於這個距離（格）就不再放，那時方塊已經來不及擋。");
        help("SpeedBlocker", "show-plan", "畫出附近每個在移動的玩家預測會跑的路線（灰點）、被選中的目標路線（黃點）和要放方塊的格子（藍框）。");
        help("AutoBlockIn", "debug", "開發用：把每一步的判斷寫進 config/Atlas/placedebug-*.txt（背景寫入，不影響 fps）。平常不用開。");
        help("AutoBlockIn", "debug-chat", "debug 時也印到聊天欄（每秒最多 4 行）。裝了聊天相關模組時很吃 fps，只在需要即時看時才開。");
        d("AutoBedDef", "自動在自己的床周圍放方塊防守。");
        help("AutoBedDef", "own-bed-only", "只守這個世界裡第一張找到的床（你出生在它旁邊）。關掉：守最近的床，敵人的也算。");
        help("AutoBedDef", "wool-only", "只用羊毛。關掉：沒有羊毛時用任何完整的實心方塊。");
        d("AutoHeadHitter", "跳躍時頭頂碰到方塊會自動調整，維持頂頭跳加速。");
        d("BedNuker", "自動挖附近敵方的床（可以先挖外圍的保護方塊）。");
        help("BedNuker", "outside-first", "從外面開始挖：一層一層挖你和床之間最先擋住的方塊，直到床露出來。關掉時挖貼著床、最好挖的那塊。");
        d("ChestAura", "自動打開附近的箱子。");
        d("ChestStealer", "打開箱子時自動把有用的東西拿走。");
        d("FastPlace", "加快放方塊的速度。");
        help("FastPlace", "skip-landing", "往下掉、下一刻就要踩上去時，不把方塊疊在剛放好 1 tick 的方塊上：這種方塊伺服器最常拒絕，拒絕後你會被拉回。你會踩在下面那塊，矮一格。其他時候照樣全速放。");
        help("FastPlace", "landing-steps", "往前看幾步會不會踩到。1 只擋會被拒絕的；2 連伺服器還沒放好的也擋，比較不會被拉回；數字越大略過越多。");
        help("FastPlace", "air-delay", "在空中時每塊方塊隔幾 tick。1 最快，跳著往下放可以放最多。");
        help("FastPlace", "walk-out", "被拉回到方塊裡時先不讓你跳，自動走到旁邊有地板的空位。按著跳會一直被拉回去，所以才會卡住。");
        d("SpeedMine", "加快挖方塊。BreakSpeed：工具原本的挖掘速度乘上 multiplier（1.4 約快 40%）。FinishEarly：挖到一定進度就提早完成，speed 100% 是原版伺服器能接受的最快（原版時間的 70%）。Intave、Grim、NCP：照那種反作弊的規則自己挖，按住左鍵對著方塊就好；Intave 和 Grim 會兩塊一起挖。準心在人身上時不會挖。");
        help("SpeedMine", "silent-look", "Intave、Grim、NCP：準心移開後，自動接著挖旁邊同種的方塊；只有伺服器看到你轉頭，畫面不會動。關閉 = 只挖準心對著的。");
        help("SpeedMine", "two-blocks", "Intave、Grim：讓伺服器在背景同時挖第二塊。");
        help("SpeedMine", "next-blocks", "PATH：挖隧道用，只挖擋路的，邊走邊挖時不會挖到地板和天花板。TOUCHING：挖牆、挖床的防禦用，碰到的同種方塊都挖。");
        help("SpeedMine", "max-turn", "旁邊的方塊最多轉幾度去挖。");
        help("SpeedMine", "hole-delay", "Intave：挖掉後晚幾刻才在畫面上消失。0 最快，但走進洞裡偶爾會被小拉回。");
        help("SpeedMine", "margin", "Intave、Grim、NCP：比最快的時間晚幾刻完成；延遲不穩、方塊常常彈回來時調高。");

        d("ESP", "在其他玩家身上畫外框或光暈，隔牆也看得到。");
        d("Chams", "隔牆顯示玩家模型。");
        d("NameTags", "放大並強化名牌：顯示血量、距離、裝備與附魔。");
        d("Tracers", "從畫面中央畫線指向其他玩家。");
        d("TargetESP", "在目前的攻擊目標身上畫標記。");
        d("TargetHUD", "顯示目前目標的資訊面板（血量、頭像等）。");
        d("ItemESP", "標出地上掉落的物品（綠寶石、鑽石、金、鐵）。");
        d("ChestESP", "標出箱子、陷阱箱和終界箱的位置。");
        d("BedESP", "標出床的位置。");
        d("Xray", "透視方塊，標出礦物和指定方塊。");
        d("ViewClip", "第三人稱視角時鏡頭可以穿過方塊。");
        d("Trajectories", "顯示弓箭、投擲物、珍珠的預測軌跡。");
        d("BlockOverlay", "強化準心指著的方塊外框。");
        d("BreakProgress", "顯示方塊被挖的進度。");
        d("Indicators", "在畫面邊緣提示飛向你的火球、珍珠、箭等投擲物。");
        d("Radar", "小地圖雷達，顯示附近玩家的方向與距離。");
        d("TeamHealthDisplay", "顯示隊友或敵人的血量。");
        d("RenderFixes", "較現代的聊天框與計分板外觀（圓角、可移動）。");
        help("RenderFixes", "shader", "聊天框、計分板、快捷欄等的模糊背景。只有這個模組開著時才看這個設定；模組關掉時模糊照常。");
        help("RenderFixes", "fast-blur", "模糊與光暈只計算每個元件蓋住的那一塊（加上模糊會讀到的範圍），而不是整個螢幕。看起來完全一樣，顯示卡的工作少很多。關掉 = 舊的整個螢幕算法，用來比較，或萬一哪裡顯示不對時。.perf compare 會自動比較兩者。");
        help("RenderFixes", "gpu-timing", "量測顯示卡花在每一格畫面、Atlas 2D/3D 與每個模糊、光暈上的時間（每 4 格量一次，從不等待顯示卡），寫進 perf log、Bug 回報和 .perf。關掉 = 完全不量。模組關掉時也有效。");
        help("RenderFixes", "effects", "Atlas 在遊戲中的模糊與光暈（HUD、快捷欄、目標 HUD、聊天框、計分板）。Auto：開著，但畫著它們時遊戲連續 15 秒低於 30 FPS，這次遊戲就自動關掉，並提示一次。Full：一直開。Lite：一直關。模組關掉時也有效；ClickGUI 和選單不受影響。");
        d("AntiDebuff", "移除失明、反胃等畫面效果。");

        d("AntiBot", "辨識伺服器的假人（NPC、反作弊機器人），讓其他模組略過它們。");
        d("TargetFilter", "統一判斷「誰算目標」（好友、隊友、假人、隱身、距離），給戰鬥與延遲類模組共用。");
        d("MCF", "中鍵點玩家加入或移除好友。");
        d("NickHider", "隱藏自己的名字（聊天、計分板、等級）。");
        d("TimerBurst", "預測多跑幾個 tick 能讓對手進入攻擊範圍、而對手打不到你時，在一幀內連跑這些 tick，之後凍結到時間還清（balance），伺服器看到的平均速度不變。");
        d("TimerBurstV2", "分階段的計時衝刺：可先凍結數 tick，再一次跑完預定的 tick（考慮擊退後對手打不回來），之後凍結還清時間。");
        d("NoiseAura", "以模擬滑鼠的雜訊瞄準引擎打人：瞄準點由多種點模式混合（最近點、中心、畫圈、Esound、未來俯仰），滑鼠帶加減速、過衝與抖動；含範圍模式、預瞄/預打範圍、三種點擊模式與多種格擋模式。");
        d("HumanAura", "轉頭像真人的手在動滑鼠的 aura：晚一點才看到目標、一次一個動作轉過去、會轉過頭或差一點再修正，不會一直黏在人身上。只有這個 tick 送出的視角真的打得到人時才出手。Silent Aura、NoiseAura、Scaffold 開著或 Clutch 在救人時它會讓開。");
        help("HumanAura", "hand", "Mine：你自己的手，用 Recorder 錄到的打架學出來（存在 config/Atlas/hand.txt，不會上傳）；還沒錄夠之前先用 Quick。Quick：很常打的玩家。Average：一般玩家，比較慢、比較容易打空。Fast：反應最快、最少偏掉，打得最多，但 Intave 測試時會覺得太準。");
        help("HumanAura", "hold-attack", "按住攻擊鍵（或剛點過）才動作。關掉的話附近有敵人就自己打。");
        help("HumanAura", "weapons-only", "手上拿劍或工具才動作。");
        help("HumanAura", "aim-range", "敵人在幾格內就開始轉過去。打得到的距離仍然是原版的 3 格。");
        help("HumanAura", "fov", "只找鏡頭前方這個角度內的敵人（360 = 全部）。");
        help("HumanAura", "sort-by", "先打誰：離準心最近、離你最近、血最少。正在打的人還打得到時不會換人。");
        help("HumanAura", "click-style", "Steady：像手指一樣照 CPS 一直點，HitSelect 開著時由它決定哪幾下出手。Timed：算好對手又能受傷的那一下才打，出手少、比較能保持衝刺。");
        help("HumanAura", "spare-ticks", "Timed：對手無敵結束後多等幾 tick 再打。伺服器的 tick 跟你的不同步，太早會白打；1 等於上一下之後 11 tick。Hitflick 開著時不多等，因為它轉頭要多花 1 tick。");
        help("HumanAura", "second-try", "Timed：每一下後面 1～3 tick 內再補一下。伺服器的 tick 跟你差一點，第一下可能剛好太早或差一點搆不到。關掉的話出手最少、最保留衝刺，但比較容易落空。");
        help("HumanAura", "crit-top-up", "Timed：剛打中一下普通攻擊、而你正好在往下掉，就再補一下暴擊。對手還在無敵時，伺服器會補上兩下的差額傷害。");
        help("HumanAura", "min-cps", "連點最慢的速度。每場打架在這個範圍抽一次。");
        help("HumanAura", "max-cps", "連點最快的速度。");
        help("HumanAura", "miss-clicks", "視角剛好偏掉時，手指照樣點的機率（%）：揮空，不送攻擊，也不耗衝刺。完全不揮空不像人，Intave 會因此砍你的傷害。不用開 NoDelay。");
        help("HumanAura", "move-fix", "Silent：照伺服器收到的視角走，按鍵一起轉，你還是往鏡頭方向走。Strict：直接往那個視角走。Off：照鏡頭走，容易被判定。");
        d("AntiStrike", "直播保護：隱藏聊天、Tab 列表、計分板、名牌、物品名稱、標題、告示牌、書本、地圖與箱子名稱，並把伺服器位址和名稱換成替代文字。");
        d("Denick", "找出使用暱稱的玩家的真實帳號：皮膚簽章、離線 UUID、Mojang 查詢，以及 Atlas 玩家共享的資料庫（share 開啟且在隱私視窗同意後）。真名顯示在名牌和聊天裡；.denick list / who 查看。");
        d("MommyIsHere", "緊急鍵：開著這個模組時，用 panic-key 觸發，立刻把遊戲靜音並藏起來、叫出掩護畫面、關掉指定程式，必要時再睡眠／關機。restore-key（或手機）一鍵還原。.mommy setup 設定掩護和要關的程式、配對手機、測試。");
        help("MommyIsHere", "panic-key", "觸發的按鍵（不是模組本身的開關鍵）。開著選單時只有不會打字的鍵（F1~F15、Insert、Pause、Page Up/Down 等）有效，不會在聊天打字時誤觸。");
        help("MommyIsHere", "trigger", "觸發方式：Double tap（預設）0.4 秒內按兩下，第二下立刻觸發；Hold 按住 0.3 秒；Single 按一下（建議搭配 modifier）。");
        help("MommyIsHere", "modifier", "必須同時按住的鍵（Ctrl／Shift／Alt），讓單鍵也不容易誤觸。");
        help("MommyIsHere", "restore-key", "還原鍵：叫回遊戲、取消靜音、取消倒數、回到伺服器。沒設就用 panic-key。Windows 上遊戲被藏起來時也有效（全域快捷鍵）。");
        help("MommyIsHere", "mute", "立刻把遊戲靜音，接著把整台電腦靜音；還原時只有原本沒靜音才會打開。");
        help("MommyIsHere", "hide-game", "藏起遊戲：Minimize 縮到工作列；Hide 連工作列和 Alt+Tab 都看不到（用還原鍵或手機叫回）。");
        help("MommyIsHere", "cover", "叫出掩護畫面：在 .mommy setup 設定的網頁、程式或已開啟的視窗。");
        help("MommyIsHere", "close-apps", "關掉事先選好的程式。打開這個選項時會跳出程式清單讓你勾選（有視窗的在前面，也能顯示背景程式），之後在 .mommy setup 也能改。");
        help("MommyIsHere", "custom-command", "Custom 要執行的指令，直接在這裡輸入。它只存在 config/Atlas/mommy-command.* 檔案裡（多行請用 .mommy edit），不會寫進 config，別人的 config 也改不到。");
        help("MommyIsHere", "pause-game", "同時打開遊戲暫停選單。");
        help("MommyIsHere", "leave-server", "離開伺服器，避免掛機被打或被檢舉。");
        help("MommyIsHere", "auto-rejoin", "還原時自動連回剛剛的伺服器。");
        help("MommyIsHere", "action", "最後做什麼：Nothing；Black screen 關掉所有螢幕（動滑鼠就亮）；Sleep 睡眠；Shut down 關機；Lock 鎖定；Custom 執行自訂指令（.mommy edit）。");
        help("MommyIsHere", "force", "Shut down 時強制關閉所有程式，未存檔的東西會不見。");
        help("MommyIsHere", "custom-shell", "Custom 用 CMD、PowerShell 或 sh（macOS／Linux）。指令在 .mommy setup 的「Custom command」欄位輸入（多行用 Open file 或 .mommy edit），只存在 config/Atlas/mommy-command.* 檔案，別人的 config 無法修改。");
        help("MommyIsHere", "quit-game", "最後直接關閉遊戲。");
        help("MommyIsHere", "delay", "睡眠、關機、關遊戲前等幾秒，期間按還原鍵可取消（防誤觸）。靜音和藏遊戲不受影響，一樣立刻生效。");
        help("MommyIsHere", "phone-remote", "手機遙控：打開就會自動在瀏覽器跳出 QR code，手機（同一個 Wi-Fi）掃描後就有大按鈕可以觸發和還原。只要這個選項開著就能用，模組本身不用開。");
        d("AutoAuth", "自動輸入伺服器的登入／註冊密碼。只在剛進伺服器的一分鐘內回答，最多三次，別的玩家打的字不會觸發。");
        help("AutoAuth", "servers", "只在這些伺服器自動登入，用逗號或空格分開，例如 example.net。留空 = 每個伺服器都會。同一個密碼用在很多伺服器時，建議填上。");
        d("AutoHypixel", "Hypixel 小工具：自動接受規範、自動下一場等。");
        d("BedwarUtils", "Bedwars 輔助：鑽石升級、物品追蹤、隱身提醒、珍珠／接近提醒等 HUD。");
        d("BedTracker", "追蹤床的狀態，敵人靠近自己的床時提醒，可自動發訊息。");
        d("LightningTracker", "在聊天欄報出閃電落下的座標（常代表有人死亡）。");
        d("AntiCheat", "偵測從過遠距離或隔牆打你的玩家並回報。");
        d("AntiObfuscate", "移除文字的亂碼效果（§k），讓被混淆的字看得清楚。");
        d("MouseRawInput", "使用原始滑鼠輸入，不受系統滑鼠加速影響。");
        d("ResourceSpoofer", "回應伺服器的材質包要求但不真的載入，並隱藏模組專用的頻道。");
        d("NoRotate", "伺服器拉回你的位置時，不讓它改掉你的視角。");

        d("Disabler", "讓反作弊的某些檢查暫時不作用。先在 against 選伺服器用的反作弊，再選要關掉哪一種；這一區每一項都用真的客戶端在本機伺服器測過。下面其他選項是從別的客戶端搬來的，沒有測過。");
        help("KillAura", "all-settings", "關閉 = 只顯示常用的設定，還有你改過的。開啟 = 全部顯示。只影響選單，不影響作用。");
        help("Disabler", "against", "伺服器用哪一種反作弊。GRIM、INTAVE、NCP、HAWK 各有不同做法。POLAR_UNTESTED = 跟 GRIM 一樣的做法，我們沒有 Polar 可以測，不知道有沒有用；先用不怕被封的帳號，找朋友打你幾下，看有沒有被拉回。OFF = 這一區全部不作用。");
        help("Disabler", "no-knockback", "不吃擊退（爆炸照樣推你，要連爆炸也不吃再開 no-explosions）。GRIM、INTAVE：第一次被打開始，先不回答伺服器的確認，所以它不知道你已經收到擊退；適合跑步、搭橋、挖床：在虛空的橋上被打也不會掉下去。這段時間打人會打不到或被記，所以你一出手就會先恢復回答，兩秒內打過人就照平常吃擊退；對打時沒有用。NCP：直接不吃，它不檢查。開著時 Velocity、KnockbackDelay、EdgeGuard 會自動讓開，不用關。HAWK：在地上被打時改成往你要去的方向跳一下，擊退只剩一小部分；在空中照樣吃；那一下會把你推下去時就完全不吃，留 1 筆紀錄。");
        help("Disabler", "no-explosions", "連火焰彈、TNT 炸你的推力也不吃，搭橋時用。開著的時候你自己丟火焰彈也飛不起來，所以預設關閉。");
        help("Disabler", "only-at-edges", "只有附近是懸空、被打會掉下去時才不吃擊退，平地照樣被打退。別人比較看不出來，被檢舉的機會也小。挖床要站著不動的話請關閉。");
        help("Disabler", "shield-quiet", "GRIM、INTAVE：最後一次被打之後多久（毫秒）才恢復回答。");
        help("Disabler", "shield-most", "GRIM、INTAVE：最多連續多久（毫秒）不回答。太久可能被當成斷線。");
        help("Disabler", "take-the-last", "GRIM、INTAVE：恢復時吃下最後那一次擊退，連一筆紀錄都不留。如果那一下會把你推下去，就等你走到安全的地方；到 shield-most 還不安全就不吃，留 1 筆紀錄。關閉 = 完全不吃，每次留 1 筆紀錄。HAWK：開啟 = 用跳的回應，關閉 = 完全不吃，每一下留 1 筆紀錄，挖床時用。");
        help("Disabler", "let-go", "恢復回答時擊退怎麼吃。ALL_AT_ONCE = 先全部回答，再吃最後一下（以前的做法）；PUSH_FIRST = 回答到最後那一下就馬上吃，剩下的下一刻再回答；ONE_BY_ONE = 每一下都在回答它的那一刻吃，一下都不跳過，會被推比較遠；在虛空上會把你推下去的那一下會等到安全的地方，等不到就跳過。AUTO = POLAR_UNTESTED 用 ONE_BY_ONE，而且最多存 3 下、5 秒，跟在那裡能用的 STORED_KNOCKBACK 一樣；其他反作弊用 ALL_AT_ONCE。");
        help("Disabler", "double-hit", "NCP：用傷害只有 1 的東西打人（空手、方塊、擊退棒）時，距離和角度都不檢查：背對他、隔 6 格都打得到，擊退照算。劍沒有用。每次發動至少留 1 筆紀錄，打太多會被踢，所以最多連打 10 下，之後每 2.5 秒補 1 下。伺服器要是 1.8。");
        help("Disabler", "hit-everyone", "NCP：雙擊時連周圍 5.7 格內的其他敵人一起打，同一刻全部擊退（隊友、好友、假人除外）。用擊退棒可以一次推下一群人。");
        help("Disabler", "his-past", "HAWK：別人的位置晚這麼多毫秒才顯示，延遲也一起變高，Hawk 就承認你打他剛才的位置。網路快的人設 300，逃跑的人在 5.8 格外還打得到；延遲已經 200 以上的人設 100 就好，加起來超過 6 格伺服器不收。開了之後大約 10 秒內慢慢生效。0 = 關閉。");
        help("Disabler", "clock", "加快遊戲時間。NCP：一直 1.05 倍，它容許。HAWK：剛進伺服器或換世界後的 135 刻內用 clock-speed 的速度，這段時間它不檢查；死掉重生不算。");
        help("Disabler", "clock-speed", "HAWK：那段時間要幾倍速。");
        help("Disabler", "saved-dash", "站著不動時把時間存起來，一開始走就用快轉跑出去，適合衝出基地或逃跑。站 2 到 3 秒存滿：HAWK 36 刻、INTAVE 40 刻、GRIM 18 刻（20 刻 = 1 秒）。名稱旁邊的 +數字 = 已經存了幾刻。10 格內有敵人、開著箱子、按著滑鼠時不會存。GRIM 每 10 秒要重存一次；INTAVE 站超過 40 秒就作廢，跑 5 秒後才會再存。打人或被傳送也會作廢。");
        help("Disabler", "dash-speed", "saved-dash 起跑時要幾倍速。越快，存的時間越快用完，總共多跑的距離差不多。");
        d("GhostHand", "準心可以穿過隊友，直接點到後面的東西。");
        d("ClientSpoofer", "偽裝回報給伺服器的客戶端品牌。");

        d("ClickGUIModule", "點擊選單的樣式設定：外觀、顏色、視窗大小。");
        d("ThemeGUI", "用自己的按鍵打開 Theme 視窗（所有顏色和外觀都在裡面），不用先開選單。先用 .bind ThemeGUI 按鍵 綁定。");
        d("GuiModule", "開啟點擊選單（預設右 Shift）。");
        d("FlagDetector", "偵測伺服器的拉回、方塊被退回、傷害被減，並推斷是哪個模組造成的。");
        d("FlagResponder", "某個模組一直被伺服器拉回時，自動把它關掉。");
        d("HitCheck", "統計哪幾刀真的有打到，並解釋沒打到的原因。");
        d("FightLog", "每場對戰記一行：命中、連擊、擊退、勝負。");
        d("Debug", "所有診斷工具的總開關。");
        d("Logs", "config/Atlas 診斷紀錄的總開關。關（預設）：只寫 flags 紀錄（拉回等伺服器修正）。開：所有模組的測試紀錄都寫。每次啟動時刪除超過 keep-days 天的舊紀錄。");
        help("Logs", "keep-days", "啟動遊戲時，刪除超過這麼多天的紀錄。");
        help("Logs", "diagnostics-defaults", "內部用：記錄是否已經替這份設定打開過預設的診斷紀錄（只做一次）。");
        d("PacketLogger", "記錄封包，被踢出時寫成檔案方便查原因。");
        d("ServerFingerprint", "記錄伺服器透露的資訊，推測它用哪種反作弊。");
        d("AutoTune", "自動試不同的設定值，保留實測表現較好的。");
        d("Adaptive", "長時間學習這個伺服器會抓哪些模組，逐步把它們調弱。");
        d("ServerProfiles", "依照進入的伺服器自動載入對應的設定檔。");
        d("LatencyGovernor", "網路變差時，自動把對延遲敏感的設定調保守。");
        d("Panic", "一鍵關掉所有功能模組，並放出所有被扣住的封包。");
        d("Rotations", "共用轉頭引擎的參數：速度隨機、弧線路徑、接近目標時減速。");

        d("HUD", "畫面上的模組清單與介面外觀（顏色、背景、模糊、光暈、字型）。");
        d("Hotbar", "自訂快捷欄的外觀。");
        d("FPScounter", "在畫面上顯示 FPS。");
        d("WaterMark", "畫面上的客戶端浮水印。");
        d("DynamicIsland", "仿動態島的資訊條（目前狀態、通知）。");
        d("Statistics", "這次連線的時間、擊殺與勝場統計。");
        d("PlayTracker", "小 HUD：記錄玩了多久、玩了幾場（含今天累計、勝敗），並在疑似被減傷時提醒。");
        d("Ambience", "改變世界的時間與天氣（只有自己看得到）。");
        d("FullBright", "全亮，暗處也看得清楚。");
        d("NoHurtCam", "受傷時畫面不搖晃（或減少搖晃）。");
        d("Sprint", "自動衝刺。");
        d("FreeLook", "按住按鍵時可以自由轉動鏡頭，身體方向不變。");
        d("ItemPhysics", "掉落物平躺在地上，空中會翻滾。");
        d("Capes", "顯示自訂披風。");
        d("Accessories", "在玩家頭上畫頭飾與翅膀，只有你看得到。");
        d("Freeze", "把來襲的擊退封包扣住不動，時間到才一次放行。");
        d("ResetVL", "原地小跳 times 次（timer 加速），讓舊型反作弊把違規值降下來，跳完自動關閉。只對舊的或有漏洞的反作弊有用；Grim、Polar 這類預測型反作弊反而可能會抓到。（來源：LiquidBounce）");
        help("ResetVL", "times", "要跳幾次，跳完自動關閉。");
        help("ResetVL", "timer", "跳的時候遊戲速度的倍數；跳完回到 1.0。");
        d("Animations", "自訂揮劍與格擋動畫。");
        d("HitParticleEffects", "打中時的粒子效果，擊殺時可播音效。");
        d("LegitHUD", "座標、FPS、延遲、CPS 與按鍵顯示。");
        d("ArmorHUD", "顯示身上的護甲與耐久。");
        d("EffectsHUD", "顯示目前的藥水效果與剩餘時間。");
        d("AutoRespawn", "死亡後自動重生。");

        d("Theme", "主題總開關與主色；各主題群組可以統一或個別上色。");
        d("PlayerColors", "主題群組：玩家 ESP 與 2D ESP 的顏色。");
        d("TracerColors", "主題群組：Tracer 線與箭頭的顏色。");
        d("TargetColors", "主題群組：攻擊目標標記的顏色。");
        d("BacktrackColors", "主題群組：Backtrack 顯示真實位置的方框顏色。");
        d("BedColors", "主題群組：床 ESP 的顏色。");
        d("ChestColors", "主題群組：箱子 ESP 的顏色。");
        d("ItemColors", "主題群組：掉落物 ESP 的顏色。");
        d("BlockColors", "主題群組：準心方塊外框的顏色。");
        d("ProjectileColors", "主題群組：投擲物軌跡與來襲提示的顏色。");
        d("InterfaceColors", "主題群組：HUD 模組清單等介面的顏色。");
        d("ChamsColors", "主題群組：Chams 模型的顏色。");
        d("NameTagColors", "主題群組：名牌背景與外框的顏色。");
        d("WidgetColors", "主題群組：快捷欄、雷達等小工具的顏色。");
        d("EffectColors", "主題群組：打擊粒子的顏色。");
        d("HUDStyle", "所有 HUD 面板共用的樣子：顏色、透明度、圓角、陰影、外框。模組清單、TargetHUD、通知、按鍵顯示等一起變。關掉就回到預設樣子。");
        help("HUDStyle", "panel-color", "面板的底色。");
        help("HUDStyle", "panel-opacity", "面板有多不透明；0 就沒有底。");
        help("HUDStyle", "card-corners", "大卡片的圓角（TargetHUD、通知、藥水效果）。");
        help("HUDStyle", "small-corners", "小方塊的圓角（模組清單每一行、按鍵、護甲格）。");
        help("HUDStyle", "shadow", "面板外圍陰影的深淺；0 就沒有陰影。");
        help("HUDStyle", "shadow-size", "陰影往外擴散多遠。");
        help("HUDStyle", "outline", "面板加一圈細外框。");
        help("HUDStyle", "outline-color", "外框的顏色。");
        help("HUDStyle", "outline-opacity", "外框有多明顯。");

        g("KillAura",
                h("常用", "Rotations", "CPS Mode", "MinCPS", "MaxCPS", "AttackRange", "SwingRange", "auto-block",
                        "Mode", "MoveFix"),
                h("目標", "Sort", "SwitchDelay", "FOV", "Players", "Bosses", "Mobs", "Animals", "Golems",
                        "Silverfish", "Teams", "BotCheck", "ThroughWalls"),
                h("出手", "AttackRangeDrift", "ScanExtra", "Raycast", "ExitClick", "RequirePress",
                        "AllowMining", "WeaponsOnly", "AllowTools", "InventoryCheck", "AttackOnDamage",
                        "NoAirSprintHit", "simulate-clicks"),
                h("格擋", "AttackTick", "LegitThreat", "LegitTolerance", "LegitSameTick", "AutoBlockRequirePress", "AutoBlockCPS", "AutoBlockRange",
                        "yuri-*"),
                h("轉頭", "SmoothBack", "AimMode", "MinTurnSpeed", "MaxTurnSpeed",
                        "Multipoint", "AimDrift", "FlickOvershoot", "TurnAccel", "Smoothing", "AngleStep", "AimLead", "AimLeadCap",
                        "RotationTiming", "LazyRotation", "ShortStop", "FailAim"),
                h("Hypixel 轉頭", "Hypixel*"),
                h("LiquidBounce 轉頭", "LB-*", "DeadZone", "MaxSpeed", "MinSpeed", "Acceleration", "Deceleration",
                        "Overshoot", "OverStr", "OverRecov", "Noise", "Randomize", "RandomRange", "YRandomize",
                        "VisualizeAim"),
                h("Advanced 轉頭", "Adv-*", "KBDisplace"),
                h("顯示與除錯", "ShowTarget", "Debug"));
        g("Clutch",
                h("觸發", "trigger", "hold-key", "edge-fall", "void-only", "safe-drop", "min-height", "combat-window",
                        "only-sideways", "fov"),
                h("放置", "reach", "place-interval", "safe-mode", "early-turn", "chain", "chain-length", "keep-y", "extra-block", "auto-ladder",
                        "swing", "pre-aim", "counter-knockback", "counter-delay", "hit-settle"),
                h("轉頭", "mode", "move-fix", "speed", "max-speed", "rotation-random", "turn-random", "humanize", "ease",
                        "reset-angle", "snapback-*", "snap-on-jump"),
                h("物品", "auto-switch", "switch-back", "item-spoof", "only-on-depletion", "pause-autoclicker"),
                h("其他", "disable-after", "log"));
        g("Scaffold",
                h("常用", "rotations", "placement", "sprint", "tower", "keep-y", "safe-walk", "move-fix", "turn-speed"),
                h("放置位置（LINE）", "line-predict", "expand", "down", "stabilize"),
                h("轉頭", "steady-yaw", "max-place-turn", "humanize", "rotation-random", "telly-*", "gb2-*", "moonwalk-*", "snap-*",
                        "gb-cps-min", "gb-cps-max", "godbridge-trace"),
                h("移動", "ground-motion", "air-motion", "speed-motion", "eagle",
                        "edge-distance", "sneak-delay", "blocks-per-sneak"),
                h("疊高與高度", "tower-pulldown-trigger", "hypixeltower", "keep-y-on-press", "no-keep-y-on-jump-potion"),
                h("放置", "sure-place", "pause-on-correction", "jump-builds-up", "edge-stop", "safe", "safe-delay-ticks", "multi-place", "swing", "item-spoof"),
                h("顯示", "block-counter", "outline-esp", "outline-color"));
        g("Humanization",
                h("預設與套用", "preset", "apply-*"),
                h("命中率", "hit-rate*", "drift-seconds", "window", "correction", "streaks", "hot-*", "cold-*"),
                h("情境修正", "distance-*", "strafe-penalty", "target-air-penalty", "self-air-penalty", "hurt-*",
                        "first-hit-bonus", "low-health-*", "min-hits-per-second", "max-hits-per-second"),
                h("怎麼揮空", "miss-*", "aim-off*"),
                h("反應時間", "reaction-*", "reacquire-window"),
                h("瞄準誤差", "tracking-noise", "noise-*", "overshoot*", "undershoot*", "lapse-*", "speed*"),
                h("點擊", "human-clicks", "click-*"),
                h("觀察", "show-stats", "log"));
        g("Velocity",
                h("模式與比例", "mode", "chance", "horizontal", "vertical", "explosions-horizontal",
                        "explosions-vertical"),
                h("作用條件", "only-while-targeting", "pause-on-S"),
                h("模式設定", "jitter", "intave-*", "intave14-*", "grim-*", "oldgrim-*", "matrix-*", "legit-*",
                        "delay-*", "tick-*", "zip-*", "karhu-*", "xz-*"),
                h("Reduce 模式", "reduce", "attack-times", "only-sprinting", "reduce-when-can-attack", "slap-reduce"),
                h("Jump / Rotate", "jump", "rotate", "rotate-ticks", "tickExact"),
                h("Lag 模式", "lag-*"),
                h("Polar 模式", "polar-*"),
                h("依延遲調整（毫秒）", "500", "1000", "2000", "3000", "4000", "5000", "6000", "7000", "8000",
                        "9000", "10000"),
                h("其他", "fake-check", "debug-log"));
        g("HUD",
                h("顏色", "color", "color-*", "custom-color-*"),
                h("位置與大小", "position-*", "offset-*", "scale", "interface"),
                h("背景與特效", "background", "bg-alpha", "blur", "blur-radius", "glow", "glow-*", "bar",
                        "sidebar-mode", "shadow", "Shaders", "rounded", "corner-radius", "padding", "chat-outline"),
                h("模組清單", "suffixes", "separator-mode", "lower-case", "hide-*"),
                h("自訂模組清單", "list-*"),
                h("字型與資訊", "font-mode", "creida-*", "client-info", "blink-timer"),
                h("通知", "notifications", "toggle-sounds", "toggle-alerts"));
        g("NameTags",
                h("對象", "players", "friends", "enemies", "bosses", "mobs", "creepers", "endermen", "blazes",
                        "animals", "self", "bots", "show-invis", "show-self"),
                h("一般樣式", "mode", "scale", "auto-scale", "background", "shadow", "distance", "health", "armor",
                        "effects"),
                h("Raven 樣式", "raven-*", "bg-opacity", "bg-border", "only-name", "health-display",
                        "heart-symbol", "enchantments", "durability", "friend-color", "enemy-color"));
        g("AntiBot",
                h("基本檢查", "Basic", "MatrixBot", "Tab", "TabMode", "EntityID", "Color", "IllegalName",
                        "ExperimentalNPCDetection"),
                h("行為檢查", "LivingTime", "LivingTimeTicks", "Ground", "Air", "InvalidGround", "Swing", "Derp",
                        "WasInvisible", "Armor", "Ping", "NeedHit", "SpawnInCombat"),
                h("血量檢查", "Health", "MinHealth", "MaxHealth"),
                h("重複檢查", "DuplicateInWorld", "DuplicateInTab", "DuplicateCompareMode"),
                h("處理", "RemoveFromWorld", "Remove-Interval", "Debug"));
        g("Disabler",
                h("測過的（先選反作弊）", "against", "no-knockback", "no-explosions", "only-at-edges", "shield-*", "take-the-last", "let-go", "double-hit", "hit-everyone", "his-past", "clock*", "saved-dash", "dash-speed"),
                h("Grim / 通用", "grim-place", "basic-disabler", "no-rotation-disabler", "modify-mode", "only-combat"),
                h("取消封包", "cancel-*", "c03-no-move"),
                h("Vulcan", "vulcan-*"),
                h("Verus", "verus-*"),
                h("Intave / Matrix", "intave-*", "matrix-*"),
                h("Watchdog / 其他伺服器", "watchdog-*", "lifeboat", "message", "exp-void-tp*"),
                h("重送與除錯", "buffer-size", "repeat-times*", "flag-delay", "chat-debug"));
        g("TimerRange",
                h("模式與時鐘", "mode", "ticks", "timer-boost", "boost-delay-*", "timer-charged",
                        "charged-delay-*", "min-tick-delay", "max-tick-delay", "cooldown-tick"),
                h("距離", "range", "min-range", "max-range", "scan-range", "max-angle-difference"),
                h("預測", "blink", "predict-*"),
                h("存時間", "save-speed", "save-in-fight"),
                h("限制", "on-web", "on-liquid", "on-forward-only", "reset-on-*"),
                h("顯示與除錯", "mark", "outline", "chat-debug"));
        g("BlockHit",
                h("一般", "Mode", "StopTicks", "Smart", "BlockHitChance", "Range"),
                h("自動格擋", "AutoBlockTime", "AutoMode", "AutoBlockRange", "HoldTick", "BlockDelay", "BlockTick",
                        "DelayPacketTick"),
                h("受傷時機", "MinHurtTime", "MaxHurtTime"),
                h("Manual", "ManualChance"),
                h("Predict", "Rhythm*"),
                h("Swing（舊）", "Predict*"),
                h("Slinky 格擋", "block-range", "max-hold-ticks", "random-hold-ticks", "block-cooldown-ms", "require-*", "max-hurt-time"),
                h("Slinky 假動畫", "fake-animation*"),
                h("Slinky 延遲封包", "lag-*"),
                h("Full", "full-*"),
                h("Yuri", "yuri-*"),
                h("Raven", "raven-*"));
        g("TargetHUD",
                h("樣式", "style", "Anim Mode", "animations", "head", "indicator", "outline", "shadow", "bold-text",
                        "text-size"),
                h("顏色", "color", "CustomColor", "Bg-Alpha", "background"),
                h("位置與大小", "position-*", "offset-*", "scale"),
                h("顯示條件", "ka-only", "chat-preview"));
        g("Blink",
                h("扣住", "mode", "hold-transactions", "auto-off", "timeout"),
                h("釋放", "auto-send", "send-threshold", "max-drift", "latency-budget", "ping-aware",
                        "release-on-correction", "release-per-tick", "release-every", "release-on-place",
                        "release-on-attack", "release-on-dig"),
                h("顯示", "announce-release", "server-position", "breadcrumbs"));
        g("FlagDetector",
                h("拉回偵測", "min-distance", "teleport-distance", "show-teleports", "group-bursts", "burst-window"),
                h("歸因", "context", "blame", "blame-window"),
                h("方塊與傷害", "detect-rejects", "place-log", "detect-low-damage", "damage-chat"),
                h("提示", "chat", "sound", "log-file"),
                h("HUD", "hud", "hud-*", "scale", "background"));
        g("BedwarUtils",
                h("資訊 HUD", "hud", "hud-x", "hud-y", "hud-scale", "hud-shadow", "diamond-upgrades", "item-tracker",
                        "invis-alert", "auto-inc"),
                h("床追蹤 HUD", "bedtracker", "tracker-hud", "hud-position-*", "hud-offset-*", "tracker-hud-*"),
                h("提醒", "alerts*"),
                h("巨集", "macro*"));
        g("Xray",
                h("一般", "mode", "opacity", "range", "caves-only", "caves-radius"),
                h("礦物", "diamonds", "gold", "iron", "coal", "redstone", "lapis", "emeralds", "spawners", "canes",
                        "warts"),
                h("追蹤線", "*-tracers"));
        g("InvManager",
                h("時機", "min-delay", "max-delay", "open-delay"),
                h("整理", "auto-armor", "auto-armor-interval", "drop-trash", "check-durability", "blocks",
                        "projectiles", "arrow"),
                h("固定格子", "*-slot"));
        g("KillAuraLB",
                h("一般", "Technique", "MinCPS", "MaxCPS", "MaxPerTick", "MissCooldown", "NearMiss*"),
                h("距離", "RangeIncrease", "RangeDrift", "LagAware*", "ThroughWallsRange", "ScanRangeIncrease*"),
                h("目標", "TargetFOV", "HurtTime", "Priority", "ThenBy", "PlayersFirst", "Players", "Mobs", "Animals", "Golems", "Silverfish",
                        "Bosses", "Teams", "BotCheck"),
                h("轉頭", "AngleSmooth", "MovementCorrection", "ResetThreshold", "TicksUntilReset", "RotationTiming",
                        "ThroughWalls", "LazyRotation"),
                h("轉頭平滑", "Noise-*", "React-*", "Recorded-*", "Tracking-*", "HorizontalTurnSpeed*",
                        "VerticalTurnSpeed*", "Sigmoid-*", "HorizontalSpeed*", "VerticalSpeed*",
                        "DirectionChangeFactor*", "Interpolation-*", "YawAcceleration*", "PitchAcceleration*",
                        "DynamicAccel", "CoefDistance", "YawCrosshairAccel*", "PitchCrosshairAccel*",
                        "AccelerationError", "YawAccelError", "PitchAccelError", "ConstantError", "YawConstantError",
                        "PitchConstantError", "SigmoidDeceleration", "Deceleration-*"),
                h("短停與失誤", "ShortStop*", "Fail", "Fail-*"),
                h("瞄準點", "Exempt*", "Gaussian*", "Lazy", "Lazy-*", "Delay", "Delay-*"),
                h("出手", "Require-*", "Raycast", "AttackPath", "Criticals", "KeepSprint", "IgnoreOpenInventory",
                        "SimulateInventoryClosing", "AttackOnDamage", "NoAirSprintHit"),
                h("格擋", "AutoBlocking", "BlockMode", "SimulateVanillaUse", "UnblockMode", "Reblock*",
                        "PauseOnUnblock*", "AutoBlock-Chance", "Blink", "PrioritizeBlocking", "OnScanRange",
                        "OnlyWhenInDanger", "BlockHurtTime", "Danger-*"),
                h("節奏", "Rhythm-*"),
                h("揮空提示", "FailSwing*", "NotifyWhenFail", "Notify-*"),
                h("FightBot", "FightBot", "FightBot-*", "OpponentRange", "DangerousYaw", "RunawayOnCooldown",
                        "VisibleOnly", "NotWhenVoid", "Leader", "Leader-*", "Auto-*"),
                h("距離顯示", "RangeIndicator", "Indicator-*"),
                h("目標標記", "TargetRender", "TargetRender-*"));
        g("NoSlow",
                h("劍", "Sword Mode", "HW *", "Swap Delay", "No Attack", "Sword Motion", "Sword Sprint",
                        "Only Kill Aura Auto Block"),
                h("食物", "Food *"),
                h("弓", "Bow *"),
                h("模式設定", "NG *", "Anti-Switch", "Exhi *", "GrimTest *", "GrimSemi *", "Luckyvn *",
                        "OldIntave *", "Intave14 *", "IntaveBlink *", "OldIntaveV2 *", "Vulcan *", "Grim19 *"));
        g("AimAssist",
                h("目標", "target-mode", "sort-by", "exceed-fov", "line-of-sight", "ignore-invisible", "weapons-only",
                        "allow-tools", "bot-check", "teams"),
                h("觸發", "require-click", "require-mouse-move", "stop-on-block-break"),
                h("轉頭", "speed-h", "speed-v", "lock-vertical", "predict", "randomization", "hitbox-*", "dead-zone",
                        "horizontal-speed", "vertical-speed", "smoothing", "multipoint", "lead", "strafe-increase"),
                h("Silent 模式", "max-offset", "silent-*", "move-fix"));
        g("ProjectileAimBot",
                h("物品", "bow", "egg", "snowball", "ender-pearl", "other-items"),
                h("目標", "range", "through-walls", "through-walls-range", "priority", "teams", "bot-check"),
                h("瞄準", "gravity-type", "predict", "latency-compensation", "allow-lob", "turn-speed", "move-fix",
                        "highest-body-point", "lowest-body-point"),
                h("射擊", "auto-shoot", "shoot-charge", "redraw", "early-let-go", "charge-random"),
                h("閃避", "dodge-*", "learn-habits"),
                h("顯示", "mark", "show-path", "bow-trace"));
        g("SprintReset",
                h("時機", "Only While Sprinting", "Only While Moving", "Reset On Crit", "min-gap", "chance",
                        "wait-for-damage", "select-hits"),
                h("重置方式", "release-*", "randomize", "Smart Reset", "Fast Reset"),
                h("Crab 模式", "crab-*"),
                h("Zest 模式", "zest-*"));
        g("Tower",
                h("模式設定", "vanilla-speed", "jump-*", "constant-motion", "packet-delay", "teleport-*",
                        "sprint-speed", "off-ground-speed", "no-strafe", "low-hop", "only-while-moving",
                        "blocksmc-speed", "timer", "not-while-moving", "trigger-motion", "drag-motion", "tunnel-*",
                        "turn-delay"));
        g("AutoClicker",
                h("點擊", "min-cps", "max-cps", "click-mode", "randomization", "low-max-cps", "jitter",
                        "jitter-strength", "double-*", "fatigue*", "click-sound", "start-delay-ms"),
                h("格擋", "block-hit", "block-hit-ticks"),
                h("挖方塊", "break-blocks", "range", "hit-box-*", "break-chance"),
                h("限制", "weapons-only", "allow-tools", "inv-fill-*", "gui-attack"));
        g("SpeedBlocker",
                h("偵測", "range", "scan-range", "min-approach", "lead", "lead-ping", "contact-ticks"),
                h("放置", "speed", "place-interval", "swap-delay", "restore-delay", "max-retries", "retry-cooldown",
                        "move-fix"),
                h("對象", "require-sprint", "ignore-teammates", "target-invisible"),
                h("顯示與除錯", "show-plan", "record-runs", "debug", "debug-chat"));
        g("KnockbackDelay",
                h("模式設定", "Classic*", "SteadyDelay", "Ramp", "AirDelay", "GroundDelay", "GroundTicks", "Cooldown", "Chance",
                        "AirMax", "AirChance", "MaxDivergence"),
                h("目標", "RequireTarget", "TargetRange", "TargetFOV"),
                h("扣住", "HoldOthers", "HoldTransactions", "MaxVertical"),
                h("作用條件", "WaterCheck", "RealtimeDamage", "OnlySwords", "RequireAttackKey", "OnlyInAir"));
        g("FakeLag",
                h("距離", "range", "melee-distance"),
                h("釋放", "release-on-attack", "release-style", "catch-up", "taper", "hold-transactions"),
                h("PING 模式", "ramp", "ramp-speed", "dash", "dash-time", "reset-distance", "server-reach",
                        "start-delay", "flush-time"),
                h("顯示與除錯", "log"));
        g("BackTrack",
                h("延遲", "adaptive", "normal-delay", "adaptive-delay", "randomize", "natural-delay", "hold", "release-on-hit",
                        "interrupt-lagrange", "through-knockback", "knockback-range"),
                h("目標", "players", "teams", "bot-check", "max-hurt-time", "weapons-only", "only-in-combat",
                        "require-attack-key"),
                h("顯示", "esp", "esp-head", "hit-stats"));
        g("TargetOrbit",
                h("顏色", "color", "custom-color", "core-color"),
                h("樣式", "crystals", "crystal-size", "comets", "trail"),
                h("光暈", "body-glow", "glow-*", "hit-rings"),
                h("顯示條件", "combat-range", "combat-time"));
        g("BedNuker",
                h("破壞", "ground-spoof", "ignore-velocity", "tool-check", "swing", "post-break-delay",
                        "break-margin", "abort-on-drop", "move-fix"),
                h("目標", "surroundings", "outside-first", "whitelist", "protect-own-bed", "own-bed-radius"),
                h("顯示", "show-target", "show-progress"));
        g("MommyIsHere",
                h("觸發", "panic-key", "trigger", "modifier", "restore-key", "phone-remote"),
                h("動作", "action", "mute", "hide-game", "cover", "close-apps", "pause-game", "leave-server",
                        "auto-rejoin", "force", "custom-shell", "quit-game", "delay"));
        g("Radar",
                h("對象", "players", "friends", "enemies", "bots", "show-pvp"),
                h("顏色", "color", "fill-color", "outline-color", "cross-color", "background"),
                h("位置與大小", "position", "offset-x", "offset-y", "radar-radius", "dot-radius", "scale"));
        g("HumanAura",
                h("一般", "hand", "hold-attack", "weapons-only", "aim-range", "move-fix"),
                h("目標", "fov", "sort-by", "players", "mobs", "teams", "bot-check"),
                h("點擊", "click-style", "min-cps", "max-cps", "miss-clicks", "spare-ticks", "second-try", "crit-top-up"));
        g("HitSelect",
                h("作用條件", "only-in-combo", "first-hit", "wait-first", "low-health", "hit-back", "only-jumping",
                        "weapon-only", "more-damage"));
        g("Speed",
                h("模式設定", "vulcan-*", "grim-*", "intave-*", "blocksmc-*", "hypixel-*", "matrix-*",
                        "strafe-boost", "speed-timer"));
        g("JumpReset",
                h("作用條件", "require-sprint", "only-if-helps", "min-reduction", "moving-forward", "mouse-down",
                        "aiming-on-player", "range", "fov"),
                h("暫停", "pause-when", "flag-ticks", "combat-ticks"));
        g("Pointers",
                h("樣式", "style", "scale", "radius", "distance-radius"),
                h("顏色", "colors", "near", "far", "*-color"));
        g("AuraAutoBlock",
                h("觸發", "require-killaura", "require-right-click", "manual-left-click"),
                h("智慧解除", "smart-unblock*"),
                h("NoSlow", "allow-noslow", "only-unblock-without-noslow", "disable-noslow-in-range",
                        "noslow-disable-range"));
        g("KeepSprint",
                h("命中控制", "hit-control", "Hit Slow Down *", "Buffer *", "Max Buffer", "Velocity Hit Sprint",
                        "Normal Hit Sprint", "Only In Air"));
        g("CheatDetector",
                h("檢查", "check-*", "reach-limit"));

        help("move-fix", "移動修正：靜默轉頭時讓移動方向跟伺服器看到的視角一致，避免移動類 flag。");
        help("movefix", "移動修正：靜默轉頭時讓移動方向跟伺服器看到的視角一致，避免移動類 flag。");
        help("swing", "動作時揮手（送出揮手動畫）。原版每次攻擊或放方塊都會揮手。");
        help("range", "作用距離（格）。");
        help("fov", "只對準心前方這個角度內的目標作用；360 為全方向。");
        help("teams", "略過隊友。");
        help("ignore-teammates", "略過隊友。");
        help("bot-check", "略過 AntiBot 判定為假人的玩家。");
        help("botcheck", "略過 AntiBot 判定為假人的玩家。");
        help("weapons-only", "只有手上拿武器時才作用。");
        help("weapon-only", "只有手上拿武器時才作用。");
        help("allow-tools", "拿斧頭、鎬子等工具時也算拿武器。");
        help("show-target", "在目標上畫標記。");
        help("min-cps", "每秒點擊次數下限（實際在上下限之間隨機）。");
        help("max-cps", "每秒點擊次數上限（實際在上下限之間隨機）。");
        help("min-delay", "最短延遲（隨機範圍下限）。");
        help("max-delay", "最長延遲（隨機範圍上限）。");
        help("open-delay", "打開畫面後先等這麼久才開始動作。");
        help("delay", "延遲。");
        help("chance", "觸發機率（%）。");
        help("mode", "運作模式。");
        help("speed", "速度。");
        help("rotations", "轉頭方式。");
        help("require-press", "只有按住對應按鍵時才作用。");
        help("chat", "在聊天欄顯示訊息。");
        help("sound", "出現時播放提示音。");
        help("log-file", "同時寫入 config/Atlas 底下的紀錄檔。");
        help("log", "寫入 config/Atlas 底下的紀錄檔。");
        help("debug", "輸出除錯訊息。");
        help("hud", "顯示 HUD 面板。");
        help("hud-x", "HUD 的水平位置。");
        help("hud-y", "HUD 的垂直位置。");
        help("x", "水平位置。");
        help("y", "垂直位置。");
        help("position-x", "水平位置。");
        help("position-y", "垂直位置。");
        help("offset-x", "水平微調。");
        help("offset-y", "垂直微調。");
        help("scale", "大小縮放。");
        help("color", "顏色。");
        help("opacity", "不透明度。");
        help("bg-alpha", "背景不透明度。");
        help("background-alpha", "背景不透明度。");
        help("background", "顯示背景。");
        help("shadow", "文字陰影。");
        help("outline", "外框。");
        help("players", "包含玩家。");
        help("friends", "包含好友。");
        help("enemies", "包含敵人。");
        help("self", "包含自己。");
        help("bots", "包含假人。");
        help("mobs", "包含怪物。");
        help("animals", "包含動物。");
        help("cooldown", "冷卻時間，觸發一次後要等這麼久才會再觸發。");
        help("item-spoof", "伺服器看到你換成方塊，但手上顯示的物品不變。");
        help("keep-y", "搭橋時維持在同一高度，不往上疊。");
        help("through-walls", "允許隔著方塊作用。");
        help("throughwalls", "允許隔著方塊作用。");
        help("alerts", "開啟提醒。");
        help("alerts-range", "提醒的距離。");
        help("alerts-sound", "提醒時播放音效。");
        help("macro", "觸發時自動送出設定的訊息。");
        help("macro-text", "巨集要送出的文字。");
        help("macro-delay", "巨集兩次送出之間的最短間隔。");
        help("dry-run", "只報告會做什麼，不真的動手（觀察用）。");
        help("ping-aware", "依你的延遲自動調整時間。");
        help("auto-switch", "需要時自動切到對應物品的格子。");
        help("switch-back", "用完切回原本的格子。");
        help("multi-place", "同一個 tick 最多放 4 格。Grim 會抓（MultiPlace），預設關。");

        String ka2 = "KillAura2";
        help(ka2, "legit-threat", "Legit 格擋什麼時候算「有危險」。Look（建議，參考 LiquidBounce NextGen）：有敵人的準心真的對著你（他的視線在攻擊距離內打到你、中間沒有牆）才舉劍，擋得少、衝刺斷得少。Swing：舊的判斷，你剛被打，或對方在 3.6 格內面向你（60 度內）在揮手；打架時幾乎一直成立。");
        help(ka2, "legit-tolerance", "Look 判斷時把你的身體放大幾格。越大越容易舉劍；0.3 是 NextGen 的預設。");
        help(ka2, "block-min-ticks", "劍舉起後至少維持幾 tick，放下後至少隔 2 tick 才能再舉（Rise 的反作弊會抓 1-2 tick 就切換的格擋）。");
        help(ka2, "block-stop-sprint", "舉劍前一 tick 先停疾跑、舉劍時不疾跑，放下後等疾跑恢復才出手，讓那一下是疾跑攻擊（邊疾跑邊擋是不可能的狀態，會被抓）。");
        help(ka2, "block-release", "怎麼放下劍。Slot：這 tick 切到下一格、下一 tick 切回來（1.8 伺服器要中間隔一個移動封包才會放開）。Release：一般的放開封包。");
        help(ka2, "block-log", "每次被打寫一行到 config/Atlas/ka2block-*.txt：用扣血量判斷伺服器有沒有算到格擋，加上被打前 13 tick 的舉劍和疾跑狀態。");
        help(ka2, "mode", "Single 一直打同一個人，直到他失效或離開攻擊範圍而有別人在範圍內；Switch 每過 switch-delay 換下一個範圍內的人。");
        help(ka2, "sort", "選目標的順序（攻擊範圍內的人永遠優先）：距離、血量、離準心的角度、受傷時間。");
        help(ka2, "switch-delay", "Switch 模式換人的間隔（毫秒）。");
        help(ka2, "attack-range", "出手距離（眼睛到碰撞箱）。視角射線要在這個距離內打到對方才會出手；原版是 3.0。");
        help(ka2, "scan-extra", "比出手距離多看幾格：對方還沒進入攻擊範圍就先開始轉頭。");
        help(ka2, "fov", "只選在準心這個角度以內的人。");
        help(ka2, "through-walls", "隔著方塊也選、也打。關掉時視線被擋就不出手。");
        help(ka2, "players", "攻擊玩家。");
        help(ka2, "mobs", "攻擊怪物（含鐵傀儡、Boss）。");
        help(ka2, "animals", "攻擊動物。");
        help(ka2, "teams", "不打同隊的人。");
        help(ka2, "bot-check", "不打判定為機器人的玩家。");
        help(ka2, "min-cps", "每秒點擊下限。每輪連擊在上下限間抽一個速度，間隔像真人一樣不規則。");
        help(ka2, "max-cps", "每秒點擊上限。");
        help(ka2, "max-per-tick", "一個 tick 最多出手幾次。1 最安全；2 和原版一樣允許快速連點擠在同一 tick。");
        help(ka2, "min-turn", "接近目標時每 tick 最少轉幾度（舊版 MinTurnSpeed，你調好的值是 14）。");
        help(ka2, "max-turn", "離目標 60 度以上時每 tick 最多轉幾度（舊版 MaxTurnSpeed，60）。中間依平滑曲線變化。");
        help(ka2, "turn-accel", "轉速每 tick 最多能增加多少（舊版 TurnAccel，30）；0 為不限制。");
        help(ka2, "aim-drift", "瞄準點在碰撞箱裡慢慢飄移的比重（舊版 AimDrift，0.4），不會一直瞄同一點。");
        help(ka2, "flick-overshoot", "大角度轉頭時偶爾轉過頭一點再拉回來，像真人甩槍。");
        help(ka2, "short-stop", "偶爾停頓 1～2 tick，只轉一小段，像真人的猶豫。");
        help(ka2, "lazy", "準心已經能打到時就不轉頭，像真人一樣手不亂動。");
        help(ka2, "move-fix", "FollowAim（建議）：移動跟著瞄準方向轉，按鍵不變，伺服器一定能模擬，最不容易被拉回。KeepDirection：重新對應按鍵，維持往鏡頭方向走；對應後不是往前時會取消疾跑。None：不處理。");
        help(ka2, "require-press", "按住左鍵時才攻擊。");
        help(ka2, "weapons-only", "只有拿劍時才攻擊。");
        help(ka2, "inventory-check", "開著箱子或背包時不攻擊。");
        help(ka2, "ignored-backoff", "連續 3 下打出去對方都沒反應（大廳、出生保護、伺服器不收）時，暫停攻擊他 1.5 秒，只瞄不打。等反應的時間依延遲算（延遲未知時當 300ms），不會因為延遲高就誤判。");
        help(ka2, "swing-range", "點擊打不到時（視角還沒對上、對方剛好在攻擊範圍外），對方在這個距離內就照樣揮空，像真人邊靠近邊點；格擋也只在這個距離內舉劍。");
        help(ka2, "raycast", "照原版準心：視線上第一個碰到的實體才吃這一下。前面擋著另一個敵人就改打他；擋著的是隊友等其他東西就不出手。");
        help(ka2, "auto-block", "Legit（建議，舊版 LEGIT 的做法）：打中後 1～2 tick（大約五次裡四次），對方還在無敵時間、而且他打得到你（你剛被打，或他面向你在揮）時舉劍，對方無敵時間結束前 1～2 tick 放下，下一下照常打中。Always：不看威脅，只要對方在無敵時間內就舉劍。None：不格擋。Clutch 墊方塊或正在放方塊時不舉劍。出手時機看 InvulnTiming 模組（hold-fire 開著時，對方無敵時間內不點擊，結束後下一次點擊才出手）。");
        String ka = "KillAura";
        help(ka, "Mode", "Single 一直打同一個人；Switch 每過 SwitchDelay 換下一個目標。");
        help(ka, "Sort", "選目標的優先順序：距離、血量、受傷時間、或離準心最近。");
        help(ka, "SwitchDelay", "多久重新挑一次目標（毫秒）；Switch 模式下也是換人的間隔。");
        help(ka, "CPS Mode", "Normal：在 MinCPS～MaxCPS 間隨機。Record：照一段真人錄下的點擊節奏（約 9.8 CPS）。Human：真人點擊器，每輪連擊在 MinCPS～MaxCPS 間抽一個速度，間隔呈對數常態分布。");
        help(ka, "MinCPS", "每秒攻擊次數下限（實際在上下限間隨機，最高受 tick 限制為 20）。");
        help(ka, "MaxCPS", "每秒攻擊次數上限。");
        help(ka, "AttackRange", "真正出手的距離（格）。原版是 3.0。");
        help(ka, "AttackRangeDrift", "出手距離隨機縮短 0 到這個值，目標每次進出就重抽，開打距離不會每次都一樣。只會變短。0 = 關。");
        help(ka, "SwingRange", "開始轉頭與揮手的距離，略大於攻擊距離。");
        help(ka, "RotationTiming", "Normal：一直瞄準。Snap：只在「轉到位時剛好要點」才轉頭。");
        help(ka, "LazyRotation", "視角已經打得到目標就不再轉。");
        help(ka, "ShortStop", "偶爾（每 tick 3%）停頓 1–2 tick，只轉一點點，像真人。");
        help(ka, "FailAim", "偶爾（每 tick 3%）瞄偏 5–10 度 1–4 tick，像真人失誤。");
        help(ka, "Raycast", "Enemy：視角先碰到別的敵人，就打那個人並改成目標（像真的準星）。None：永遠打選定的目標。");
        help(ka, "ExitClick", "目標下一 tick 就要離開攻擊距離時，把下一下提早一 tick 打出去。");
        help(ka, "ScanExtra", "比揮手距離再遠幾格就先轉頭（不揮手），每個目標隨機 ±0.5；0 = 只從揮手距離才轉。");
        help(ka, "RequirePress", "只有按住左鍵時才攻擊。");
        help(ka, "AllowMining", "準心對著方塊且按住左鍵時，讓你挖方塊而不是打人。");
        help(ka, "InventoryCheck", "開著背包、箱子等畫面時不攻擊。");
        help(ka, "yuri-only-when-hurt", "Yuri 模式：自己的 hurtTime 到 yuri-hurt-ticks 才格擋。");
        help(ka, "yuri-hurt-ticks", "Yuri 模式：hurtTime 到多少才允許格擋。");
        help(ka, "simulate-clicks", "Yuri：每一下都用原版左鍵點擊，打準心對著的東西，而不是 aura 自己送攻擊封包。打空會有原版的點擊冷卻，除非開著 NoDelay。");
        help(ka, "engine", "LiquidBounce：完整移植的 LiquidBounce NextGen KillAura（設定在 LiquidBounce 標題下）。Atlas：原本的 Silent Aura，所有模式和設定照舊。");
        help("KillAuraLB", "AngleSmooth", "每 tick 怎麼轉：Linear、Sigmoid、Interpolation、Acceleration，或 AimAssist（用 Atlas AimAssist 的 Smooth 轉法和瞄準點，數值讀 AimAssist 模組自己的速度、smoothing、lead、multipoint；AimAssist 本身可以關著）、Tracking、Noise（速度和瞄準點用平滑雜訊慢慢飄，轉頭會加速、減速）、Noise-React（晚幾 tick 反應，像彈簧一樣甩過去，手會微微抖）、Recorded（用 Recorder 錄下來的你自己的瞄準，照偏差找最像的來轉）。");
        help("KillAuraLB", "Noise-AimSpeed", "Noise：最快轉速（度/tick），每個目標在這個範圍裡抽一次。");
        help("KillAuraLB", "Noise-Acceleration", "Noise：轉速一個 tick 最多變多少。越低越平滑、起步越慢。");
        help("KillAuraLB", "Noise-Response", "Noise：每 tick 想轉掉剩下角度的幾成。");
        help("KillAuraLB", "Noise-SpreadYaw", "Noise：瞄準點左右在目標身上飄多遠（度）。");
        help("KillAuraLB", "Noise-SpreadPitch", "Noise：瞄準點上下飄多遠（度）。");
        help("KillAuraLB", "Noise-Scale", "Noise：飄動和速度變化有多快。越低飄得越慢。");
        help("KillAuraLB", "Noise-SpeedSway", "Noise：最快轉速隨時間上下擺動多少。");
        help("KillAuraLB", "React-DelayTicks", "Noise-React：手晚幾個 tick 才反應，每個目標抽一次。");
        help("KillAuraLB", "React-Stiffness", "Noise-React：往目標拉的力道。越高越快，可能稍微甩過頭。");
        help("KillAuraLB", "React-Damping", "Noise-React：擺動收得多快。越低越容易稍微甩過頭再拉回來。");
        help("KillAuraLB", "React-Prediction", "Noise-React：反應延遲這段時間裡，會猜目標往哪走多少。");
        help("KillAuraLB", "React-Tremor", "Noise-React：手停在目標上時的小抖動（度）。");
        help("KillAuraLB", "React-MaxTurn", "Noise-React：一個 tick 最多轉多少，上下（低值）和左右（高值）。");
        help("KillAuraLB", "Recorded-Follow", "Recorded：錄到的那段轉頭跟現在差多遠就換一段。越高越能保持你整段轉頭的樣子。");
        help("KillAuraLB", "Recorded-Strength", "Recorded：每段錄到的轉頭用幾成。");
        help("KillAuraLB", "Recorded-UseAuraData", "Recorded：也用 Recorder 在這個 aura 開著時錄的資料（record-with-aura）。那還是你的視角，但知道 aura 在幫你打時，手常常瞄得比較隨便。");
        help("KillAuraLB", "Recorded-AutoRecord", "Recorded：aura 開著時自己錄你的瞄準，讓 Recorded 一直學。不會關掉任何模組，也不會錄搭橋檔案；會用 Recorder 的 aim-fov 和 only-when-clicking。你自己開的 Recorder 不會被動到；手動關掉 Recorder 的話，要等 aura 下次打開才會再錄。");
        help("TellyRecorder", "record-with-aura", "錄瞄準時不關 Silent Aura。它是靜默轉頭，視角還是你的手。MovementCorrection 是 ChangeLook 時不錄（那時 aura 會動視角）。這些資料會做記號，Recorded 可以選擇不用。");
        help("TellyRecorder", "aura-target", "開 record-with-aura 時：錄 aura 正在打的那個人，不是離你準心最近的人。");
        help("TellyRecorder", "aim-fov", "只錄準心在目標附近幾度內的 tick，看別的地方不算。");
        help("TellyRecorder", "only-when-clicking", "最近 1 秒內有揮手或按著攻擊鍵才錄：真的在打，不是只站在人旁邊。");
        help("KillAuraLB", "RangeDrift", "第一下要等到比攻擊距離短多少以內才打（隨機，0 到這個值）。目標每次進出這個距離就重抽一次，所以開打的距離不會每次都一樣。只會變短，不會變長。0 = 關。");
        help("KillAuraLB", "RangeIncrease", "攻擊距離 = 3.0 + 這個值。LB 預設 1.0 也就是 4 格，會檢查距離的伺服器請調低。");
        help("KillAuraLB", "ThroughWallsRange", "隔著方塊也打得到的距離（不會超過攻擊距離）。0 = 只打看得到的人。真的滑鼠點不到方塊後面，會檢查的伺服器請保持 0。");
        help("KillAuraLB", "ThenBy", "Priority 分不出高下時，再用這個比。None = 不比。");
        help("KillAuraLB", "PlayersFirst", "同時有玩家和怪物時先選玩家。關掉就全部一起按 Priority 比。");
        help("KillAuraLB", "RotationTiming", "Normal：一直瞄著。Snap：快要出手才轉過去。OnTick：只在出手那一瞬間轉過去再轉回來，每一下多送兩個轉頭封包，Grim 會抓（Timer）。");
        help("KillAuraLB", "KeepSprint", "打中人不減速。只在 AttackPath = Packet 時有用；其他兩種請用 KeepSprint 模組。");
        help("KillAuraLB", "IgnoreOpenInventory", "開著背包或箱子也繼續打。AttackPath = Input 時沒有這個選項：開著畫面不能點人。");
        help("KillAuraLB", "Blink", "放下劍打人、再舉起來之前，先扣住送出的封包最多這麼多 tick，伺服器幾乎看不到劍放下來。0 = 不用。");
        help("KillAuraLB", "MovementCorrection", "Off：照鏡頭走。Strict：照伺服器朝向走。Silent：連按鍵方向一起轉。ChangeLook：鏡頭跟著瞄準轉。");
        help("KillAuraLB", "AutoBlocking", "LB 的自動格擋：兩下之間舉劍，打之前放下。");
        help("KillAuraLB", "FightBot", "自動走位：走到目標視線外的側邊。RunawayOnCooldown 開著時，打中後到他能再受傷之前會先退開。");
        help(ka, "auto-block", "自動格擋方式。Yuri-Hypixel：3 格內兩下之間舉劍一 tick，8 CPS。Yuri-Legit：自己 hurtTime 6-10 且目標 3 格內時按住右鍵，5 CPS。Yuri-NCP：每 tick 先放下、移動封包後再舉。Yuri-Vanilla：每 tick 送格擋封包。LEGIT：只在對方面向你、正在揮劍（或你剛被打）時才 block hit——打完立刻舉劍、下一下之前放下，不降 CPS；對方沒威脅就不格擋，跑得快。SameTick：要點的那 tick 先放下、打、立刻再舉，其餘時間舉著；離開揮手距離就放下。");
        help(ka, "LegitThreat", "LEGIT 什麼時候算「有危險」才舉劍。Look（建議，參考 LiquidBounce NextGen）：敵人的準心真的對著你（他的視線在攻擊距離內打到你、中間沒有牆）才擋，擋得少、跑得快。Swing：舊的判斷，你剛被打，或敵人在 3.6 格內面向你（60 度內）在揮手；打架時幾乎一直成立。");
        help(ka, "LegitTolerance", "Look 判斷時把你的身體放大幾格。越大越早舉劍、擋得越多；0.3 是 NextGen 的預設。");
        help(ka, "LegitSameTick", "開：要出手的那個 tick 先放下、打、立刻再舉（同 SameTick），不浪費 tick。關：舊做法，出手前一個 tick 先放下，每下多花一個 tick。部分反作弊可能在意放下和出手在同一個 tick，被抓再關掉。");
        help(ka, "AutoBlockCPS", "格擋時的攻擊速度（LEGIT、SameTick 不用，照 MinCPS～MaxCPS）。");
        help(ka, "AutoBlockRange", "目標在這個距離內就舉劍格擋。");
        help(ka, "AutoBlockRequirePress", "只有按住右鍵時才自動格擋。");
        help(ka, "AttackTick", "SWAP 格擋時，NoSlow 的 No Attack 在哪個 tick 不出手。");
        help(ka, "Rotations", "Silent：伺服器看到你轉頭，畫面不動。Legit：同時轉畫面。LockView：鎖定視角。");
        help(ka, "MoveFix", "靜默轉頭時修正移動方向，避免移動類 flag。");
        help(ka, "SmoothBack", "沒目標或關閉時，把伺服器看到的視角平滑轉回你的畫面，不會一瞬間跳回去。");
        help(ka, "AimMode", "SMOOTHSTEP：遠快近慢、保證到位。LEGACY：舊的比例平滑。");
        help(ka, "MinTurnSpeed", "快對準時每 tick 最少轉幾度。");
        help(ka, "MaxTurnSpeed", "離目標很遠時每 tick 最多轉幾度（平滑轉回也用這個速度）。");
        help(ka, "Multipoint", "瞄準碰撞箱上離準心最近的點，而不是中心，轉頭量最小。");
        help(ka, "TurnAccel", "轉頭速度每 tick 最多能加快幾度，像手一樣慢慢加速。");
        help(ka, "AimDrift", "瞄準點在碰撞箱裡慢慢飄動的程度。0 = 永遠瞄最近的邊緣；越高越往箱子裡面一個會慢慢移動的點瞄，不會一直鎖同一點。");
        help(ka, "FlickOvershoot", "大幅度轉頭時偶爾會稍微轉過頭（最多 4 度），再修正回來，像真人甩槍。");
        help(ka, "Smoothing", "LEGACY 模式的平滑程度。");
        help(ka, "AngleStep", "LEGACY 模式每 tick 最多轉幾度。");
        help(ka, "AimLead", "依延遲往目標移動方向多瞄一點（0 = 不預判；Grim 建議 0）。");
        help(ka, "AimLeadCap", "預判最多偏移幾格。");
        help(ka, "FOV", "只攻擊準心前方這個角度內的目標。");
        help(ka, "ThroughWalls", "允許攻擊隔著方塊的目標。");
        help(ka, "KBDisplace", "Advanced 專用：把擊退方向轉向危險處。SAFE 只在還打得到時轉。");
        help(ka, "ShowTarget", "在目標身上畫方框。");
        help(ka, "Debug", "Health：在聊天欄顯示自己每次血量變化。");

        String cl = "Clutch";
        help(cl, "trigger", "AUTO：偵測到會摔下去就自動接。HOLD：按住 hold-key 時才作用。");
        help(cl, "hold-key", "trigger 為 HOLD 時要按住的按鍵。");
        help(cl, "edge-fall", "沒被打時，往虛空掉多少格才出手（小跳不算掉落）。");
        help(cl, "void-only", "只在下面是虛空時才接。");
        help(cl, "safe-drop", "落差在這個高度以內、下面又有地面時就不接。");
        help(cl, "combat-window", "被打後多少毫秒內的掉落算「被擊落」。");
        help(cl, "reach", "放方塊的最遠距離。");
        help(cl, "place-interval", "兩次放置之間至少隔幾個 tick。");
        help(cl, "safe-mode", "安全模式：先用伺服器已經知道的視角點；大角度轉頭在時間夠時提早一個 tick 轉。不降連續放置速度。關閉 = 原本同一 tick 轉頭加點擊。");
        help(cl, "early-turn", "要轉超過這個角度、而且時間還來得及時，提早一個 tick 先轉頭，下一個 tick 再點（伺服器先看到視角）。來不及就照原本同一 tick 轉加點，不會變慢。180 = 關閉。");
        help(cl, "chain", "直接接不到時，先鋪一條橋延伸過去再接。");
        help(cl, "chain-length", "橋最多鋪幾格。");
        help(cl, "keep-y", "不會放到你起跳前站的那一層以上。");
        help(cl, "extra-block", "快落地且會踩在方塊邊緣時，在腳下正中央多補一格。");
        help(cl, "humanize", "點擊位置用常態分佈隨機，轉頭走 Rotations 引擎的速度隨機與弧線。");
        help(cl, "ease", "轉頭最後一段減速（會多花 tick，接不到的機率稍增）。");
        help(cl, "rotation-random", "隨機程度（點擊位置的分散範圍）。");
        help(cl, "speed", "每 tick 最少轉幾度。");
        help(cl, "max-speed", "每 tick 最多轉幾度。");
        help("Scaffold", "steady-yaw", "yaw 固定在搭橋方向，只用 pitch 找方塊的側面（像真人倒退搭橋只上下微調）。找不到時照原本的方式瞄。只在 DEFAULT、BACKWARDS、SMOOTH、Hypixel 模式。");
        help("Scaffold", "max-place-turn", "這一 tick 送出的視角轉超過幾度就先不放，等下一 tick（同一 tick 又轉又放很明顯）。只管一般搭橋：往上蓋和 keep-y 開著時不擋。0 = 關。");
        help("Scaffold", "turn-speed", "每 tick 最多轉幾度（DEFAULT～Hypixel 模式）。不再一次甩到位，轉不到就等下一 tick，不會亂點。180 = 不限制。");
        help("Scaffold", "humanize", "轉頭加上 Rotations 引擎的速度隨機與弧線，比較像人手。");
        help("Scaffold", "telly-auto-jump", "SPEED-TELLY 和 WEIRD-TELLY 模式：按住 W 在地上時自動跳，放開就停。");
        help("Scaffold", "gb-cps-min", "GODBRIDGE：右鍵連點的速度（最慢），每秒幾下。放得到的那一下一定會點，其他時間照這個速度空點，跟真人連點一樣。");
        help("Scaffold", "gb-cps-max", "GODBRIDGE：右鍵連點的速度（最快），每秒幾下。0 = 只點放得到的那一下。");
        help("Scaffold", "godbridge-trace", "GODBRIDGE：搭橋時每個 tick 寫一行到 config/Atlas/godbridge-*.txt（要開 Logs），用來查為什麼會掉下去。只記錄，不改任何行為。");
        help("Scaffold", "edge-stop", "GODBRIDGE2：safe-walk 關著也有最後一道防掉。只有「再走一步就會掉、而且來不及放方塊」時才放開按鍵（不蹲）。");
        help("Scaffold", "jump-builds-up", "GODBRIDGE / GODBRIDGE2：跳的時候橋跟著往上一格（God Bridge 本來的樣子）。關掉：跳起來還是放在起跳那一層。");
        help("Scaffold", "placement", "放方塊的位置怎麼選。LINE：沿著你走的直線（最後兩個方塊或移動方向），只填腳下附近 ±1 格，選面向眼睛的那一面，視角沒剛好點到計畫的格子就不放，橋會比較直。CLASSIC：舊的做法，在 9×9 範圍找最近的支撐方塊。GODBRIDGE 和 GODBRIDGE2 有自己固定的視角，一律用 CLASSIC。");
        help("Scaffold", "line-predict", "LINE：預判幾 tick 後的位置來決定腳下那格。0 = 用現在的位置。");
        help("Scaffold", "expand", "LINE：腳下已經有方塊時，往前方最多幾格先放好。0 = 關。");
        help("Scaffold", "down", "LINE：按住蹲下鍵就往下搭（放在腳下兩格，讓你掉下去），按跳時不作用。");
        help("Scaffold", "stabilize", "LINE：偏離走的直線太多時，自動輕點左右鍵把你拉回線上（只在地上、只按 W 時）。");
        help("Scaffold", "tower-pulldown-trigger", "PULLDOWN 疊高：跳到垂直速度低於這個值、腳下已有方塊時，直接往下拉落地，再跳下一次，疊得比較快。");
        help("Scaffold", "rotations", "轉頭方式。TELLY：衝刺往前跳，看前面；跳到最高點開始往下時才轉身放方塊，落地再轉回前面；高度保持在起跳那層，按住 W 在地上會自動跳。GODBRIDGE：真正的 God Bridge。視角斜 45 度往後固定不動，用 S 加側鍵倒退走，不蹲、不衝刺，準星剛好在方塊側面時放下去；腳步會慢慢錯開，大約每 10 格要跳一次，會先算好在哪一刻跳。斜著搭不用跳。GODBRIDGE2：Augustus 那種 God Bridge，正後方看、不偏 45 度；開始時先站著（前幾 tick 蹲下）等視角轉好再走，每放幾格跳一次，跳幾次後重新開始。MOONWALK：往後搭橋時左右鍵輕輕點，讓路線在方塊中線兩邊小幅擺動，不是一直線。 SNAP-SPEED：以 SNAP 為基底再加上衝刺跳。要放方塊時一樣轉回去放，但轉頭是平滑的；在空中不會轉回前方，放完一格就維持在後方等下一格；在地上起跳那一 tick 轉到前方（或斜 45 度），等視角對好才起跳，衝刺跳的速度全往前。移動一律跟著伺服器視角修正。看 snap-move、snap-takeoff、snap-smooth。");
        help("Scaffold", "telly-turn-speed", "TELLY：每 tick 最多轉幾度（往下時轉身、落地時轉回）。135 = 約 2 tick 轉完。");
        help("Scaffold", "snap-move", "SNAP-SPEED：Jump 按住 W 沿著橋的那一層自動衝刺跳；Ground 不跳（跟 SNAP 一樣，只是轉頭平滑）。");
        help("Scaffold", "snap-takeoff", "SNAP-SPEED 起跳時的視角：Forward 正前方（最快、不會偏）；Diagonal 斜 45 度（W 加側鍵，每跳換邊），轉頭比較小，但跳躍的加速有一半往側邊，每跳大約偏一格。");
        help("Scaffold", "snap-smooth", "SNAP-SPEED 小轉頭每 tick 最多轉幾度；超過 90 度的大轉頭固定分兩 tick 完成。");
        help("Scaffold", "snap-trace", "SNAP-SPEED 每 tick 寫一行到 config/Atlas/snapspeed-*.txt，掉下去時可以拿來查原因。");
        help("Scaffold", "gb2-jump-after-min", "GODBRIDGE2：每放幾格跳一次（最少）。");
        help("Scaffold", "gb2-jump-after-max", "GODBRIDGE2：每放幾格跳一次（最多），每次在最少和最多之間隨機。");
        help("Scaffold", "gb2-jump-delay-min", "GODBRIDGE2：放完最後一格後等幾 tick 才跳（最少）。");
        help("Scaffold", "gb2-jump-delay-max", "GODBRIDGE2：放完最後一格後等幾 tick 才跳（最多）。");
        help("Scaffold", "gb2-reset-after-jumps-min", "GODBRIDGE2：跳幾次後重新開始（含最後那一跳，落地後停下、蹲、重新轉好視角）（最少）。");
        help("Scaffold", "gb2-reset-after-jumps-max", "GODBRIDGE2：跳幾次後重新開始（最多）。");
        help("Scaffold", "gb2-start-delay-min", "GODBRIDGE2：開始時先站著幾 tick 再走（最少）。");
        help("Scaffold", "gb2-start-delay-max", "GODBRIDGE2：開始時先站著幾 tick 再走（最多）。");
        help("Scaffold", "gb2-start-crouch", "GODBRIDGE2：開始時前 5-7 tick 蹲下。關掉也會在還在滑動時蹲，避免滑出邊緣。");
        help("Scaffold", "moonwalk-width-min", "MOONWALK：離中線最少擺多遠（格）。");
        help("Scaffold", "moonwalk-width-max", "MOONWALK：離中線最多擺多遠（格），每次轉向重新隨機。上限 0.2。");
        help("Scaffold", "moonwalk-middle-min", "MOONWALK：中線位置（最少），0.5 = 方塊正中間。");
        help("Scaffold", "moonwalk-middle-max", "MOONWALK：中線位置（最多），每隔一段時間在兩者之間重新隨機。");
        help("Scaffold", "moonwalk-redraw-min", "MOONWALK：每隔幾 tick 重新隨機中線（最少）。");
        help("Scaffold", "moonwalk-redraw-max", "MOONWALK：每隔幾 tick 重新隨機中線（最多）。");
        help("Scaffold", "sure-place", "盡量不漏放：先模擬接下來兩個 tick 的移動，算出哪一格方塊會接住你；快要掉下去而視角還沒對到那個面時，那一 tick 不限轉速直接轉過去，選一個吸附到滑鼠格點後仍然打得到的位置，必要時同一 tick 補第二格。safe-walk（或 edge-stop）開著時，地上的邊緣由它們撐住，所以只有在空中（跳、keep-y、往上蓋）才會快速轉頭。快速轉頭比較容易被轉頭檢查抓。BACKWARDS、MOONWALK 固定往後的 yaw 打不到面時（人偏離橋的中線），會在同一個 yaw 重新找 pitch，找不到才改用對得到面的視角。某個面放不進去（裡面有東西）時，2 tick 後就重試，不是 10 tick。漏放時會把原因寫進 config/Atlas/notes-*.txt。只在 DEFAULT、BACKWARDS、SMOOTH、Hypixel、MOONWALK、GODBRIDGE2 模式。");
        help("Scaffold", "pause-on-correction", "被伺服器拉回後，等一個來回延遲再放方塊；被退回的方塊也會暫停。避免在錯的位置連續放出 ghost block。");
        help(cl, "pre-aim", "還沒到時機前先把頭轉到大概的位置，等一下轉比較少。");
        help(cl, "counter-knockback", "被打飛時往回走，抵銷一部分擊退。");
        help(cl, "auto-ladder", "接不到方塊時嘗試放梯子。");
        help(cl, "only-on-depletion", "只有手上方塊用完時才自動換格子。");
        help(cl, "pause-autoclicker", "接的時候暫停 AutoClicker。");
        help(cl, "disable-after", "接完一次就自動關閉 Clutch。");

        String rt = "Rotations";
        help(rt, "speed-noise", "轉頭速度上下浮動的幅度（常態分佈的標準差，% 為每步的比例）。");
        help(rt, "curve", "轉頭路徑偏離直線的幅度（每步的 %）。0 = 直線。");
        help(rt, "curve-smooth", "弧線的平滑度：越高，每 tick 的偏移越延續上一 tick。");
        help(rt, "ease", "接近目標時減速，不會全速衝到再急停。");
        help(rt, "ease-zone", "剩下幾度以內開始減速。");
        help(rt, "ease-floor", "減速時每 tick 最少還轉幾度，保證一定轉得到。");

        String pt = "PlayTracker";
        help(pt, "show-today", "同時顯示今天累計的時間與場數。");
        help(pt, "show-wins", "顯示勝敗場數。");
        help(pt, "show-mitigation", "偵測到被減傷或連續打不到時，多顯示一行提醒（需要 FlagDetector）。");
        help(pt, "mitigation-always", "沒有減傷時也顯示「減傷 無」。");

        String fd = "FlagDetector";
        help(fd, "detect-rejects", "方塊被伺服器退回時回報，並直接算給放那格的模組。");
        help(fd, "detect-low-damage", "偵測打中但傷害偏低（減傷），以及連續打不到。");
        help(fd, "damage-chat", "每一刀都在聊天欄顯示實際傷害與原版最低應有的傷害。");
        help(fd, "check-taken", "用你吃到的傷害來確認減傷：舉劍有沒有用、傷害有沒有變高。警告會寫 confirmed（確認）或 unsure（不確定）。只看不改。");
        help(fd, "clear-block", "劍在被打的前後都舉了至少這麼多毫秒，那次格擋才拿來判斷。數字越大越準，但能用的次數越少。");
        help(fd, "round-summary", "每場結束在 damage-rounds.txt 記一行：有沒有減傷、從第幾下開始、之前各模組做了什麼。有減傷時聊天欄也會說。");
        help(fd, "blame", "顯示是哪個模組最可能造成這次 flag。");
        help(fd, "blame-window", "歸因時往前看幾秒內的模組動作。");
        help(fd, "min-distance", "拉回小於這個距離就不回報。");
        help(fd, "far-setbacks", "被拉回很遠（超過 teleport-distance），而且是回到你之前站過的地方時，當成拉回來回報，並把前後每一刻的位置記進 farback 檔案。重生點不算。");
        help(fd, "trail-seconds", "上面那個檔案要記下被拉回之前幾秒的位置。");
        help(fd, "group-bursts", "短時間內連續的拉回合併成一行。");
    }
}
