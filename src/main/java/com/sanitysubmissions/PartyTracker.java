package com.sanitysubmissions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;

/**
 * Knows who is on the team. ToB, ToA and the Fractured Archive give the client the party's names
 * directly. Chambers does not, so there the side panel list and the players seen inside are used.
 * Outside raids it remembers who was attacking which boss.
 */
@Singleton
class PartyTracker
{
	private static final int TOB_IN_RAID = 2;
	/** A gap this long outside the raid means the next one is a new raid, not a reconnect. */
	private static final int NEW_RAID_GAP_TICKS = 50;
	/** How long the team at completion stays valid, so the loot can be opened later. */
	private static final int LOOT_WINDOW_TICKS = 500;
	private static final int FIGHT_WINDOW_TICKS = 200;
	private static final int SCAN_INTERVAL_TICKS = 5;

	private static class Attacker
	{
		private String name;
		private String target;
		private int tick;
	}

	private final Client client;
	/** Everyone seen since the current raid began, by comparison name. */
	private final Map<String, String> seenInRaid = new LinkedHashMap<>();
	private final Map<String, Attacker> attackers = new HashMap<>();

	private Raid raid;
	private int lastRaidTick = Integer.MIN_VALUE / 2;

	private Raid completedRaid;
	private List<String> completedTeam = Collections.emptyList();
	private int completedTick;

	@Inject
	PartyTracker(Client client)
	{
		this.client = client;
	}

	void reset()
	{
		seenInRaid.clear();
		attackers.clear();
		raid = null;
		completedRaid = null;
	}

	void onTick()
	{
		int tick = client.getTickCount();
		Raid current = currentRaid();
		if (current != null)
		{
			if (current != raid || tick - lastRaidTick > NEW_RAID_GAP_TICKS)
			{
				seenInRaid.clear();
			}
			raid = current;
			lastRaidTick = tick;
			if (tick % SCAN_INTERVAL_TICKS == 0)
			{
				remember(partyNames(current));
				if (current == Raid.COX)
				{
					remember(playersNearby());
				}
			}
		}
		else if (tick % SCAN_INTERVAL_TICKS == 0)
		{
			scanFights(tick);
		}
	}

	/** The raid the player is in, or finished moments ago. */
	@Nullable
	Raid recentRaid()
	{
		int tick = client.getTickCount();
		if (completedRaid != null && tick - completedTick <= LOOT_WINDOW_TICKS)
		{
			return completedRaid;
		}
		return raid != null && tick - lastRaidTick <= NEW_RAID_GAP_TICKS ? raid : null;
	}

	/** Fixes the team when the raid is won, before people start leaving. */
	List<String> completeRaid(Raid finished, int statedTeamSize)
	{
		List<String> party = partyNames(finished);
		boolean listIsComplete = !party.isEmpty() && (statedTeamSize == 0 || party.size() == statedTeamSize);
		if (!listIsComplete && raid == finished && !seenInRaid.isEmpty())
		{
			party = new ArrayList<>(seenInRaid.values());
		}
		completedRaid = finished;
		completedTeam = withSelf(party);
		completedTick = client.getTickCount();
		return completedTeam;
	}

	List<String> raidTeam(Raid lootRaid)
	{
		if (completedRaid == lootRaid && client.getTickCount() - completedTick <= LOOT_WINDOW_TICKS)
		{
			return completedTeam;
		}
		return withSelf(raid == lootRaid && !seenInRaid.isEmpty() ? seenInRaid.values() : partyNames(lootRaid));
	}

	/** Everyone who was recently attacking the given boss, or the same target as the player. */
	List<String> fightTeam(String bossName)
	{
		int tick = client.getTickCount();
		scanFights(tick);
		attackers.values().removeIf(a -> tick - a.tick > FIGHT_WINDOW_TICKS);

		Set<String> targets = new HashSet<>();
		targets.add(bossName);
		Attacker self = attackers.get(Names.key(selfName()));
		if (self != null)
		{
			targets.add(self.target);
		}

		List<String> names = new ArrayList<>();
		for (Attacker attacker : attackers.values())
		{
			if (targets.contains(attacker.target))
			{
				names.add(attacker.name);
			}
		}
		return withSelf(names);
	}

	String selfName()
	{
		Player self = client.getLocalPlayer();
		return self == null ? "" : Names.clean(self.getName());
	}

	@Nullable
	private Raid currentRaid()
	{
		if (client.getVarbitValue(VarbitID.RAIDS_CLIENT_INDUNGEON) == 1)
		{
			return Raid.COX;
		}
		if (client.getVarbitValue(VarbitID.TOB_CLIENT_PARTYSTATUS) >= TOB_IN_RAID)
		{
			return Raid.TOB;
		}
		if (anySlotFilled(VarbitID.TOA_CLIENT_P0, 8))
		{
			return Raid.TOA;
		}
		if (anySlotFilled(VarbitID.TFA_CLIENT_P0, 8))
		{
			return Raid.TFA;
		}
		return null;
	}

	private boolean anySlotFilled(int firstStatusVarbit, int slots)
	{
		for (int i = 0; i < slots; i++)
		{
			if (client.getVarbitValue(firstStatusVarbit + i) != 0)
			{
				return true;
			}
		}
		return false;
	}

	private List<String> partyNames(Raid of)
	{
		switch (of)
		{
			case TOB:
				return clientNames(VarbitID.TOB_CLIENT_P0, VarClientID.TOB_CLIENT_NAME0, 5);
			case TOA:
				return clientNames(VarbitID.TOA_CLIENT_P0, VarClientID.TOA_CLIENT_NAME0, 8);
			case TFA:
				return clientNames(VarbitID.TFA_CLIENT_P0, VarClientID.TFA_CLIENT_NAME0, 8);
			default:
				return chambersNames();
		}
	}

	/** Slots are numbered in a row. A slot whose status is 0 is empty, even if an old name is left in it. */
	private List<String> clientNames(int firstStatusVarbit, int firstNameVarc, int slots)
	{
		List<String> names = new ArrayList<>();
		for (int i = 0; i < slots; i++)
		{
			String name = Names.clean(client.getVarcStrValue(firstNameVarc + i));
			if (!name.isEmpty() && client.getVarbitValue(firstStatusVarbit + i) != 0)
			{
				names.add(name);
			}
		}
		return names;
	}

	private List<String> chambersNames()
	{
		Widget list = client.getWidget(InterfaceID.RaidsSidepanel.LIST);
		Widget[] rows = list == null ? null : list.getChildren();
		if (rows == null)
		{
			return Collections.emptyList();
		}
		Map<String, String> names = new LinkedHashMap<>();
		for (Widget row : rows)
		{
			String name = row == null ? "" : Names.clean(row.getName());
			if (!name.isEmpty())
			{
				names.put(Names.key(name), name);
			}
		}
		return new ArrayList<>(names.values());
	}

	List<String> playersNearby()
	{
		List<String> names = new ArrayList<>();
		for (Player player : client.getTopLevelWorldView().players())
		{
			if (player != null && player.getName() != null)
			{
				names.add(Names.clean(player.getName()));
			}
		}
		return names;
	}

	private void scanFights(int tick)
	{
		for (Player player : client.getTopLevelWorldView().players())
		{
			Actor target = player == null ? null : player.getInteracting();
			if (player == null || player.getName() == null || !(target instanceof NPC) || target.getName() == null)
			{
				continue;
			}
			Attacker attacker = attackers.computeIfAbsent(Names.key(player.getName()), k -> new Attacker());
			attacker.name = Names.clean(player.getName());
			attacker.target = Names.clean(target.getName());
			attacker.tick = tick;
		}
		if (attackers.size() > 200)
		{
			attackers.values().removeIf(a -> tick - a.tick > FIGHT_WINDOW_TICKS);
		}
	}

	private void remember(Collection<String> names)
	{
		names.forEach(name -> seenInRaid.put(Names.key(name), name));
	}

	/** The player first, then everyone else once. */
	private List<String> withSelf(Collection<String> names)
	{
		Map<String, String> unique = new LinkedHashMap<>();
		String self = selfName();
		unique.put(Names.key(self), self);
		names.forEach(name -> unique.putIfAbsent(Names.key(name), name));
		return new ArrayList<>(unique.values());
	}
}
