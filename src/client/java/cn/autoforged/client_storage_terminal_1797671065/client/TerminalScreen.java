package cn.autoforged.client_storage_terminal_1797671065.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public class TerminalScreen extends Screen {
    private static final int PANEL_W = 246;
    private static final int PANEL_H = 238;
    private static final int GRID_COLS = 9;
    private static final int GRID_ROWS = 5;
    private static final int SLOT = 18;

    private int leftPos;
    private int topPos;
    private EditBox searchBox;
    private String filter = "";
    private int scrollRow = 0;
    private ContainerTerminal.AggregateEntry hoveredEntry;
    private int hoveredInvIndex = -1;

    public TerminalScreen() {
        super(Component.literal("客户端容器终端"));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - PANEL_W) / 2;
        this.topPos = (this.height - PANEL_H) / 2;

        this.searchBox = new EditBox(this.font, this.leftPos + 8, this.topPos + 6, 130, 16, Component.literal("搜索"));
        this.searchBox.setHint(Component.literal("搜索物品..."));
        this.searchBox.setMaxLength(50);
        this.searchBox.setResponder(value -> {
            this.filter = value == null ? "" : value.toLowerCase(Locale.ROOT).trim();
            this.scrollRow = 0;
        });
        this.addRenderableWidget(this.searchBox);

        this.addRenderableWidget(Button.builder(Component.literal("工作台"), button -> {
            ContainerTerminal.openVanillaCraftingTable();
        }).bounds(this.leftPos + 142, this.topPos + 6, 44, 16).build());

        this.addRenderableWidget(Button.builder(Component.literal("刷新"), button -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player == null) {
                return;
            }
            if (ContainerTerminal.isSessionActive()) {
                ContainerTerminal.setStatus("终端正在处理中，请稍候...");
                return;
            }
            ContainerTerminal.rescan(minecraft.player);
        }).bounds(this.leftPos + 190, this.topPos + 6, 48, 16).build());

        this.addRenderableWidget(Button.builder(Component.literal("整理碎片"), button -> {
            ContainerTerminal.requestCompact();
        }).bounds(this.leftPos + 176, this.topPos + 50, 62, 16).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.drawPanel(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.drawHoverTooltip(graphics, mouseX, mouseY);
    }

    private void drawPanel(GuiGraphics graphics, int mouseX, int mouseY) {
        this.hoveredEntry = null;
        this.hoveredInvIndex = -1;

        graphics.fill(this.leftPos, this.topPos, this.leftPos + PANEL_W, this.topPos + PANEL_H, 0xFF5B6C8A);
        graphics.fill(this.leftPos + 1, this.topPos + 1, this.leftPos + PANEL_W - 1, this.topPos + PANEL_H - 1, 0xFF1E2430);
        graphics.fill(this.leftPos + 4, this.topPos + 26, this.leftPos + PANEL_W - 4, this.topPos + 27, 0xFF3C475C);

        List<ContainerTerminal.AggregateEntry> all = ContainerTerminal.getAggregates();
        List<ContainerTerminal.AggregateEntry> visible = this.filterEntries(all);
        int occupied = ContainerTerminal.getUsedSlotCount();
        int free = ContainerTerminal.getFreeSlotCount();
        long totalItems = 0;
        for (ContainerTerminal.AggregateEntry entry : all) {
            totalItems += entry.total();
        }
        graphics.drawString(this.font, "占用: " + occupied + "  空闲: " + free + "  容器: " + ContainerTerminal.getContainerCount() + "  总数: " + totalItems, this.leftPos + 8, this.topPos + 28, 0xFFB8C4D8, false);

        String activity = ContainerTerminal.getActivityText();
        String status = !activity.isEmpty() ? activity : ContainerTerminal.getStatusMessage();
        if (!status.isEmpty()) {
            graphics.drawString(this.font, status, this.leftPos + 8, this.topPos + 38, activity.isEmpty() ? 0xFFE0C060 : 0xFF9FD4FF, false);
        }

        int gridX = this.leftPos + 8;
        int gridY = this.topPos + 50;
        for (int row = 0; row < GRID_ROWS; row++) {
            for (int col = 0; col < GRID_COLS; col++) {
                int x = gridX + col * SLOT;
                int y = gridY + row * SLOT;
                this.drawSlotBg(graphics, x, y);
                int index = this.scrollRow * GRID_COLS + row * GRID_COLS + col;
                if (index < visible.size()) {
                    ContainerTerminal.AggregateEntry entry = visible.get(index);
                    ItemStack icon = entry.sample();
                    graphics.renderItem(icon, x + 1, y + 1);
                    graphics.renderItemDecorations(this.font, icon, x + 1, y + 1, formatCount(entry.total()));
                }
                if (this.inside(mouseX, mouseY, x, y, SLOT, SLOT)) {
                    graphics.fill(x, y, x + SLOT, y + SLOT, 0x40FFFFFF);
                    if (index < visible.size()) {
                        this.hoveredEntry = visible.get(index);
                    }
                }
            }
        }

        int hintX = this.leftPos + 178;
        graphics.drawString(this.font, "点击顶部「工作台」", hintX, this.topPos + 74, 0xFF7F8DA3, false);
        graphics.drawString(this.font, "切换原版合成界面", hintX, this.topPos + 86, 0xFF7F8DA3, false);

        graphics.drawString(this.font, "背包 (左键/右键存入1个, Shift+左键存入一组)", this.leftPos + 8, this.topPos + 142, 0xFFB8C4D8, false);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            Inventory inventory = minecraft.player.getInventory();
            int invX = this.leftPos + 8;
            int invY = this.topPos + 154;
            for (int i = 0; i < 36; i++) {
                int col;
                int row;
                if (i < 9) {
                    col = i;
                    row = 3;
                } else {
                    int main = i - 9;
                    col = main % 9;
                    row = main / 9;
                }
                int x = invX + col * SLOT;
                int y = invY + row * SLOT + (row == 3 ? 4 : 0);
                this.drawSlotBg(graphics, x, y);
                ItemStack stack = inventory.getItem(i);
                if (!stack.isEmpty()) {
                    graphics.renderItem(stack, x + 1, y + 1);
                    graphics.renderItemDecorations(this.font, stack, x + 1, y + 1);
                }
                if (this.inside(mouseX, mouseY, x, y, SLOT, SLOT)) {
                    graphics.fill(x, y, x + SLOT, y + SLOT, 0x40FFFFFF);
                    if (!stack.isEmpty()) {
                        this.hoveredInvIndex = i;
                    }
                }
            }
        }
    }

    private void drawSlotBg(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + SLOT, y + SLOT, 0xFF3C475C);
        graphics.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xFF11151C);
    }

    private void drawHoverTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (this.hoveredEntry != null) {
            Minecraft minecraft = Minecraft.getInstance();
            List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, this.hoveredEntry.sample()));
            lines.add(Component.literal("总计: " + this.hoveredEntry.total() + " 个"));
            lines.add(Component.literal("左键/右键: 取出 1 个"));
            lines.add(Component.literal("Shift+左键: 取出一组"));
            graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
        } else if (this.hoveredInvIndex >= 0) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.player != null) {
                ItemStack stack = minecraft.player.getInventory().getItem(this.hoveredInvIndex);
                if (!stack.isEmpty()) {
                    List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
                    lines.add(Component.literal("左键/右键: 存入 1 个"));
                    lines.add(Component.literal("Shift+左键: 存入一组"));
                    graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
                }
            }
        }
    }

    private boolean inside(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    private List<ContainerTerminal.AggregateEntry> filterEntries(List<ContainerTerminal.AggregateEntry> all) {
        if (this.filter.isEmpty()) {
            return all;
        }
        List<ContainerTerminal.AggregateEntry> result = new ArrayList<>();
        for (ContainerTerminal.AggregateEntry entry : all) {
            String name = entry.sample().getHoverName().getString().toLowerCase(Locale.ROOT);
            if (name.contains(this.filter)) {
                result.add(entry);
            }
        }
        return result;
    }

    private List<ContainerTerminal.AggregateEntry> visibleEntries() {
        return this.filterEntries(ContainerTerminal.getAggregates());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int mouseX = (int) Math.floor(event.x());
        int mouseY = (int) Math.floor(event.y());
        int button = event.button();
        boolean shift = event.hasShiftDown();

        int gridX = this.leftPos + 8;
        int gridY = this.topPos + 50;
        if (mouseX >= gridX && mouseX < gridX + GRID_COLS * SLOT && mouseY >= gridY && mouseY < gridY + GRID_ROWS * SLOT) {
            int col = (mouseX - gridX) / SLOT;
            int row = (mouseY - gridY) / SLOT;
            List<ContainerTerminal.AggregateEntry> visible = this.visibleEntries();
            int index = this.scrollRow * GRID_COLS + row * GRID_COLS + col;
            if (index < visible.size()) {
                ContainerTerminal.AggregateEntry entry = visible.get(index);
                if (shift && button == 0) {
                    ContainerTerminal.requestTake(entry.key(), true);
                } else if (button == 0 || button == 1) {
                    ContainerTerminal.requestTake(entry.key(), false);
                }
            }
            return true;
        }

        int invIndex = this.playerInvAt(mouseX, mouseY);
        if (invIndex >= 0) {
            if (button == 0 || button == 1) {
                ContainerTerminal.requestDeposit(invIndex, shift && button == 0);
            }
            return true;
        }
        return false;
    }

    private int playerInvAt(int mouseX, int mouseY) {
        int invX = this.leftPos + 8;
        int invY = this.topPos + 154;
        for (int i = 0; i < 36; i++) {
            int col;
            int row;
            if (i < 9) {
                col = i;
                row = 3;
            } else {
                int main = i - 9;
                col = main % 9;
                row = main / 9;
            }
            int x = invX + col * SLOT;
            int y = invY + row * SLOT + (row == 3 ? 4 : 0);
            if (this.inside(mouseX, mouseY, x, y, SLOT, SLOT)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int gridX = this.leftPos + 8;
        int gridY = this.topPos + 50;
        if (mouseX >= gridX && mouseX < gridX + GRID_COLS * SLOT && mouseY >= gridY && mouseY < gridY + GRID_ROWS * SLOT) {
            int total = this.visibleEntries().size();
            int maxRow = Math.max(0, (total + GRID_COLS - 1) / GRID_COLS - GRID_ROWS);
            if (scrollY < 0) {
                this.scrollRow = Math.min(maxRow, this.scrollRow + 1);
            } else if (scrollY > 0) {
                this.scrollRow = Math.max(0, this.scrollRow - 1);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            this.onClose();
            return true;
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            super.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        ContainerTerminal.onScreenClosed();
        super.onClose();
    }

    @Override
    public void removed() {
        ContainerTerminal.onScreenClosed();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public static String formatCount(int count) {
        if (count <= 999) {
            return String.valueOf(count);
        }
        return String.format(Locale.ROOT, "%.1fk", count / 1000.0);
    }
}