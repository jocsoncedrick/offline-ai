package com.offlineai.assistant

import com.offlineai.assistant.web.Sports
import com.offlineai.assistant.web.WebIntent
import com.offlineai.assistant.web.WebNeed
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportsTest {
  private val nba = Sports.LEAGUES.first { it.code == "nba" }
  private val nhl = Sports.LEAGUES.first { it.code == "nhl" }
  private val epl = Sports.LEAGUES.first { it.code == "eng.1" }

  private val nbaTeams =
    """{"sports":[{"leagues":[{"teams":[
      {"team":{"id":"13","slug":"los-angeles-lakers","abbreviation":"LAL","displayName":"Los Angeles Lakers",
        "shortDisplayName":"Lakers","name":"Lakers","nickname":"Los Angeles","location":"Los Angeles",
        "links":[{"rel":["clubhouse","desktop","team"],"href":"https://www.espn.com/nba/team/_/name/lal/los-angeles-lakers"},
                 {"rel":["schedule","desktop","team"],"href":"https://www.espn.com/nba/team/schedule/_/name/lal"}]}},
      {"team":{"id":"9","displayName":"Golden State Warriors","shortDisplayName":"Warriors","name":"Warriors",
        "location":"Golden State"}},
      {"team":{"id":"23","displayName":"Sacramento Kings","shortDisplayName":"Kings","name":"Kings",
        "location":"Sacramento"}}
    ]}]}]}"""

  private val nhlTeams =
    """{"sports":[{"leagues":[{"teams":[
      {"team":{"id":"8","displayName":"LA Kings","shortDisplayName":"Kings","name":"Kings","location":"LA"}}
    ]}]}]}"""

  private val eplTeams =
    """{"sports":[{"leagues":[{"teams":[
      {"team":{"id":"360","displayName":"Manchester United","shortDisplayName":"Man United","name":"Manchester United","location":"Manchester United"}},
      {"team":{"id":"382","displayName":"Manchester City","shortDisplayName":"Man City","name":"Manchester City","location":"Manchester City"}}
    ]}]}]}"""

  private fun all() =
    Sports.teams(nbaTeams, nba) + Sports.teams(nhlTeams, nhl) + Sports.teams(eplTeams, epl)

  @Test fun teamListsAreRead() {
    val teams = Sports.teams(nbaTeams, nba)
    assertEquals(listOf("13", "9", "23"), teams.map { it.id })
    assertEquals("https://www.espn.com/nba/team/schedule/_/name/lal", teams[0].pageUrl)
    assertTrue(teams[1].pageUrl.startsWith("https://www.espn.com/nba/team/"))
    assertTrue(Sports.teams("""{"sports":[]}""", nba).isEmpty())
  }

  @Test fun theTeamAQuestionNamesIsFound() {
    val found = Sports.findTeams("So can you check the internet for the next lakers schedule", all())
    assertEquals(listOf("Los Angeles Lakers"), found.map { it.displayName })
    assertEquals(
      listOf("Manchester City"),
      Sports.findTeams("When does Man City play next?", all()).map { it.displayName },
    )
    assertTrue(Sports.findTeams("Who won the election?", all()).isEmpty())
    // "United" alone is not enough to name a team.
    assertTrue(Sports.findTeams("united nations meeting schedule", all()).isEmpty())
  }

  @Test fun aNamedLeagueSettlesASharedName() {
    assertEquals(2, Sports.findTeams("kings game tonight", all()).size)
    assertEquals(
      listOf("Sacramento Kings"),
      Sports.findTeams("NBA kings game tonight", all()).map { it.displayName },
    )
  }

  @Test fun sportsQuestionsAreRecognised() {
    assertTrue(Sports.looksLikeSports("next lakers schedule"))
    assertTrue(Sports.looksLikeSports("Did Arsenal win yesterday?"))
    assertFalse(Sports.looksLikeSports("What is the capital of France?"))
  }

  @Test fun aScheduleListsNextGamesAndResults() {
    val schedule =
      """{"team":{"recordSummary":"15-10","standingSummary":"4th in Pacific Division"},
      "events":[
        {"id":"1","date":"2026-12-18T03:30Z","name":"Phoenix Suns at Los Angeles Lakers",
         "competitions":[{"competitors":[
           {"id":"13","homeAway":"home","winner":true,"team":{"id":"13","displayName":"Los Angeles Lakers"},"score":{"value":112.0,"displayValue":"112"}},
           {"id":"21","homeAway":"away","winner":false,"team":{"id":"21","displayName":"Phoenix Suns"},"score":{"value":108.0,"displayValue":"108"}}],
           "venue":{"fullName":"Crypto.com Arena"}}],
         "status":{"type":{"state":"post","completed":true,"description":"Final"}}},
        {"id":"2","date":"2026-12-22T03:30Z","name":"Golden State Warriors at Los Angeles Lakers",
         "competitions":[{"competitors":[
           {"id":"13","homeAway":"home","team":{"id":"13","displayName":"Los Angeles Lakers"}},
           {"id":"9","homeAway":"away","team":{"id":"9","displayName":"Golden State Warriors"}}],
           "venue":{"fullName":"Crypto.com Arena"}}],
         "status":{"type":{"state":"pre","completed":false,"description":"Scheduled"}}},
        {"id":"3","date":"2026-12-25T22:00Z","name":"Los Angeles Lakers at Dallas Mavericks",
         "competitions":[{"competitors":[
           {"id":"6","homeAway":"home","team":{"id":"6","displayName":"Dallas Mavericks"}},
           {"id":"13","homeAway":"away","team":{"id":"13","displayName":"Los Angeles Lakers"}}]}],
         "status":{"type":{"state":"pre","description":"Scheduled"}}}
      ]}"""
    val lakers = Sports.teams(nbaTeams, nba).first()
    val finding =
      Sports.schedule(
        lakers,
        listOf(schedule),
        ZoneId.of("Asia/Dubai"),
        Instant.parse("2026-12-20T17:00:00Z"),
        2000,
      )
    assertNotNull(finding)
    val text = finding!!.text
    assertEquals("Los Angeles Lakers schedule", finding.title)
    assertEquals("https://www.espn.com/nba/team/schedule/_/name/lal", finding.url)
    assertTrue(text, text.contains("Record: 15-10. 4th in Pacific Division."))
    assertTrue(text, text.contains("Asia/Dubai"))
    // 03:30 UTC is 7:30 AM in Dubai.
    assertTrue(
      text,
      text.contains("Tue 22 Dec 2026, 7:30 AM: Golden State Warriors at Los Angeles Lakers, Crypto.com Arena"),
    )
    assertTrue(text, text.contains("Sat 26 Dec 2026, 2:00 AM: Los Angeles Lakers at Dallas Mavericks"))
    assertTrue(text, text.indexOf("22 Dec") < text.indexOf("26 Dec"))
    assertTrue(
      text,
      text.contains("Fri 18 Dec 2026: Phoenix Suns 108, Los Angeles Lakers 112, Los Angeles Lakers won"),
    )
  }

  @Test fun soccerReadsFixturesAndResultsTogether() {
    val city = Sports.teams(eplTeams, epl).last()
    assertEquals(2, Sports.scheduleUrls(city).size)
    assertTrue(Sports.scheduleUrls(city)[0].endsWith("/soccer/eng.1/teams/382/schedule?fixture=true"))
    val fixtures =
      """{"events":[{"id":"7","date":"2026-12-26T15:00Z","competitions":[{"competitors":[
        {"id":"382","homeAway":"home","team":{"id":"382","displayName":"Manchester City"}},
        {"id":"360","homeAway":"away","team":{"id":"360","displayName":"Manchester United"}}]}],
        "status":{"type":{"state":"pre"}}}]}"""
    val results =
      """{"events":[{"id":"6","date":"2026-12-13T15:00Z","competitions":[{"competitors":[
        {"id":"382","homeAway":"home","winner":false,"team":{"id":"382","displayName":"Manchester City"},"score":"1"},
        {"id":"1","homeAway":"away","winner":false,"team":{"id":"1","displayName":"Arsenal"},"score":"1"}]}],
        "status":{"type":{"state":"post","description":"Full Time"}}}]}"""
    val text =
      Sports.schedule(city, listOf(fixtures, results), ZoneId.of("UTC"), Instant.parse("2026-12-20T00:00:00Z"), 2000)!!.text
    assertTrue(text, text.contains("Manchester United at Manchester City"))
    assertTrue(text, text.contains("Arsenal 1, Manchester City 1, a draw (Full Time)"))
  }

  @Test fun noGamesMeansNoFinding() {
    val lakers = Sports.teams(nbaTeams, nba).first()
    assertNull(Sports.schedule(lakers, listOf("""{"events":[]}"""), ZoneId.of("UTC"), Instant.EPOCH, 500))
  }

  @Test fun askingWhenATeamPlaysNextNeedsTheWeb() {
    assertEquals(WebNeed.GENERAL, WebIntent.classify("When do the Lakers play next?"))
    assertEquals(WebNeed.GENERAL, WebIntent.classify("lakers next game"))
    assertEquals(WebNeed.GENERAL, WebIntent.classify("What's the NBA schedule tonight?"))
  }
}
