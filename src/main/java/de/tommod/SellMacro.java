package de.tommod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Öffnet /sell, legt die ausgewählten Items hinein und drückt auf den Haken,
 * sobald das Verkaufsmenü voll ist.
 */
class SellMacro {
    private static final String MENU_TITLE = "items verkaufen";
    private static final String BUTTON_NAME = "verkaufen";
    private static final int DEFAULT_WAIT_SECONDS = 5;
    private static final int OPEN_DELAY = 4;
    private static final int CLICK_DELAY = 1;
    private static final int STACKS_PER_CLICK = 2;
    private static final int AFTER_SALE_DELAY = 8;
    private static final long ANSWER_MILLIS = 3_000; // so lange zählt die Antwort des Servers
    private static final long TEST_MILLIS = 60_000;

    private enum Test { OFF, PREPARE, RUNNING, FINISH }

    private final Set<String> selected = new TreeSet<>();
    private boolean active;
    private int closedTicks;
    private int openTicks;
    private int cooldown;
    private int justSold;
    private int waitSeconds = DEFAULT_WAIT_SECONDS;

    final SellStats stats = new SellStats();
    private Test test = Test.OFF;
    private long testEnd;
    private long phaseStart;
    private boolean finalSaleDone;
    private double testRevenue;
    private boolean stopAfterTest;
    private long soldAt;
    private boolean saleCounts;

    boolean isActive() {
        return active;
    }

    // ---- Auswahl ----

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tommod-sell.txt");
    }

    private static Path waitFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("tommod-sell-wait.txt");
    }

    int waitSeconds() {
        return waitSeconds;
    }

    /** Pause, bis das Menü nach dem Schließen wieder geöffnet wird. */
    void setWaitSeconds(int seconds) {
        waitSeconds = seconds;
        try {
            Files.writeString(waitFile(), Integer.toString(seconds));
        } catch (IOException ignored) {
            // dann gilt der Wert nur bis zum Neustart
        }
    }

    private int waitTicks() {
        return waitSeconds * 20;
    }

    private static Path statsFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("tommod-sell-stats.txt");
    }

    void saveStats() {
        stats.save(statsFile());
    }

    void load() {
        stats.load(statsFile());
        try {
            int seconds = Integer.parseInt(Files.readString(waitFile()).trim());
            if (seconds >= 5 && seconds <= 3600) {
                waitSeconds = seconds;
            }
        } catch (IOException | NumberFormatException ignored) {
            // Standard bleibt 5 Sekunden
        }
        try {
            selected.addAll(Files.readAllLines(file(), StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // noch nichts ausgewählt
        }
    }

    private void save() {
        try {
            Files.write(file(), selected, StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // dann gilt die Auswahl nur bis zum Neustart
        }
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    boolean isSelected(Item item) {
        return selected.contains(id(item));
    }

    int selectedCount() {
        return selected.size();
    }

    void toggleItem(Item item) {
        if (!selected.remove(id(item))) {
            selected.add(id(item));
        }
        save();
    }

    void clearSelection() {
        selected.clear();
        save();
    }

    // ---- Ablauf ----

    static boolean isSellMenu(Screen screen) {
        return screen instanceof AbstractContainerScreen
                && SpawnerMacro.normalize(screen.getTitle().getString()).contains(MENU_TITLE);
    }

    void toggle(Minecraft client) {
        if (active) {
            stop();
            if (isSellMenu(client.screen)) {
                client.player.closeContainer();
            }
        } else if (!Server.onHugoSmp(client)) {
            message(client, "§cSellmacro geht nur auf hugosmp.net");
        } else if (selected.isEmpty()) {
            message(client, "§eWähle zuerst im Menü Items für das Sellmacro aus");
        } else {
            active = true;
            closedTicks = waitTicks(); // sofort öffnen
            justSold = 0;
            openTicks = 0;
            stats.startSession(System.currentTimeMillis());
        }
    }

    void tick(Minecraft client, KeyMapping key, SpawnerMacro spawner) {
        while (key.consumeClick()) {
            if (client.player != null) {
                toggle(client);
            }
        }
        if (client.player == null || client.level == null || client.gameMode == null) {
            if (active) {
                stop();
            }
            return;
        }
        if (active && !Server.onHugoSmp(client)) {
            stop();
            message(client, "§cSellmacro AUS (nur auf HugoSMP)");
        }
        if (!active) {
            return;
        }
        tickTest(client);
        if (!active) {
            return;
        }

        // Läuft gleichzeitig das Spawner-Macro, bekommt es kurz Vorrang.
        if (spawner.wantsToRun(client)) {
            if (isSellMenu(client.screen)) {
                client.player.closeContainer();
                closedTicks = waitTicks() - 20; // danach gleich weitermachen
            }
            return;
        }

        if (isSellMenu(client.screen)) {
            closedTicks = 0;
            openTicks++;
            if (justSold > 0) {
                justSold--;
            }
            if (cooldown > 0) {
                cooldown--;
            } else if (openTicks >= OPEN_DELAY) {
                step(client, ((AbstractContainerScreen<?>) client.screen).getMenu());
            }
        } else {
            openTicks = 0;
            if (justSold > 0) {
                // Der Server hat das Menü nach dem Verkaufen geschlossen: gleich von vorne.
                justSold = 0;
                closedTicks = waitTicks() - 20;
            }
            closedTicks = Math.min(closedTicks + 1, waitTicks());
            // Chat, Inventar usw. nicht stören, erst danach öffnen.
            if (closedTicks >= waitTicks() && client.screen == null) {
                closedTicks = 0;
                client.player.connection.sendCommand("sell");
            }
        }
    }

    private void step(Minecraft client, AbstractContainerMenu menu) {
        if (test == Test.FINISH && finalSaleDone) {
            flushed(client); // nur noch auf den Betrag warten
            return;
        }
        // Eine laufende Farm liefert dauernd nach, deshalb im Test spätestens nach 2,5 s verkaufen.
        if ((test == Test.PREPARE || test == Test.FINISH) && System.currentTimeMillis() - phaseStart > 2_500) {
            sellIfNeeded(client, menu);
            return;
        }
        for (int moved = 0; moved < STACKS_PER_CLICK; moved++) {
            if (!moveOne(client, menu)) {
                if (moved == 0) {
                    sellIfNeeded(client, menu);
                }
                return;
            }
            cooldown = CLICK_DELAY;
        }
    }

    private boolean moveOne(Minecraft client, AbstractContainerMenu menu) {
        Slot button = sellButton(client, menu);
        boolean hasEmptySlot = hasEmptySlot(client, menu);
        for (Slot slot : menu.slots) {
            if (slot.container == client.player.getInventory() && slot.hasItem()
                    && isSelected(slot.getItem().getItem())
                    && (hasEmptySlot || fitsIntoStack(client, menu, button, slot.getItem()))) {
                click(client, menu, slot, ClickType.QUICK_MOVE);
                return true;
            }
        }
        return false;
    }

    /** Verkauft, wenn das Menü voll ist oder der Minutentest gerade leerräumt. */
    private void sellIfNeeded(Minecraft client, AbstractContainerMenu menu) {
        long items = 0;
        for (Slot slot : menu.slots) {
            if (slot.container != client.player.getInventory() && slot.hasItem() && !isButton(slot)) {
                items += slot.getItem().getCount();
            }
        }
        boolean flush = test == Test.PREPARE || test == Test.FINISH;
        if (flush ? items == 0 : hasEmptySlot(client, menu)) {
            if (flush) {
                flushed(client);
            }
            return;
        }
        Slot button = sellButton(client, menu);
        if (button == null) {
            message(client, "§cHaken \"Verkaufen\" nicht gefunden");
            cooldown = 20;
            return;
        }
        click(client, menu, button, ClickType.PICKUP);
        stats.addItems(items);
        soldAt = System.currentTimeMillis();
        saleCounts = test == Test.RUNNING || test == Test.FINISH;
        justSold = 60;
        cooldown = AFTER_SALE_DELAY;
        if (test == Test.PREPARE) {
            flushed(client); // ab jetzt läuft die Testminute
        } else if (test == Test.FINISH) {
            finalSaleDone = true;
        }
    }

    private static boolean isButton(Slot slot) {
        return slot.hasItem()
                && SpawnerMacro.normalize(slot.getItem().getHoverName().getString()).contains(BUTTON_NAME);
    }

    private Slot sellButton(Minecraft client, AbstractContainerMenu menu) {
        for (Slot slot : menu.slots) {
            if (slot.container != client.player.getInventory() && isButton(slot)) {
                return slot;
            }
        }
        return null;
    }

    private boolean hasEmptySlot(Minecraft client, AbstractContainerMenu menu) {
        for (Slot slot : menu.slots) {
            if (slot.container != client.player.getInventory() && !slot.hasItem()) {
                return true;
            }
        }
        return false;
    }

    // ---- Statistik und Minutentest ----

    /** Liest nach einem Verkauf den Betrag aus der Antwort des Servers. */
    void onServerMessage(String message) {
        long now = System.currentTimeMillis();
        if (soldAt == 0 || now - soldAt > ANSWER_MILLIS) {
            return;
        }
        double amount = SellStats.parseMoney(SpawnerMacro.normalize(message));
        if (amount < 0) {
            return;
        }
        soldAt = 0;
        stats.addSale(amount, now);
        if (saleCounts) {
            testRevenue += amount;
        }
        saveStats();
    }

    boolean isTesting() {
        return test != Test.OFF;
    }

    /** Erst wird das Inventar leerverkauft, dann zählt 60 Sekunden lang jeder Verkauf. */
    void startTest(Minecraft client) {
        if (test != Test.OFF) {
            return;
        }
        boolean wasActive = active;
        if (!active) {
            toggle(client);
        }
        if (active) {
            stopAfterTest = !wasActive;
            testRevenue = 0;
            test = Test.PREPARE;
            phaseStart = System.currentTimeMillis();
            closedTicks = waitTicks();
        }
    }

    private void tickTest(Minecraft client) {
        long now = System.currentTimeMillis();
        if (test == Test.PREPARE && now - phaseStart > 10_000) {
            flushed(client); // Menü ging nicht auf oder leert sich nicht
        } else if (test == Test.RUNNING && now >= testEnd) {
            test = Test.FINISH;
            phaseStart = now;
            finalSaleDone = false;
            if (!isSellMenu(client.screen)) {
                closedTicks = waitTicks();
            }
        } else if (test == Test.FINISH && now - phaseStart > 10_000) {
            finishTest(client);
        }
    }

    private void flushed(Minecraft client) {
        if (test == Test.PREPARE) {
            test = Test.RUNNING;
            testEnd = System.currentTimeMillis() + TEST_MILLIS;
        } else if (test == Test.FINISH
                && (soldAt == 0 || System.currentTimeMillis() - soldAt > ANSWER_MILLIS)) {
            finishTest(client); // der letzte Betrag ist angekommen oder kommt nicht mehr
        }
    }

    private void finishTest(Minecraft client) {
        test = Test.OFF;
        stats.addTest(testRevenue);
        saveStats();
        client.player.displayClientMessage(Component.literal(
                "§bMinutentest fertig: §f" + SellStats.money(testRevenue) + " §7(gespeichert unter Tests)"), false);
        if (stopAfterTest) {
            toggle(client);
        }
    }

    /** Schaltet aus; ein laufender Test wird dabei abgebrochen. */
    private void stop() {
        active = false;
        test = Test.OFF;
        stats.endSession(System.currentTimeMillis());
    }

    private boolean fitsIntoStack(Minecraft client, AbstractContainerMenu menu, Slot button, ItemStack stack) {
        for (Slot slot : menu.slots) {
            if (slot == button || slot.container == client.player.getInventory()) {
                continue;
            }
            ItemStack there = slot.getItem();
            if (ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < there.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private void click(Minecraft client, AbstractContainerMenu menu, Slot slot, ClickType type) {
        client.gameMode.handleInventoryMouseClick(menu.containerId, slot.index, 0, type, client.player);
    }

    /** Anzeige oben rechts. */
    void renderBadge(GuiGraphics g, KeyMapping key) {
        if (!active) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        String keyName = key.isUnbound() ? "Menü" : key.getTranslatedKeyMessage().getString().toUpperCase();
        String text = "Sellmacro aktiviert (" + keyName + " zum Beenden)";
        if (test == Test.PREPARE) {
            text += " · Test startet...";
        } else if (test == Test.RUNNING) {
            long seconds = Math.max(0, (testEnd - System.currentTimeMillis() + 999) / 1000);
            text += " · Test " + seconds + "s " + SellStats.money(testRevenue);
        } else if (test == Test.FINISH) {
            text += " · Test wird ausgewertet";
        }
        if (!isSellMenu(client.screen)) {
            int left = Math.max(0, (waitTicks() - closedTicks + 19) / 20);
            text += String.format(" · /sell in %d:%02d", left / 60, left % 60);
        }
        int w = client.font.width(text) + 18;
        int x = g.guiWidth() - w - 4;
        Draw.card(g, x, 3, w, 14, Draw.BACKGROUND, Draw.BLUE);
        Draw.dot(g, x + 5, 8, Draw.GREEN);
        g.drawString(client.font, text, x + 14, 6, Draw.WHITE, true);
    }

    private void message(Minecraft client, String text) {
        if (client.player != null) {
            client.player.displayClientMessage(Component.literal(text), true);
        }
    }
}
