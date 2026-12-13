package de.tommod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Gebote und Timer einer Auktion, unabhängig von Minecraft. */
class Auction {
    record Bid(String name, double amount) {
    }

    // "[HugoSMP] Du hast $1 von Spieler erhalten." Muss am Anfang stehen, damit niemand im Chat Gebote fälschen kann.
    private static final Pattern PAYMENT = Pattern.compile(
            "^\\s*(?:\\[?\\s*hugosmp\\s*\\]?\\s*[»›>|:•\\-]*\\s*)?du hast\\s*\\$?\\s?([0-9][0-9.,]*)\\s?([kmb])?\\s?\\$?"
                    + "\\s*von\\s+(.+?)\\s+erhalten");

    final String item;
    final double startPrice;
    final boolean addUp;
    private final long deadline;
    private boolean stopped;
    private int version;
    private final Map<String, Bid> bids = new LinkedHashMap<>(); // Reihenfolge des letzten Gebots

    Auction(String item, double startPrice, boolean addUp, long deadline) {
        this.item = item;
        this.startPrice = startPrice;
        this.addUp = addUp;
        this.deadline = deadline;
    }

    /**
     * Erkennt eine Zahlung. {@code normalized} ist der Text in normalen Kleinbuchstaben,
     * {@code original} derselbe Text mit richtiger Schreibweise (gleiche Länge).
     */
    static Bid parsePayment(String normalized, String original) {
        Matcher match = PAYMENT.matcher(normalized);
        if (!match.find()) {
            return null;
        }
        // Vor dem Namen kann ein Rang stehen, der Name ist das letzte Wort.
        String[] words = original.substring(match.start(3), match.end(3)).trim().split("\\s+");
        String name = words[words.length - 1].replaceAll("^[\\[\\(<]+|[\\]\\)>]+$", "");
        if (!name.matches("[.*]?[A-Za-z0-9_]{1,16}")) {
            return null;
        }
        String suffix = match.group(2) == null ? "" : match.group(2);
        double amount = SellStats.parseMoney("$" + match.group(1) + suffix);
        return amount > 0 ? new Bid(name, amount) : null;
    }

    boolean isOver(long now) {
        return stopped || now >= deadline;
    }

    void stop() {
        stopped = true;
        version++;
    }

    long secondsLeft(long now) {
        return isOver(now) ? 0 : (deadline - now + 999) / 1000;
    }

    /** false, wenn die Auktion schon vorbei ist. */
    boolean addPayment(Bid payment, long now) {
        if (isOver(now)) {
            return false;
        }
        String key = payment.name().toLowerCase(Locale.ROOT);
        Bid old = bids.get(key);
        double amount = old == null ? payment.amount()
                : addUp ? old.amount() + payment.amount() : Math.max(old.amount(), payment.amount());
        if (old == null || amount > old.amount()) {
            bids.remove(key); // bei Gleichstand liegt vorne, wer zuerst so hoch war
            bids.put(key, new Bid(payment.name(), amount));
            version++;
        }
        return true;
    }

    /** Höchstes Gebot zuerst. */
    List<Bid> ranking() {
        List<Bid> list = new ArrayList<>(bids.values());
        list.sort(Comparator.comparingDouble(Bid::amount).reversed());
        return list;
    }

    /** null, solange niemand mindestens das Startgebot erreicht hat. */
    Bid leader() {
        List<Bid> list = ranking();
        return list.isEmpty() || list.get(0).amount() < startPrice ? null : list.get(0);
    }

    int version() {
        return version;
    }

    static String clock(long seconds) {
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    List<String> hologramLines(long now) {
        String rule = "§1§m                    §r §b✦ §1§m                    ";
        List<String> lines = new ArrayList<>();
        lines.add(rule);
        lines.add("§9§lAUK§b§lTION");
        lines.add("§f§l" + item.replace("§", "").replace("{", "(").replace("}", ")"));
        lines.add(isOver(now) ? "§c§lVorbei!" : "§7Noch §b§l" + clock(secondsLeft(now)));
        lines.add(" ");
        Bid leader = leader();
        if (leader == null) {
            lines.add("§7Biete mit §b§l/pay");
            if (startPrice > 0) {
                lines.add("§7Startgebot §f" + SellStats.money(startPrice));
            }
        } else {
            lines.add(isOver(now) ? "§7Gewinner" : "§7Höchstgebot");
            lines.add("§b§l★ {head:" + leader.name() + "} §b§l" + leader.name() + " §f§l" + SellStats.money(leader.amount()));
            List<Bid> list = ranking();
            for (int i = 1; i < Math.min(5, list.size()); i++) {
                lines.add("§9" + (i + 1) + ". {head:" + list.get(i).name() + "} §f" + list.get(i).name()
                        + " §3" + SellStats.money(list.get(i).amount()));
            }
        }
        lines.add(rule);
        return lines;
    }
}
