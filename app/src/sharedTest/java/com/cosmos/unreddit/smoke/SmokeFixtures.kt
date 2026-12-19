package com.cosmos.unreddit.smoke

/** Reddit API JSON for the smoke test: one image post with one comment. Content is made up. */
object SmokeFixtures {

    const val TITLE = "Smoke test image post"
    const val COMMENT = "Smoke test comment body"
    const val COMMENT_AUTHOR = "smoke_commenter"

    private const val IMAGE = "https://i.redd.it/smoketest.jpg"

    private val POST_DATA = """
        {
          "subreddit": "pics", "subreddit_name_prefixed": "r/pics",
          "link_flair_richtext": [], "author_flair_richtext": [],
          "title": "$TITLE", "name": "t3_smoke1", "upvote_ratio": 0.97,
          "total_awards_received": 0, "is_original_content": false,
          "link_flair_text": null, "author_flair_text": null, "gallery_data": null,
          "score": 1234, "post_hint": "image", "is_self": false, "crosspost_parent_list": null,
          "domain": "i.redd.it", "selftext_html": null, "suggested_sort": null,
          "archived": false, "over_18": false,
          "preview": {"images": [{"source": {"url": "$IMAGE", "width": 640, "height": 480},
                                  "resolutions": [], "variants": null}],
                      "reddit_video_preview": null},
          "all_awardings": [], "spoiler": false, "locked": false, "distinguished": null,
          "author": "smoke_tester", "num_comments": 1,
          "permalink": "/r/pics/comments/smoke1/smoke_test_image_post/", "stickied": false,
          "url": "$IMAGE", "created_utc": 1766000000, "media": null, "media_metadata": null,
          "is_gallery": false, "is_video": false
        }
    """.trimIndent()

    val FEED = """{"kind": "Listing", "data": {"modhash": null, "dist": 1, "after": null, "before": null,
        "children": [{"kind": "t3", "data": $POST_DATA}]}}"""

    val POST = FEED

    val COMMENTS = """
        {"kind": "Listing", "data": {"modhash": null, "dist": 1, "after": null, "before": null,
          "children": [{"kind": "t1", "data": {
            "total_awards_received": 0, "author_flair_richtext": [], "link_id": "t3_smoke1",
            "replies": "", "author": "$COMMENT_AUTHOR", "score": 42, "all_awardings": [],
            "body_html": "&lt;div class=\"md\"&gt;&lt;p&gt;$COMMENT&lt;/p&gt;&lt;/div&gt;",
            "edited": false, "is_submitter": false, "stickied": false, "score_hidden": false,
            "permalink": "/r/pics/comments/smoke1/smoke_test_image_post/c1/", "id": "c1",
            "name": "t1_c1", "created_utc": 1766000100, "controversiality": 0,
            "author_flair_text": null, "depth": 0, "distinguished": null,
            "subreddit_name_prefixed": "r/pics", "link_title": null,
            "link_permalink": null, "link_author": null}}]}}
    """.trimIndent()

    const val EMPTY = """{"kind": "Listing", "data": {"modhash": null, "dist": 0, "after": null, "before": null, "children": []}}"""
}
