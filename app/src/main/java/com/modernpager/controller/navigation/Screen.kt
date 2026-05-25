package com.modernpager.controller.navigation

sealed class Screen(val route: String) {
    object Welcome : Screen("welcome")
    object AppSelection : Screen("app_selection")
    object PatternSelection : Screen("pattern_selection")
    object PatternEditor : Screen("pattern_editor")
    object Settings : Screen("settings")
}
