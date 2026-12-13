package de.tommod;

import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

class GiveawayScreen extends BlueScreen {
    private enum Prize {
        MONEY("Geld"), ITEM("Item"), OTHER("Anderes");

        final String label;

        Prize(String label) {
            this.label = label;
        }
    }

    // Eingaben bleiben bis zum Neustart des Spiels erhalten.
    private static String lastChannel = "";
    private static String lastKeyword = "!join";
    private static String lastMinutes = "5";
    private static Prize prize = Prize.MONEY;
    private static String lastMoney = "";
    private static String lastOther = "";
    private static ItemStack lastStack = ItemStack.EMPTY;

    private String error = "";
    private boolean running;
    private boolean hasWinner;

    GiveawayScreen(Screen parent) {
        super("GIVEAWAY!", parent);
    }

    @Override
    protected int windowHeight() {
        return 228;
    }

    @Override
    protected void init() {
        super.init();
        running = GiveawayManager.isActive();
        int left = width / 2 - 100;
        int top = windowTop();
        if (running) {
            hasWinner = GiveawayManager.current().winnerName() != null;
            if (hasWinner) {
                button(left, top + 90, 200, () -> "⟳ Reroll (neu auslosen)", Draw.CYAN, this::reroll);
            } else {
                button(left, top + 90, 200, () -> "★ Jetzt auslosen", Draw.GREEN, this::drawNow);
            }
            button(left, top + 116, 200, () -> "Giveaway beenden", Draw.RED, () -> {
                GiveawayManager.end();
                error = "";
                rebuildWidgets();
            });
        } else {
            field(left, top + 32, 200, lastChannel, 25, value -> lastChannel = value);
            field(left, top + 66, 200, lastKeyword, 100, value -> lastKeyword = value);
            field(left, top + 100, 60, lastMinutes, 4, value -> lastMinutes = value);
            button(left + 66, top + 100, 134, () -> "Preis: " + prize.label, Draw.CYAN, () -> {
                prize = Prize.values()[(prize.ordinal() + 1) % Prize.values().length];
                rebuildWidgets();
            });
            if (prize == Prize.MONEY) {
                field(left, top + 134, 200, lastMoney, 20, value -> lastMoney = value);
            } else if (prize == Prize.OTHER) {
                field(left, top + 134, 200, lastOther, 40, value -> lastOther = value);
            } else {
                button(left, top + 134, 200,
                        () -> lastStack.isEmpty() ? "Item aus Inventar wählen" : font.plainSubstrByWidth(ItemText.label(lastStack), 190),
                        Draw.BLUE, () -> {
                            if (minecraft.player != null) {
                                minecraft.setScreen(new ItemPickScreen(this, stack -> lastStack = stack));
                            }
                        });
            }
            button(left, top + 160, 200, () -> "Giveaway starten", Draw.BLUE, this::start);
        }
        button(left, top + 202, 200, () -> "Zurück", 0xFF1C3B8A, this::onClose);
    }

    private void field(int x, int y, int width, String value, int maxLength, Consumer<String> save) {
        EditBox box = new EditBox(font, x, y, width, 20, Component.literal("Eingabe"));
        box.setMaxLength(maxLength);
        box.setValue(value);
        box.setResponder(save);
        addRenderableWidget(box);
    }

    private void drawNow() {
        if (GiveawayManager.drawNow()) {
            minecraft.setScreen(null); // damit man das Rad sieht
        } else {
            error = "Noch keine Teilnehmer.";
        }
    }

    @Override
    public void tick() {
        Giveaway giveaway = GiveawayManager.current();
        if (running && giveaway != null && !hasWinner && giveaway.winnerName() != null) {
            rebuildWidgets(); // Timer ist abgelaufen: Knopf auf Reroll umstellen
        }
    }

    private void reroll() {
        if (GiveawayManager.reroll()) {
            minecraft.setScreen(null);
        } else {
            error = "Reroll geht erst nach der Auslosung und wenn noch jemand übrig ist.";
        }
    }

    private void start() {
        String name = lastChannel.trim().toLowerCase(Locale.ROOT);
        String word = lastKeyword.trim();
        int time;
        try {
            time = Integer.parseInt(lastMinutes.trim());
        } catch (NumberFormatException e) {
            time = 0;
        }

        String label = "";
        ItemStack icon = ItemStack.EMPTY;
        if (prize == Prize.MONEY && !lastMoney.isBlank()) {
            double amount = SellStats.parseMoney("$" + lastMoney.trim());
            label = amount > 0 ? SellStats.money(amount) : lastMoney.trim();
            icon = new ItemStack(Items.GOLD_INGOT);
        } else if (prize == Prize.ITEM && !lastStack.isEmpty()) {
            label = ItemText.label(lastStack);
            icon = lastStack.copy();
        } else if (prize == Prize.OTHER) {
            label = lastOther.trim();
        }

        if (!name.matches("[a-z0-9_]{3,25}")) {
            error = "Bitte einen gültigen Twitch-Namen eingeben.";
        } else if (word.isEmpty()) {
            error = "Bitte eine Teilnahme-Nachricht eingeben.";
        } else if (time < 1 || time > 1440) {
            error = "Timer: 1 bis 1440 Minuten.";
        } else if (label.isEmpty()) {
            error = "Was wird verlost?";
        } else if (minecraft.player == null) {
            error = "Du musst in einer Welt oder auf einem Server sein.";
        } else {
            GiveawayManager.start(name, word, time * 60, label, icon);
            minecraft.setScreen(null);
        }
    }

    @Override
    protected void drawContent(GuiGraphics g) {
        int left = width / 2 - 100;
        int top = windowTop();
        Giveaway giveaway = GiveawayManager.current();
        if (running && giveaway != null) {
            g.drawCenteredString(font, "Preis: " + giveaway.prize, width / 2, top + 30, Draw.WHITE);
            g.drawCenteredString(font, "Teilnehmer: " + giveaway.participantCount(), width / 2, top + 46, Draw.WHITE);
            String winner = giveaway.winnerName();
            boolean spinning = giveaway.phase(System.currentTimeMillis()) == Giveaway.Phase.SPINNING;
            g.drawCenteredString(font, spinning ? "Auslosung läuft..." : winner == null ? "Noch kein Gewinner" : "Gewinner: " + winner,
                    width / 2, top + 64, Draw.CYAN);
        } else {
            g.drawString(font, "Dein Twitch-Name", left, top + 22, Draw.GRAY, true);
            g.drawString(font, "Nachricht zum Mitmachen", left, top + 56, Draw.GRAY, true);
            g.drawString(font, "Minuten", left, top + 90, Draw.GRAY, true);
            String what = prize == Prize.MONEY ? "Wie viel Geld? (z. B. 5k)" : prize == Prize.ITEM ? "Welches Item?" : "Was wird verlost?";
            g.drawString(font, what, left, top + 124, Draw.GRAY, true);
        }
        g.drawCenteredString(font, font.plainSubstrByWidth(error, 236), width / 2, top + 188, Draw.RED);
    }
}
