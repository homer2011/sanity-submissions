package com.sanitysubmissions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.Value;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarPlayerID;

/**
 * The player's own kill counts, as the game keeps them. The list comes from the Valiance plugin,
 * see valiance-license.txt.
 */
@Singleton
class KillCounts
{
	/** A counter that went up this shortly before the loot belongs to it, whatever the loot is called. */
	private static final int SAME_KILL_TICKS = 3;

	private static final Map<Integer, String> BOSSES = new LinkedHashMap<>();

	static
	{
		BOSSES.put(VarPlayerID.TOTAL_ABYSSALSIRE_KILLS, "Abyssal Sire");
		BOSSES.put(VarPlayerID.TOTAL_HYDRABOSS_KILLS, "Alchemical Hydra");
		BOSSES.put(VarPlayerID.TOTAL_AMOXLIATL_KILLS, "Amoxliatl");
		BOSSES.put(VarPlayerID.TOTAL_ARAXXOR_KILLS, "Araxxor");
		BOSSES.put(VarPlayerID.TOTAL_ARTIO_KILLS, "Artio");
		BOSSES.put(VarPlayerID.TOTAL_BARROWS_CHESTS, "Barrows");
		BOSSES.put(VarPlayerID.TOTAL_COWBOSS_KILLS, "Brutus");
		BOSSES.put(VarPlayerID.TOTAL_COWBOSS_HARDMODE_KILLS, "Demonic Brutus");
		BOSSES.put(VarPlayerID.TOTAL_BRYOPHYTA_KILLS, "Bryophyta");
		BOSSES.put(VarPlayerID.TOTAL_CALLISTO_KILLS, "Callisto");
		BOSSES.put(VarPlayerID.TOTAL_CALVARION_KILLS, "Calvar'ion");
		BOSSES.put(VarPlayerID.TOTAL_CERBERUS_KILLS, "Cerberus");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_XERICCHAMBERS, "Chambers of Xeric");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_XERICCHAMBERS_CHALLENGE, "Chambers of Xeric (Challenge Mode)");
		BOSSES.put(VarPlayerID.TOTAL_CHAOSELE_KILLS, "Chaos Elemental");
		BOSSES.put(VarPlayerID.TOTAL_CHAOSFANATIC_KILLS, "Chaos Fanatic");
		BOSSES.put(VarPlayerID.TOTAL_SARADOMIN_KILLS, "Commander Zilyana");
		BOSSES.put(VarPlayerID.TOTAL_CORP_KILLS, "Corporeal Beast");
		BOSSES.put(VarPlayerID.TOTAL_CRAZYARCHAEOLOGIST_KILLS, "Crazy Archaeologist");
		BOSSES.put(VarPlayerID.TOTAL_PRIME_KILLS, "Dagannoth Prime");
		BOSSES.put(VarPlayerID.TOTAL_REX_KILLS, "Dagannoth Rex");
		BOSSES.put(VarPlayerID.TOTAL_SUPREME_KILLS, "Dagannoth Supreme");
		BOSSES.put(VarPlayerID.TOTAL_DERANGEDARCHAEOLOGIST_KILLS, "Deranged Archaeologist");
		BOSSES.put(VarPlayerID.TOTAL_DUKE_SUCELLUS_KILLS, "Duke Sucellus");
		BOSSES.put(VarPlayerID.TOTAL_DUKE_SUCELLUS_AWAKENED_KILLS, "Duke Sucellus (Awakened)");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_THEFRACTUREDARCHIVE, "Fractured Archive");
		BOSSES.put(VarPlayerID.TOTAL_BANDOS_KILLS, "General Graardor");
		BOSSES.put(VarPlayerID.TOTAL_MOLE_KILLS, "Giant Mole");
		BOSSES.put(VarPlayerID.TOTAL_GARGBOSS_KILLS, "Grotesque Guardians");
		BOSSES.put(VarPlayerID.TOTAL_HESPORI_KILLS, "Hespori");
		BOSSES.put(VarPlayerID.TOTAL_KALPHITE_KILLS, "Kalphite Queen");
		BOSSES.put(VarPlayerID.TOTAL_KBD_KILLS, "King Black Dragon");
		BOSSES.put(VarPlayerID.TOTAL_KRAKEN_BOSS_KILLS, "Kraken");
		BOSSES.put(VarPlayerID.TOTAL_ARMADYL_KILLS, "Kree'arra");
		BOSSES.put(VarPlayerID.TOTAL_ZAMORAK_KILLS, "K'ril Tsutsaroth");
		BOSSES.put(VarPlayerID.TOTAL_PMOON_CHESTS, "Lunar Chest");
		BOSSES.put(VarPlayerID.TOTAL_MAD_ANGEL_KILLS, "Mad Angel");
		BOSSES.put(VarPlayerID.TOTAL_MAGGOT_KING_KILLS, "Maggot King");
		BOSSES.put(VarPlayerID.TOTAL_MIMIC_KILLS, "Mimic");
		BOSSES.put(VarPlayerID.TOTAL_NEX_KILLS, "Nex");
		BOSSES.put(VarPlayerID.TOTAL_NIGHTMARE_KILLS, "Nightmare");
		BOSSES.put(VarPlayerID.TOTAL_NIGHTMARE_CHALLENGE_KILLS, "Phosani's Nightmare");
		BOSSES.put(VarPlayerID.TOTAL_HILLGIANT_BOSS_KILLS, "Obor");
		BOSSES.put(VarPlayerID.TOTAL_MUSPAH_KILLS, "Phantom Muspah");
		BOSSES.put(VarPlayerID.TOTAL_SARACHNIS_KILLS, "Sarachnis");
		BOSSES.put(VarPlayerID.TOTAL_SCORPIA_KILLS, "Scorpia");
		BOSSES.put(VarPlayerID.TOTAL_RAT_BOSS_KILLS, "Scurrius");
		BOSSES.put(VarPlayerID.TOTAL_GRYPHON_BOSS_KILLS, "Shellbane Gryphon");
		BOSSES.put(VarPlayerID.TOTAL_CATA_BOSS_KILLS, "Skotizo");
		BOSSES.put(VarPlayerID.TOTAL_SOL_KILLS, "Sol Heredit");
		BOSSES.put(VarPlayerID.TOTAL_SPINDEL_KILLS, "Spindel");
		BOSSES.put(VarPlayerID.TOTAL_TEMPOROSS_KILLS, "Tempoross");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_GAUNTLET, "Gauntlet");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_GAUNTLET_HM, "Gauntlet (Corrupted)");
		BOSSES.put(VarPlayerID.TOTAL_HUEY_KILLS, "Hueycoatl");
		BOSSES.put(VarPlayerID.TOTAL_LEVIATHAN_KILLS, "Leviathan");
		BOSSES.put(VarPlayerID.TOTAL_LEVIATHAN_AWAKENED_KILLS, "Leviathan (Awakened)");
		BOSSES.put(VarPlayerID.TOTAL_ROYAL_TITAN_KILLS, "Royal Titans");
		BOSSES.put(VarPlayerID.TOTAL_WHISPERER_KILLS, "Whisperer");
		BOSSES.put(VarPlayerID.TOTAL_WHISPERER_AWAKENED_KILLS, "Whisperer (Awakened)");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD, "Theatre of Blood");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD_HARD, "Theatre of Blood (Hard Mode)");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_THEATREOFBLOOD_STORY, "Theatre of Blood (Entry Mode)");
		BOSSES.put(VarPlayerID.TOTAL_THERMY_KILLS, "Thermonuclear Smoke Devil");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_TOMBSOFAMASCUT, "Tombs of Amascut");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_TOMBSOFAMASCUT_EXPERT, "Tombs of Amascut (Expert Mode)");
		BOSSES.put(VarPlayerID.TOTAL_COMPLETED_TOMBSOFAMASCUT_ENTRY, "Tombs of Amascut (Entry Mode)");
		BOSSES.put(VarPlayerID.TOTAL_ZUK_KILLS, "TzKal-Zuk");
		BOSSES.put(VarPlayerID.TOTAL_JAD_KILLS, "TzTok-Jad");
		BOSSES.put(VarPlayerID.TOTAL_VARDORVIS_KILLS, "Vardorvis");
		BOSSES.put(VarPlayerID.TOTAL_VARDORVIS_AWAKENED_KILLS, "Vardorvis (Awakened)");
		BOSSES.put(VarPlayerID.TOTAL_VENENATIS_KILLS, "Venenatis");
		BOSSES.put(VarPlayerID.TOTAL_VETION_KILLS, "Vet'ion");
		BOSSES.put(VarPlayerID.TOTAL_VORKATH_KILLS, "Vorkath");
		BOSSES.put(VarPlayerID.TOTAL_WINTERTODT_KILLS, "Wintertodt");
		BOSSES.put(VarPlayerID.TOTAL_YAMA_KILLS, "Yama");
		BOSSES.put(VarPlayerID.TOTAL_ZALCANO_KILLS, "Zalcano");
		BOSSES.put(VarPlayerID.TOTAL_SNAKEBOSS_KILLS, "Zulrah");
	}

	@Value
	static class KillCount
	{
		String name;
		int count;
	}

	private final Client client;
	private final Map<Integer, Integer> counts = new HashMap<>();
	/** The tick at which a counter went up by one. Loading all of them at login is not a kill. */
	private final Map<Integer, Integer> lastKill = new HashMap<>();
	private boolean loaded;

	@Inject
	KillCounts(Client client)
	{
		this.client = client;
	}

	void reset()
	{
		counts.clear();
		lastKill.clear();
		loaded = false;
	}

	/** The game only sends what is not 0 at login, and nothing when the plugin is turned on while playing. */
	void onTick()
	{
		if (!loaded)
		{
			loaded = true;
			BOSSES.keySet().forEach(id -> counts.putIfAbsent(id, client.getVarpValue(id)));
		}
	}

	void onChanged(int varpId, int value)
	{
		if (BOSSES.containsKey(varpId))
		{
			Integer before = counts.put(varpId, value);
			if (before != null && value == before + 1)
			{
				lastKill.put(varpId, client.getTickCount());
			}
		}
	}

	/** The kill count of whatever the loot came from, or null when that is not clear. */
	@Nullable
	KillCount of(String source, int lootTick)
	{
		String key = key(source);
		List<Integer> modes = new ArrayList<>();
		BOSSES.forEach((id, name) ->
		{
			if (key(name).equals(key))
			{
				modes.add(id);
			}
		});
		// A raid has a counter for each mode, and only the one that went up last says which it was
		Integer id = modes.size() == 1 ? modes.get(0) : latest(modes);
		if (id == null && modes.isEmpty())
		{
			id = latest(BOSSES.keySet());
			if (id != null && Math.abs(lootTick - lastKill.get(id)) > SAME_KILL_TICKS)
			{
				id = null;
			}
		}
		int count = id == null ? 0 : counts.getOrDefault(id, 0);
		return count > 0 ? new KillCount(BOSSES.get(id), count) : null;
	}

	@Nullable
	private Integer latest(Iterable<Integer> ids)
	{
		List<Integer> killed = new ArrayList<>();
		ids.forEach(id ->
		{
			if (lastKill.containsKey(id))
			{
				killed.add(id);
			}
		});
		return killed.stream().max(Comparator.comparing(lastKill::get)).orElse(null);
	}

	/** "The Leviathan" and "Leviathan (Awakened)" are the same source of loot. */
	private static String key(String name)
	{
		return name.toLowerCase(Locale.ROOT).replaceFirst("^the ", "").replaceFirst(" \\(.*\\)$", "").trim();
	}
}
