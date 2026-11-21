package com.vinnyvangogh.skillboosts;

import com.google.inject.Provides;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.events.GameTick;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;

/**
 * Skill Boosts.
 *
 * <p>The shape to keep: state is rebuilt once per game tick and published as
 * an immutable snapshot. Anything that renders reads the latest snapshot and
 * computes nothing itself, because rendering runs every frame and the game
 * state it describes only changes on a tick.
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
	@Inject
	private Client client;

	@Inject
	private SkillBoostsConfig config;

	@Provides
	SkillBoostsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SkillBoostsConfig.class);
	}

	@Override
	protected void startUp()
	{
		// Everything registered here must be unregistered in shutDown().
	}

	@Override
	protected void shutDown()
	{
		// Mirror of startUp(), in reverse. Never block here: no
		// awaitTermination, no joins, no sleeps.
	}

	@Subscribe
	public void onGameTick(GameTick tick)
	{
		// Rebuild the snapshot here. Cheap work only: this runs 100 times a
		// minute. Scanning the whole scene belongs in a spawn/despawn
		// listener that maintains its own collection, not here.
	}

}
