package de.tommod;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Auswahl aller Items und Taste für das Sellmacro. */
class SellScreen extends BlueScreen {
    private static final int COLUMNS = 12;
    private static final int ROWS = 4;
    private static final int TEST_ROWS = 6;
    private static final String[] TABS = {"Steuerung", "Statistik", "Tests"};
    private static final int CELL = 18;

    private final List<Item> matches = new ArrayList<>();
    private String query = "";
    private int page;
    private boolean waiting;
    private String hovered = "";
    private String notice = "";
    private int tab;
    private int testScroll;
    private SellStats.Test renaming;

    SellScreen(Screen parent) {
        super("Sellmacro", parent);
    }

    @Override
    protected int windowHeight() {
        return 228;
    }

    @Override
    protected void init() {
        super.init();
        int left = width / 2 - 108;
        int top = windowTop();
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            button(left + i * 73, top + 22, 70, () -> tab == index ? "§b§l" + TABS[index] : "§7" + TABS[index],
                    tab == index ? Draw.CYAN : 0xFF1C3B8A, () -> {
                        endRename();
                        tab = index;
                        waiting = false;
                        notice = "";
                        rebuildWidgets();
                    });
        }
        if (tab == 0) {
            initControls(left, top);
        } else if (tab == 2) {
            initTests(left, top);
        }
        button(left, top + 203, 216, () -> "Zurück", 0xFF1C3B8A, this::onClose);
    }

    private void initControls(int left, int top) {
        EditBox search = new EditBox(font, left, top + 45, 216, 20, Component.literal("Item suchen"));
        search.setHint(Component.literal("§9Item suchen..."));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            page = 0;
            filter();
        });
        addRenderableWidget(search);
        button(left, top + 155, 30, () -> "<", Draw.BLUE, () -> turn(-1));
        button(left + 34, top + 155, 148, () -> "Alle abwählen", Draw.RED, TomModClient.SELL::clearSelection);
        button(left + 186, top + 155, 30, () -> ">", Draw.BLUE, () -> turn(1));
        button(left, top + 179, 124, this::keyLabel, Draw.CYAN, () -> {
            waiting = true;
            setFocused(null);
        });
        EditBox wait = new EditBox(font, left + 180, top + 179, 36, 20, Component.literal("Pause in Sekunden"));
        wait.setMaxLength(4);
        wait.setValue(Integer.toString(TomModClient.SELL.waitSeconds()));
        wait.setResponder(value -> {
            try {
                int seconds = Integer.parseInt(value.trim());
                if (seconds >= 5 && seconds <= 3600) {
                    TomModClient.SELL.setWaitSeconds(seconds);
                }
            } catch (NumberFormatException ignored) {
                // erst speichern, wenn eine Zahl drinsteht
            }
        });
        addRenderableWidget(wait);
        filter();
    }

    private void initTests(int left, int top) {
        List<SellStats.Test> tests = TomModClient.SELL.stats.tests;
        testScroll = Math.max(0, Math.min(testScroll, tests.size() - TEST_ROWS));
        for (int row = 0; row < TEST_ROWS && testScroll + row < tests.size(); row++) {
            SellStats.Test test = tests.get(testScroll + row);
            int y = top + 45 + row * 22;
            boolean editing = test == renaming;
            if (editing) {
                EditBox name = new EditBox(font, left, y, 120, 20, Component.literal("Name"));
                name.setMaxLength(24);
                name.setValue(test.name);
                name.setResponder(value -> test.name = value.replace('\t', ' '));
                addRenderableWidget(name);
                setInitialFocus(name);
            }
            button(left + 174, y, 20, () -> editing ? "✓" : "✎", Draw.BLUE, () -> {
                endRename();
                renaming = editing ? null : test;
                rebuildWidgets();
            });
            button(left + 196, y, 20, () -> "✕", Draw.RED, () -> {
                endRename();
                tests.remove(test);
                TomModClient.SELL.saveStats();
                rebuildWidgets();
            });
        }
        button(left, top + 179, 216, () -> TomModClient.SELL.isTesting() ? "Minutentest läuft..." : "Minutentest starten",
                Draw.CYAN, () -> {
                    endRename();
                    TomModClient.SELL.startTest(minecraft);
                    if (TomModClient.SELL.isTesting()) {
                        minecraft.setScreen(null); // damit sich /sell öffnen kann
                    } else {
                        notice = "Nur auf HugoSMP und mit Items";
                    }
                });
    }

    private void endRename() {
        if (renaming != null) {
            renaming = null;
            TomModClient.SELL.saveStats();
        }
    }

    @Override
    public void onClose() {
        endRename();
        super.onClose();
    }

    private void filter() {
        String q = query.trim().toLowerCase(Locale.ROOT);
        matches.clear();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) {
                continue;
            }
            if (q.isEmpty() || name(item).toLowerCase(Locale.ROOT).contains(q)
                    || BuiltInRegistries.ITEM.getKey(item).getPath().contains(q)) {
                matches.add(item);
            }
        }
        // Ausgewählte zuerst, damit man sie wiederfindet.
        matches.sort((a, b) -> Boolean.compare(TomModClient.SELL.isSelected(b), TomModClient.SELL.isSelected(a)));
    }

    private static String name(Item item) {
        return new ItemStack(item).getHoverName().getString();
    }

    private int pages() {
        return Math.max(1, (matches.size() + COLUMNS * ROWS - 1) / (COLUMNS * ROWS));
    }

    private void turn(int direction) {
        page = Math.floorMod(page + direction, pages());
    }

    private Item itemAt(double mouseX, double mouseY) {
        int column = (int) Math.floor((mouseX - (width / 2 - 108)) / CELL);
        int row = (int) Math.floor((mouseY - (windowTop() + 68)) / CELL);
        if (column < 0 || column >= COLUMNS || row < 0 || row >= ROWS) {
            return null;
        }
        int index = page * COLUMNS * ROWS + row * COLUMNS + column;
        return index < matches.size() ? matches.get(index) : null;
    }

    private String keyLabel() {
        if (waiting) {
            return "> Taste drücken <";
        }
        KeyMapping key = TomModClient.sellKey;
        return "Start-Taste: " + (key.isUnbound() ? "keine" : key.getTranslatedKeyMessage().getString().toUpperCase());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!waiting) {
            return super.keyPressed(event);
        }
        waiting = false;
        if (!event.isEscape()) {
            TomModClient.sellKey.setKey(InputConstants.getKey(event));
            KeyMapping.resetMapping();
            minecraft.options.save();
        }
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Item item = event.button() == 0 && tab == 0 ? itemAt(event.x(), event.y()) : null;
        if (item != null) {
            TomModClient.SELL.toggleItem(item);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && tab == 0) {
            turn(scrollY > 0 ? -1 : 1);
        } else if (scrollY != 0 && tab == 2 && renaming == null) {
            testScroll += scrollY > 0 ? -1 : 1;
            rebuildWidgets();
        }
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Item item = tab == 0 ? itemAt(mouseX, mouseY) : null;
        hovered = item == null ? "" : name(item);
        super.render(g, mouseX, mouseY, delta);
    }

    @Override
    protected void drawContent(GuiGraphics g) {
        int left = width / 2 - 108;
        int top = windowTop();
        if (tab == 0) {
            drawItems(g, left, top);
        } else if (tab == 1) {
            drawStats(g, left, top);
        } else {
            drawTests(g, left, top);
        }
    }

    private void drawItems(GuiGraphics g, int left, int top) {
        for (int i = 0; i < COLUMNS * ROWS; i++) {
            int index = page * COLUMNS * ROWS + i;
            if (index >= matches.size()) {
                break;
            }
            Item item = matches.get(index);
            int x = left + i % COLUMNS * CELL;
            int y = top + 68 + i / COLUMNS * CELL;
            boolean chosen = TomModClient.SELL.isSelected(item);
            Draw.card(g, x, y, CELL - 1, CELL - 1, chosen ? 0xFF12502F : Draw.CARD, chosen ? Draw.GREEN : 0xFF1C3B8A);
            g.renderItem(new ItemStack(item), x + 1, y + 1);
        }
        g.drawString(font, "Pause (s)", left + 128, top + 185, Draw.GRAY, true);
        String info = hovered.isEmpty()
                ? TomModClient.SELL.selectedCount() + " ausgewählt · Seite " + (page + 1) + "/" + pages()
                : hovered;
        g.drawCenteredString(font, info, width / 2, top + 143, hovered.isEmpty() ? Draw.GRAY : Draw.WHITE);
    }

    private void drawStats(GuiGraphics g, int left, int top) {
        SellStats stats = TomModClient.SELL.stats;
        long now = System.currentTimeMillis();
        double perHour = stats.perHour(now);
        long seconds = stats.runtimeSeconds(now);
        String runtime = seconds < 60 ? seconds + "s"
                : seconds < 3600 ? seconds / 60 + "m " + seconds % 60 + "s"
                : seconds / 3600 + "h " + seconds % 3600 / 60 + "m";
        String[][] rows = {
                {"Umsatz", SellStats.money(stats.sessionRevenue())},
                {"Pro Stunde", perHour < 0 ? "wird gemessen..." : SellStats.money(perHour)},
                {"Items verkauft", Long.toString(stats.sessionItems())},
                {"Laufzeit", runtime},
                {"Letzte 24h", SellStats.money(stats.last24Hours(now))},
                {"Gesamt", SellStats.money(stats.total())}};
        for (int i = 0; i < rows.length; i++) {
            int y = top + 52 + i * 18;
            g.drawString(font, rows[i][0], left + 2, y, Draw.GRAY, true);
            g.drawString(font, rows[i][1], left + 214 - font.width(rows[i][1]), y,
                    i == 0 ? Draw.CYAN : Draw.WHITE, true);
            g.fill(left, y + 12, left + 216, y + 13, 0x332F7BFF);
        }
    }

    private void drawTests(GuiGraphics g, int left, int top) {
        List<SellStats.Test> tests = TomModClient.SELL.stats.tests;
        if (tests.isEmpty()) {
            g.drawCenteredString(font, "Noch kein Minutentest", width / 2, top + 100, Draw.GRAY);
        }
        for (int row = 0; row < TEST_ROWS && testScroll + row < tests.size(); row++) {
            SellStats.Test test = tests.get(testScroll + row);
            int y = top + 51 + row * 22;
            if (test != renaming) {
                g.drawString(font, font.plainSubstrByWidth(test.name, 118), left + 2, y, Draw.WHITE, true);
            }
            String amount = SellStats.money(test.amount);
            g.drawString(font, amount, left + 168 - font.width(amount), y, Draw.CYAN, true);
        }
        g.drawCenteredString(font, notice, width / 2, top + 168, Draw.RED);
    }
}
