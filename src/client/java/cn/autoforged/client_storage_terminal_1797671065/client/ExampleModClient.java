package cn.autoforged.client_storage_terminal_1797671065.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public class ExampleModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		TerminalConfig.get();

		UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
			if (!level.isClientSide()) {
				return InteractionResult.PASS;
			}
			if (!(player instanceof LocalPlayer localPlayer)) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hitResult.getBlockPos();
			BlockState state = level.getBlockState(pos);
			if (!state.is(Blocks.CRAFTING_TABLE)) {
				return InteractionResult.PASS;
			}
			if (!TerminalConfig.get().enabled) {
				return InteractionResult.PASS;
			}
			ContainerTerminal.openTerminal(pos, localPlayer);
			return InteractionResult.FAIL;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> ContainerTerminal.tick());

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
			dispatcher.register(ClientCommandManager.literal("cst")
				.then(ClientCommandManager.literal("config")
					.executes(context -> {
						sendConfigSummary(context.getSource());
						return 1;
					})
					.then(ClientCommandManager.literal("radius")
						.then(ClientCommandManager.argument("value", IntegerArgumentType.integer(1, 8))
							.executes(context -> {
								TerminalConfig config = TerminalConfig.get();
								config.scanRadius = IntegerArgumentType.getInteger(context, "value");
								config.save();
								context.getSource().sendFeedback(Component.literal("终端扫描半径已设为 " + config.scanRadius));
								return 1;
							})))
					.then(ClientCommandManager.literal("vertical")
						.then(ClientCommandManager.argument("value", IntegerArgumentType.integer(0, 4))
							.executes(context -> {
								TerminalConfig config = TerminalConfig.get();
								config.verticalRadius = IntegerArgumentType.getInteger(context, "value");
								config.save();
								context.getSource().sendFeedback(Component.literal("终端垂直扫描范围已设为 ±" + config.verticalRadius));
								return 1;
							})))
					.then(ClientCommandManager.literal("timeout")
						.then(ClientCommandManager.argument("value", IntegerArgumentType.integer(5, 1200))
							.executes(context -> {
								TerminalConfig config = TerminalConfig.get();
								config.readTimeoutTicks = IntegerArgumentType.getInteger(context, "value");
								config.save();
								context.getSource().sendFeedback(Component.literal("读取超时已设为 " + config.readTimeoutTicks + " tick"));
								return 1;
							})))
					.then(ClientCommandManager.literal("enabled")
						.then(ClientCommandManager.literal("true").executes(context -> setEnabled(context.getSource(), true)))
						.then(ClientCommandManager.literal("false").executes(context -> setEnabled(context.getSource(), false))))
					.then(ClientCommandManager.literal("reset")
						.executes(context -> {
							TerminalConfig.get().reset();
							context.getSource().sendFeedback(Component.literal("终端配置已恢复默认并保存到本地配置文件"));
							return 1;
						}))));
		});
	}

	private static int setEnabled(FabricClientCommandSource source, boolean enabled) {
		TerminalConfig config = TerminalConfig.get();
		config.enabled = enabled;
		config.save();
		source.sendFeedback(Component.literal("终端右键工作台触发已" + (enabled ? "启用" : "禁用")));
		return 1;
	}

	private static void sendConfigSummary(FabricClientCommandSource source) {
		TerminalConfig config = TerminalConfig.get();
		source.sendFeedback(Component.literal("客户端容器终端配置（仅本地，不发送数据包）:"));
		source.sendFeedback(Component.literal("扫描半径: " + config.scanRadius + " 格 (5x5 默认 2)"));
		source.sendFeedback(Component.literal("垂直范围: ±" + config.verticalRadius + " 格"));
		source.sendFeedback(Component.literal("读取超时: " + config.readTimeoutTicks + " tick"));
		source.sendFeedback(Component.literal("启用: " + config.enabled));
		source.sendFeedback(Component.literal("可用: /cst config radius|vertical|timeout <值>, /cst config enabled true|false, /cst config reset"));
	}
}
