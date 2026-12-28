package pug.pay;

import java.util.*;
import java.util.regex.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public class PugPay implements ClientModInitializer {
    record Pay(String name, String shown, int tier) {}
    static final String[] TITLES = {"PAYMENT", "NICE!", "HUGE!", "INSANE!!", "GODLIKE!!!"};
    static final int[] COLORS = {0xFFFFD700, 0xFF45B6FF, 0xFFB56BFF, 0xFF4DF3FF, 0xFFFFC52E};
    static final long[] MILLIS = {3000, 4000, 5000, 7000, 10000};
    static final Pattern PAID = Pattern.compile("^(?:\\[[^\\]:]*\\]|[^\\w.\\[:])*(\\.?\\w{2,16}) paid you \\$ ?([\\d,.]+)([KMBT]?)\\.?$", Pattern.CASE_INSENSITIVE);
    static final Deque<Pay> QUEUE = new ArrayDeque<>();
    static Pay now;
    static long start;

    @Override
    public void onInitializeClient() {
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            var server = Minecraft.getInstance().getCurrentServer();
            if (!overlay && server != null && server.ip.toLowerCase(Locale.ROOT).contains("donutsmp"))
                read(msg.getString().replaceAll("§.", "").trim(), false);
        });
        ClientSendMessageEvents.ALLOW_CHAT.register(msg -> {
            String[] part = msg.trim().split("\\s+");
            if (!part[0].equalsIgnoreCase("!pugtest")) return true;
            if (part.length > 1) read("Tester paid you $ " + part[1], true);
            return false; // never sent to the server
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("pugpay", "alert"), (g, delta) -> draw(g));
    }

    static void read(String text, boolean test) {
        Matcher m = PAID.matcher(text);
        if (!m.matches()) return;
        double v;
        try { v = Double.parseDouble(m.group(2).replace(",", "")); } catch (NumberFormatException e) { return; }
        String s = m.group(3).toUpperCase(Locale.ROOT);
        v *= switch (s) { case "K" -> 1e3; case "M" -> 1e6; case "B" -> 1e9; case "T" -> 1e12; default -> 1; };
        int tier = v >= 1e9 ? 4 : v >= 1e8 ? 3 : v >= 1e7 ? 2 : v > 500 ? 1 : 0;
        if (QUEUE.size() < 20) QUEUE.add(new Pay((test ? "[TEST] " : "") + m.group(1), "$" + m.group(2) + s, tier));
    }

    static void image(GuiGraphicsExtractor g, String name, float x, float y, int size, float angle, int color) {
        var p = g.pose();
        p.pushMatrix();
        p.translate(x, y);
        p.rotate(angle);
        g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("pugpay", "textures/" + name + ".png"),
            -size / 2, -size / 2, 0, 0, size, size, size, size, color);
        p.popMatrix();
    }

    static void words(GuiGraphicsExtractor g, String text, float x, float y, float scale, int color) {
        var p = g.pose();
        p.pushMatrix();
        p.translate(x, y);
        p.scale(scale, scale);
        g.centeredText(Minecraft.getInstance().font, text, 0, -4, color);
        p.popMatrix();
    }

    static void draw(GuiGraphicsExtractor g) {
        long time = System.currentTimeMillis();
        if (now != null && time - start > MILLIS[now.tier]) now = null;
        if (now == null) {
            now = QUEUE.poll();
            if (now == null) return;
            start = time;
            var sound = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("pugpay", "tier" + now.tier));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1f, 1f));
        }
        int tier = now.tier, color = COLORS[tier];
        float t = (time - start) / 1000f, left = (MILLIS[tier] - (time - start)) / 1000f;
        float in = Math.min(1, t / .6f), ease = 1 - (1 - in) * (1 - in) * (1 - in);
        float fade = Math.min(1, Math.min(t * 3, left * 2));
        int alpha = (int) (fade * 255) << 24, white = alpha | 0xFFFFFF;
        int w = g.guiWidth(), h = g.guiHeight(), size = (int) (h * (.32f + tier * .05f));
        float cx = w / 2f, cy = h * .4f;
        if (tier >= 3) g.fill(0, 0, w, h, (int) (fade * 120) << 24);
        if (tier == 4 && t > .6f && t < 1.2f) cx += (float) Math.sin(t * 60) * 4;
        if (tier >= 1) image(g, "rays", cx, cy, size * 2, t * .3f, white);
        if (tier >= 2) image(g, "ring", cx, cy, (int) (size * 1.5f), -t * (tier - 1), white);
        if (tier >= 3) {
            int c = (int) (size * 1.25f);
            image(g, "clock", cx, cy, c, 0, white);
            image(g, "minute", cx, cy, c, t * 9, white);
            image(g, "hour", cx, cy, c, t * 2, white);
        }
        float shake = t > .6f && t < 2.8f ? (float) Math.sin(t * 18) * size * .035f : 0;
        float gap = (1 - ease) * w * .6f;
        image(g, "hand_left", cx - gap, cy + shake, size, 0, white);
        image(g, "hand_right", cx + gap, cy + shake, size, 0, white);
        int coins = tier * tier * 8 + 6;
        for (int i = 0; i < coins; i++) {
            float a = i * 2.39996f, r = ((t * (.35f + (i % 5) * .08f) + i * .137f) % 1) * w * .55f;
            image(g, "coin", cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r, 8 + i % 4 * 3, t * 3 + i, white);
        }
        float pop = 1 + Math.max(0, .8f - t) * 2;
        words(g, TITLES[tier], cx, h * .13f, (2 + tier * .6f) * pop, alpha | (color & 0xFFFFFF));
        words(g, now.shown, cx, h * .74f, 3 + tier * .5f, alpha | 0xFFD700);
        words(g, now.name + " paid you", cx, h * .83f, 1.5f, white);
    }
}
