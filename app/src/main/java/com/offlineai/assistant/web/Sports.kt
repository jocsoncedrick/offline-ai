package com.offlineai.assistant.web

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sports schedules and results from ESPN's public site data (the same data its web pages
 * read, with no account or key). Wikipedia has no fixture lists, so without this a question
 * like "when do the Lakers play next?" found only encyclopedia pages.
 */
object Sports {
  /** A league ESPN lists, with the words people use for it. */
  data class League(val sport: String, val code: String, val label: String, val words: Regex) {
    val path: String
      get() = "$sport/$code"

    val isSoccer: Boolean
      get() = sport == "soccer"
  }

  /** A team found in a league's team list. */
  data class Team(
    val id: String,
    val displayName: String,
    val names: List<String>,
    val league: League,
    val pageUrl: String,
  )

  val LEAGUES =
    listOf(
      League("basketball", "nba", "NBA", Regex("\\b(nba|basketball)\\b")),
      League("football", "nfl", "NFL", Regex("\\b(nfl|american football|super bowl)\\b")),
      League("baseball", "mlb", "MLB", Regex("\\b(mlb|baseball|world series)\\b")),
      League("hockey", "nhl", "NHL", Regex("\\b(nhl|hockey|stanley cup)\\b")),
      League("soccer", "eng.1", "Premier League", Regex("\\b(premier league|epl|english football)\\b")),
      League("soccer", "esp.1", "La Liga", Regex("\\b(la liga|laliga|spanish football)\\b")),
      League("soccer", "ita.1", "Serie A", Regex("\\b(serie a|italian football)\\b")),
      League("soccer", "ger.1", "Bundesliga", Regex("\\b(bundesliga|german football)\\b")),
      League("soccer", "fra.1", "Ligue 1", Regex("\\b(ligue 1|french football)\\b")),
      League("soccer", "ksa.1", "Saudi Pro League", Regex("\\b(saudi (pro )?league|roshn)\\b")),
      League("soccer", "usa.1", "MLS", Regex("\\b(mls|major league soccer)\\b")),
      League("basketball", "wnba", "WNBA", Regex("\\b(wnba)\\b")),
    )

  /** Words that show a question is about games: a schedule, a score, a result. */
  private val SPORTS_WORDS =
    Regex(
      "\\b(schedule|schedules|fixtures?|next (game|match|fixture)|games?|match|matches|scores?|" +
        "scored|played|play|plays|playing|vs|versus|standings|table|kick ?off|tip ?off|season|" +
        "record|won|win|wins|lose|lost|loses|beat|beaten|playoffs?|derby|league|cup|" +
        "nba|nfl|mlb|nhl|mls|wnba)\\b"
    )
  private val ARABIC_SPORTS = Regex("(مباراة|مباريات|المباراة|جدول|نتيجة|دوري|كأس)")

  /** Team names that are everyday words on their own, never enough to name a team. */
  private val TOO_COMMON =
    setOf(
      "united", "city", "real", "athletic", "sporting", "town", "rovers", "wanderers", "albion",
      "county", "fc", "sc", "cf", "club", "team", "the", "new", "los", "san", "st", "saint",
    )

  /** Whether a question looks like it is about games, so the sports data is worth reading. */
  fun looksLikeSports(text: String): Boolean {
    val t = text.lowercase()
    return SPORTS_WORDS.containsMatchIn(t) || ARABIC_SPORTS.containsMatchIn(t) ||
      LEAGUES.any { it.words.containsMatchIn(t) }
  }

  /** The leagues a question names ("nba", "premier league"), or none. */
  fun namedLeagues(text: String): List<League> {
    val t = text.lowercase()
    return LEAGUES.filter { it.words.containsMatchIn(t) }
  }

  /** The teams in one of ESPN's team lists. */
  fun teams(json: String, league: League): List<Team> {
    val leagues =
      JSONObject(json).optJSONArray("sports")?.optJSONObject(0)?.optJSONArray("leagues")
        ?: return emptyList()
    val entries = leagues.optJSONObject(0)?.optJSONArray("teams") ?: return emptyList()
    return objects(entries).mapNotNull { entry ->
      val t = entry.optJSONObject("team") ?: entry
      val id = t.optString("id")
      val display = t.optString("displayName")
      if (id.isEmpty() || display.isEmpty()) return@mapNotNull null
      val location = t.optString("location")
      val name = t.optString("name")
      val names =
        listOf(
            display,
            t.optString("shortDisplayName"),
            name,
            if (location.isNotEmpty() && name.isNotEmpty()) "$location $name" else "",
          )
          .map { normalize(it) }
          .filter { it.length >= 3 && it !in TOO_COMMON }
          .distinct()
      Team(id, display, names, league, pageUrl(t, league, id))
    }
  }

  /**
   * The teams a question names, best match first: "lakers" finds the Los Angeles Lakers.
   * A team named in full beats one that only shares a word ("kings" fits two teams).
   */
  fun findTeams(text: String, teams: List<Team>, max: Int = 2): List<Team> {
    val t = " " + normalize(text) + " "
    val preferred = namedLeagues(text).toSet()
    val scored =
      teams.mapNotNull { team ->
        val best = team.names.filter { t.contains(" $it ") }.maxOfOrNull { it.length } ?: return@mapNotNull null
        team to best
      }
    if (scored.isEmpty()) return emptyList()
    val inLeague = scored.filter { it.first.league in preferred }
    val pool = inLeague.ifEmpty { scored }
    return pool
      .sortedByDescending { it.second }
      .distinctBy { it.first.league.code + ":" + it.first.id }
      .take(max)
      .map { it.first }
  }

  /**
   * A team's next games and latest results, from one or more of ESPN's schedule answers
   * for it (soccer lists upcoming fixtures separately from results).
   */
  fun schedule(
    team: Team,
    answers: List<String>,
    zone: ZoneId,
    now: Instant,
    maxChars: Int,
  ): WebFinding? {
    val events = LinkedHashMap<String, JSONObject>()
    var summary: JSONObject? = null
    for (json in answers) {
      val o = runCatching { JSONObject(json) }.getOrNull() ?: continue
      if (summary == null) summary = o.optJSONObject("team")
      o.optJSONArray("events")?.let { array ->
        objects(array).forEach { e -> e.optString("id").takeIf { it.isNotEmpty() }?.let { events[it] = e } }
      }
    }
    if (events.isEmpty()) return null

    val games = events.values.mapNotNull { game(it, team, zone) }
    val live = games.filter { it.state == "in" }
    val upcoming =
      games
        .filter { it.state == "pre" && it.time.isAfter(now.minusSeconds(6 * 3600)) }
        .sortedBy { it.time }
        .take(MAX_UPCOMING)
    val recent = games.filter { it.state == "post" }.sortedByDescending { it.time }.take(MAX_RECENT)

    val text = buildString {
      append(team.displayName).append(" (").append(team.league.label).append("), from ESPN just now.")
      val record = summary?.optString("recordSummary").orEmpty()
      val standing = summary?.optString("standingSummary").orEmpty()
      if (record.isNotEmpty()) append(" Record: ").append(record).append('.')
      if (standing.isNotEmpty()) append(' ').append(standing).append('.')
      append(" Times are in the phone's time zone (").append(zone.id).append(").")
      if (live.isNotEmpty()) {
        append("\nPlaying now:")
        live.forEach { append("\n- ").append(it.line) }
      }
      append("\nNext games:")
      if (upcoming.isEmpty()) {
        append("\n- None listed yet (the season may be over, or the next games are not scheduled yet).")
      } else {
        upcoming.forEach { append("\n- ").append(it.line) }
      }
      if (recent.isNotEmpty()) {
        append("\nLatest results:")
        recent.forEach { append("\n- ").append(it.line) }
      }
    }
    return WebFinding("${team.displayName} schedule", team.pageUrl, WebParse.cut(text, maxChars))
  }

  /** The address of a team's list of games for its schedule, best guess for a team list. */
  fun scheduleUrls(team: Team): List<String> {
    val base = "https://site.api.espn.com/apis/site/v2/sports/${team.league.path}/teams/${team.id}/schedule"
    // Soccer lists results by default and upcoming fixtures only when asked.
    return if (team.league.isSoccer) listOf("$base?fixture=true", base) else listOf(base)
  }

  fun teamsUrl(league: League): String =
    "https://site.api.espn.com/apis/site/v2/sports/${league.path}/teams?limit=500"

  private class Game(val time: Instant, val state: String, val line: String)

  private fun game(e: JSONObject, team: Team, zone: ZoneId): Game? {
    val time = parseTime(e.optString("date")) ?: return null
    val competition = e.optJSONArray("competitions")?.optJSONObject(0)
    val status = e.optJSONObject("status") ?: competition?.optJSONObject("status")
    val type = status?.optJSONObject("type")
    val state = type?.optString("state").orEmpty().ifEmpty { "pre" }
    val competitors = competition?.optJSONArray("competitors")?.let { objects(it) }.orEmpty()
    val home = competitors.firstOrNull { it.optString("homeAway") == "home" }
    val away = competitors.firstOrNull { it.optString("homeAway") == "away" }
    val homeName = home?.let { teamName(it) }.orEmpty()
    val awayName = away?.let { teamName(it) }.orEmpty()
    val matchup =
      if (homeName.isNotEmpty() && awayName.isNotEmpty()) "$awayName at $homeName"
      else e.optString("name").ifEmpty { e.optString("shortName") }
    val venue = competition?.optJSONObject("venue")?.optString("fullName").orEmpty()
    val local = time.atZone(zone)
    val line =
      when (state) {
        "post" -> {
          val us = competitors.firstOrNull { isTeam(it, team) }
          val outcome =
            when {
              us == null || !us.has("winner") -> ""
              us.optBoolean("winner") -> ", ${team.displayName} won"
              competitors.none { it.optBoolean("winner") } -> ", a draw"
              else -> ", ${team.displayName} lost"
            }
          val scored =
            if (home != null && away != null && score(home).isNotEmpty() && score(away).isNotEmpty()) {
              "$awayName ${score(away)}, $homeName ${score(home)}"
            } else {
              matchup
            }
          val detail = type?.optString("description").orEmpty()
          val note = if (detail.isNotEmpty() && detail != "Final" && !detail.startsWith("Final")) " ($detail)" else ""
          "${local.format(DAY)}: $scored$outcome$note"
        }
        "in" -> {
          val detail = type?.optString("shortDetail").orEmpty()
          val now =
            if (home != null && away != null) "$awayName ${score(away)}, $homeName ${score(home)}" else matchup
          if (detail.isEmpty()) now else "$now ($detail)"
        }
        else -> {
          val detail = type?.optString("description").orEmpty()
          val odd = detail.isNotEmpty() && detail != "Scheduled"
          val at = if (venue.isNotEmpty()) ", $venue" else ""
          val note = if (odd) " ($detail)" else ""
          "${local.format(DAY_TIME)}: $matchup$at$note"
        }
      }
    return Game(time, state, line)
  }

  private fun teamName(competitor: JSONObject): String {
    val t = competitor.optJSONObject("team") ?: return ""
    return t.optString("displayName").ifEmpty { t.optString("shortDisplayName") }
  }

  private fun isTeam(competitor: JSONObject, team: Team): Boolean {
    val id = competitor.optString("id").ifEmpty { competitor.optJSONObject("team")?.optString("id").orEmpty() }
    return id == team.id || teamName(competitor) == team.displayName
  }

  /** A score is a plain value in some answers and an object with "displayValue" in others. */
  private fun score(competitor: JSONObject): String =
    when (val s = competitor.opt("score")) {
      is JSONObject -> s.optString("displayValue").ifEmpty { s.optString("value") }.removeSuffix(".0")
      is String -> s
      is Number -> s.toString().removeSuffix(".0")
      else -> ""
    }

  private fun parseTime(text: String): Instant? {
    if (text.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(text).toInstant() }.getOrNull()
      ?: runCatching { Instant.parse(text) }.getOrNull()
  }

  /** The team's schedule page on ESPN, for the source link under the answer. */
  private fun pageUrl(t: JSONObject, league: League, id: String): String {
    val links = t.optJSONArray("links")?.let { objects(it) }.orEmpty()
    fun rel(link: JSONObject) = link.optJSONArray("rel")?.let { r -> (0 until r.length()).map { r.optString(it) } }.orEmpty()
    val href =
      (links.firstOrNull { "schedule" in rel(it) } ?: links.firstOrNull { "clubhouse" in rel(it) })
        ?.optString("href")
        .orEmpty()
    if (href.startsWith("https://")) return href
    if (href.startsWith("http://")) return "https://" + href.removePrefix("http://")
    return "https://www.espn.com/${if (league.isSoccer) "soccer" else league.code}/team/_/id/$id"
  }

  /** Lower case letters and digits only, with single spaces, for comparing names. */
  fun normalize(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
      .replace(Regex("\\p{M}+"), "")
      .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
      .trim()

  private fun objects(array: JSONArray): List<JSONObject> =
    (0 until array.length()).mapNotNull { array.optJSONObject(it) }

  private val DAY = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH)
  private val DAY_TIME = DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a", Locale.ENGLISH)
  private const val MAX_UPCOMING = 5
  private const val MAX_RECENT = 3
}
