package com.zionhuang.innertube.pages

import com.zionhuang.innertube.models.ArtistItem
import com.zionhuang.innertube.models.SongItem
import com.zionhuang.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_PODCAST_EPISODE
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebYouTubeParserTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parseDurationSeconds handles Indonesian dot notation, colons, and rejects LIVE`() {
        assertEquals(3468, WebYouTubeParser.parseDurationSeconds("57.48"))
        assertEquals(3750, WebYouTubeParser.parseDurationSeconds("1.02.30"))
        assertEquals(205, WebYouTubeParser.parseDurationSeconds("3:25"))
        assertEquals(3661, WebYouTubeParser.parseDurationSeconds("1:01:01"))
        assertNull(WebYouTubeParser.parseDurationSeconds("LIVE"))
        assertNull(WebYouTubeParser.parseDurationSeconds("SHORTS"))
        assertNull(WebYouTubeParser.parseDurationSeconds(""))
    }

    @Test
    fun `parseSearchResponse preserves clean channelId and rejects live items`() {
        val raw = """
        {
          "contents": {
            "twoColumnSearchResultsRenderer": {
              "primaryContents": {
                "sectionListRenderer": {
                  "contents": [
                    {
                      "itemSectionRenderer": {
                        "contents": [
                          {
                            "channelRenderer": {
                              "channelId": "UC5Mfi8GuGay-MIAX_VMIX6A",
                              "title": { "simpleText": "Lentera Malam" },
                              "thumbnail": { "thumbnails": [{ "url": "//yt3.googleusercontent.com/avatar=s176" }] }
                            }
                          },
                          {
                            "videoRenderer": {
                              "videoId": "-v03W3uFNPY",
                              "title": { "runs": [{ "text": "ASTAGHFIRULLAH !!! HOROR" }] },
                              "ownerText": {
                                "runs": [{
                                  "text": "Lentera Malam",
                                  "navigationEndpoint": { "browseEndpoint": { "browseId": "UC5Mfi8GuGay-MIAX_VMIX6A" } }
                                }]
                              },
                              "lengthText": { "simpleText": "57.48" },
                              "thumbnail": { "thumbnails": [{ "url": "https://i.ytimg.com/vi/-v03W3uFNPY/hq720.jpg" }] }
                            }
                          },
                          {
                            "videoRenderer": {
                              "videoId": "live1234567",
                              "title": { "runs": [{ "text": "Live Radio 24/7" }] },
                              "badges": [{ "metadataBadgeRenderer": { "label": "LIVE" } }]
                            }
                          }
                        ]
                      }
                    },
                    {
                      "continuationItemRenderer": {
                        "continuationEndpoint": {
                          "continuationCommand": { "token": "SEARCH_CONT_1" }
                        }
                      }
                    }
                  ]
                }
              }
            }
          }
        }
        """.trimIndent()

        val result = WebYouTubeParser.parseSearchResponse(json.parseToJsonElement(raw).jsonObject, asPodcast = true)
        assertEquals(2, result.items.size)
        val ch = result.items[0] as ArtistItem
        assertEquals("UC5Mfi8GuGay-MIAX_VMIX6A", ch.id)
        assertEquals("Lentera Malam", ch.title)
        assertEquals("https://yt3.googleusercontent.com/avatar=s176", ch.thumbnail)

        val ep = result.items[1] as SongItem
        assertEquals("-v03W3uFNPY", ep.id)
        assertEquals("Lentera Malam", ep.artists.first().name)
        assertEquals("UC5Mfi8GuGay-MIAX_VMIX6A", ep.artists.first().id)
        assertEquals(3468, ep.duration)
        assertEquals(MUSIC_VIDEO_TYPE_PODCAST_EPISODE, ep.musicVideoType)
        assertEquals("WEB:SEARCH_CONT_1", result.continuation)
    }

    @Test
    fun `parseChannelPage keeps real channel name instead of view counts and extracts continuation`() {
        val raw = """
        {
          "header": {
            "pageHeaderRenderer": {
              "pageTitle": "Lentera Malam",
              "content": {
                "pageHeaderViewModel": {
                  "title": { "dynamicTextViewModel": { "text": { "content": "Lentera Malam" } } },
                  "image": {
                    "decoratedAvatarViewModel": {
                      "avatar": {
                        "avatarViewModel": {
                          "image": { "sources": [{ "url": "https://yt3.googleusercontent.com/ch.jpg" }] }
                        }
                      }
                    }
                  },
                  "metadata": {
                    "contentMetadataViewModel": {
                      "metadataRows": [
                        { "metadataParts": [{ "text": { "content": "3,29 jt subscriber" } }] }
                      ]
                    }
                  }
                }
              }
            }
          },
          "contents": {
            "twoColumnBrowseResultsRenderer": {
              "tabs": [
                {
                  "tabRenderer": {
                    "title": "Video",
                    "selected": true,
                    "endpoint": { "browseEndpoint": { "params": "EgZ2aWRlb3PyBgQKAjoA" } },
                    "content": {
                      "richGridRenderer": {
                        "contents": [
                          {
                            "richItemRenderer": {
                              "content": {
                                "lockupViewModel": {
                                  "contentId": "-v03W3uFNPY",
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "contentImage": {
                                    "thumbnailViewModel": {
                                      "image": { "sources": [{ "url": "https://i.ytimg.com/vi/-v03W3uFNPY/hq720.jpg" }] },
                                      "overlays": [{
                                        "thumbnailBottomOverlayViewModel": {
                                          "badges": [{ "thumbnailBadgeViewModel": { "text": "57.48" } }]
                                        }
                                      }]
                                    }
                                  },
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "EPISODE BARU" },
                                      "metadata": {
                                        "contentMetadataViewModel": {
                                          "metadataRows": [
                                            { "metadataParts": [{ "text": { "content": "63 rb x ditonton" } }, { "text": { "content": "3 jam yang lalu" } }] }
                                          ]
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            }
                          },
                          {
                            "continuationItemRenderer": {
                              "continuationEndpoint": {
                                "continuationCommand": { "token": "CH_PAGE_2" }
                              }
                            }
                          }
                        ]
                      }
                    }
                  }
                }
              ]
            }
          }
        }
        """.trimIndent()

        val channel = WebYouTubeParser.parseChannelPage("UC5Mfi8GuGay-MIAX_VMIX6A", json.parseToJsonElement(raw).jsonObject)
        assertEquals("Lentera Malam", channel.title)
        assertEquals("3,29 jt subscriber", channel.subscriberCount)
        assertEquals(1, channel.tabs.size)
        val tab = channel.tabs.first()
        assertEquals("WEB:CH_PAGE_2", tab.continuation)
        assertEquals(1, tab.items.size)
        val item = tab.items.first() as SongItem
        assertEquals("Lentera Malam", item.artists.first().name)
        assertEquals("UC5Mfi8GuGay-MIAX_VMIX6A", item.artists.first().id)
        assertEquals(3468, item.duration)
    }

    @Test
    fun `parseWatchNextRelated extracts channelId from avatar command`() {
        val raw = """
        {
          "contents": {
            "twoColumnWatchNextResults": {
              "secondaryResults": {
                "secondaryResults": {
                  "results": [
                    {
                      "lockupViewModel": {
                        "contentId": "dEboBksplJI",
                        "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                        "contentImage": {
                          "thumbnailViewModel": {
                            "image": { "sources": [{ "url": "https://i.ytimg.com/vi/dEboBksplJI/hq720.jpg" }] },
                            "overlays": [{
                              "thumbnailBottomOverlayViewModel": {
                                "badges": [{ "thumbnailBadgeViewModel": { "text": "42:10" } }]
                              }
                            }]
                          }
                        },
                        "metadata": {
                          "lockupMetadataViewModel": {
                            "title": { "content": "GUNUNG SALAK" },
                            "image": {
                              "decoratedAvatarViewModel": {
                                "rendererContext": {
                                  "commandContext": {
                                    "onTap": {
                                      "innertubeCommand": {
                                        "browseEndpoint": { "browseId": "UCs6CbTU7AcWq1wA0sh4FdSg" }
                                      }
                                    }
                                  }
                                }
                              }
                            },
                            "metadata": {
                              "contentMetadataViewModel": {
                                "metadataRows": [
                                  { "metadataParts": [{ "text": { "content": "BESOK PAGI" } }] },
                                  { "metadataParts": [{ "text": { "content": "19 rb x ditonton" } }] }
                                ]
                              }
                            }
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
          }
        }
        """.trimIndent()

        val next = WebYouTubeParser.parseWatchNextRelated(json.parseToJsonElement(raw).jsonObject)
        assertNotNull(next)
        assertEquals(1, next!!.items.size)
        val first = next.items.first()
        assertEquals("BESOK PAGI", first.artists.first().name)
        assertEquals("UCs6CbTU7AcWq1wA0sh4FdSg", first.artists.first().id)
        assertTrue(first.duration == 2530)
    }
}
