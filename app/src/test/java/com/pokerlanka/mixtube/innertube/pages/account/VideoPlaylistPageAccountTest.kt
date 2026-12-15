package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import com.pokerlanka.mixtube.innertube.pages.toVideoPlaylistPage
import kotlinx.serialization.json.Json
import org.junit.Test

class VideoPlaylistPageAccountTest {
    @Test
    fun `parses playlistVideoListRenderer items with setVideoIds, editability, and privacy`() {
        val payload =
            """
            {
              "header": {
                "playlistHeaderRenderer": {
                  "playlistId": "WL",
                  "title": { "simpleText": "Watch later" },
                  "privacy": "PRIVATE",
                  "isEditable": true,
                  "numVideosText": { "runs": [{ "text": "2" }, { "text": " videos" }] }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "itemSectionRenderer": {
                              "contents": [{
                                "playlistVideoListRenderer": {
                                  "isEditable": true,
                                  "contents": [
                                    {
                                      "playlistVideoRenderer": {
                                        "videoId": "vid1",
                                        "setVideoId": "set1",
                                        "isPlayable": true,
                                        "title": { "runs": [{ "text": "First Video" }] },
                                        "shortBylineText": {
                                          "runs": [{
                                            "text": "Creator One",
                                            "navigationEndpoint": {
                                              "browseEndpoint": {
                                                "browseId": "UCone",
                                                "canonicalBaseUrl": "/@creatorone"
                                              }
                                            }
                                          }]
                                        },
                                        "lengthSeconds": "185",
                                        "thumbnail": {
                                          "thumbnails": [{ "url": "//i.ytimg.com/vi/vid1/hqdefault.jpg", "width": 480, "height": 360 }]
                                        }
                                      }
                                    },
                                    {
                                      "playlistVideoRenderer": {
                                        "videoId": "deletedVid",
                                        "setVideoId": "setDeleted",
                                        "isPlayable": false,
                                        "title": { "runs": [{ "text": "[Deleted video]" }] }
                                      }
                                    },
                                    {
                                      "playlistVideoRenderer": {
                                        "videoId": "short2",
                                        "setVideoId": "set2",
                                        "title": { "runs": [{ "text": "Short Clip" }] },
                                        "lengthText": { "simpleText": "0:45" },
                                        "navigationEndpoint": {
                                          "reelWatchEndpoint": { "videoId": "short2" }
                                        }
                                      }
                                    },
                                    {
                                      "continuationItemRenderer": {
                                        "continuationEndpoint": {
                                          "continuationCommand": { "token": "WL_PAGE_2" }
                                        }
                                      }
                                    }
                                  ]
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent()

        val page = Json.parseToJsonElement(payload).toVideoPlaylistPage()

        assertThat(page.title).isEqualTo("Watch later")
        assertThat(page.isEditable).isTrue()
        assertThat(page.isPrivate).isTrue()
        assertThat(page.videoCount).isEqualTo(2)
        assertThat(page.continuation).isEqualTo("WL_PAGE_2")
        assertThat(page.videos.map { it.id }).containsExactly("vid1", "short2").inOrder()
        assertThat(page.videos[0].channelName).isEqualTo("Creator One")
        assertThat(page.videos[0].channelId).isEqualTo("UCone")
        assertThat(page.videos[0].channelHandle).isEqualTo("/@creatorone")
        assertThat(page.videos[0].duration).isEqualTo(185)
        assertThat(page.videos[0].thumbnailUrl).isEqualTo("https://i.ytimg.com/vi/vid1/hqdefault.jpg")
        assertThat(page.videos[1].isShort).isTrue()
        assertThat(page.videos[1].duration).isEqualTo(45)
        assertThat(page.setVideoIds).containsExactly("vid1", "set1", "short2", "set2")
    }

    @Test
    fun `extracts setVideoIds from lockupViewModel edit menus`() {
        val payload =
            """
            {
              "header": {
                "pageHeaderRenderer": {
                  "pageTitle": "Saved List",
                  "content": {
                    "pageHeaderViewModel": {
                      "metadata": {
                        "contentMetadataViewModel": {
                          "metadataRows": [{
                            "metadataParts": [{ "text": { "content": "Private" } }]
                          }]
                        }
                      }
                    }
                  }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "itemSectionRenderer": {
                              "contents": [{
                                "lockupViewModel": {
                                  "contentId": "abc123",
                                  "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                  "metadata": {
                                    "lockupMetadataViewModel": {
                                      "title": { "content": "Lockup Video" },
                                      "menuButton": {
                                        "buttonViewModel": {
                                          "onTap": {
                                            "innertubeCommand": {
                                              "showSheetCommand": {
                                                "panelLoadingStrategy": {
                                                  "inlineContent": {
                                                    "sheetViewModel": {
                                                      "content": {
                                                        "listViewModel": {
                                                          "listItems": [{
                                                            "listItemViewModel": {
                                                              "rendererContext": {
                                                                "commandContext": {
                                                                  "onTap": {
                                                                    "innertubeCommand": {
                                                                      "playlistEditEndpoint": {
                                                                        "actions": [{
                                                                          "action": "ACTION_REMOVE_VIDEO",
                                                                          "removedVideoId": "abc123",
                                                                          "setVideoId": "lockupSet1"
                                                                        }]
                                                                      }
                                                                    }
                                                                  }
                                                                }
                                                              }
                                                            }
                                                          }]
                                                        }
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        }
                                      }
                                    }
                                  }
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent()

        val page = Json.parseToJsonElement(payload).toVideoPlaylistPage()

        assertThat(page.isPrivate).isTrue()
        assertThat(page.videos.map { it.id }).containsExactly("abc123")
        assertThat(page.setVideoIds).containsExactly("abc123", "lockupSet1")
    }
}
