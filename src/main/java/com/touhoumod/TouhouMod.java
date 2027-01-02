package com.touhoumod;

import com.touhoumod.ffa.FfaArenas;
import com.touhoumod.ffa.FfaGenerator;
import com.touhoumod.ffa.FfaReview;
import com.touhoumod.ffa.FfaScores;
import com.touhoumod.ffa.FfaTools;
import com.touhoumod.ffa.FfaZones;
import com.touhoumod.ffa.FfaResults;
import com.touhoumod.ffa.FfaWalls;
import com.touhoumod.match.MatchModes;
import com.touhoumod.character.PlayerCharacterData;
import com.touhoumod.contribution.Contributions;
import com.touhoumod.level.PlayerLevels;
import com.touhoumod.command.TouhouCommand;
import com.touhoumod.match.Match;
import com.touhoumod.match.Spectators;
import com.touhoumod.settings.WorldRules;
import com.touhoumod.race.Race;
import com.touhoumod.respawn.Respawns;
import com.touhoumod.respawn.SpawnZoneRules;
import com.touhoumod.ultimate.ModComponents;
import com.touhoumod.ultimate.UltimateGauge;
import com.touhoumod.zone.CaptureView;
import com.touhoumod.zone.ZoneCapture;
import com.touhoumod.event.ModEvents;
import com.touhoumod.item.ModItemGroups;
import com.touhoumod.item.ModItems;
import com.touhoumod.network.ModNetworking;
import com.touhoumod.skill.DashManager;
import com.touhoumod.skill.DefenseStanceSkill;
import com.touhoumod.skill.HungerPassiveSkill;
import com.touhoumod.skill.RopePullSkill;
import com.touhoumod.skill.StalkSkill;
import com.touhoumod.skill.ZoneWarpSkill;
import com.touhoumod.skill.SkillCasts;
import com.touhoumod.skill.SkillTasks;
import com.touhoumod.skill.fx.Cutscenes;
import com.touhoumod.skill.fx.LegacyDisplayCleanup;
import com.touhoumod.effect.ModEffects;
import com.touhoumod.effect.ItemLocks;
import com.touhoumod.skill.gun.GunSkill;
import com.touhoumod.skill.hoshino.BreakthroughSkill;
import com.touhoumod.skill.hoshino.HoshinoModes;
import com.touhoumod.skill.hoshino.ShieldWallSkill;
import com.touhoumod.effect.Launches;
import com.touhoumod.skill.tenshi.KeystonePillars;
import com.touhoumod.skill.tenshi.KeystoneSkill;
import com.touhoumod.skill.tenshi.RiftBeamSkill;
import com.touhoumod.skill.lemuen.DriveSkill;
import com.touhoumod.skill.lemuen.MemorialSkill;
import com.touhoumod.skill.tenshi.TenshiWeather;
import com.touhoumod.effect.RootedEnforcer;
import com.touhoumod.effect.PhotoFreezes;
import com.touhoumod.effect.StatusMarkers;
import com.touhoumod.effect.TeamEffectSync;
import com.touhoumod.effect.UnconsciousGazes;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class TouhouMod implements ModInitializer {
	public static final String MOD_ID = "touhoumod";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ModEffects.register();
		ModNetworking.register();
		ModComponents.register();
		PlayerCharacterData.init();
		Cutscenes.init();
		ModItems.register();
		ModItemGroups.register();
		ModEvents.register();
		DashManager.register();
		SkillCasts.register();
		RootedEnforcer.register();
		TeamEffectSync.register();
		StatusMarkers.register();
		PhotoFreezes.register();
		SkillTasks.register();
		LegacyDisplayCleanup.register();
		TouhouCommand.register();
		ZoneCapture.register();
		CaptureView.register();
		MatchModes.register();
		Match.register();
		FfaScores.register();
		FfaArenas.register();
		FfaWalls.register();
		FfaGenerator.register();
		FfaReview.register();
		FfaTools.register();
		FfaZones.register();
		FfaResults.register();
		Spectators.register();
		WorldRules.register();
		UltimateGauge.register();
		Race.register(); // 경기 중에는 팀이 있어도 즉시 부활하지 않도록 부활보다 먼저
		Respawns.register();
		PlayerLevels.register();
		Contributions.register();
		DefenseStanceSkill.register();
		ZoneWarpSkill.register();
		RopePullSkill.register();
		StalkSkill.register();
		UnconsciousGazes.register();
		ItemLocks.register();
		GunSkill.register();
		HoshinoModes.register();
		SpawnZoneRules.register();
		ShieldWallSkill.register();
		BreakthroughSkill.register();
		Launches.register();
		KeystonePillars.register();
		KeystoneSkill.register();
		RiftBeamSkill.register();
		TenshiWeather.register();
		DriveSkill.register();
		MemorialSkill.register();
		HungerPassiveSkill.register(); // 무적, 보호 규칙보다 나중에 회피를 확인하도록 마지막에
		LOGGER.info("TouhouMod initialized");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
