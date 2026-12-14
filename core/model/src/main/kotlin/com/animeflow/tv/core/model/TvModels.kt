package com.animeflow.tv.core.model

/**
 * Top-level navigation destinations in the expandable left TV NavigationDrawer.
 */
enum class TvTopDestination(
    val route: String,
    val label: String,
) {
    Home("home", "首页"),
    Schedule("schedule", "时间表"),
    Ranking("ranking", "排行榜"),
    Search("search", "搜索 / 识番"),
    Community("community", "社区"),
    Wallpaper("wallpaper", "壁纸"),
    Profile("profile", "我的追番"),
    Settings("settings", "设置"),
}

/**
 * Bangumi / AnimeFlow collection state mapping (0..5).
 */
enum class CollectType(val value: Int, val label: String) {
    None(0, "未收藏"),
    PlanToWatch(1, "想看"),
    Watched(2, "看过"),
    Watching(3, "在看"),
    OnHold(4, "搁置"),
    Abandoned(5, "抛弃");

    val isCollected: Boolean get() = this != None

    companion object {
        fun fromValue(value: Int): CollectType =
            entries.firstOrNull { it.value == value } ?: None
    }
}
