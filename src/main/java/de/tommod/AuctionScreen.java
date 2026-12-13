package de.tommod;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Auktion einrichten, Gebote sehen und zu Bietern teleportieren. */
class AuctionScreen extends BlueScreen {
    private static final int ROWS = 5;
    private static String lastItem = "";
    private static String lastStart = "0";
    private static String lastMinutes = "5";
    private static boolean addUp = true;
    private static ItemStack lastStack = ItemStack.EMPTY;

    private int page;
    private int shownVersion;
    private String error = "";

    AuctionScreen(Screen parent) {
        super("Auktion", parent);
    }

    @Override
    protected int windowHeight() {
        return 228;
    }

    @Override
    protected int windowWidth() {
        return 264;
    }

    @Override
    protected void init() {
        super.init();
        int left = width / 2 - 108;
        int top = windowTop();
        Auction auction = AuctionManager.current();
        if (auction == null) {
            field(left, top + 34, 130, lastItem, 40, value -> lastItem = value);
            button(left + 136, top + 34, 80, () -> "Inventar", Draw.CYAN, () -> {
                if (minecraft.player != null) {
                    minecraft.setScreen(new ItemPickScreen(this, stack -> {
                        lastStack = stack;
                        lastItem = ItemText.label(stack);
                    }));
                }
            });
            field(left, top + 70, 104, lastStart, 10, value -> lastStart = value);
            field(left + 112, top + 70, 104, lastMinutes, 4, value -> lastMinutes = value);
            button(left, top + 98, 216, this::modeLabel, Draw.CYAN, this::toggleMode);
            button(left, top + 122, 216, () -> "Mehrfach zahlen addieren: " + (addUp ? "§aJa" : "§cNein"),
                    Draw.BLUE, () -> addUp = !addUp);
            button(left, top + 154, 216, () -> "Auktion starten", Draw.GREEN, this::start);
        } else {
            shownVersion = auction.version();
            List<Auction.Bid> ranking = auction.ranking();
            page = Math.max(0, Math.min(page, (ranking.size() - 1) / ROWS));
            for (int row = 0; row < ROWS && page * ROWS + row < ranking.size(); row++) {
                String name = ranking.get(page * ROWS + row).name();
                int y = top + 48 + row * 22;
                button(left + 162, y, 26, () -> "TPA", Draw.BLUE, () -> teleport("tpa", name));
                button(left + 190, y, 50, () -> "TPAHERE", Draw.CYAN, () -> teleport("tpahere", name));
            }
            button(left, top + 160, 30, () -> "<", Draw.BLUE, () -> turn(-1));
            button(left + 34, top + 160, 148, this::modeLabel, Draw.CYAN, this::toggleMode);
            button(left + 186, top + 160, 30, () -> ">", Draw.BLUE, () -> turn(1));
            button(left, top + 182, 216,
                    () -> auction.isOver(System.currentTimeMillis()) ? "Liste schließen" : "Auktion jetzt beenden",
                    Draw.RED, () -> {
                        if (auction.isOver(System.currentTimeMillis())) {
                            AuctionManager.close();
                        } else {
                            auction.stop();
                        }
                        rebuildWidgets();
                    });
        }
        button(left, top + 204, 216, () -> "Zurück", 0xFF1C3B8A, this::onClose);
    }

    private void field(int x, int y, int width, String value, int maxLength, Consumer<String> save) {
        EditBox box = new EditBox(font, x, y, width, 20, Component.literal("Eingabe"));
        box.setMaxLength(maxLength);
        box.setValue(value);
        box.setResponder(save);
        addRenderableWidget(box);
    }

    private String modeLabel() {
        return "Anzeige: " + (AuctionManager.hologramMode ? "Hologramm" : "Bildschirm");
    }

    private void toggleMode() {
        AuctionManager.hologramMode = !AuctionManager.hologramMode;
    }

    private void turn(int direction) {
        page += direction;
        rebuildWidgets();
    }

    private void teleport(String command, String name) {
        minecraft.player.connection.sendCommand(command + " " + name);
        minecraft.setScreen(null);
    }

    private void start() {
        String item = lastItem.trim();
        String startText = lastStart.trim().toLowerCase();
        double start = startText.isEmpty() || startText.equals("0") ? 0 : SellStats.parseMoney("$" + startText);
        int minutes;
        try {
            minutes = Integer.parseInt(lastMinutes.trim());
        } catch (NumberFormatException e) {
            minutes = 0;
        }
        if (item.isEmpty()) {
            error = "Was wird versteigert?";
        } else if (start < 0) {
            error = "Startgebot z. B. 0, 5000 oder 5k";
        } else if (minutes < 1 || minutes > 1440) {
            error = "Timer: 1 bis 1440 Minuten";
        } else if (!Server.onHugoSmp(minecraft)) {
            error = "Nur auf hugosmp.net";
        } else {
            error = "";
            page = 0;
            AuctionManager.start(item, lastStack, start, minutes * 60, addUp);
            if (AuctionManager.hologramMode) {
                minecraft.setScreen(null);
            } else {
                rebuildWidgets();
            }
        }
    }

    @Override
    public void tick() {
        Auction auction = AuctionManager.current();
        if (auction != null && auction.version() != shownVersion) {
            rebuildWidgets(); // neue Gebote sofort anzeigen
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && AuctionManager.current() != null) {
            turn(scrollY > 0 ? -1 : 1);
        }
        return true;
    }

    @Override
    protected void drawContent(GuiGraphics g) {
        int left = width / 2 - 108;
        int top = windowTop();
        Auction auction = AuctionManager.current();
        if (auction == null) {
            g.drawString(font, "Was wird versteigert?", left, top + 23, Draw.GRAY, true);
            g.drawString(font, "Startgebot", left, top + 59, Draw.GRAY, true);
            g.drawString(font, "Minuten", left + 112, top + 59, Draw.GRAY, true);
            g.drawCenteredString(font, error, width / 2, top + 182, Draw.RED);
            return;
        }
        long now = System.currentTimeMillis();
        String time = auction.isOver(now) ? "§cVorbei" : Auction.clock(auction.secondsLeft(now));
        g.drawString(font, font.plainSubstrByWidth(auction.item, 170), left, top + 28, Draw.WHITE, true);
        g.drawString(font, time, left + 216 - font.width(time), top + 28, Draw.CYAN, true);
        List<Auction.Bid> ranking = auction.ranking();
        if (ranking.isEmpty()) {
            g.drawCenteredString(font, "Warte auf Gebote per /pay...", width / 2, top + 90, Draw.GRAY);
        }
        for (int row = 0; row < ROWS && page * ROWS + row < ranking.size(); row++) {
            int index = page * ROWS + row;
            Auction.Bid bid = ranking.get(index);
            int y = top + 54 + row * 22;
            int color = index == 0 && auction.leader() != null ? Draw.GREEN : Draw.WHITE;
            String amount = SellStats.money(bid.amount());
            g.drawString(font, Heads.text((index == 0 && color == Draw.GREEN ? "§a" : "§f") + (index + 1) + ". §r{head:" + bid.name() + "} "
                    + (color == Draw.GREEN ? "§a" : "§f") + bid.name()),
                    left - 14, y, Draw.WHITE, true);
            g.drawString(font, amount, left + 158 - font.width(amount), y, color, true);
        }
    }
}
