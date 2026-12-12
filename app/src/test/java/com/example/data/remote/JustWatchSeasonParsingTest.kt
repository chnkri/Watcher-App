package com.example.data.remote

import com.example.data.model.SeriesSeasonReport
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class JustWatchSeasonParsingTest {

    private val client = JustWatchClient()

    @Test
    fun parseShowSeasons_readsTotalEpisodeCountFromSeasonAndComputesSummaries() {
        val response = JSONObject(
            """
            {
              "data": {
                "node": {
                  "seasons": [
                    {
                      "id": "tss2",
                      "totalEpisodeCount": 8,
                      "content": {
                        "seasonNumber": 2,
                        "title": "Season 2",
                        "originalReleaseYear": 2019
                      },
                      "offers": [
                        {
                          "monetizationType": "FLATRATE",
                          "presentationType": "HD",
                          "standardWebURL": "https://www.netflix.com/title/80100172",
                          "package": {
                            "clearName": "Netflix",
                            "shortName": "nfx",
                            "icon": "/icon/207360008/{profile}"
                          }
                        }
                      ]
                    },
                    {
                      "id": "tss1",
                      "totalEpisodeCount": 10,
                      "content": {
                        "seasonNumber": 1,
                        "title": "Season 1",
                        "originalReleaseYear": 2017
                      },
                      "offers": [
                        {
                          "monetizationType": "FLATRATE",
                          "presentationType": "4K",
                          "standardWebURL": "https://www.netflix.com/title/80100172",
                          "package": {
                            "clearName": "Netflix",
                            "shortName": "nfx",
                            "icon": "/icon/207360008/{profile}"
                          }
                        }
                      ]
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val seasons = client.parseShowSeasons(
            response = response,
            fallbackPath = "/us/tv-show/dark",
            countryCode = "US"
        )

        assertNotNull(seasons)
        assertEquals(2, seasons!!.size)
        // Sorted ascending by seasonNumber
        assertEquals(1, seasons[0].seasonNumber)
        assertEquals(10, seasons[0].episodeCount)
        assertEquals(2, seasons[1].seasonNumber)
        assertEquals(8, seasons[1].episodeCount)

        val report = SeriesSeasonReport(
            titleId = "ts22026",
            countryCode = "US",
            seasons = seasons
        )
        assertEquals(18, report.totalEpisodes)
        assertEquals("S1: 10 eps • S2: 8 eps", report.compactEpisodeBreakdown())
        assertEquals(1, report.providerSummaries.size)
        assertEquals("Netflix", report.providerSummaries.first().providerName)
        assertEquals(18, report.providerSummaries.first().episodeCount)
        assertEquals("S1–S2", report.providerSummaries.first().formattedRange)
    }

    @Test
    fun parseShowSeasons_handlesMinimalTierWithoutEpisodeCount() {
        val response = JSONObject(
            """
            {
              "data": {
                "node": {
                  "seasons": [
                    {
                      "id": "tss1",
                      "content": {
                        "seasonNumber": 1,
                        "originalReleaseYear": 2022
                      },
                      "offers": [
                        {
                          "monetizationType": "FLATRATE",
                          "presentationType": "HD",
                          "standardWebURL": "https://www.primevideo.com/detail/xyz",
                          "package": {
                            "clearName": "Amazon Prime Video",
                            "shortName": "amp"
                          }
                        }
                      ]
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val seasons = client.parseShowSeasons(
            response = response,
            fallbackPath = null,
            countryCode = "IN"
        )

        assertNotNull(seasons)
        assertEquals(1, seasons!!.size)
        assertNull(seasons[0].episodeCount)
        assertEquals("Prime Video", seasons[0].offers.first().providerName)
    }

    @Test
    fun parseShowSeasons_returnsNullOnGraphQlValidationError() {
        val errorResponse = JSONObject(
            """
            {
              "errors": [
                {
                  "message": "Cannot query field \"episodeCount\" on type \"SeasonContent\"."
                }
              ]
            }
            """.trimIndent()
        )

        val seasons = client.parseShowSeasons(
            response = errorResponse,
            fallbackPath = null,
            countryCode = "US"
        )
        assertNull(seasons)
    }

    @Test
    fun parseShowSeasons_returnsEmptyListWhenShowHasNoSeasons() {
        val emptyResponse = JSONObject(
            """
            {
              "data": {
                "node": {
                  "seasons": []
                }
              }
            }
            """.trimIndent()
        )

        val seasons = client.parseShowSeasons(
            response = emptyResponse,
            fallbackPath = null,
            countryCode = "US"
        )
        assertNotNull(seasons)
        assertTrue(seasons!!.isEmpty())
    }
}
