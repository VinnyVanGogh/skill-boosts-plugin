package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.vinnyvangogh.skillboosts.scenarios.FakeItemContainer;
import java.awt.Font;
import java.awt.event.HierarchyEvent;
import java.awt.event.HierarchyListener;
import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import org.junit.Test;

public class SkillBoostsRefreshTest
{
	private static final int ITEM_COINS = 995;
	private static final int ITEM_RUNE_ARROW = 892;
	private static final int ITEM_SUPER_ATTACK_4 = 2436;
	private static final int ITEM_SUPER_ATTACK_3 = 145;
	private static final int ITEM_SUPER_STRENGTH_4 = 2440;
	private static final int ITEM_DRAGON_PICKAXE = 11920;

	private static final Map<Integer, String> ITEM_NAMES = Map.of(
		ITEM_COINS, "Coins",
		ITEM_RUNE_ARROW, "Rune arrow",
		ITEM_SUPER_ATTACK_4, "Super attack(4)",
		ITEM_SUPER_ATTACK_3, "Super attack(3)",
		ITEM_SUPER_STRENGTH_4, "Super strength(4)",
		ITEM_DRAGON_PICKAXE, "Dragon pickaxe"
	);

	private static final Font TEST_BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 12);
	private static final Font TEST_SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 12);

	private final BoostData data = TestData.real();
	private final BoostEvaluator evaluator = new BoostEvaluator(data);

	private static final class FakeClientState
	{
		GameState gameState = GameState.LOGGED_IN;
		final EnumMap<Skill, Integer> realLevels = new EnumMap<>(Skill.class);
		final EnumMap<Skill, Integer> boostedLevels = new EnumMap<>(Skill.class);
		final Map<Integer, ItemContainer> containers = new HashMap<>();

		FakeClientState(int baseLevel)
		{
			for (Skill s : Skill.values())
			{
				if (s != Skill.OVERALL)
				{
					realLevels.put(s, baseLevel);
					boostedLevels.put(s, baseLevel);
				}
			}
		}

		Client proxy()
		{
			return (Client) Proxy.newProxyInstance(
				Client.class.getClassLoader(),
				new Class<?>[] { Client.class },
				(proxy, method, args) ->
				{
					switch (method.getName())
					{
						case "getGameState":
							return gameState;
						case "getRealSkillLevel":
							return realLevels.getOrDefault((Skill) args[0], 1);
						case "getBoostedSkillLevel":
							return boostedLevels.getOrDefault((Skill) args[0], 1);
						case "getItemContainer":
							return containers.get((Integer) args[0]);
						case "getVarbitValue":
						case "getVarpValue":
							return 0;
						case "getIntStack":
							return new int[] { 0 };
						case "getIntStackSize":
							return 1;
						default:
							return defaultValue(method.getReturnType());
					}
				});
		}

		private static Object defaultValue(Class<?> type)
		{
			if (type == boolean.class)
			{
				return false;
			}
			if (type == int.class)
			{
				return 0;
			}
			if (type == long.class)
			{
				return 0L;
			}
			if (type == double.class)
			{
				return 0.0;
			}
			if (type == float.class)
			{
				return 0.0f;
			}
			return null;
		}
	}

	private SkillBoostsPanel newPanel(AtomicBoolean showing)
	{
		return new SkillBoostsPanel(
			null,
			SkillBoostsPlugin.skillsWithBoosts(data),
			TEST_BOLD,
			TEST_SMALL,
			showing::get
		);
	}

	private SkillBoostsPlugin newPlugin(FakeClientState state, SkillBoostsPanel panel)
	{
		SkillBoostsPlugin plugin = new SkillBoostsPlugin();
		SkillBoostsConfig config = new SkillBoostsConfig()
		{
			@Override
			public boolean showMinigameBoosts()
			{
				return false;
			}

			@Override
			public boolean shareWithPlugins()
			{
				return false;
			}
		};
		plugin.initForTest(
			state.proxy(),
			new EventBus(),
			new Gson(),
			config,
			data,
			panel,
			id -> ITEM_NAMES.getOrDefault(id, "Unknown " + id),
			Runnable::run
		);
		return plugin;
	}

	private static ItemContainer container(int id, Item... items)
	{
		return new FakeItemContainer(id, List.of(items));
	}

	@Test
	public void xpOnlyStatChangedDoesNotRebuild()
	{
		FakeClientState state = new FakeClientState(70);
		AtomicBoolean showing = new AtomicBoolean(false);
		SkillBoostsPanel panel = newPanel(showing);
		SkillBoostsPlugin plugin = newPlugin(state, panel);

		plugin.onGameTick(new GameTick());
		assertEquals("Initial tick should perform one login rebuild", 1, plugin.getRebuildCount());

		for (int i = 1; i <= 100; i++)
		{
			plugin.onStatChanged(new StatChanged(Skill.ATTACK, 737627 + i * 24, 70, 70));
			plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, 737627 + i * 8, 70, 70));
			plugin.onStatChanged(new StatChanged(Skill.OVERALL, 15000000 + i * 32, 1600, 1600));
			plugin.onGameTick(new GameTick());
		}

		assertEquals("XP-only StatChanged must never trigger rebuild", 1, plugin.getRebuildCount());
		assertEquals("Hidden panel must not refresh", 0, panel.getRefreshCount());
	}

	@Test
	public void realLevelChangeDoesRebuild()
	{
		FakeClientState state = new FakeClientState(70);
		AtomicBoolean showing = new AtomicBoolean(true);
		SkillBoostsPanel panel = newPanel(showing);
		SkillBoostsPlugin plugin = newPlugin(state, panel);

		plugin.onGameTick(new GameTick());
		assertEquals(1, plugin.getRebuildCount());
		assertEquals(1, panel.getRefreshCount());

		state.realLevels.put(Skill.ATTACK, 71);
		state.boostedLevels.put(Skill.ATTACK, 71);
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 814445, 71, 71));
		plugin.onGameTick(new GameTick());
		assertEquals("Real level increase must trigger rebuild", 2, plugin.getRebuildCount());
		assertEquals("Changed Attack rows must refresh visible panel", 2, panel.getRefreshCount());

		// Subsequent XP drop at level 71 must not rebuild again.
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 814500, 71, 71));
		plugin.onGameTick(new GameTick());
		assertEquals(2, plugin.getRebuildCount());
	}

	@Test
	public void boostedLevelChangeDoesRebuild()
	{
		FakeClientState state = new FakeClientState(70);
		AtomicBoolean showing = new AtomicBoolean(true);
		SkillBoostsPanel panel = newPanel(showing);
		SkillBoostsPlugin plugin = newPlugin(state, panel);

		plugin.onGameTick(new GameTick());
		assertEquals(1, plugin.getRebuildCount());
		assertEquals(1, panel.getRefreshCount());

		// Drinking a potion raises boosted level from 70 to 85 -> marks dirty & rebuilds.
		state.boostedLevels.put(Skill.ATTACK, 85);
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 737627, 70, 85));
		plugin.onGameTick(new GameTick());
		assertEquals("Boosted level change must trigger rebuild", 2, plugin.getRebuildCount());
		// Because real levels and items did not change, rows are equal -> panel skips refresh!
		assertEquals("Equal evaluated rows must skip panel refresh", 1, panel.getRefreshCount());

		// XP drop while boosted at 85 must not rebuild.
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 738000, 70, 85));
		plugin.onGameTick(new GameTick());
		assertEquals(2, plugin.getRebuildCount());

		// Boost decay 85 -> 84 marks dirty & rebuilds.
		state.boostedLevels.put(Skill.ATTACK, 84);
		plugin.onStatChanged(new StatChanged(Skill.ATTACK, 738000, 70, 84));
		plugin.onGameTick(new GameTick());
		assertEquals("Boosted level decay must trigger rebuild", 3, plugin.getRebuildCount());
		assertEquals("Equal rows after boost decay still skip panel refresh", 1, panel.getRefreshCount());
	}

	@Test
	public void inventoryWornBankProfileAndConfigTriggerRebuild()
	{
		FakeClientState state = new FakeClientState(70);
		AtomicBoolean showing = new AtomicBoolean(false);
		SkillBoostsPanel panel = newPanel(showing);
		SkillBoostsPlugin plugin = newPlugin(state, panel);

		plugin.onGameTick(new GameTick());
		assertEquals(1, plugin.getRebuildCount());

		// Irrelevant inventory (coins) and worn (arrows) changes do not rebuild.
		ItemContainer invCoins = container(InventoryID.INV, new Item(ITEM_COINS, 500));
		state.containers.put(InventoryID.INV, invCoins);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, invCoins));
		ItemContainer wornArrows = container(InventoryID.WORN, new Item(ITEM_RUNE_ARROW, 200));
		state.containers.put(InventoryID.WORN, wornArrows);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.WORN, wornArrows));
		plugin.onGameTick(new GameTick());
		assertEquals("Irrelevant inventory/worn changes must not rebuild", 1, plugin.getRebuildCount());

		// Relevant inventory item triggers rebuild.
		ItemContainer invPot = container(InventoryID.INV, new Item(ITEM_SUPER_ATTACK_4, 1));
		state.containers.put(InventoryID.INV, invPot);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, invPot));
		plugin.onGameTick(new GameTick());
		assertEquals("Relevant inventory change must rebuild", 2, plugin.getRebuildCount());

		// Same relevant inventory item plus extra coins does not rebuild.
		ItemContainer invPotAndCoins = container(InventoryID.INV,
			new Item(ITEM_SUPER_ATTACK_4, 1), new Item(ITEM_COINS, 900));
		state.containers.put(InventoryID.INV, invPotAndCoins);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, invPotAndCoins));
		plugin.onGameTick(new GameTick());
		assertEquals(2, plugin.getRebuildCount());

		// Relevant worn item triggers rebuild.
		ItemContainer wornPick = container(InventoryID.WORN, new Item(ITEM_DRAGON_PICKAXE, 1));
		state.containers.put(InventoryID.WORN, wornPick);
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.WORN, wornPick));
		plugin.onGameTick(new GameTick());
		assertEquals("Relevant worn item must rebuild", 3, plugin.getRebuildCount());

		// Relevant bank change triggers rebuild.
		ItemContainer bankPot = container(InventoryID.BANK, new Item(ITEM_SUPER_STRENGTH_4, 2));
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.BANK, bankPot));
		plugin.onGameTick(new GameTick());
		assertEquals("Relevant bank change must rebuild", 4, plugin.getRebuildCount());

		// Profile change triggers rebuild.
		plugin.onRuneScapeProfileChanged(new RuneScapeProfileChanged("profile-a", "profile-b"));
		plugin.onGameTick(new GameTick());
		assertEquals("Profile change must rebuild", 5, plugin.getRebuildCount());

		// Config change for this plugin triggers rebuild; unrelated group or bank key does not.
		ConfigChanged otherGroup = new ConfigChanged();
		otherGroup.setGroup("other-plugin");
		otherGroup.setKey("foo");
		plugin.onConfigChanged(otherGroup);
		ConfigChanged bankSave = new ConfigChanged();
		bankSave.setGroup(SkillBoostsConfig.GROUP);
		bankSave.setKey("bank");
		plugin.onConfigChanged(bankSave);
		plugin.onGameTick(new GameTick());
		assertEquals(5, plugin.getRebuildCount());

		ConfigChanged ownConfig = new ConfigChanged();
		ownConfig.setGroup(SkillBoostsConfig.GROUP);
		ownConfig.setKey("showMinigameBoosts");
		plugin.onConfigChanged(ownConfig);
		plugin.onGameTick(new GameTick());
		assertEquals("Config change for skill-boosts must rebuild", 6, plugin.getRebuildCount());

		// Login state reset triggers rebuild on next tick.
		GameStateChanged loggedIn = new GameStateChanged();
		loggedIn.setGameState(GameState.LOGGED_IN);
		plugin.onGameStateChanged(loggedIn);
		plugin.onGameTick(new GameTick());
		assertEquals(7, plugin.getRebuildCount());
	}

	@Test
	public void hiddenPanelDoesNotRefreshUntilShown() throws Exception
	{
		AtomicBoolean showing = new AtomicBoolean(false);
		SkillBoostsPanel panel = newPanel(showing);

		List<BoostRow> rows1 = evaluator.evaluate(TestData.player(60, Set.of()), Holdings.EMPTY, false);
		List<BoostRow> rows2 = evaluator.evaluate(TestData.player(75, Set.of()),
			TestData.held("Super attack(4)", 1), false);

		panel.update(rows1, Collections.emptyMap(), true);
		panel.update(rows2, Collections.emptyMap(), true);
		assertEquals("Hidden panel must never refresh on update()", 0, panel.getRefreshCount());
		assertEquals("Hidden panel must create zero cards", 0, panel.getCardCreateCount());
		assertEquals("Hidden panel list must remain empty", 0, panel.getListComponentCount());

		// Show via onActivate().
		showing.set(true);
		panel.onActivate();
		assertEquals("Showing panel must refresh once with latest rows", 1, panel.getRefreshCount());
		assertTrue("Panel must populate cards once shown", panel.getCardCreateCount() > 100);
		assertEquals(rows2, panel.getLastRenderedRows());

		// Hide, update, then show via ComponentListener (setVisible false -> true).
		showing.set(false);
		panel.setVisible(false);
		List<BoostRow> rows3 = evaluator.evaluate(TestData.player(80, Set.of()),
			TestData.held("Super attack(3)", 1), false);
		panel.update(rows3, Collections.emptyMap(), true);
		assertEquals("Hidden panel must not refresh on later update()", 1, panel.getRefreshCount());

		showing.set(true);
		javax.swing.SwingUtilities.invokeAndWait(() -> panel.setVisible(true));
		javax.swing.SwingUtilities.invokeAndWait(() -> {});
		assertEquals("componentShown must flush pending refresh once", 2, panel.getRefreshCount());
		assertEquals(rows3, panel.getLastRenderedRows());

		// Hide, update, then show via HierarchyListener (SHOWING_CHANGED).
		showing.set(false);
		List<BoostRow> rows4 = evaluator.evaluate(TestData.player(85, Set.of()), Holdings.EMPTY, false);
		panel.update(rows4, Collections.emptyMap(), true);
		assertEquals(2, panel.getRefreshCount());

		showing.set(true);
		HierarchyEvent shownEvent = new HierarchyEvent(
			panel, HierarchyEvent.HIERARCHY_CHANGED, panel, new JPanel(), HierarchyEvent.SHOWING_CHANGED);
		for (HierarchyListener listener : panel.getHierarchyListeners())
		{
			listener.hierarchyChanged(shownEvent);
		}
		assertEquals("Hierarchy SHOWING_CHANGED must flush pending refresh once", 3, panel.getRefreshCount());
		assertEquals(rows4, panel.getLastRenderedRows());
	}

	@Test
	public void equalRowsSkipRefresh()
	{
		AtomicBoolean showing = new AtomicBoolean(true);
		SkillBoostsPanel panel = newPanel(showing);

		List<BoostRow> rowsA = evaluator.evaluate(TestData.player(70, Set.of()),
			TestData.held("Super attack(4)", 1), false);
		panel.update(rowsA, Collections.emptyMap(), true);
		assertEquals(1, panel.getRefreshCount());

		// Re-evaluate fresh BoostRow objects with identical values.
		List<BoostRow> rowsACopy = evaluator.evaluate(TestData.player(70, Set.of()),
			TestData.held("Super attack(4)", 1), false);
		assertEquals("Freshly evaluated identical rows must compare equal", rowsA, rowsACopy);

		panel.update(rowsACopy, new HashMap<>(), true);
		assertEquals("Equal rows and filters must skip refresh", 1, panel.getRefreshCount());

		// Changing one potion dose must trigger refresh.
		List<BoostRow> rowsB = evaluator.evaluate(TestData.player(70, Set.of()),
			TestData.held("Super attack(3)", 1), false);
		assertFalse(rowsA.equals(rowsB));
		panel.update(rowsB, Collections.emptyMap(), true);
		assertEquals("Changed rows must refresh", 2, panel.getRefreshCount());
	}

	@Test
	public void refreshReusesCardsCachesHtmlAndMeasuresFontsOnce()
	{
		AtomicBoolean showing = new AtomicBoolean(true);
		SkillBoostsPanel panel = newPanel(showing);

		List<BoostRow> rows4Doses = evaluator.evaluate(TestData.player(70, Set.of()),
			TestData.held("Super attack(4)", 1), false);
		panel.update(rows4Doses, Collections.emptyMap(), true);

		int cardsAfterFirst = panel.getCardCreateCount();
		int bodyUpdatesAfterFirst = panel.getBodyUpdateCount();
		int htmlBuildsAfterFirst = panel.getBodyBuildCount();
		int fontMeasuresAfterFirst = panel.getFontMeasureCount();

		assertEquals(rows4Doses.size(), cardsAfterFirst);
		assertEquals(rows4Doses.size(), bodyUpdatesAfterFirst);
		assertEquals(rows4Doses.size(), htmlBuildsAfterFirst);
		assertTrue("Font measuring should happen at most twice (bold + small)", fontMeasuresAfterFirst <= 2);
		assertEquals("Collapsed details must not build before expanded", 0, panel.getDetailsBuildCount());

		// Drink 1 dose: Super attack(4) -> Super attack(3). Only 1 BoostRow changed!
		List<BoostRow> rows3Doses = evaluator.evaluate(TestData.player(70, Set.of()),
			TestData.held("Super attack(3)", 1), false);
		panel.update(rows3Doses, Collections.emptyMap(), true);

		assertEquals("Card components must be reused, not recreated", cardsAfterFirst, panel.getCardCreateCount());
		assertEquals("Only the 1 changed card should update its body",
			bodyUpdatesAfterFirst + 1, panel.getBodyUpdateCount());
		assertEquals("Only 1 new body layout should be built",
			htmlBuildsAfterFirst + 1, panel.getBodyBuildCount());
		assertEquals("Font measuring must not repeat", fontMeasuresAfterFirst, panel.getFontMeasureCount());

		// Switch back to 4 doses -> cache hit, zero new body builds!
		panel.update(rows4Doses, Collections.emptyMap(), true);
		assertEquals(cardsAfterFirst, panel.getCardCreateCount());
		assertEquals("Cached row body must be reused without rebuilding",
			htmlBuildsAfterFirst + 1, panel.getBodyBuildCount());

		// Filter to Attack and back to All skills -> zero new cards created, zero body updates!
		int bodyUpdatesBeforeFilter = panel.getBodyUpdateCount();
		JComboBox<String> skillBox = panel.getSkillBoxForTest();
		skillBox.setSelectedItem("Attack");
		skillBox.setSelectedItem(SkillBoostsPanel.ALL_SKILLS);
		assertEquals("Filter changes must reuse existing card components",
			cardsAfterFirst, panel.getCardCreateCount());
		assertEquals("Filter changes must not re-parse unchanged card body HTML",
			bodyUpdatesBeforeFilter, panel.getBodyUpdateCount());
		assertEquals("Font measuring must remain once-only across filter changes",
			fontMeasuresAfterFirst, panel.getFontMeasureCount());

		// Paint the panel onto an offscreen image to verify WrappedLinesView paints cleanly.
		panel.setSize(SkillBoostsPanel.CONTENT_WIDTH, 600);
		panel.doLayout();
		java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(
			SkillBoostsPanel.CONTENT_WIDTH, 600, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = img.createGraphics();
		try
		{
			panel.paint(g);
		}
		finally
		{
			g.dispose();
		}

		// Selecting a +N filter expands matching cards lazily and caches their details.
		panel.getSkillBoxForTest().setSelectedItem("Crafting");
		panel.setMinBoostForTest("+3");
		int detailsAfterPlus3 = panel.getDetailsBuildCount();
		assertTrue("Expanding via +N filter must lazily build details for matching cards", detailsAfterPlus3 > 0);
		panel.setMinBoostForTest(SkillBoostsPanel.ANY_BOOST);
		panel.setMinBoostForTest("+3");
		assertEquals("Re-expanding cached cards must reuse cached details",
			detailsAfterPlus3, panel.getDetailsBuildCount());
	}

	@Test
	public void combatWorkloadStaysUnderLatencyAndAllocationBudgets()
	{
		FakeClientState state = new FakeClientState(85);
		state.boostedLevels.put(Skill.ATTACK, 103);
		ItemContainer inv = container(InventoryID.INV,
			new Item(ITEM_SUPER_ATTACK_4, 1), new Item(ITEM_COINS, 1000));
		ItemContainer worn = container(InventoryID.WORN, new Item(ITEM_RUNE_ARROW, 500));
		state.containers.put(InventoryID.INV, inv);
		state.containers.put(InventoryID.WORN, worn);

		AtomicBoolean showing = new AtomicBoolean(false);
		SkillBoostsPanel panel = newPanel(showing);
		SkillBoostsPlugin plugin = newPlugin(state, panel);

		// Login tick
		plugin.onGameTick(new GameTick());

		// 1,000 ticks = 10 minutes of continuous combat (600ms/tick) with hidden panel.
		long allocBefore = threadAllocatedBytes();
		long maxTickNs = 0;
		long loopStartNs = System.nanoTime();
		int boosted = 103;
		for (int tick = 1; tick <= 1000; tick++)
		{
			long t0 = System.nanoTime();
			plugin.onStatChanged(new StatChanged(Skill.ATTACK, 3300000 + tick * 48, 85, boosted));
			plugin.onStatChanged(new StatChanged(Skill.HITPOINTS, 3300000 + tick * 16, 85, 85));
			plugin.onStatChanged(new StatChanged(Skill.SLAYER, 3300000 + tick * 12, 85, 85));
			if (tick % 10 == 0)
			{
				ItemContainer lootInv = container(InventoryID.INV,
					new Item(ITEM_SUPER_ATTACK_4, 1), new Item(ITEM_COINS, 1000 + tick * 50));
				state.containers.put(InventoryID.INV, lootInv);
				plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, lootInv));

				ItemContainer fewerArrows = container(InventoryID.WORN,
					new Item(ITEM_RUNE_ARROW, Math.max(1, 500 - tick / 10)));
				state.containers.put(InventoryID.WORN, fewerArrows);
				plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.WORN, fewerArrows));
			}
			if (tick % 100 == 0)
			{
				boosted--;
				state.boostedLevels.put(Skill.ATTACK, boosted);
				plugin.onStatChanged(new StatChanged(Skill.ATTACK, 3300000 + tick * 48, 85, boosted));
			}
			plugin.onGameTick(new GameTick());
			long dt = System.nanoTime() - t0;
			if (dt > maxTickNs)
			{
				maxTickNs = dt;
			}
		}
		long loopTotalNs = System.nanoTime() - loopStartNs;
		long allocAfter = threadAllocatedBytes();
		long combatAllocBytes = (allocBefore >= 0 && allocAfter >= 0) ? (allocAfter - allocBefore) : 0;

		// Now open the panel once and measure single dose update while open.
		long openT0 = System.nanoTime();
		showing.set(true);
		panel.onActivate();
		long openNs = System.nanoTime() - openT0;

		ItemContainer drunkInv = container(InventoryID.INV,
			new Item(ITEM_SUPER_ATTACK_3, 1), new Item(ITEM_COINS, 50000));
		state.containers.put(InventoryID.INV, drunkInv);
		long updateT0 = System.nanoTime();
		plugin.onItemContainerChanged(new ItemContainerChanged(InventoryID.INV, drunkInv));
		plugin.onGameTick(new GameTick());
		long liveUpdateNs = System.nanoTime() - updateT0;

		double combatMB = combatAllocBytes / (1024.0 * 1024.0);
		double combatMBPerSecOfGameTime = combatMB / 600.0;
		System.out.printf(
			"PERF_SUMMARY ticks=1000 rebuilds=%d refreshes=%d totalMs=%.2f maxTickMs=%.2f openMs=%.2f liveUpdateMs=%.2f combatAllocMB=%.2f combatMBPerSec=%.4f%n",
			plugin.getRebuildCount(), panel.getRefreshCount(),
			loopTotalNs / 1e6, maxTickNs / 1e6, openNs / 1e6, liveUpdateNs / 1e6,
			combatMB, combatMBPerSecOfGameTime);

		// 1 login + 10 boost decays + 1 potion drink = 12 rebuilds total across 1,000 ticks.
		assertEquals(12, plugin.getRebuildCount());
		assertEquals(2, panel.getRefreshCount());
		assertTrue("Max single tick must be well under 100 ms, was " + (maxTickNs / 1e6) + " ms",
			maxTickNs < 100_000_000L);
		assertTrue("Cold panel open of all rows must stay under 100 ms, was " + (openNs / 1e6) + " ms",
			openNs < 100_000_000L);
		assertTrue("Live single-dose refresh must be well under 100 ms, was " + (liveUpdateNs / 1e6) + " ms",
			liveUpdateNs < 100_000_000L);
		assertTrue("10-minute combat allocation rate must be well under 5 MB/s, was " + combatMBPerSecOfGameTime + " MB/s",
			combatMBPerSecOfGameTime < 5.0);
	}

	private static long threadAllocatedBytes()
	{
		java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
		if (bean instanceof com.sun.management.ThreadMXBean)
		{
			com.sun.management.ThreadMXBean sun = (com.sun.management.ThreadMXBean) bean;
			if (sun.isThreadAllocatedMemorySupported())
			{
				return sun.getThreadAllocatedBytes(Thread.currentThread().getId());
			}
		}
		return -1;
	}
}
