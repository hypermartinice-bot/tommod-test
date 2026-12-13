package de.tommod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Verbindet Auktion, Servermeldungen, Hologramm und Bildschirmanzeige. */
final class AuctionManager {
    private static final Hologram HOLOGRAM = new Hologram();
    private static Auction auction;
    private static ItemStack icon = ItemStack.EMPTY;
    /** false = Anzeige am Bildschirm statt Hologramm. */
    static boolean hologramMode = true;

    private AuctionManager() {
    }

    static Auction current() {
        return auction;
    }

    static void start(String item, ItemStack stack, double startPrice, int seconds, boolean addUp) {
        close();
        icon = stack.copy();
        auction = new Auction(item, startPrice, addUp, System.currentTimeMillis() + seconds * 1000L);
        log("--- Auktion: " + item + " ---");
    }

    static void close() {
        auction = null;
        HOLOGRAM.remove();
    }

    /** true, wenn die Meldung eine Zahlung an dich war. */
    static boolean onServerMessage(Minecraft client, String message) {
        String original = ChatFormatting.stripFormatting(message);
        Auction.Bid payment = Auction.parsePayment(SpawnerMacro.normalize(original), original);
        if (payment == null) {
            return false;
        }
        if (auction != null && Server.onHugoSmp(client)) {
            boolean counted = auction.addPayment(payment, System.currentTimeMillis());
            log(payment.name() + " " + payment.amount() + (counted ? "" : " (nach Auktionsende)"));
            if (!counted && client.player != null) {
                client.player.displayClientMessage(Component.literal("§cZahlung nach Auktionsende von "
                        + payment.name() + ": " + SellStats.money(payment.amount()) + " - bitte zurückzahlen!"), false);
            }
        }
        return true;
    }

    /** Jede Zahlung wird mitgeschrieben, damit du Überbotenen ihr Geld zurückgeben kannst. */
    private static void log(String line) {
        try {
            Files.writeString(FabricLoader.getInstance().getConfigDir().resolve("tommod-auction-log.txt"),
                    LocalDateTime.now().withNano(0) + "  " + line + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            // die Liste im Spiel bleibt trotzdem
        }
    }

    static void tick(Minecraft client) {
        if (auction == null || !hologramMode) {
            HOLOGRAM.remove();
            return;
        }
        // Läuft gleichzeitig ein Giveaway, steht die Auktion daneben.
        double side = GiveawayManager.isActive() ? 3.5 : 0;
        List<String> lines = auction.hologramLines(System.currentTimeMillis());
        HOLOGRAM.update(client, Heads.text(String.join("\n", lines)), lines.size(), icon, side);
    }

    /** Anzeige oben links im Bildschirm-Modus. */
    static void renderHud(GuiGraphics g) {
        Minecraft client = Minecraft.getInstance();
        if (auction == null || hologramMode || client.screen != null) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Auction.Bid> ranking = auction.ranking();
        int rows = Math.max(1, Math.min(5, ranking.size()));
        Draw.window(g, 6, 6, 180, 44 + rows * 11);
        g.drawString(client.font, "§lAUKTION", 13, 12, Draw.CYAN, true);
        String time = auction.isOver(now) ? "Vorbei" : Auction.clock(auction.secondsLeft(now));
        g.drawString(client.font, time, 179 - client.font.width(time), 12, Draw.WHITE, true);
        g.drawString(client.font, client.font.plainSubstrByWidth(auction.item, 146), 13, 24, Draw.WHITE, true);
        if (ranking.isEmpty()) {
            g.drawString(client.font, "Noch kein Gebot", 13, 38, Draw.GRAY, true);
        }
        for (int i = 0; i < Math.min(5, ranking.size()); i++) {
            Auction.Bid bid = ranking.get(i);
            String amount = SellStats.money(bid.amount());
            int color = i == 0 && auction.leader() != null ? Draw.GREEN : Draw.GRAY;
            String style = color == Draw.GREEN ? "§a" : "§7";
            g.drawString(client.font, Heads.text(style + (i + 1) + ". §r{head:" + bid.name() + "} " + style + bid.name()),
                    13, 38 + i * 11, Draw.WHITE, true);
            g.drawString(client.font, amount, 179 - client.font.width(amount), 38 + i * 11, color, true);
        }
    }
}
