package com.vinnyvangogh.skillboosts;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import net.runelite.http.api.item.ItemPrice;

/**
 * Skill Boosts: every temporary skill boost, whether you have it, can get it
 * or can make it, and what it gets you.
 *
 * <p>State is rebuilt at most once per game tick, and only when something it
 * depends on changed. The panel and the PluginMessage replies read the latest
 * rows and compute nothing themselves. All boost data is a bundled file; the
 * plugin makes no network calls.
 */
@Slf4j
@PluginDescriptor(
	name = "Skill Boosts",
	// The Plugin Hub name. getPluginDirectory() (the Filepath API, required for
	// new Hub plugins) is .runelite/plugin-data/skill-boosts. Frozen like the
	// config group: changing it orphans every user's files.
	internalName = "skill-boosts",
	description = "Every temporary skill boost: what you have, can get or make, and what it gets you",
	tags = {"boosts", "skilling", "potions"}
)
public class SkillBoostsPlugin extends Plugin
{
	private static final String BANK_KEY = "bank";

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ItemManager itemManager;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private EventBus eventBus;

	@Inject
	private Gson gson;

	@Inject
	private SkillBoostsConfig config;

	private BoostData data;
	private BoostEvaluator evaluator;
	private Set<String> relevantNames = Collections.emptySet();
	private Set<String> questNames = Collections.emptySet();
	private SkillBoostsPanel panel;
	private NavigationButton navButton;

	/** Item name to quantity for the bank as last seen, filtered to names the data file cares about. */
	private Map<String, Integer> bank = Collections.emptyMap();
	private Map<String, Integer> inv = Collections.emptyMap();
	private Map<String, Integer> worn = Collections.emptyMap();
	private boolean bankLoaded;
	private boolean invLoaded;
	private boolean wornLoaded;
	private final EnumMap<Skill, Integer> lastRealLevels = new EnumMap<>(Skill.class);
	private final EnumMap<Skill, Integer> lastBoostedLevels = new EnumMap<>(Skill.class);
	/** Canonical item id to raw name when relevant to boost evaluation, or "" when irrelevant. */
	private final Map<Integer, String> relevantItemNameCache = new HashMap<>();
	private boolean dirty;
	private final Map<String, Integer> iconIds = new HashMap<>();
	private Map<String, Integer> iconSnapshot = Collections.emptyMap();
	private volatile List<BoostRow> rows = Collections.emptyList();
	private String lastAvailable = "";
	private IntFunction<String> itemNameResolver;
	private Consumer<Runnable> uiDispatcher = SwingUtilities::invokeLater;
	private int rebuildCount;

	@Provides
	SkillBoostsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SkillBoostsConfig.class);
	}

	@Override
	protected void startUp()
	{
		try
		{
			data = BoostDataLoader.load(gson);
		}
		catch (IOException e)
		{
			log.warn("Skill Boosts: could not read the bundled boost data", e);
			return;
		}
		evaluator = new BoostEvaluator(data);
		relevantNames = relevantNames(data);
		questNames = questNames(data);

		panel = new SkillBoostsPanel(itemManager, skillsWithBoosts(data));
		addNavButton();
		dirty = true;
	}

	private void addNavButton()
	{
		navButton = NavigationButton.builder()
			.tooltip("Skill Boosts")
			.icon(navIcon())
			.priority(config.sidebarPosition())
			.panel(panel)
			.build();
		clientToolbar.addNavigation(navButton);
	}

	@Override
	protected void shutDown()
	{
		if (navButton != null)
		{
			clientToolbar.removeNavigation(navButton);
		}
		navButton = null;
		panel = null;
		data = null;
		evaluator = null;
		bank = Collections.emptyMap();
		inv = Collections.emptyMap();
		worn = Collections.emptyMap();
		bankLoaded = false;
		invLoaded = false;
		wornLoaded = false;
		lastRealLevels.clear();
		lastBoostedLevels.clear();
		relevantItemNameCache.clear();
		dirty = false;
		rows = Collections.emptyList();
		lastAvailable = "";
		iconIds.clear();
		iconSnapshot = Collections.emptyMap();
	}

	/** Package-private wiring for headless unit tests without a Guice injector. */
	void initForTest(Client client, EventBus eventBus, Gson gson, SkillBoostsConfig config,
		BoostData data, SkillBoostsPanel panel, IntFunction<String> itemNameResolver,
		Consumer<Runnable> uiDispatcher)
	{
		this.client = client;
		this.eventBus = eventBus;
		this.gson = gson;
		this.config = config;
		this.data = data;
		this.evaluator = new BoostEvaluator(data);
		this.relevantNames = relevantNames(data);
		this.questNames = questNames(data);
		this.panel = panel;
		this.itemNameResolver = itemNameResolver;
		this.uiDispatcher = uiDispatcher;
		this.dirty = true;
	}

	int getRebuildCount()
	{
		return rebuildCount;
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (evaluator == null)
		{
			return;
		}
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			bankLoaded = false;
			invLoaded = false;
			wornLoaded = false;
			lastRealLevels.clear();
			lastBoostedLevels.clear();
			dirty = true;
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			bank = Collections.emptyMap();
			inv = Collections.emptyMap();
			worn = Collections.emptyMap();
			bankLoaded = false;
			invLoaded = false;
			wornLoaded = false;
			lastRealLevels.clear();
			lastBoostedLevels.clear();
			dirty = false;
			rows = Collections.emptyList();
			lastAvailable = "";
			uiDispatcher.accept(() ->
			{
				if (panel != null)
				{
					panel.update(Collections.emptyList(), Collections.emptyMap(), false);
				}
			});
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		bankLoaded = false;
		invLoaded = false;
		wornLoaded = false;
		lastRealLevels.clear();
		lastBoostedLevels.clear();
		dirty = true;
	}

	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (evaluator == null)
		{
			return;
		}
		int id = event.getContainerId();
		if (id == InventoryID.BANK)
		{
			Map<String, Integer> next = names(event.getItemContainer());
			boolean changed = !bankLoaded || !next.equals(bank);
			bank = next;
			bankLoaded = true;
			if (changed)
			{
				saveBank();
				dirty = true;
			}
		}
		else if (id == InventoryID.INV)
		{
			Map<String, Integer> next = names(event.getItemContainer());
			if (!invLoaded || !next.equals(inv))
			{
				inv = next;
				invLoaded = true;
				dirty = true;
			}
		}
		else if (id == InventoryID.WORN)
		{
			Map<String, Integer> next = names(event.getItemContainer());
			if (!wornLoaded || !next.equals(worn))
			{
				worn = next;
				wornLoaded = true;
				dirty = true;
			}
		}
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (evaluator == null)
		{
			return;
		}
		Skill skill = event.getSkill();
		if (skill == null || skill == Skill.OVERALL)
		{
			return;
		}
		int real = event.getLevel();
		int boosted = event.getBoostedLevel();
		Integer prevReal = lastRealLevels.get(skill);
		Integer prevBoosted = lastBoostedLevels.get(skill);
		if (prevReal == null || prevReal != real || prevBoosted == null || prevBoosted != boosted)
		{
			lastRealLevels.put(skill, real);
			lastBoostedLevels.put(skill, boosted);
			dirty = true;
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		if (SkillBoostsConfig.GROUP.equals(event.getGroup()) && "sidebarPosition".equals(event.getKey()))
		{
			// Priority is fixed once a button is built, so swap it for a new one.
			if (navButton != null && panel != null)
			{
				clientToolbar.removeNavigation(navButton);
				addNavButton();
			}
			return;
		}
		if (SkillBoostsConfig.GROUP.equals(event.getGroup()) && !BANK_KEY.equals(event.getKey()))
		{
			dirty = true;
		}
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		if (evaluator != null && dirty && client.getGameState() == GameState.LOGGED_IN)
		{
			rebuild();
		}
	}

	@Subscribe
	public void onPluginMessage(PluginMessage message)
	{
		if (data == null || !config.shareWithPlugins()
			|| !BoostMessages.NAMESPACE.equals(message.getNamespace())
			|| !BoostMessages.REQUEST.equals(message.getName())
			|| message.getData() == null)
		{
			return;
		}
		Map<String, Object> request = message.getData();
		String type = String.valueOf(request.get("type"));
		Map<String, Object> reply;
		switch (type)
		{
			case BoostMessages.BOOSTS:
				reply = BoostMessages.boosts(data);
				break;
			case BoostMessages.AVAILABLE:
				reply = BoostMessages.available(rows);
				break;
			case BoostMessages.BEST_FOR:
				if (!(request.get("level") instanceof Number))
				{
					return;
				}
				reply = BoostMessages.bestFor(rows, String.valueOf(request.get("skill")).toUpperCase(Locale.ROOT),
					((Number) request.get("level")).intValue());
				break;
			default:
				return;
		}
		if (request.containsKey("requestId"))
		{
			reply.put("requestId", request.get("requestId"));
		}
		eventBus.post(new PluginMessage(BoostMessages.NAMESPACE, type, reply));
	}

	/** Recomputes every row. Client thread, at most once per tick. */
	private void rebuild()
	{
		dirty = false;
		rebuildCount++;
		if (!bankLoaded)
		{
			loadBank();
		}
		Map<String, Integer> levels = new HashMap<>();
		for (Skill skill : Skill.values())
		{
			if (skill != Skill.OVERALL)
			{
				int real = client.getRealSkillLevel(skill);
				levels.put(skill.name(), real);
				lastRealLevels.put(skill, real);
				lastBoostedLevels.put(skill, client.getBoostedSkillLevel(skill));
			}
		}
		Set<String> finished = new HashSet<>();
		for (String name : questNames)
		{
			if (Quest.valueOf(name).getState(client) == QuestState.FINISHED)
			{
				finished.add(name);
			}
		}
		inv = names(client.getItemContainer(InventoryID.INV));
		invLoaded = true;
		worn = names(client.getItemContainer(InventoryID.WORN));
		wornLoaded = true;
		Holdings held = Holdings.of(List.of(bank, inv, worn));

		rows = evaluator.evaluate(new PlayerState(levels, finished), held, config.showMinigameBoosts());
		resolveIcons();

		List<BoostRow> snapshot = rows;
		Map<String, Integer> icons = iconSnapshot;
		uiDispatcher.accept(() ->
		{
			if (panel != null)
			{
				panel.update(snapshot, icons, true);
			}
		});
		broadcastAvailable(snapshot);
	}

	private void broadcastAvailable(List<BoostRow> snapshot)
	{
		if (!config.shareWithPlugins())
		{
			return;
		}
		Map<String, Object> payload = BoostMessages.available(snapshot);
		String signature = payload.toString();
		if (!signature.equals(lastAvailable))
		{
			lastAvailable = signature;
			eventBus.post(new PluginMessage(BoostMessages.NAMESPACE, BoostMessages.AVAILABLE, payload));
		}
	}

	/** One item-name search per boost, ever; -1 remembers "no icon found". */
	private void resolveIcons()
	{
		if (itemManager == null)
		{
			return;
		}
		boolean added = false;
		for (BoostData.Boost boost : data.boosts)
		{
			if (iconIds.containsKey(boost.id))
			{
				continue;
			}
			int found = -1;
			for (String name : boost.items)
			{
				String wanted = Names.normalize(name);
				for (ItemPrice price : itemManager.search(name))
				{
					if (Names.normalize(price.getName()).equals(wanted))
					{
						found = price.getId();
						break;
					}
				}
				if (found > 0)
				{
					break;
				}
			}
			iconIds.put(boost.id, found);
			added = true;
		}
		if (added)
		{
			iconSnapshot = Collections.unmodifiableMap(new HashMap<>(iconIds));
		}
	}

	/** Item name to quantity, keeping only names the data file mentions. Null container is empty. */
	private Map<String, Integer> names(ItemContainer container)
	{
		if (container == null)
		{
			return Collections.emptyMap();
		}
		Item[] items = container.getItems();
		if (items == null || items.length == 0)
		{
			return Collections.emptyMap();
		}
		Map<String, Integer> out = null;
		for (Item item : items)
		{
			if (item.getId() <= 0 || item.getQuantity() <= 0)
			{
				continue;
			}
			String name = relevantItemName(item.getId());
			if (!name.isEmpty())
			{
				if (out == null)
				{
					out = new HashMap<>();
				}
				out.merge(name, item.getQuantity(), Integer::sum);
			}
		}
		return out == null ? Collections.emptyMap() : out;
	}

	private String relevantItemName(int rawId)
	{
		int id = itemNameResolver != null ? rawId : (itemManager != null ? itemManager.canonicalize(rawId) : rawId);
		String cached = relevantItemNameCache.get(id);
		if (cached != null)
		{
			return cached;
		}
		String name;
		if (itemNameResolver != null)
		{
			name = itemNameResolver.apply(id);
		}
		else if (itemManager != null)
		{
			name = itemManager.getItemComposition(id).getName();
		}
		else
		{
			return "";
		}
		String stored = (name != null && relevantNames.contains(Names.normalize(name))) ? name : "";
		relevantItemNameCache.put(id, stored);
		return stored;
	}

	private void loadBank()
	{
		bankLoaded = true;
		if (configManager == null)
		{
			bank = Collections.emptyMap();
			return;
		}
		String json = configManager.getRSProfileConfiguration(SkillBoostsConfig.GROUP, BANK_KEY);
		if (json == null || json.isEmpty())
		{
			bank = Collections.emptyMap();
			return;
		}
		try
		{
			Map<String, Integer> loaded = gson.fromJson(json, new TypeToken<LinkedHashMap<String, Integer>>()
			{
			}.getType());
			bank = loaded == null ? Collections.emptyMap() : loaded;
		}
		catch (RuntimeException e)
		{
			log.debug("Skill Boosts: ignoring unreadable saved bank", e);
			bank = Collections.emptyMap();
		}
	}

	private void saveBank()
	{
		if (configManager != null)
		{
			configManager.setRSProfileConfiguration(SkillBoostsConfig.GROUP, BANK_KEY, gson.toJson(bank));
		}
	}

	/** Normalized names of every item the data file can match or use as an ingredient. */
	static Set<String> relevantNames(BoostData data)
	{
		Set<String> out = new HashSet<>();
		for (BoostData.Boost b : data.boosts)
		{
			for (String item : b.items)
			{
				out.add(Names.normalize(item));
			}
			if (b.recipe != null)
			{
				for (BoostData.Ingredient ing : b.recipe.ingredients)
				{
					out.add(Names.normalize(ing.item));
				}
			}
		}
		out.add(Names.normalize(RecipeResolver.VIAL));
		for (BoostData.Unfinished u : data.unfinished)
		{
			out.add(Names.normalize(u.name));
			out.add(Names.normalize(u.herb));
			out.add(Names.normalize(u.grimy));
		}
		return out;
	}

	static Set<String> questNames(BoostData data)
	{
		Set<String> out = new HashSet<>();
		for (BoostData.Boost b : data.boosts)
		{
			out.addAll(b.requires.quests);
		}
		return out;
	}

	/** Skills that have at least one boost, in the game's skill order. */
	static List<String> skillsWithBoosts(BoostData data)
	{
		Set<String> present = new HashSet<>();
		for (BoostData.Boost b : data.boosts)
		{
			for (BoostData.Effect e : b.boosts)
			{
				present.add(e.skill);
			}
		}
		List<String> out = new ArrayList<>();
		for (Skill skill : Skill.values())
		{
			if (present.contains(skill.name()))
			{
				out.add(skill.name());
			}
		}
		return out;
	}

	/** The sidebar icon: the bundled 48x48 icon.png scaled to 16x16. */
	static BufferedImage navIcon()
	{
		return ImageUtil.resizeImage(ImageUtil.loadImageResource(SkillBoostsPlugin.class, "icon.png"), 16, 16);
	}
}
