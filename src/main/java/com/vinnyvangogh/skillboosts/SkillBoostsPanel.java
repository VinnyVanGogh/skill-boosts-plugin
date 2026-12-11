package com.vinnyvangogh.skillboosts;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.AncestorEvent;
import javax.swing.event.AncestorListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.AsyncBufferedImage;

/**
 * The sidebar panel: filters on top, one card per (boost, skill) below.
 * Reads the latest evaluated rows and computes nothing about the game itself.
 * Every method runs on the Swing thread. All rendered text is plain ASCII.
 *
 * <p>Rebuilds are skipped while the panel is hidden (flushed once when shown)
 * and skipped when rows and filters have not changed. Row components, wrapped
 * lines, HTML tooltips and font metrics are cached and reused across refreshes.
 */
final class SkillBoostsPanel extends PluginPanel
{
	static final String ALL_SKILLS = "All skills";
	static final String ANY_BOOST = "Any boost";
	/** Text width inside a card; the sidebar is 225px wide with padding and an icon. */
	static final int TEXT_WIDTH = 120;
	/** Width of the sidebar content area: 225px minus the 10px padding either side. */
	static final int CONTENT_WIDTH = 205;

	private static final int MAX_ROW_CACHE = 512;
	private boolean syncingChoices;
	private List<String> lastSizeChoices;
	private String lastSizeSkill;
	private static final Pattern QUERY_BOOST = Pattern.compile("(?:^|\\s)\\+(\\d+)(?=\\s|$)");

	private final ItemManager itemManager;
	private final Font boldFont;
	private final Font smallFont;
	private final BooleanSupplier showingCheck;
	private final JComboBox<String> skillBox = new JComboBox<>();
	private final JComboBox<StatusFilter> statusBox = new JComboBox<>(StatusFilter.values());
	private final JComboBox<String> minBoostBox = new JComboBox<>(new String[] {ANY_BOOST});
	private final JTextField search = new JTextField();
	private final JPanel list = new JPanel();
	private final WrappedLinesView note;
	private final WrappedLinesView emptyLabel;

	private final Map<String, BoostCard> cardCache = new HashMap<>();
	private final Map<String, JLabel> headerCache = new HashMap<>();
	private final Map<String, List<StyledLine>> detailsLinesCache = new HashMap<>();
	private final Map<BoostRow, List<StyledLine>> bodyLinesCache = boundedCache();
	private final Map<BoostRow, String> tooltipCache = boundedCache();

	private FontMetrics boldMetrics;
	private FontMetrics smallMetrics;

	private List<BoostRow> rows = Collections.emptyList();
	private Map<String, Integer> icons = Collections.emptyMap();
	private boolean loggedIn;
	private boolean pendingRefresh;

	private boolean hasRendered;
	private List<BoostRow> lastRows = Collections.emptyList();
	private Map<String, Integer> lastIcons = Collections.emptyMap();
	private boolean lastLoggedIn;
	private String lastSkill;
	private StatusFilter lastStatus;
	private String lastQuery;
	private int lastEffectiveMin;
	private List<BoostRow> lastShown = Collections.emptyList();
	private boolean lastShowHeaders;
	private boolean lastExpandDetails;
	private String lastEmptyMsg;
	private String lastNoteText;
	private String lastEmptyLabelText;
	private List<String> lastLayoutKeys = Collections.emptyList();

	private int refreshCount;
	private int cardCreateCount;
	private int bodyUpdateCount;
	private int bodyBuildCount;
	private int detailsBuildCount;
	private int fontMeasureCount;

	SkillBoostsPanel(ItemManager itemManager, List<String> skills)
	{
		this(itemManager, skills, FontManager.getRunescapeBoldFont(), FontManager.getRunescapeSmallFont(), null);
	}

	SkillBoostsPanel(ItemManager itemManager, List<String> skills, Font boldFont, Font smallFont,
		BooleanSupplier showingCheck)
	{
		this.itemManager = itemManager;
		this.boldFont = boldFont;
		this.smallFont = smallFont;
		this.showingCheck = showingCheck;
		this.pendingRefresh = true;
		setLayout(new BorderLayout(0, 6));

		skillBox.addItem(ALL_SKILLS);
		for (String skill : skills)
		{
			skillBox.addItem(BoostEvaluator.title(skill));
		}
		skillBox.setToolTipText("Show one skill's boosts");
		statusBox.setToolTipText("Have: in bank, inventory or worn. Can make: you hold every ingredient and level. Can obtain: a shop, drop, spawn or random event gives it. Missing: neither held nor makeable.");
		minBoostBox.setEditable(true);
		minBoostBox.setToolTipText("Boost needed: +N shows boosts that give N or more at your current level (pick or type e.g. +3)");
		search.setToolTipText("Search boost, item, skill, or +N (e.g. +3)");

		JPanel filters = new JPanel(new GridLayout(0, 1, 0, 4));
		filters.add(search);
		filters.add(skillBox);
		filters.add(statusBox);
		filters.add(minBoostBox);

		note = new WrappedLinesView(smallFont, CONTENT_WIDTH);
		emptyLabel = new WrappedLinesView(smallFont, TEXT_WIDTH);
		emptyLabel.setAlignmentX(LEFT_ALIGNMENT);

		JPanel top = new JPanel(new BorderLayout(0, 4));
		top.add(filters, BorderLayout.NORTH);
		top.add(note, BorderLayout.SOUTH);

		list.setLayout(new BoxLayout(list, BoxLayout.Y_AXIS));
		add(top, BorderLayout.NORTH);
		add(list, BorderLayout.CENTER);

		skillBox.addActionListener(e -> requestRefresh());
		statusBox.addActionListener(e -> requestRefresh());
		minBoostBox.addActionListener(e -> requestRefresh());
		DocumentListener onEdit = new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				requestRefresh();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				requestRefresh();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				requestRefresh();
			}
		};
		search.getDocument().addDocumentListener(onEdit);
		if (minBoostBox.getEditor().getEditorComponent() instanceof JTextField)
		{
			((JTextField) minBoostBox.getEditor().getEditorComponent()).getDocument().addDocumentListener(onEdit);
		}

		addHierarchyListener(e ->
		{
			if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0)
			{
				flushPendingRefresh();
			}
		});
		addAncestorListener(new AncestorListener()
		{
			@Override
			public void ancestorAdded(AncestorEvent e)
			{
				flushPendingRefresh();
			}

			@Override
			public void ancestorRemoved(AncestorEvent e)
			{
			}

			@Override
			public void ancestorMoved(AncestorEvent e)
			{
			}
		});
		addComponentListener(new ComponentAdapter()
		{
			@Override
			public void componentShown(ComponentEvent e)
			{
				flushPendingRefresh();
			}
		});
	}

	@Override
	public void onActivate()
	{
		super.onActivate();
		flushPendingRefresh();
	}

	void update(List<BoostRow> rows, Map<String, Integer> icons, boolean loggedIn)
	{
		this.rows = rows;
		this.icons = icons;
		this.loggedIn = loggedIn;
		requestRefresh();
	}

	private boolean isPanelShowing()
	{
		return showingCheck != null ? showingCheck.getAsBoolean() : isShowing();
	}

	/**
	 * The "+N" choices for a skill: "Any boost" plus every distinct boost size some row of that skill really gives
	 * at the player's current level, smallest first. Pure, so it is tested without Swing.
	 */
	static List<String> sizeChoices(List<BoostRow> rows, String skillChoice)
	{
		java.util.TreeSet<Integer> sizes = new java.util.TreeSet<>();
		for (BoostRow r : rows)
		{
			if ((ALL_SKILLS.equals(skillChoice) || r.skill.equalsIgnoreCase(skillChoice)) && r.amount > 0)
			{
				sizes.add(r.amount);
			}
		}
		List<String> out = new ArrayList<>();
		out.add(ANY_BOOST);
		for (int size : sizes)
		{
			out.add("+" + size);
		}
		return out;
	}

	/** Rebuilds the size dropdown when the offered sizes change; a size the new skill lacks resets to Any boost. */
	private void syncSizeChoices(String skill)
	{
		List<String> choices = sizeChoices(rows, skill);
		if (choices.equals(lastSizeChoices))
		{
			return;
		}
		boolean skillChanged = !Objects.equals(skill, lastSizeSkill);
		Object current = minBoostBox.getEditor().getItem();
		String currentText = current == null ? "" : String.valueOf(current);
		int wanted = parseMinBoost(currentText);
		syncingChoices = true;
		try
		{
			minBoostBox.removeAllItems();
			for (String c : choices)
			{
				minBoostBox.addItem(c);
			}
			boolean offered = wanted == 0 || choices.contains("+" + wanted);
			minBoostBox.setSelectedItem(offered || !skillChanged ? (currentText.isEmpty() ? ANY_BOOST : currentText) : ANY_BOOST);
		}
		finally
		{
			syncingChoices = false;
		}
		lastSizeChoices = choices;
		lastSizeSkill = skill;
	}

	private void requestRefresh()
	{
		if (syncingChoices)
		{
			return;
		}
		pendingRefresh = true;
		if (isPanelShowing())
		{
			refresh();
		}
	}

	private void flushPendingRefresh()
	{
		if (pendingRefresh && isPanelShowing())
		{
			refresh();
		}
	}

	int getRefreshCount()
	{
		return refreshCount;
	}

	int getCardCreateCount()
	{
		return cardCreateCount;
	}

	int getBodyUpdateCount()
	{
		return bodyUpdateCount;
	}

	int getBodyBuildCount()
	{
		return bodyBuildCount;
	}

	int getDetailsBuildCount()
	{
		return detailsBuildCount;
	}

	int getFontMeasureCount()
	{
		return fontMeasureCount;
	}

	int getListComponentCount()
	{
		return list.getComponentCount();
	}

	List<BoostRow> getLastRenderedRows()
	{
		return lastRows;
	}

	JComboBox<String> getSkillBoxForTest()
	{
		return skillBox;
	}

	void setMinBoostForTest(String choice)
	{
		minBoostBox.setSelectedItem(choice);
	}

	/** Parses "+3" or "3" to 3; returns 0 for "Any boost", blank or non-numeric input. */
	static int parseMinBoost(String text)
	{
		if (text == null)
		{
			return 0;
		}
		String trimmed = text.trim();
		if (trimmed.isEmpty() || ANY_BOOST.equalsIgnoreCase(trimmed))
		{
			return 0;
		}
		if (trimmed.startsWith("+"))
		{
			trimmed = trimmed.substring(1).trim();
		}
		try
		{
			int value = Integer.parseInt(trimmed);
			return value > 0 ? value : 0;
		}
		catch (NumberFormatException e)
		{
			return 0;
		}
	}

	/** Extracts any standalone "+N" boost requirement from a search query, or 0 if none. */
	static int queryMinBoost(String query)
	{
		if (query == null)
		{
			return 0;
		}
		Matcher m = QUERY_BOOST.matcher(query);
		int best = 0;
		while (m.find())
		{
			try
			{
				int v = Integer.parseInt(m.group(1));
				if (v > best)
				{
					best = v;
				}
			}
			catch (NumberFormatException ignored)
			{
				// Ignore out-of-range integer literals.
			}
		}
		return best;
	}

	private static String stripQueryBoost(String query)
	{
		if (query == null)
		{
			return "";
		}
		return QUERY_BOOST.matcher(query).replaceAll(" ").trim();
	}

	/** Whether a row passes the panel's three filters. Pure, so it is tested without Swing. */
	static boolean matches(BoostRow row, String skillChoice, StatusFilter status, String query)
	{
		if (!ALL_SKILLS.equals(skillChoice) && !row.skill.equalsIgnoreCase(skillChoice))
		{
			return false;
		}
		if (!status.accepts(row))
		{
			return false;
		}
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty())
		{
			return true;
		}
		if (row.boost.name.toLowerCase(Locale.ROOT).contains(q) || row.skill.toLowerCase(Locale.ROOT).contains(q))
		{
			return true;
		}
		for (String item : row.boost.items)
		{
			if (item.toLowerCase(Locale.ROOT).contains(q))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Filters rows by skill, status, text query and minimum needed boost (+N).
	 * When a minimum boost is active, sorts smallest sufficient boost first.
	 */
	static List<BoostRow> filterAndSort(List<BoostRow> rows, String skillChoice, StatusFilter status,
		String query, int minBoost)
	{
		int effectiveMin = Math.max(Math.max(0, minBoost), queryMinBoost(query));
		String textQuery = effectiveMin > 0 ? stripQueryBoost(query) : query;
		List<BoostRow> shown = new ArrayList<>();
		for (BoostRow r : rows)
		{
			if (matches(r, skillChoice, status, textQuery) && (effectiveMin == 0 || r.amount >= effectiveMin))
			{
				shown.add(r);
			}
		}
		if (effectiveMin > 0)
		{
			shown.sort(Comparator.comparing((BoostRow r) -> r.skill)
				.thenComparingInt(r -> r.amount)
				.thenComparing(r -> r.random)
				.thenComparing(r -> r.status)
				.thenComparing(r -> r.boost.name));
		}
		return shown;
	}

	/** Plain ASCII line shown when no boost matches a +N needed-boost search. */
	static String emptyMessage(String skillChoice, int minBoost)
	{
		if (minBoost > 0)
		{
			if (skillChoice == null || ALL_SKILLS.equals(skillChoice))
			{
				return "No boost gives +" + minBoost + ".";
			}
			return "No boost gives +" + minBoost + " for " + skillChoice + ".";
		}
		return "No matching boosts.";
	}

	/** Plain ASCII boost line showing amount, skill and resulting level, with no Unicode arrow. */
	static String boostLine(BoostRow r)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(BoostMath.signed(r.amount))
			.append(' ')
			.append(BoostEvaluator.title(r.skill))
			.append(" (to ")
			.append(r.levelAfter);
		if (r.random)
		{
			sb.append(", random");
		}
		if (r.invisible)
		{
			sb.append(", invisible");
		}
		sb.append(')');
		return sb.toString();
	}

	/** The four required detail lines for a boost, or "unknown" when unverified. */
	static List<String> detailLines(BoostData.Boost boost)
	{
		if (boost.details == null || !boost.details.verified)
		{
			return Arrays.asList(
				"Make: unknown",
				"Requires: unknown",
				"Where: unknown",
				"How: unknown"
			);
		}
		return Arrays.asList(
			"Make: " + boost.details.make,
			"Requires: " + boost.details.requires,
			"Where: " + boost.details.where,
			"How: " + boost.details.how
		);
	}

	/** Plain ASCII HTML tooltip with boost summary and the four acquisition details. */
	static String cardTooltip(BoostRow r)
	{
		StringBuilder sb = new StringBuilder("<html>");
		sb.append(escape(r.boost.name)).append("<br>").append(escape(boostLine(r)));
		for (String detail : detailLines(r.boost))
		{
			sb.append("<br>").append(escape(detail));
		}
		sb.append("</html>");
		return sb.toString();
	}

	private int selectedMinBoost()
	{
		Object item = minBoostBox.isEditable()
			? minBoostBox.getEditor().getItem()
			: minBoostBox.getSelectedItem();
		return parseMinBoost(item == null ? "" : String.valueOf(item));
	}

	private void refresh()
	{
		pendingRefresh = false;
		String skill = (String) skillBox.getSelectedItem();
		syncSizeChoices(skill);
		StatusFilter status = (StatusFilter) statusBox.getSelectedItem();
		String query = search.getText();
		int effectiveMin = Math.max(selectedMinBoost(), queryMinBoost(query));

		if (hasRendered
			&& loggedIn == lastLoggedIn
			&& Objects.equals(skill, lastSkill)
			&& status == lastStatus
			&& Objects.equals(query, lastQuery)
			&& effectiveMin == lastEffectiveMin
			&& Objects.equals(icons, lastIcons)
			&& Objects.equals(rows, lastRows))
		{
			return;
		}

		List<BoostRow> shown = filterAndSort(rows, skill, status, query, effectiveMin);
		boolean showHeaders = ALL_SKILLS.equals(skill);
		boolean expandDetails = effectiveMin > 0;
		String emptyMsg = (shown.isEmpty() && effectiveMin > 0) ? emptyMessage(skill, effectiveMin) : null;

		if (hasRendered
			&& loggedIn == lastLoggedIn
			&& showHeaders == lastShowHeaders
			&& expandDetails == lastExpandDetails
			&& Objects.equals(emptyMsg, lastEmptyMsg)
			&& Objects.equals(icons, lastIcons)
			&& Objects.equals(shown, lastShown))
		{
			lastRows = rows;
			lastSkill = skill;
			lastStatus = status;
			lastQuery = query;
			lastEffectiveMin = effectiveMin;
			return;
		}

		refreshCount++;

		String noteText = loggedIn
			? shown.size() + " boosts. Bank is remembered from your last visit."
			: "Log in to see your levels and items.";
		if (!noteText.equals(lastNoteText))
		{
			lastNoteText = noteText;
			note.setLines(wrapLine(noteText, ColorScheme.LIGHT_GRAY_COLOR, CONTENT_WIDTH, smallMetrics()), smallMetrics());
		}

		List<String> layoutKeys = computeLayoutKeys(shown, showHeaders, emptyMsg);
		if (emptyMsg == null && layoutKeys.equals(lastLayoutKeys))
		{
			boolean anyChanged = false;
			for (BoostRow r : shown)
			{
				BoostCard card = cardCache.get(r.key());
				if (card != null && card.bind(r, icons.get(r.boost.id), expandDetails))
				{
					anyChanged = true;
				}
			}
			if (anyChanged)
			{
				list.revalidate();
				list.repaint();
			}
		}
		else
		{
			list.removeAll();
			if (emptyMsg != null)
			{
				if (!emptyMsg.equals(lastEmptyLabelText))
				{
					lastEmptyLabelText = emptyMsg;
					emptyLabel.setLines(
						wrapLine(emptyMsg, ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, smallMetrics()),
						smallMetrics());
				}
				list.add(emptyLabel);
			}
			else
			{
				String lastHeaderSkill = null;
				for (BoostRow r : shown)
				{
					if (showHeaders && !r.skill.equals(lastHeaderSkill))
					{
						list.add(headerFor(r.skill));
						lastHeaderSkill = r.skill;
					}
					BoostCard card = cardCache.computeIfAbsent(r.key(), k ->
					{
						cardCreateCount++;
						return new BoostCard(r);
					});
					card.bind(r, icons.get(r.boost.id), expandDetails);
					list.add(card);
				}
			}
			list.revalidate();
			list.repaint();
		}

		hasRendered = true;
		lastRows = rows;
		lastIcons = icons;
		lastLoggedIn = loggedIn;
		lastSkill = skill;
		lastStatus = status;
		lastQuery = query;
		lastEffectiveMin = effectiveMin;
		lastShown = shown;
		lastShowHeaders = showHeaders;
		lastExpandDetails = expandDetails;
		lastEmptyMsg = emptyMsg;
		lastLayoutKeys = layoutKeys;
	}

	private static List<String> computeLayoutKeys(List<BoostRow> shown, boolean showHeaders, String emptyMsg)
	{
		if (emptyMsg != null)
		{
			return Collections.singletonList("E");
		}
		List<String> keys = new ArrayList<>(shown.size() + (showHeaders ? 24 : 0));
		String lastHeaderSkill = null;
		for (BoostRow r : shown)
		{
			if (showHeaders && !r.skill.equals(lastHeaderSkill))
			{
				keys.add("H:" + r.skill);
				lastHeaderSkill = r.skill;
			}
			keys.add(r.key());
		}
		return keys;
	}

	private JLabel headerFor(String skill)
	{
		return headerCache.computeIfAbsent(skill, s ->
		{
			JLabel label = new JLabel(BoostEvaluator.title(s));
			label.setFont(boldFont);
			label.setForeground(ColorScheme.BRAND_ORANGE);
			label.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 0));
			label.setAlignmentX(LEFT_ALIGNMENT);
			return label;
		});
	}

	private FontMetrics boldMetrics()
	{
		if (boldMetrics == null)
		{
			boldMetrics = getFontMetrics(boldFont);
			fontMeasureCount++;
		}
		return boldMetrics;
	}

	private FontMetrics smallMetrics()
	{
		if (smallMetrics == null)
		{
			smallMetrics = getFontMetrics(smallFont);
			fontMeasureCount++;
		}
		return smallMetrics;
	}

	private List<StyledLine> bodyLinesFor(BoostRow r)
	{
		List<StyledLine> cached = bodyLinesCache.get(r);
		if (cached != null)
		{
			return cached;
		}
		bodyBuildCount++;
		FontMetrics fm = smallMetrics();
		List<StyledLine> out = new ArrayList<>(8);
		appendWrapped(out, statusText(r), statusColor(r.status), TEXT_WIDTH, fm);
		if (r.obtainable)
		{
			appendWrapped(out, obtainText(r.sources), ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, fm);
		}
		appendWrapped(out, boostLine(r), Color.WHITE, TEXT_WIDTH, fm);
		if (!r.drawbacks.isEmpty())
		{
			appendWrapped(out, "Costs " + String.join(", ", r.drawbacks), ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, fm);
		}
		for (String why : r.unmet)
		{
			appendWrapped(out, "Needs " + why, ColorScheme.PROGRESS_ERROR_COLOR, TEXT_WIDTH, fm);
		}
		for (String why : r.missingIngredients)
		{
			appendWrapped(out, "Missing " + why, ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, fm);
		}
		if (!r.unlocks.isEmpty())
		{
			appendWrapped(out, "Unlocks " + String.join("; ", r.unlocks), ColorScheme.BRAND_ORANGE, TEXT_WIDTH, fm);
		}
		if (r.boost.where != null)
		{
			appendWrapped(out, "Only in " + r.boost.where, ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, fm);
		}
		if (r.boost.note != null)
		{
			appendWrapped(out, r.boost.note, ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, fm);
		}
		bodyLinesCache.put(r, out);
		return out;
	}

	private String tooltipFor(BoostRow r)
	{
		return tooltipCache.computeIfAbsent(r, SkillBoostsPanel::cardTooltip);
	}

	private List<StyledLine> detailsLinesFor(BoostData.Boost boost)
	{
		List<StyledLine> cached = detailsLinesCache.get(boost.id);
		if (cached != null)
		{
			return cached;
		}
		detailsBuildCount++;
		FontMetrics fm = smallMetrics();
		List<StyledLine> out = new ArrayList<>(6);
		for (String detail : detailLines(boost))
		{
			appendWrapped(out, detail, ColorScheme.LIGHT_GRAY_COLOR, TEXT_WIDTH, fm);
		}
		detailsLinesCache.put(boost.id, out);
		return out;
	}

	private static List<StyledLine> wrapLine(String text, Color color, int maxWidth, FontMetrics fm)
	{
		List<StyledLine> out = new ArrayList<>(2);
		appendWrapped(out, text, color, maxWidth, fm);
		return out;
	}

	/** Word-wraps one plain ASCII line using a pre-measured FontMetrics; avoids Swing HTML parsing. */
	private static void appendWrapped(List<StyledLine> out, String text, Color color, int maxWidth, FontMetrics fm)
	{
		if (text == null || text.isEmpty())
		{
			return;
		}
		if (fm == null || fm.stringWidth(text) <= maxWidth)
		{
			out.add(new StyledLine(text, color));
			return;
		}
		int len = text.length();
		int start = 0;
		while (start < len)
		{
			while (start < len && text.charAt(start) == ' ')
			{
				start++;
			}
			if (start >= len)
			{
				break;
			}
			int lineEnd = start;
			int lastFitSpace = -1;
			int i = start;
			while (i < len)
			{
				int nextSpace = text.indexOf(' ', i);
				int wordEnd = nextSpace < 0 ? len : nextSpace;
				if (fm.stringWidth(text.substring(start, wordEnd)) <= maxWidth)
				{
					lineEnd = wordEnd;
					lastFitSpace = nextSpace;
					i = nextSpace < 0 ? len : nextSpace + 1;
				}
				else
				{
					if (lineEnd == start)
					{
						// Single word wider than maxWidth: emit it whole on its own line.
						lineEnd = wordEnd;
					}
					break;
				}
			}
			out.add(new StyledLine(text.substring(start, lineEnd), color));
			start = lastFitSpace >= 0 && lineEnd == lastFitSpace ? lastFitSpace + 1 : lineEnd;
		}
	}

	/** One already-wrapped display line and its color. Immutable. */
	private static final class StyledLine
	{
		final String text;
		final Color color;

		StyledLine(String text, Color color)
		{
			this.text = text;
			this.color = color;
		}
	}

	/** Lightweight non-HTML multi-line text component using pre-wrapped lines and once-measured FontMetrics. */
	private static final class WrappedLinesView extends JComponent
	{
		private final Font font;
		private final int wrapWidth;
		private List<StyledLine> lines = Collections.emptyList();
		private int lineHeight = 14;
		private int ascent = 11;
		private Dimension cachedPref = new Dimension(0, 0);

		WrappedLinesView(Font font, int wrapWidth)
		{
			this.font = font;
			this.wrapWidth = wrapWidth;
			setOpaque(false);
		}

		void setLines(List<StyledLine> lines, FontMetrics fm)
		{
			this.lines = lines;
			if (fm != null)
			{
				this.lineHeight = Math.max(1, fm.getHeight());
				this.ascent = fm.getAscent();
			}
			Insets in = getInsets();
			int h = lines.isEmpty() ? 0 : lines.size() * lineHeight;
			cachedPref = new Dimension(wrapWidth + in.left + in.right, h + in.top + in.bottom);
			revalidate();
			repaint();
		}

		@Override
		public Dimension getPreferredSize()
		{
			return cachedPref;
		}

		@Override
		public Dimension getMinimumSize()
		{
			return cachedPref;
		}

		@Override
		public Dimension getMaximumSize()
		{
			return cachedPref;
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			if (lines.isEmpty())
			{
				return;
			}
			Insets in = getInsets();
			g.setFont(font);
			int x = in.left;
			int y = in.top + ascent;
			for (int i = 0; i < lines.size(); i++)
			{
				StyledLine line = lines.get(i);
				g.setColor(line.color);
				g.drawString(line.text, x, y);
				y += lineHeight;
			}
		}
	}

	/** Reusable card for one (boost, skill) row, with lazy details and cached wrapped lines. */
	private final class BoostCard extends JPanel
	{
		private final BoostData.Boost boost;
		private final JPanel innerCard;
		private final JLabel icon;
		private final WrappedLinesView bodyView;
		private final JButton toggle;
		private final WrappedLinesView detailsView;

		private BoostRow lastRow;
		private int boundIconId = Integer.MIN_VALUE;
		private List<StyledLine> boundBodyLines;
		private String boundTooltip;
		private boolean detailsPopulated;
		private boolean hasBoundExpand;
		private boolean lastExpandMode;

		BoostCard(BoostRow initial)
		{
			super(new BorderLayout());
			this.boost = initial.boost;
			setOpaque(false);
			setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
			setAlignmentX(LEFT_ALIGNMENT);

			innerCard = new JPanel(new BorderLayout(6, 0));
			innerCard.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			innerCard.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

			icon = new JLabel();
			icon.setPreferredSize(new Dimension(36, 32));
			icon.setVerticalAlignment(JLabel.TOP);
			innerCard.add(icon, BorderLayout.WEST);

			JPanel text = new JPanel();
			text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
			text.setOpaque(false);

			WrappedLinesView titleView = new WrappedLinesView(boldFont, TEXT_WIDTH);
			titleView.setAlignmentX(LEFT_ALIGNMENT);
			titleView.setLines(wrapLine(initial.boost.name, Color.WHITE, TEXT_WIDTH, boldMetrics()), boldMetrics());
			text.add(titleView);

			bodyView = new WrappedLinesView(smallFont, TEXT_WIDTH);
			bodyView.setAlignmentX(LEFT_ALIGNMENT);
			text.add(bodyView);

			detailsView = new WrappedLinesView(smallFont, TEXT_WIDTH);
			detailsView.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
			detailsView.setAlignmentX(LEFT_ALIGNMENT);
			detailsView.setVisible(false);

			toggle = new JButton("[+] Details");
			toggle.setFont(smallFont);
			toggle.setForeground(ColorScheme.BRAND_ORANGE);
			toggle.setBorder(BorderFactory.createEmptyBorder(2, 0, 0, 0));
			toggle.setContentAreaFilled(false);
			toggle.setFocusPainted(false);
			toggle.setAlignmentX(LEFT_ALIGNMENT);
			toggle.addActionListener(e ->
			{
				setDetailsExpanded(!detailsView.isVisible());
				list.revalidate();
				list.repaint();
			});
			text.add(toggle);
			text.add(detailsView);

			innerCard.add(text, BorderLayout.CENTER);
			add(innerCard, BorderLayout.CENTER);
		}

		boolean bind(BoostRow r, Integer iconId, boolean expandDetails)
		{
			boolean changed = false;

			int nextIconId = iconId == null ? -1 : iconId;
			if (nextIconId != boundIconId)
			{
				boundIconId = nextIconId;
				if (nextIconId > 0 && itemManager != null)
				{
					AsyncBufferedImage image = itemManager.getImage(nextIconId);
					if (image != null)
					{
						image.addTo(icon);
					}
				}
				else
				{
					icon.setIcon(null);
				}
				changed = true;
			}

			if (lastRow == null || !lastRow.equals(r))
			{
				lastRow = r;
				List<StyledLine> nextBody = bodyLinesFor(r);
				if (nextBody != boundBodyLines)
				{
					boundBodyLines = nextBody;
					bodyView.setLines(nextBody, smallMetrics());
					bodyUpdateCount++;
					changed = true;
				}
				String nextTooltip = tooltipFor(r);
				if (!nextTooltip.equals(boundTooltip))
				{
					boundTooltip = nextTooltip;
					innerCard.setToolTipText(nextTooltip);
				}
			}

			if (!hasBoundExpand || expandDetails != lastExpandMode)
			{
				hasBoundExpand = true;
				lastExpandMode = expandDetails;
				if (setDetailsExpanded(expandDetails))
				{
					changed = true;
				}
			}
			return changed;
		}

		private boolean setDetailsExpanded(boolean expanded)
		{
			boolean wasVisible = detailsView.isVisible();
			if (expanded && !detailsPopulated)
			{
				detailsView.setLines(detailsLinesFor(boost), smallMetrics());
				detailsPopulated = true;
			}
			if (wasVisible != expanded)
			{
				detailsView.setVisible(expanded);
				toggle.setText(expanded ? "[-] Details" : "[+] Details");
				return true;
			}
			return false;
		}
	}

	/** "Can obtain: shop Blue Moon Inn; drop Hill Giant", at most three sources. */
	static String obtainText(List<BoostData.Obtain> sources)
	{
		List<String> parts = new ArrayList<>();
		for (BoostData.Obtain o : sources)
		{
			if (parts.size() == 3)
			{
				break;
			}
			parts.add(o.type.replace('_', ' ') + " " + o.where);
		}
		return "Can obtain: " + String.join("; ", parts);
	}

	static String statusText(BoostRow r)
	{
		switch (r.status)
		{
			case HAVE:
				return "Have: " + r.held + (r.boost.kind.equals("potion") || r.boost.kind.equals("brew") ? " doses" : "");
			case CAN_MAKE:
				return "Can make: up to " + r.makeable;
			case LOCKED:
				return "Locked";
			default:
				return "Can get";
		}
	}

	private static Color statusColor(Status status)
	{
		switch (status)
		{
			case HAVE:
				return ColorScheme.PROGRESS_COMPLETE_COLOR;
			case CAN_MAKE:
				return ColorScheme.PROGRESS_INPROGRESS_COLOR;
			case LOCKED:
				return ColorScheme.PROGRESS_ERROR_COLOR;
			default:
				return ColorScheme.LIGHT_GRAY_COLOR;
		}
	}

	private static <K, V> Map<K, V> boundedCache()
	{
		return new LinkedHashMap<K, V>(256, 0.75f, true)
		{
			@Override
			protected boolean removeEldestEntry(Map.Entry<K, V> eldest)
			{
				return size() > MAX_ROW_CACHE;
			}
		};
	}

	/** HTML that wraps at a fixed pixel width instead of running past the panel edge. */
	static String wrapped(String text, int width)
	{
		return "<html><div style='width:" + width + "px'>" + escape(text) + "</div></html>";
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
