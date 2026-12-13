package de.tommod;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.item.ItemStack;

/** Ein Item aus dem eigenen Inventar aussuchen. */
class ItemPickScreen extends BlueScreen {
    private static final int COLUMNS = 9;
    private static final int CELL = 24;

    private final Screen back;
    private final Consumer<ItemStack> onPick;
    private final List<ItemStack> items = new ArrayList<>();

    ItemPickScreen(Screen back, Consumer<ItemStack> onPick) {
        super("Item wählen", back);
        this.back = back;
        this.onPick = onPick;
    }

    @Override
    protected int windowHeight() {
        return 228;
    }

    @Override
    protected void init() {
        super.init();
        items.clear();
        var inventory = minecraft.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (!inventory.getItem(i).isEmpty()) {
                items.add(inventory.getItem(i).copy());
            }
        }
        button(width / 2 - 108, windowTop() + 202, 216, () -> "Zurück", 0xFF1C3B8A, this::onClose);
    }

    private ItemStack itemAt(double mouseX, double mouseY) {
        int column = (int) Math.floor((mouseX - (width / 2 - 108)) / CELL);
        int row = (int) Math.floor((mouseY - (windowTop() + 28)) / CELL);
        int index = row * COLUMNS + column;
        boolean inside = column >= 0 && column < COLUMNS && row >= 0 && index < items.size();
        return inside ? items.get(index) : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ItemStack stack = event.button() == 0 ? itemAt(event.x(), event.y()) : null;
        if (stack != null) {
            onPick.accept(stack);
            minecraft.setScreen(back);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected void drawContent(GuiGraphics g) {
        int left = width / 2 - 108;
        int top = windowTop() + 28;
        if (items.isEmpty()) {
            g.drawCenteredString(font, "Dein Inventar ist leer", width / 2, top + 40, Draw.GRAY);
        }
        for (int i = 0; i < items.size(); i++) {
            int x = left + i % COLUMNS * CELL;
            int y = top + i / COLUMNS * CELL;
            Draw.card(g, x, y, CELL - 2, CELL - 2, Draw.CARD, 0xFF1C3B8A);
            g.renderItem(items.get(i), x + 3, y + 3);
            g.renderItemDecorations(font, items.get(i), x + 3, y + 3);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        ItemStack hovered = itemAt(mouseX, mouseY);
        if (hovered != null) {
            g.drawCenteredString(font, ItemText.label(hovered), width / 2, windowTop() + 188, Draw.WHITE);
        }
    }
}
