package com.touhoumod.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.touhoumod.character.CharacterRules;
import com.touhoumod.skill.lemuen.DriveTuning;
import com.touhoumod.skill.tenshi.KeystoneTuning;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.List;

/**
 * 모드의 모든 명령어는 /touhou 아래에 있다. <b>새 명령어도 여기에 붙이고 {@link #HELP}에 한 줄 추가할 것.</b>
 * 하위 명령어마다 권한을 따로 정한다 (팀은 누구나, 나머지는 관리자). Tab 자동 완성은 명령어 구조에서 자동으로 된다.
 *
 * <ul>
 *   <li>/touhou help : 명령어 목록</li>
 *   <li>/touhou team ... ({@link ZoneCommand#teamNode()})</li>
 *   <li>/touhou zone ... ({@link ZoneCommand#zoneNode()})</li>
 *   <li>/touhou mode team|ffa ({@link ModeCommand#node()})</li>
 *   <li>/touhou ffa ... ({@link FfaCommand#node()})</li>
 *   <li>/touhou match ... ({@link MatchCommand#node()})</li>
 *   <li>/touhou spawn ... ({@link SpawnCommand#node()})</li>
 *   <li>/touhou settings ... ({@link SettingsCommand#node()})</li>
 *   <li>/touhou map build &lt;번호&gt; ({@link MapCommand#node()})</li>
 *   <li>/touhou weather ... : 텐시의 날씨 ({@link WeatherCommand#node()})</li>
 *   <li>/touhou drive reload : 르무엔 주행 수치 다시 불러오기 ({@link TuningCommand#node})</li>
 *   <li>/touhou keystone reload : 텐시 요석 수치 다시 불러오기 ({@link TuningCommand#node})</li>
 *   <li>/touhou race ... : 르무엔 레이싱 ({@link RaceCommand#node()})</li>
 *   <li>/touhou clearmobs : 모든 몹 없애기</li>
 *   <li>/touhou lock [on|off] : 캐릭터 변경 금지 / 허용</li>
 * </ul>
 */
public final class TouhouCommand {
	/** 도움말 한 줄: 명령어, 설명 번역 키, 관리자 전용인지. */
	private record HelpEntry(String usage, String descriptionKey, boolean adminOnly) {
	}

	private static final List<HelpEntry> HELP = List.of(
			new HelpEntry("/touhou help", "help.touhoumod.help", false),
			new HelpEntry("/touhou team blue|red", "help.touhoumod.team_join", false),
			new HelpEntry("/touhou team leave", "help.touhoumod.team_leave", false),
			new HelpEntry("/touhou zone create", "help.touhoumod.zone_create", true),
			new HelpEntry("/touhou zone create small", "help.touhoumod.zone_create_small", true),
			new HelpEntry("/touhou zone remove", "help.touhoumod.zone_remove", true),
			new HelpEntry("/touhou zone reset", "help.touhoumod.zone_reset", true),
			new HelpEntry("/touhou zone list", "help.touhoumod.zone_list", true),
			new HelpEntry("/touhou zone info", "help.touhoumod.zone_info", true),
			new HelpEntry("/touhou zone rename <이름> <새 이름>", "help.touhoumod.zone_rename", true),
			new HelpEntry("/touhou mode team|ffa", "help.touhoumod.mode", true),
			new HelpEntry("/touhou ffa join", "help.touhoumod.ffa_join", false),
			new HelpEntry("/touhou ffa leave", "help.touhoumod.ffa_leave", false),
			new HelpEntry("/touhou ffa players", "help.touhoumod.ffa_players", false),
			new HelpEntry("/touhou ffa setup", "help.touhoumod.ffa_setup", true),
			new HelpEntry("/touhou ffa pos1|pos2", "help.touhoumod.ffa_pos", true),
			new HelpEntry("/touhou ffa generate", "help.touhoumod.ffa_generate", true),
			new HelpEntry("/touhou ffa list", "help.touhoumod.ffa_list", true),
			new HelpEntry("/touhou ffa tp <번호>", "help.touhoumod.ffa_tp", true),
			new HelpEntry("/touhou ffa next", "help.touhoumod.ffa_next", true),
			new HelpEntry("/touhou ffa reroll <번호>|all", "help.touhoumod.ffa_reroll", true),
			new HelpEntry("/touhou ffa move <번호>", "help.touhoumod.ffa_move", true),
			new HelpEntry("/touhou ffa approve", "help.touhoumod.ffa_approve", true),
			new HelpEntry("/touhou ffa cancel", "help.touhoumod.ffa_cancel", true),
			new HelpEntry("/touhou ffa save|load <이름>", "help.touhoumod.ffa_layout", true),
			new HelpEntry("/touhou match start|stop|status", "help.touhoumod.match", true),
			new HelpEntry("/touhou spawn set blue|red", "help.touhoumod.spawn_set", true),
			new HelpEntry("/touhou spawn remove blue|red", "help.touhoumod.spawn_remove", true),
			new HelpEntry("/touhou spawn list", "help.touhoumod.spawn_list", true),
			new HelpEntry("/touhou spawn clear", "help.touhoumod.spawn_clear", true),
			new HelpEntry("/touhou map build 1|2|3", "help.touhoumod.map_build", true),
			new HelpEntry("/touhou map reset", "help.touhoumod.map_reset", true),
			new HelpEntry("/touhou map remove", "help.touhoumod.map_remove", true),
			new HelpEntry("/touhou fixview", "help.touhoumod.fixview", false),
			new HelpEntry("/touhou settings", "help.touhoumod.settings", false),
			new HelpEntry("/touhou settings mobspawn on|off", "help.touhoumod.settings_mobspawn", true),
			new HelpEntry("/touhou settings weather on|off", "help.touhoumod.settings_weather", true),
			new HelpEntry("/touhou settings daytime on|off", "help.touhoumod.settings_daytime", true),
			new HelpEntry("/touhou settings nocooldown on|off", "help.touhoumod.settings_nocooldown", true),
			new HelpEntry("/touhou settings xplog on|off", "help.touhoumod.settings_xplog", true),
			new HelpEntry("/touhou settings cutscene on|off", "help.touhoumod.settings_cutscene", false),
			new HelpEntry("/touhou clearmobs", "help.touhoumod.clearmobs", true),
			new HelpEntry("/touhou lock on|off", "help.touhoumod.lock", true),
			new HelpEntry("/touhou weather clear|dust|snow|rain|aurora|off", "help.touhoumod.weather", true),
			new HelpEntry("/touhou drive reload", "help.touhoumod.drive_reload", true),
			new HelpEntry("/touhou keystone reload", "help.touhoumod.keystone_reload", true),
			new HelpEntry("/touhou race join", "help.touhoumod.race_join", false),
			new HelpEntry("/touhou race leave", "help.touhoumod.race_leave", false),
			new HelpEntry("/touhou race record", "help.touhoumod.race_record", false),
			new HelpEntry("/touhou race start|stop", "help.touhoumod.race_start", true),
			new HelpEntry("/touhou race map create", "help.touhoumod.race_map_create", true),
			new HelpEntry("/touhou race map reset", "help.touhoumod.race_map_reset", true),
			new HelpEntry("/touhou race map remove", "help.touhoumod.race_map_remove", true),
			new HelpEntry("/touhou cctest <CC>|all", "help.touhoumod.cctest", true));

	private TouhouCommand() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> register(dispatcher));
		CcTestCommand.registerTicker();
		FixViewCommand.register();
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("touhou")
				.executes(TouhouCommand::help)
				.then(Commands.literal("help").executes(TouhouCommand::help))
				.then(ZoneCommand.teamNode())
				.then(ZoneCommand.zoneNode())
				.then(ModeCommand.node())
				.then(FfaCommand.node())
				.then(MatchCommand.node())
				.then(SpawnCommand.node())
				.then(SettingsCommand.node())
				.then(FixViewCommand.node())
				.then(MapCommand.node())
				.then(WeatherCommand.node())
				.then(TuningCommand.node(DriveTuning.FILE))
				.then(TuningCommand.node(KeystoneTuning.FILE))
				.then(RaceCommand.node())
				.then(CcTestCommand.node())
				.then(Commands.literal("clearmobs")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(TouhouCommand::clearMobs))
				.then(Commands.literal("lock")
						.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(TouhouCommand::showLock)
						.then(Commands.literal("on").executes(ctx -> setLock(ctx, true)))
						.then(Commands.literal("off").executes(ctx -> setLock(ctx, false)))));
	}

	/** 명령어 목록. 관리자 전용 명령어는 관리자에게만 보인다. */
	private static int help(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		boolean admin = Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source);
		source.sendSuccess(() -> Component.translatable("help.touhoumod.header").withStyle(ChatFormatting.GOLD), false);
		for (HelpEntry entry : HELP) {
			if (entry.adminOnly() && !admin) {
				continue;
			}
			source.sendSuccess(() -> Component.literal(entry.usage()).withStyle(ChatFormatting.YELLOW)
					.append(Component.literal(" - ").withStyle(ChatFormatting.DARK_GRAY))
					.append(Component.translatable(entry.descriptionKey()).withStyle(ChatFormatting.GRAY)), false);
		}
		return 1;
	}

	/**
	 * 모든 차원의 불러와진 몹(동물, 몬스터, 주민, 물고기 등 플레이어가 아닌 생명체)을 없앤다.
	 * 아이템이나 경험치를 떨어뜨리지 않고 바로 사라진다. 아이템, 화살 같은 몹이 아닌 엔티티는 남는다.
	 */
	private static int clearMobs(CommandContext<CommandSourceStack> ctx) {
		int count = 0;
		for (ServerLevel level : ctx.getSource().getServer().getAllLevels()) {
			List<Mob> mobs = new ArrayList<>();
			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof Mob mob && !mob.isRemoved()) {
					mobs.add(mob);
				}
			}
			mobs.forEach(Entity::discard);
			count += mobs.size();
		}
		int removed = count;
		ctx.getSource().sendSuccess(() -> Component.translatable("command.touhoumod.clearmobs", removed), true);
		return removed;
	}

	private static int setLock(CommandContext<CommandSourceStack> ctx, boolean locked) {
		CharacterRules.setChangeAllowed(!locked);
		return showLock(ctx);
	}

	private static int showLock(CommandContext<CommandSourceStack> ctx) {
		boolean locked = !CharacterRules.isChangeAllowed();
		ctx.getSource().sendSuccess(() -> Component.translatable(
				locked ? "command.touhoumod.lock.on" : "command.touhoumod.lock.off"), true);
		return locked ? 1 : 0;
	}
}
