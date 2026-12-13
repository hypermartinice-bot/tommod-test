package de.tommod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Umsatz, verkaufte Items und gespeicherte Minutentests. Unabhängig von Minecraft. */
class SellStats {
    static final long DAY_MILLIS = 24L * 60 * 60 * 1000;
    private static final String NUMBER = "([0-9](?:[0-9.,']*[0-9])?)";
    private static final String SUFFIX = "(?:\\s?([kKmMbB])(?![A-Za-z]))?";
    // "$4.6K" oder "4.600$" / "4,600 Coins"
    private static final Pattern BEFORE = Pattern.compile("\\$\\s?" + NUMBER + SUFFIX);
    private static final Pattern AFTER = Pattern.compile(NUMBER + SUFFIX + "\\s?(?:\\$|€|(?i:coins|münzen|dollar))");

    static final class Test {
        String name;
        final double amount;

        Test(String name, double amount) {
            this.name = name;
            this.amount = amount;
        }
    }

    private record Sale(long time, double amount) {
    }

    private final List<Sale> lastDay = new ArrayList<>();
    final List<Test> tests = new ArrayList<>(); // neueste zuerst
    private double total;

    private double sessionRevenue;
    private long sessionItems;
    private long sessionStart;
    private long sessionEnd;

    /** Geldbetrag aus einer Servermeldung, oder -1 wenn keiner drinsteht. */
    static double parseMoney(String text) {
        Matcher match = BEFORE.matcher(text);
        if (!match.find()) {
            match = AFTER.matcher(text);
            if (!match.find()) {
                return -1;
            }
        }
        String number = match.group(1).replace("'", "");
        String suffix = match.group(2) == null ? "" : match.group(2).toLowerCase(Locale.ROOT);
        int last = Math.max(number.lastIndexOf('.'), number.lastIndexOf(','));
        int decimals = last < 0 ? 0 : number.length() - last - 1;
        boolean decimal = last >= 0 && (decimals != 3 || !suffix.isEmpty());
        String digits = decimal
                ? number.substring(0, last).replaceAll("[.,]", "") + "." + number.substring(last + 1)
                : number.replaceAll("[.,]", "");
        double factor = switch (suffix) {
            case "k" -> 1e3;
            case "m" -> 1e6;
            case "b" -> 1e9;
            default -> 1;
        };
        return Double.parseDouble(digits) * factor;
    }

    static String money(double value) {
        if (value >= 1e9) {
            return String.format(Locale.US, "$%.1fB", value / 1e9);
        }
        if (value >= 1e6) {
            return String.format(Locale.US, "$%.1fM", value / 1e6);
        }
        if (value >= 1e3) {
            return String.format(Locale.US, "$%.1fK", value / 1e3);
        }
        return String.format(Locale.US, "$%.0f", value);
    }

    void startSession(long now) {
        sessionRevenue = 0;
        sessionItems = 0;
        sessionStart = now;
        sessionEnd = 0;
    }

    void endSession(long now) {
        sessionEnd = now;
    }

    void addItems(long count) {
        sessionItems += count;
    }

    void addSale(double amount, long now) {
        sessionRevenue += amount;
        total += amount;
        lastDay.add(new Sale(now, amount));
        lastDay.removeIf(sale -> now - sale.time() > DAY_MILLIS);
    }

    double sessionRevenue() {
        return sessionRevenue;
    }

    long sessionItems() {
        return sessionItems;
    }

    long runtimeSeconds(long now) {
        if (sessionStart == 0) {
            return 0;
        }
        return ((sessionEnd == 0 ? now : sessionEnd) - sessionStart) / 1000;
    }

    /** -1, solange das Macro noch keine Minute gelaufen ist. */
    double perHour(long now) {
        long seconds = runtimeSeconds(now);
        return seconds < 60 ? -1 : sessionRevenue * 3600 / seconds;
    }

    double last24Hours(long now) {
        return lastDay.stream().filter(sale -> now - sale.time() <= DAY_MILLIS).mapToDouble(Sale::amount).sum();
    }

    double total() {
        return total;
    }

    void addTest(double amount) {
        int number = tests.size() + 1;
        tests.add(0, new Test("Test " + number, amount));
    }

    void load(Path file) {
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t", 3);
                try {
                    if (parts[0].equals("total") && parts.length == 2) {
                        total = Double.parseDouble(parts[1]);
                    } else if (parts[0].equals("sale") && parts.length == 3) {
                        lastDay.add(new Sale(Long.parseLong(parts[1]), Double.parseDouble(parts[2])));
                    } else if (parts[0].equals("test") && parts.length == 3) {
                        tests.add(new Test(parts[2], Double.parseDouble(parts[1])));
                    }
                } catch (NumberFormatException ignored) {
                    // kaputte Zeile überspringen
                }
            }
        } catch (IOException ignored) {
            // noch keine Statistik
        }
    }

    void save(Path file) {
        List<String> lines = new ArrayList<>();
        lines.add("total\t" + total);
        lastDay.forEach(sale -> lines.add("sale\t" + sale.time() + "\t" + sale.amount()));
        tests.forEach(test -> lines.add("test\t" + test.amount + "\t" + test.name));
        try {
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // dann gilt alles nur bis zum Neustart
        }
    }
}
