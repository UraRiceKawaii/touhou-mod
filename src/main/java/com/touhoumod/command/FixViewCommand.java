package com.touhoumod.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.touhoumod.network.ViewSyncPayload;
import com.touhoumod.network.ViewSyncRequestPayload;
import com.touhoumod.zone.CaptureView;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * 화면 복구: {@code /touhou fixview} (누구나, 자기 화면만). 클라이언트의 화면 복구 키(기본 F9)도 같은 일을 한다.
 *
 * <p>화면을 되돌리는 일은 클라이언트({@code client/view/ViewReset})가 한다. 서버는 진짜 상태를 다시 보낼 뿐,
 * 걸려 있는 효과를 지우지 않는다 (기절 등을 이 명령어로 풀 수 없다).
 */
public final class FixViewCommand {
	private FixViewCommand() {
	}

	public static void register() {
		ServerPlayNetworking.registerGlobalReceiver(ViewSyncRequestPayload.TYPE,
				(payload, context) -> sync(context.player(), false));
	}

	static LiteralArgumentBuilder<CommandSourceStack> node() {
		return Commands.literal("fixview").executes(FixViewCommand::run);
	}

	private static int run(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		sync(ctx.getSource().getPlayerOrException(), true);
		return 1;
	}

	private static void sync(ServerPlayer player, boolean reset) {
		if (!ServerPlayNetworking.canSend(player, ViewSyncPayload.TYPE)) {
			return;
		}
		List<MobEffectInstance> active = List.copyOf(player.getActiveEffects());
		List<Identifier> ids = new ArrayList<>();
		for (MobEffectInstance effect : active) {
			ids.add(BuiltInRegistries.MOB_EFFECT.getKey(effect.getEffect().value()));
		}
		ServerPlayNetworking.send(player, new ViewSyncPayload(reset, ids));
		for (MobEffectInstance effect : active) {
			player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), effect, false));
		}
		CaptureView.resend(player); // 아직 점령 중이면 점령 시점을 다시 시작한다
	}
}
