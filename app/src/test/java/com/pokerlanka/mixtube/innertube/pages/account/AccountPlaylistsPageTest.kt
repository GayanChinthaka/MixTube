package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class AccountPlaylistsPageTest {
    @Test
    fun `extracts owned and saved playlists while skipping system playlists`() {
        val payload =
            """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "itemSectionRenderer": {
                              "contents": [{
                                "richGridRenderer": {
                                  "contents": [
                                    {
                                      "richItemRenderer": {
                                        "content": {
                                          "lockupViewModel": {
                                            "contentId": "VLWL",
                                            "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                            "metadata": {
                                              "lockupMetadataViewModel": {
                                                "title": { "content": "Watch later" }
                                              }
                                            }
                                          }
                                        }
                                      }
                                    },
                                    {
                                      "richItemRenderer": {
                                        "content": {
                                          "lockupViewModel": {
                                            "contentId": "PLowned1",
                                            "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                            "metadata": {
                                              "lockupMetadataViewModel": {
                                                "title": { "content": "My Mix" },
                                                "metadata": {
                                                  "contentMetadataViewModel": {
                                                    "metadataRows": [{
                                                      "metadataParts": [{ "text": { "content": "Private · Playlist" } }]
                                                    }]
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        }
                                      }
                                    },
                                    {
                                      "richItemRenderer": {
                                        "content": {
                                          "lockupViewModel": {
                                            "contentId": "PLsaved2",
                                            "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                                            "metadata": {
                                              "lockupMetadataViewModel": {
                                                "title": { "content": "External Course" },
                                                "metadata": {
                                                  "contentMetadataViewModel": {
                                                    "metadataRows": [{
                                                      "metadataParts": [{
                                                        "text": {
                                                          "content": "Some Creator",
                                                          "commandRuns": [{
                                                            "onTap": {
                                                              "innertubeCommand": {
                                                                "browseEndpoint": { "browseId": "UCcreator1" }
                                                              }
                                                            }
                                                          }]
                                                        }
                                                      }]
                                                    }]
                                                  }
                                                }
                                              }
                                            }
                                          }
                                        }
                                      }
                                    },
                                    {
                                      "continuationItemViewModel": {
                                        "continuationCommand": {
                                          "innertubeCommand": {
                                            "continuationCommand": { "token": "PLAYLISTS_PAGE_2" }
                                          }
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

        val page = Json.parseToJsonElement(payload).toAccountPlaylistsPage()

        assertThat(page.continuation).isEqualTo("PLAYLISTS_PAGE_2")
        assertThat(page.playlists.map { it.id }).containsExactly("PLowned1", "PLsaved2").inOrder()
        assertThat(page.playlists[0].title).isEqualTo("My Mix")
        assertThat(page.playlists[0].isOwned).isTrue()
        assertThat(page.playlists[1].title).isEqualTo("External Course")
        assertThat(page.playlists[1].isOwned).isFalse()
    }
}
