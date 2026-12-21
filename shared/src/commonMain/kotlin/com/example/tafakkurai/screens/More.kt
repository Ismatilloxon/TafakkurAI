package com.example.tafakkurai.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.tafakkurai.i18n.tr
import com.example.tafakkurai.ui.*
import com.example.tafakkurai.ui.components.TfNavigationRow
import com.example.tafakkurai.ui.components.TfSection
import com.example.tafakkurai.ui.TfLayout

private data class MoreModule(
    val titleKey: String,
    val detailKey: String,
    val icon: String,
    val route: String,
)

private data class MoreSection(
    val titleKey: String,
    val detailKey: String,
    val color: String,
    val icon: String,
    val modules: List<MoreModule>,
)

/** Only destinations with a connected implementation appear here. */
private val MORE_SECTIONS = listOf(
    MoreSection(
        titleKey = "more.section.spiritual",
        detailKey = "more.section.spiritual_detail",
        color = "gold",
        icon = "moonStars",
        modules = listOf(
            MoreModule("more.module.prayer", "more.module.prayer_detail", "moonStars", "prayer"),
            MoreModule("more.module.journal", "more.module.journal_detail", "penLine", "tafakkur"),
            MoreModule("more.module.gratitude", "more.module.gratitude_detail", "leaf", "gratitude"),
            MoreModule("more.module.quran", "more.module.quran_detail", "book", "quran"),
        ),
    ),
    MoreSection(
        titleKey = "more.section.physical",
        detailKey = "more.section.physical_detail",
        color = "green",
        icon = "activity",
        modules = listOf(
            MoreModule("more.module.habits", "more.module.habits_detail", "repeat", "habits"),
            MoreModule("more.module.focus", "more.module.focus_detail", "target", "focus"),
            MoreModule("more.module.sleep", "more.module.sleep_detail", "bedDouble", "sleep"),
            MoreModule("more.module.sport", "more.module.sport_detail", "activity", "sport"),
        ),
    ),
    MoreSection(
        titleKey = "more.section.learning",
        detailKey = "more.section.learning_detail",
        color = "purple",
        icon = "bookOpen",
        modules = listOf(
            MoreModule("more.module.learn", "more.module.learn_detail", "bookOpen", "learn"),
            MoreModule("more.module.hifz", "more.module.hifz_detail", "bookmark", "hifz"),
            MoreModule("more.module.quran_quizzes", "more.module.quran_quizzes_detail", "graduationCap", "quran:quizzes"),
            MoreModule("more.module.quran_meaning", "more.module.quran_meaning_detail", "bookOpen", "study:quran_meaning"),
            MoreModule("more.module.hadith", "more.module.hadith_detail", "quote", "study:hadith"),
            MoreModule("more.module.arabic", "more.module.arabic_detail", "languages", "study:arabic"),
        ),
    ),
    MoreSection(
        titleKey = "more.section.social",
        detailKey = "more.section.social_detail",
        color = "cyan",
        icon = "users",
        modules = listOf(
            MoreModule("more.module.thoughts", "more.module.thoughts_detail", "messageCircle", "thoughts"),
            MoreModule("more.module.community", "more.module.community_detail", "users", "social"),
        ),
    ),
    MoreSection(
        titleKey = "more.section.finance",
        detailKey = "more.section.finance_detail",
        color = "gold",
        icon = "wallet",
        modules = listOf(
            MoreModule("more.module.finance", "more.module.finance_detail", "wallet", "finance"),
        ),
    ),
)

@Composable
fun MoreScreen(onOpen: (String) -> Unit) {
    val c = LocalTf.current
    Column(Modifier.fillMaxSize()) {
        LargeTitle(tr("more.title"), subtitle = tr("more.subtitle"))
        ScrollBody(gap = TfLayout.sectionGap.value.toInt()) {
            // Every area of the product as a grouped list, the way the platform lists the things
            // an app can take you to. The tiles this replaced put each module in a card of its
            // own, two to a row, which made twelve equal-looking boxes and no hierarchy at all;
            // a list gives each row its name, its one line of explanation and a disclosure, and
            // lets the eye run down a single column instead of across a mosaic.
            MORE_SECTIONS.forEach { section ->
                val tint = c.named(section.color)
                TfSection(
                    header = tr(section.titleKey),
                    footer = tr(section.detailKey),
                    separatorInset = TfLayout.separatorInsetWithIcon,
                ) {
                    items(section.modules) { module ->
                        TfNavigationRow(
                            title = tr(module.titleKey),
                            onClick = { onOpen(module.route) },
                            detail = tr(module.detailKey),
                            icon = module.icon,
                            iconTint = tint,
                        )
                    }
                }
            }
            TfSection(separatorInset = TfLayout.separatorInsetWithIcon) {
                item {
                    TfNavigationRow(
                        title = tr("more.settings"),
                        onClick = { onOpen("settings") },
                        detail = tr("more.settings_detail"),
                        icon = "settings",
                        iconTint = c.labelSecondary,
                    )
                }
            }
        }
    }
}
