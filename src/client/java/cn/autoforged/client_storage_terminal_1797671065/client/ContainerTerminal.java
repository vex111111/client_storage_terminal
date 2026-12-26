package cn.autoforged.client_storage_terminal_1797671065.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class ContainerTerminal {
    private static final int PLAYER_INV_SLOTS = 36;

    private static final Map<BlockPos, ContainerSnapshot> snapshots = new LinkedHashMap<>();
    private static List<AggregateEntry> aggregates = new ArrayList<>();
    private static BlockPos originPos;

    private static volatile List<SnapshotView> snapshotViews = List.of();
    private static volatile int cachedUsedSlots;
    private static volatile int cachedFreeSlots;
    private static volatile int cachedContainerCount;

    private static final Deque<Task> tasks = new ArrayDeque<>();
    private static Task currentTask;
    private static boolean sessionActive;
    private static Phase phase = Phase.IDLE;
    private static int currentContainerId = -1;
    private static int currentStateId;
    private static int ticksWaiting;
    private static int updatesRemaining;
    private static boolean containerOpenRequested;
    private static int totalReads;
    private static int completedReads;

    // 整理碎片用
    private static final Set<ItemKey> compactKeys = new LinkedHashSet<>();
    private static final Set<Integer> compactMovedSlots = new LinkedHashSet<>();

    private static String statusMessage = "";

    private ContainerTerminal() {
    }

    public static final class SnapshotView {
        public final BlockPos pos;
        public final int slotsCount;
        public final List<ItemStack> items;

        SnapshotView(BlockPos pos, int slotsCount, List<ItemStack> items) {
            this.pos = pos;
            this.slotsCount = slotsCount;
            this.items = items;
        }
    }

    private enum Phase {
        IDLE,
        WAITING_OPEN,
        WAITING_INITIAL,
        WAITING_UPDATES
    }

    private enum TaskKind {
        READ,
        TAKE_ONE,
        TAKE_STACK,
        DEPOSIT_ONE,
        DEPOSIT_STACK,
        COMPACT_COLLECT,
        COMPACT_PUTBACK
    }

    public static final class SlotRef {
        public final BlockPos pos;
        public final int slot;
        public final int count;

        SlotRef(BlockPos pos, int slot, int count) {
            this.pos = pos;
            this.slot = slot;
            this.count = count;
        }
    }

    public static final class AggregateEntry {
        public final ItemKey key;
        public final ItemStack sample;
        public int total;
        public final List<SlotRef> slots = new ArrayList<>();

        AggregateEntry(ItemKey key, ItemStack sample) {
            this.key = key;
            this.sample = sample;
        }

        public ItemKey key() {
            return this.key;
        }

        public ItemStack sample() {
            return this.sample;
        }

        public int total() {
            return this.total;
        }
    }

    private static final class ContainerSnapshot {
        final BlockPos pos;
        int slotsCount;
        int stateId;
        final List<ItemStack> items = new ArrayList<>();

        ContainerSnapshot(BlockPos pos) {
            this.pos = pos;
        }
    }

    private static final class Task {
        final BlockPos pos;
        final TaskKind kind;
        final ItemKey key;
        final int playerInvIndex;

        Task(BlockPos pos, TaskKind kind, ItemKey key, int playerInvIndex) {
            this.pos = pos;
            this.kind = kind;
            this.key = key;
            this.playerInvIndex = playerInvIndex;
        }
    }

    private record ClickSpec(int slot, int button, ClickType clickType) {
    }

    public static void openTerminal(BlockPos craftingTablePos, LocalPlayer player) {
        if (player == null || player.level() == null) {
            return;
        }
        abortSession(null);
        snapshots.clear();
        refreshRenderCache();
        aggregates = new ArrayList<>();
        compactKeys.clear();
        compactMovedSlots.clear();
        statusMessage = "";
        originPos = craftingTablePos;
        Minecraft.getInstance().setScreen(new TerminalScreen());

        List<BlockPos> positions = scanContainers(craftingTablePos, player);
        tasks.clear();
        for (BlockPos pos : positions) {
            tasks.add(new Task(pos, TaskKind.READ, null, -1));
        }
        totalReads = positions.size();
        completedReads = 0;

        if (positions.isEmpty()) {
            setStatus("附近未找到容器");
            return;
        }
        sessionActive = true;
        startNextTask();
    }

    public static void rescan(LocalPlayer player) {
        if (originPos == null || player == null || player.level() == null || sessionActive) {
            return;
        }
        snapshots.clear();
        refreshRenderCache();
        aggregates = new ArrayList<>();
        compactKeys.clear();
        compactMovedSlots.clear();
        statusMessage = "";
        List<BlockPos> positions = scanContainers(originPos, player);
        tasks.clear();
        for (BlockPos pos : positions) {
            tasks.add(new Task(pos, TaskKind.READ, null, -1));
        }
        totalReads = positions.size();
        completedReads = 0;
        if (positions.isEmpty()) {
            setStatus("附近未找到容器");
            return;
        }
        sessionActive = true;
        startNextTask();
    }

    private static List<BlockPos> scanContainers(BlockPos origin, LocalPlayer player) {
        TerminalConfig config = TerminalConfig.get();
        int radius = config.scanRadius;
        int vertical = config.verticalRadius;
        LinkedHashSet<BlockPos> found = new LinkedHashSet<>();
        for (int dy = -vertical; dy <= vertical; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    BlockState state = player.level().getBlockState(pos);
                    if (!isTargetContainer(state)) {
                        continue;
                    }
                    BlockPos canonical = canonicalChestPos(pos, state, player);
                    if (!player.isWithinBlockInteractionRange(canonical, 1.0)) {
                        continue;
                    }
                    found.add(canonical);
                }
            }
        }
        return new ArrayList<>(found);
    }

    private static boolean isTargetContainer(BlockState state) {
        return state.is(Blocks.BARREL) || state.is(Blocks.CHEST) || state.getBlock() instanceof ShulkerBoxBlock;
    }

    private static BlockPos canonicalChestPos(BlockPos pos, BlockState state, LocalPlayer player) {
        if (state.is(Blocks.CHEST) && state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = ChestBlock.getConnectedBlockPos(pos, state);
            BlockState otherState = player.level().getBlockState(other);
            if (otherState.is(Blocks.CHEST)) {
                double distanceHere = player.distanceToSqr(Vec3.atCenterOf(pos));
                double distanceOther = player.distanceToSqr(Vec3.atCenterOf(other));
                if (distanceHere < distanceOther) {
                    return pos;
                }
                if (distanceOther < distanceHere) {
                    return other;
                }
                return pos.asLong() <= other.asLong() ? pos : other;
            }
        }
        return pos;
    }

    public static void tick() {
        if (!sessionActive) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.getConnection() == null) {
            abortSession("连接已断开，已中断读取");
            return;
        }
        ticksWaiting++;
        if (ticksWaiting > TerminalConfig.get().readTimeoutTicks) {
            abortSession("读取超时，已中断并放弃未完成容器");
        }
    }

    public static void onScreenClosed() {
        abortSession(null);
    }

    private static void abortSession(String message) {
        closeServerContainerIfNeeded();
        sessionActive = false;
        phase = Phase.IDLE;
        tasks.clear();
        currentTask = null;
        currentContainerId = -1;
        updatesRemaining = 0;
        ticksWaiting = 0;
        if (message != null) {
            statusMessage = message;
        }
    }

    private static void closeServerContainerIfNeeded() {
        if (containerOpenRequested) {
            sendClose();
        }
        currentContainerId = -1;
    }

    private static void sendOpenPacket(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.getConnection() == null) {
            abortSession("连接已断开，已中断读取");
            return;
        }
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        minecraft.getConnection().send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, 0));
    }

    private static void sendClose() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() != null) {
            int id = currentContainerId >= 0 ? currentContainerId : 0;
            minecraft.getConnection().send(new ServerboundContainerClosePacket(id));
        }
        containerOpenRequested = false;
    }

    private static void sendClick(int containerId, int stateId, ClickSpec spec) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getConnection() == null) {
            return;
        }
        minecraft.getConnection().send(new ServerboundContainerClickPacket(
                containerId,
                stateId,
                (short) spec.slot,
                (byte) spec.button,
                spec.clickType,
                Int2ObjectMaps.emptyMap(),
                HashedStack.EMPTY
        ));
    }

    private static void startNextTask() {
        if (currentTask != null) {
            return;
        }
        Task task = tasks.poll();
        if (task == null) {
            finishSession();
            return;
        }
        currentTask = task;
        currentContainerId = -1;
        currentStateId = 0;
        updatesRemaining = 0;
        ticksWaiting = 0;
        phase = Phase.WAITING_OPEN;
        containerOpenRequested = true;
        sendOpenPacket(task.pos);
    }

    private static void finishTask() {
        if (currentTask != null && currentTask.kind == TaskKind.READ) {
            completedReads++;
        }
        currentTask = null;
        phase = Phase.IDLE;
        currentContainerId = -1;
        updatesRemaining = 0;
        if (tasks.isEmpty()) {
            finishSession();
        } else {
            startNextTask();
        }
    }

    private static void finishSession() {
        sessionActive = false;
        phase = Phase.IDLE;
        tasks.clear();
        currentTask = null;
        currentContainerId = -1;
        updatesRemaining = 0;
        ticksWaiting = 0;
        containerOpenRequested = false;
        compactKeys.clear();
        compactMovedSlots.clear();
    }

    public static boolean handleOpenScreen(ClientboundOpenScreenPacket packet) {
        if (!sessionActive || phase != Phase.WAITING_OPEN) {
            return false;
        }
        currentContainerId = packet.getContainerId();
        phase = Phase.WAITING_INITIAL;
        ticksWaiting = 0;
        return true;
    }

    public static boolean handleContainerContent(ClientboundContainerSetContentPacket packet) {
        if (!sessionActive || currentTask == null || currentContainerId < 0) {
            return false;
        }
        if (packet.containerId() != currentContainerId) {
            return false;
        }
        if (phase == Phase.WAITING_INITIAL) {
            handleInitialContent(packet);
            return true;
        }
        if (phase == Phase.WAITING_UPDATES) {
            handleUpdateContent(packet);
            return true;
        }
        return false;
    }

    public static boolean handleContainerSetSlot(ClientboundContainerSetSlotPacket packet) {
        return sessionActive && currentTask != null && currentContainerId >= 0 && packet.getContainerId() == currentContainerId;
    }

    public static boolean handleContainerClose(ClientboundContainerClosePacket packet) {
        if (sessionActive) {
            return true;
        }
        return Minecraft.getInstance().screen instanceof TerminalScreen;
    }

    private static boolean isLoopingTask(TaskKind kind) {
        return kind == TaskKind.COMPACT_COLLECT || kind == TaskKind.COMPACT_PUTBACK;
    }

    private static void handleInitialContent(ClientboundContainerSetContentPacket packet) {
        if (currentTask == null) {
            return;
        }
        currentStateId = packet.stateId();
        int containerSlots = Math.max(0, packet.items().size() - PLAYER_INV_SLOTS);
        updateSnapshot(currentTask.pos, packet.items(), containerSlots, currentStateId);
        applyPlayerInventory(packet.items(), containerSlots);
        rebuildAggregates();
        ticksWaiting = 0;

        if (currentTask.kind == TaskKind.READ) {
            sendClose();
            finishTask();
            return;
        }

        List<ClickSpec> clicks = planOperation(currentTask, packet.items(), containerSlots);
        if (clicks.isEmpty()) {
            sendClose();
            finishTask();
            return;
        }
        int mismatchedStateId = -1;
        for (ClickSpec click : clicks) {
            sendClick(currentContainerId, mismatchedStateId, click);
        }
        updatesRemaining = clicks.size();
        phase = Phase.WAITING_UPDATES;
        ticksWaiting = 0;

        if (!isLoopingTask(currentTask.kind)) {
            sendClose();
        }
    }

    private static void handleUpdateContent(ClientboundContainerSetContentPacket packet) {
        if (currentTask == null) {
            return;
        }
        currentStateId = packet.stateId();
        int containerSlots = Math.max(0, packet.items().size() - PLAYER_INV_SLOTS);
        updateSnapshot(currentTask.pos, packet.items(), containerSlots, currentStateId);
        applyPlayerInventory(packet.items(), containerSlots);
        rebuildAggregates();
        ticksWaiting = 0;
        updatesRemaining--;
        if (updatesRemaining <= 0) {
            if (isLoopingTask(currentTask.kind)) {
                List<ClickSpec> more = planOperation(currentTask, packet.items(), containerSlots);
                if (!more.isEmpty()) {
                    int mismatchedStateId = -1;
                    for (ClickSpec click : more) {
                        sendClick(currentContainerId, mismatchedStateId, click);
                    }
                    updatesRemaining = more.size();
                    ticksWaiting = 0;
                    return;
                }
                sendClose();
            }
            finishTask();
        }
    }

    private static void updateSnapshot(BlockPos pos, List<ItemStack> items, int containerSlots, int stateId) {
        ContainerSnapshot snapshot = snapshots.get(pos);
        if (snapshot == null) {
            snapshot = new ContainerSnapshot(pos);
            snapshots.put(pos, snapshot);
        }
        snapshot.slotsCount = containerSlots;
        snapshot.stateId = stateId;
        snapshot.items.clear();
        for (int i = 0; i < containerSlots && i < items.size(); i++) {
            snapshot.items.add(items.get(i).copy());
        }
        refreshRenderCache();
    }

    private static void refreshRenderCache() {
        List<SnapshotView> views = new ArrayList<>(snapshots.size());
        int used = 0;
        int free = 0;
        for (ContainerSnapshot s : snapshots.values()) {
            List<ItemStack> copy = new ArrayList<>(s.items.size());
            int u = 0;
            for (ItemStack st : s.items) {
                copy.add(st.copy());
                if (!st.isEmpty()) {
                    u++;
                }
            }
            views.add(new SnapshotView(s.pos, s.slotsCount, List.copyOf(copy)));
            used += u;
            free += Math.max(0, s.slotsCount - u);
        }
        snapshotViews = List.copyOf(views);
        cachedUsedSlots = used;
        cachedFreeSlots = free;
        cachedContainerCount = snapshots.size();
    }

    private static void applyPlayerInventory(List<ItemStack> items, int containerSlots) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        Inventory inventory = minecraft.player.getInventory();
        for (int invIndex = 0; invIndex < PLAYER_INV_SLOTS; invIndex++) {
            int menuSlot = invToMenuSlot(invIndex, containerSlots);
            if (menuSlot < items.size()) {
                inventory.setItem(invIndex, items.get(menuSlot).copy());
            }
        }
    }

    private static void rebuildAggregates() {
        Map<ItemKey, AggregateEntry> map = new LinkedHashMap<>();
        for (ContainerSnapshot snapshot : snapshots.values()) {
            for (int i = 0; i < snapshot.items.size(); i++) {
                ItemStack stack = snapshot.items.get(i);
                if (stack.isEmpty()) {
                    continue;
                }
                ItemKey key = ItemKey.of(stack);
                AggregateEntry entry = map.get(key);
                if (entry == null) {
                    entry = new AggregateEntry(key, stack.copyWithCount(1));
                    map.put(key, entry);
                }
                entry.total += stack.getCount();
                entry.slots.add(new SlotRef(snapshot.pos, i, stack.getCount()));
            }
        }
        aggregates = new ArrayList<>(map.values());
    }

    private static int invToMenuSlot(int invIndex, int containerSlots) {
        return invIndex < 9 ? containerSlots + 27 + invIndex : containerSlots + (invIndex - 9);
    }

    public static boolean requestTake(ItemKey key, boolean stack) {
        if (key == null) {
            return false;
        }
        if (sessionActive) {
            setStatus("终端正在处理中，请稍候...");
            return false;
        }
        AggregateEntry entry = findAggregate(key);
        if (entry == null || entry.total <= 0) {
            return false;
        }
        BlockPos targetPos = null;
        for (SlotRef ref : entry.slots) {
            ContainerSnapshot snapshot = snapshots.get(ref.pos);
            if (snapshot == null || ref.slot < 0 || ref.slot >= snapshot.items.size()) {
                continue;
            }
            ItemStack stackInSlot = snapshot.items.get(ref.slot);
            if (!stackInSlot.isEmpty() && ItemKey.of(stackInSlot).equals(key)) {
                targetPos = ref.pos;
                break;
            }
        }
        if (targetPos == null) {
            outer:
            for (ContainerSnapshot snapshot : snapshots.values()) {
                for (ItemStack stackInSlot : snapshot.items) {
                    if (!stackInSlot.isEmpty() && ItemKey.of(stackInSlot).equals(key)) {
                        targetPos = snapshot.pos;
                        break outer;
                    }
                }
            }
        }
        if (targetPos == null) {
            setStatus("物品已不存在");
            return false;
        }
        tasks.clear();
        tasks.add(new Task(targetPos, stack ? TaskKind.TAKE_STACK : TaskKind.TAKE_ONE, key, -1));
        statusMessage = "";
        sessionActive = true;
        startNextTask();
        return true;
    }

    public static boolean requestDeposit(int playerInvIndex, boolean stack) {
        if (sessionActive) {
            setStatus("终端正在处理中，请稍候...");
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || playerInvIndex < 0 || playerInvIndex >= PLAYER_INV_SLOTS) {
            return false;
        }
        ItemStack source = minecraft.player.getInventory().getItem(playerInvIndex);
        if (source.isEmpty()) {
            return false;
        }
        ItemKey key = ItemKey.of(source);
        BlockPos targetPos = findDepositTarget(key);
        if (targetPos == null) {
            setStatus("容器没有可用空间");
            return false;
        }
        tasks.clear();
        tasks.add(new Task(targetPos, stack ? TaskKind.DEPOSIT_STACK : TaskKind.DEPOSIT_ONE, key, playerInvIndex));
        statusMessage = "";
        sessionActive = true;
        startNextTask();
        return true;
    }

    public static boolean requestCompact() {
        if (sessionActive) {
            setStatus("终端正在处理中，请稍候...");
            return false;
        }
        if (snapshots.isEmpty()) {
            setStatus("没有可整理的容器");
            return false;
        }
        compactKeys.clear();
        compactMovedSlots.clear();

        Map<ItemKey, Integer> totalMap = new LinkedHashMap<>();
        Map<ItemKey, Integer> stackCountMap = new LinkedHashMap<>();
        Map<ItemKey, Integer> maxStackMap = new LinkedHashMap<>();
        for (ContainerSnapshot s : snapshots.values()) {
            for (ItemStack st : s.items) {
                if (st.isEmpty()) {
                    continue;
                }
                ItemKey k = ItemKey.of(st);
                totalMap.merge(k, st.getCount(), Integer::sum);
                stackCountMap.merge(k, 1, Integer::sum);
                maxStackMap.put(k, st.getMaxStackSize());
            }
        }
        for (Map.Entry<ItemKey, Integer> e : totalMap.entrySet()) {
            ItemKey k = e.getKey();
            int total = e.getValue();
            int maxStack = Math.max(1, maxStackMap.getOrDefault(k, 64));
            int needed = (total + maxStack - 1) / maxStack;
            if (stackCountMap.getOrDefault(k, 0) > needed) {
                compactKeys.add(k);
            }
        }
        if (compactKeys.isEmpty()) {
            setStatus("没有碎片需要整理");
            return false;
        }

        tasks.clear();
        for (ContainerSnapshot s : snapshots.values()) {
            tasks.add(new Task(s.pos, TaskKind.COMPACT_COLLECT, null, -1));
        }
        for (ContainerSnapshot s : snapshots.values()) {
            tasks.add(new Task(s.pos, TaskKind.COMPACT_PUTBACK, null, -1));
        }
        statusMessage = "";
        sessionActive = true;
        startNextTask();
        return true;
    }

    private static BlockPos findDepositTarget(ItemKey key) {
        for (ContainerSnapshot snapshot : snapshots.values()) {
            for (ItemStack stack : snapshot.items) {
                if (!stack.isEmpty() && ItemKey.of(stack).equals(key) && stack.getCount() < stack.getMaxStackSize()) {
                    return snapshot.pos;
                }
            }
        }
        for (ContainerSnapshot snapshot : snapshots.values()) {
            for (ItemStack stack : snapshot.items) {
                if (stack.isEmpty()) {
                    return snapshot.pos;
                }
            }
        }
        return null;
    }

    private static List<ClickSpec> planOperation(Task task, List<ItemStack> items, int containerSlots) {
        List<ClickSpec> clicks = new ArrayList<>();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return clicks;
        }
        Inventory inventory = minecraft.player.getInventory();

        if (task.kind == TaskKind.COMPACT_COLLECT) {
            int sourceSlot = -1;
            for (int i = 0; i < containerSlots && i < items.size(); i++) {
                ItemStack st = items.get(i);
                if (st.isEmpty()) {
                    continue;
                }
                ItemKey k = ItemKey.of(st);
                if (!compactKeys.contains(k)) {
                    continue;
                }
                if (st.getCount() >= st.getMaxStackSize()) {
                    continue;
                }
                sourceSlot = i;
                break;
            }
            if (sourceSlot < 0) {
                return clicks;
            }
            ItemStack src = items.get(sourceSlot);
            ItemKey key = ItemKey.of(src);
            int targetInv = findPlayerInsertSlot(inventory, key);
            if (targetInv < 0) {
                return clicks;
            }
            compactMovedSlots.add(targetInv);
            int targetMenu = invToMenuSlot(targetInv, containerSlots);
            clicks.add(new ClickSpec(sourceSlot, 0, ClickType.PICKUP));
            clicks.add(new ClickSpec(targetMenu, 0, ClickType.PICKUP));
            clicks.add(new ClickSpec(sourceSlot, 0, ClickType.PICKUP));
            return clicks;
        }

        if (task.kind == TaskKind.COMPACT_PUTBACK) {
            int invSlot = -1;
            for (int s : compactMovedSlots) {
                if (s < 0 || s >= PLAYER_INV_SLOTS) {
                    continue;
                }
                ItemStack st = inventory.getItem(s);
                if (st.isEmpty()) {
                    continue;
                }
                if (!compactKeys.contains(ItemKey.of(st))) {
                    continue;
                }
                invSlot = s;
                break;
            }
            if (invSlot < 0) {
                return clicks;
            }
            ItemStack invStack = inventory.getItem(invSlot);
            ItemKey key = ItemKey.of(invStack);
            int targetSlot = findContainerDepositSlot(items, containerSlots, key);
            if (targetSlot < 0) {
                return clicks;
            }
            int sourceMenu = invToMenuSlot(invSlot, containerSlots);
            clicks.add(new ClickSpec(sourceMenu, 0, ClickType.PICKUP));
            clicks.add(new ClickSpec(targetSlot, 0, ClickType.PICKUP));
            clicks.add(new ClickSpec(sourceMenu, 0, ClickType.PICKUP));
            return clicks;
        }

        if (task.kind == TaskKind.TAKE_ONE || task.kind == TaskKind.TAKE_STACK) {
            int sourceSlot = findContainerSlot(task, items, containerSlots, task.key);
            if (sourceSlot < 0) {
                setStatus("物品已不存在");
                return clicks;
            }
            if (task.kind == TaskKind.TAKE_STACK) {
                clicks.add(new ClickSpec(sourceSlot, 0, ClickType.QUICK_MOVE));
                return clicks;
            }
            int targetInv = findPlayerInsertSlot(inventory, task.key);
            if (targetInv < 0) {
                setStatus("背包已满");
                return clicks;
            }
            int targetMenu = invToMenuSlot(targetInv, containerSlots);
            clicks.add(new ClickSpec(sourceSlot, 0, ClickType.PICKUP));
            clicks.add(new ClickSpec(targetMenu, 1, ClickType.PICKUP));
            clicks.add(new ClickSpec(sourceSlot, 0, ClickType.PICKUP));
            return clicks;
        }

        ItemStack source = inventory.getItem(task.playerInvIndex);
        if (source.isEmpty() || !ItemKey.of(source).equals(task.key)) {
            setStatus("背包物品已变化");
            return clicks;
        }
        int sourceMenu = invToMenuSlot(task.playerInvIndex, containerSlots);
        if (task.kind == TaskKind.DEPOSIT_STACK) {
            clicks.add(new ClickSpec(sourceMenu, 0, ClickType.QUICK_MOVE));
            return clicks;
        }
        int targetSlot = findContainerDepositSlot(items, containerSlots, task.key);
        if (targetSlot < 0) {
            setStatus("容器已满");
            return clicks;
        }
        clicks.add(new ClickSpec(sourceMenu, 0, ClickType.PICKUP));
        clicks.add(new ClickSpec(targetSlot, 1, ClickType.PICKUP));
        clicks.add(new ClickSpec(sourceMenu, 0, ClickType.PICKUP));
        return clicks;
    }

    private static int findContainerSlot(Task task, List<ItemStack> items, int containerSlots, ItemKey key) {
        AggregateEntry entry = findAggregate(key);
        if (entry != null) {
            for (SlotRef ref : entry.slots) {
                if (!ref.pos.equals(task.pos) || ref.slot < 0 || ref.slot >= containerSlots || ref.slot >= items.size()) {
                    continue;
                }
                ItemStack stack = items.get(ref.slot);
                if (!stack.isEmpty() && ItemKey.of(stack).equals(key)) {
                    return ref.slot;
                }
            }
        }
        for (int i = 0; i < containerSlots && i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (!stack.isEmpty() && ItemKey.of(stack).equals(key)) {
                return i;
            }
        }
        return -1;
    }

    private static int findContainerDepositSlot(List<ItemStack> items, int containerSlots, ItemKey key) {
        for (int i = 0; i < containerSlots && i < items.size(); i++) {
            ItemStack stack = items.get(i);
            if (!stack.isEmpty() && ItemKey.of(stack).equals(key) && stack.getCount() < stack.getMaxStackSize()) {
                return i;
            }
        }
        for (int i = 0; i < containerSlots && i < items.size(); i++) {
            if (items.get(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private static int findPlayerInsertSlot(Inventory inventory, ItemKey key) {
        for (int i = 0; i < PLAYER_INV_SLOTS; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty() && ItemKey.of(stack).equals(key) && stack.getCount() < stack.getMaxStackSize()) {
                return i;
            }
        }
        for (int i = 0; i < PLAYER_INV_SLOTS; i++) {
            if (inventory.getItem(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }

    private static AggregateEntry findAggregate(ItemKey key) {
        for (AggregateEntry entry : aggregates) {
            if (entry.key.equals(key)) {
                return entry;
            }
        }
        return null;
    }

    public static List<AggregateEntry> getAggregates() {
        return List.copyOf(aggregates);
    }

    public static int getContainerCount() {
        return cachedContainerCount;
    }

    public static String getStatusMessage() {
        return statusMessage;
    }

    public static String getActivityText() {
        if (!sessionActive || currentTask == null) {
            return "";
        }
        if (currentTask.kind == TaskKind.READ) {
            return "正在读取容器... (" + completedReads + "/" + totalReads + ")";
        }
        if (currentTask.kind == TaskKind.COMPACT_COLLECT) {
            return "正在整理碎片（收集）...";
        }
        if (currentTask.kind == TaskKind.COMPACT_PUTBACK) {
            return "正在整理碎片（合并）...";
        }
        return "正在处理物品转移...";
    }

    public static boolean isSessionActive() {
        return sessionActive;
    }

    public static void setStatus(String message) {
        statusMessage = message == null ? "" : message;
    }

    public static int getUsedSlotCount() {
        return cachedUsedSlots;
    }

    public static int getFreeSlotCount() {
        return cachedFreeSlots;
    }

    public static void openVanillaCraftingTable() {
        Minecraft minecraft = Minecraft.getInstance();
        if (originPos == null || minecraft.player == null || minecraft.getConnection() == null) {
            return;
        }
        minecraft.setScreen(null);
        abortSession(null);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(originPos), Direction.UP, originPos, false);
        minecraft.getConnection().send(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, 0));
    }
}