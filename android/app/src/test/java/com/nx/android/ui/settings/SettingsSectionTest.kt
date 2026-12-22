package com.nx.android.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 设置页的分区清单是写死的（spec: app-settings「分区清单固定」）：日志搬去了构建页，画面分区随旧前端的
 * 画面设置一起下线；构建包分区（BuildCoresSection，2026-12-02）管全部游戏的构建配置。
 * This fork adds Look (feature/look) first, and Game sources (feature/discover/GameSourcesSection.kt) right after the environment.
 */
class SettingsSectionTest {

    @Test
    fun theSettingsPageHasTenSections() {
        assertEquals(
            listOf("LOOK", "ENVIRONMENT", "GAMES", "SOURCES", "PORTS", "STORAGE", "DRIVERS", "BUILD_CORES", "AGENT", "ABOUT"),
            SettingsSection.entries.map { it.name },
        )
    }
}
