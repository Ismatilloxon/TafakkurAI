package com.example.tafakkurai.launch

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.spiritual.PrefPersistence
import kotlin.random.Random

/**
 * The five activities the launch screen encourages, one per cold start.
 *
 * Each names its icon and palette colour by token, never by value, so the launch wheel follows
 * whichever theme is active. The order is the order the wheel lays them out clockwise from
 * the top.
 */
enum class LaunchActivity(val id: String, val icon: String, val colorName: String) {
    PRAYER("prayer", "moonStars", "gold"),
    QURAN("quran", "bookOpen", "green"),
    SPORT("sport", "dumbbell", "cyan"),
    LEARNING("learning", "graduationCap", "purple"),
    GRATITUDE("gratitude", "heart", "rose"),
    ;

    val labelKey: String get() = "launch.activity.$id"
}

/** One encouraging line about one [activity]; [variant] counts from 1. */
data class LaunchMotivation(val activity: LaunchActivity, val variant: Int) {
    val messageKey: String get() = "launch.motivation.${activity.id}.$variant"

    /** Stable, language-independent identity, so the last pick survives a language change. */
    val storageKey: String get() = "${activity.id}.$variant"
}

object LaunchMotivations {
    /** Lines written per activity. Every one must exist in all four catalogs. */
    const val VARIANTS_PER_ACTIVITY: Int = 2

    val all: List<LaunchMotivation> = LaunchActivity.entries.flatMap { activity ->
        (1..VARIANTS_PER_ACTIVITY).map { LaunchMotivation(activity, it) }
    }

    /**
     * Picks at random, but never the same activity as [lastShown], so two launches in a row
     * always encourage something different. An unknown or missing [lastShown] — first launch,
     * or a line removed in an update — leaves every line eligible.
     */
    fun pick(random: Random, lastShown: String?): LaunchMotivation {
        val lastActivity = all.firstOrNull { it.storageKey == lastShown }?.activity
        val pool = all.filter { it.activity != lastActivity }
        return pool[random.nextInt(pool.size)]
    }
}

/**
 * Chooses this launch's line and remembers it on the device, so the next launch can avoid it.
 *
 * Device-level UI state only: showing a line is not a user action, so it emits no activity
 * event, earns no XP and never syncs.
 */
class LaunchMotivationRotation(
    private val prefs: PrefPersistence,
    private val random: Random = Random.Default,
) {
    fun next(): LaunchMotivation {
        val chosen = LaunchMotivations.pick(random, prefs.get(AppPrefs.LAUNCH_LAST_MOTIVATION))
        runCatching { prefs.put(AppPrefs.LAUNCH_LAST_MOTIVATION, chosen.storageKey) }
        return chosen
    }
}
