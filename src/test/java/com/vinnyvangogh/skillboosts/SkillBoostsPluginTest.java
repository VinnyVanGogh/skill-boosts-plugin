package com.vinnyvangogh.skillboosts;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;
import com.vinnyvangogh.skillboosts.scenarios.EventKinds;
import com.vinnyvangogh.skillboosts.scenarios.ScenariosPlugin;

/**
 * Launches a developer-mode RuneLite client with this plugin side-loaded,
 * plus the "Scenarios (dev)" sidebar (realistic events, Paste JSON, saved
 * scenarios; see SCENARIOS.md). Run it with {@code ./gradlew run}.
 *
 * <p>This is a launcher, not a test. A clean JVM start proves the plugin
 * loads and nothing else. It lives in src/test, so none of it reaches the
 * Plugin Hub build.
 */
public class SkillBoostsPluginTest
{
	public static void main(String[] args) throws Exception
	{
		// "This plugin only" sends to this plugin on a private bus. A plugin with its own event kinds
		// passes them instead of EventKinds.core(): ScenariosPlugin.use(MyKinds.kinds(), ...).
		ScenariosPlugin.use(EventKinds.core(), SkillBoostsPlugin.class);
		ExternalPluginManager.loadBuiltin(SkillBoostsPlugin.class, ScenariosPlugin.class);
		RuneLite.main(args);
	}
}
