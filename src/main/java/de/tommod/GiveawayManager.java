package de.tommod;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** Verbindet Twitch-Chat, Giveaway, Hologramm und Glücksrad. */
public final class GiveawayManager {
    private static final Hologram HOLOGRAM = new Hologram();
    private static Giveaway giveaway;
    private static TwitchChat chat;
    private static ItemStack icon = ItemStack.EMPTY;

    private GiveawayManager() {
    }

    public static boolean isActive() {
        return giveaway != null;
    }

    static Giveaway current() {
        return giveaway;
    }

    static void start(String channel, String keyword, int seconds, String prize, ItemStack prizeIcon) {
        end();
        Giveaway current = new Giveaway(keyword, seconds);
        current.prize = prize;
        icon = prizeIcon;
        giveaway = current;
        // Die Verbindung bleibt bis /giveaway end offen, damit der Gewinner-Chat ankommt.
        chat = new TwitchChat(channel,
                (name, message) -> current.onMessage(name, message, System.currentTimeMillis()));
    }

    static boolean drawNow() {
        return giveaway != null && giveaway.drawNow(System.currentTimeMillis());
    }

    static boolean reroll() {
        return giveaway != null && giveaway.reroll(System.currentTimeMillis());
    }

    public static boolean end() {
        if (giveaway == null) {
            return false;
        }
        chat.close();
        chat = null;
        giveaway = null;
        HOLOGRAM.remove();
        Avatars.clear();
        return true;
    }

    static void tick(Minecraft client) {
        if (giveaway == null) {
            return;
        }
        long now = System.currentTimeMillis();
        boolean connected = chat.status() == TwitchChat.Status.CONNECTED;
        if (connected) {
            giveaway.startTimer(now);
        }
        giveaway.drawIfDue(now);
        String winner = giveaway.winnerName();
        if (winner != null) {
            Avatars.load(winner); // schon während des Drehens laden
        }
        List<String> lines = giveaway.hologramLines(now, connected);
        HOLOGRAM.update(client, Heads.text(String.join("\n", lines)), lines.size(), icon, 0);
    }
}
