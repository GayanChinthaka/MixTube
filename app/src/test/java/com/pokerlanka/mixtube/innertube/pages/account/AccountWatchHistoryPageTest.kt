package com.pokerlanka.mixtube.innertube.pages.account

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class AccountWatchHistoryPageTest {
    @Test
    fun `extracts history videos, shorts, feedback remove tokens, and continuation`() {
        val payload =
            """
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {
                              "itemSectionRenderer": {
                                "contents": [
                                  {
                                    "videoRenderer": {
                                      "videoId": "hist1",
                                      "title": { "runs": [{ "text": "Watched Earlier" }] },
                                      "ownerText": { "runs": [{ "text": "Chan A", "navigationEndpoint": { "browseEndpoint": { "browseId": "UCa" } } }] },
                                      "lengthText": { "simpleText": "5:10" },
                                      "menu": {
                                        "menuRenderer": {
                                          "topLevelButtons": [{
                                            "buttonRenderer": {
                                              "serviceEndpoint": {
                                                "feedbackEndpoint": { "feedbackToken": "tok_hist1" }
                                              }
                                            }
                                          }]
                                        }
                                      }
                                    }
                                  },
                                  {
                                    "lockupViewModel": {
                                      "contentId": "hist2",
                                      "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                                      "metadata": {
                                        "lockupMetadataViewModel": {
                                          "title": { "content": "Modern Lockup Watch" },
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
                                                                  "leadingAccessory": {
                                                                    "iconViewModel": {
                                                                      "sources": [{ "clientResource": { "imageName": "DELETE" } }]
                                                                    }
                                                                  },
                                                                  "rendererContext": {
                                                                    "commandContext": {
                                                                      "onTap": {
                                                                        "innertubeCommand": {
                                                                          "feedbackEndpoint": { "feedbackToken": "tok_hist2" }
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
                                  },
                                  {
                                    "reelShelfRenderer": {
                                      "items": [{
                                        "shortsLockupViewModel": {
                                          "onTap": {
                                            "innertubeCommand": {
                                              "reelWatchEndpoint": { "videoId": "histShort" }
                                            }
                                          },
                                          "overlayMetadata": {
                                            "primaryText": { "content": "Watched Short" }
                                          }
                                        }
                                      }]
                                    }
                                  }
                                ]
                              }
                            },
                            {
                              "continuationItemRenderer": {
                                "continuationEndpoint": {
                                  "continuationCommand": { "token": "HIST_PAGE_2" }
                                }
                              }
                            }
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent()

        val page = Json.parseToJsonElement(payload).toAccountWatchHistoryPage()

        assertThat(page.continuation).isEqualTo("HIST_PAGE_2")
        assertThat(page.entries.map { it.video.id }).containsExactly("hist1", "hist2", "histShort").inOrder()
        assertThat(page.entries[0].removeFeedbackToken).isEqualTo("tok_hist1")
        assertThat(page.entries[1].removeFeedbackToken).isEqualTo("tok_hist2")
        assertThat(page.entries[2].video.isShort).isTrue()
    }
}
