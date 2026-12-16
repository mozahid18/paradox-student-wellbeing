package com.redwrite.paradox.features_logic.settings

import android.content.Context

enum class ShortsBlockMode {
    AGGRESSIVE,   // সরাসরি ব্যাক
    WATCH_FIRST   // প্রথম ভিডিও দেখতে দিবে, পরেরগুলো ব্লক করবে
}

object BlockerPreferences {

    private const val PREFS = "paradox_blocker_prefs"
    private const val KEY_YT_SHORTS = "youtube_shorts_enabled"
    private const val KEY_YT_SHORTS_MODE = "youtube_shorts_mode"
    private const val KEY_FB_REELS = "facebook_reels_enabled"
    private const val KEY_FB_REELS_MODE = "facebook_reels_mode"

    // YouTube
    fun isYoutubeShortsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_YT_SHORTS, true)

    fun setYoutubeShortsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_YT_SHORTS, enabled).apply()
    }

    fun getYoutubeShortsMode(context: Context): ShortsBlockMode {
        val modeStr = prefs(context).getString(KEY_YT_SHORTS_MODE, ShortsBlockMode.AGGRESSIVE.name)
        return try {
            ShortsBlockMode.valueOf(modeStr ?: ShortsBlockMode.AGGRESSIVE.name)
        } catch (e: Exception) {
            ShortsBlockMode.AGGRESSIVE
        }
    }

    fun setYoutubeShortsMode(context: Context, mode: ShortsBlockMode) {
        prefs(context).edit().putString(KEY_YT_SHORTS_MODE, mode.name).apply()
    }

    // Facebook
    fun isFacebookReelsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FB_REELS, false)

    fun setFacebookReelsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FB_REELS, enabled).apply()
    }

    fun getFacebookReelsMode(context: Context): ShortsBlockMode {
        val modeStr = prefs(context).getString(KEY_FB_REELS_MODE, ShortsBlockMode.AGGRESSIVE.name)
        return try {
            ShortsBlockMode.valueOf(modeStr ?: ShortsBlockMode.AGGRESSIVE.name)
        } catch (e: Exception) {
            ShortsBlockMode.AGGRESSIVE
        }
    }

    fun setFacebookReelsMode(context: Context, mode: ShortsBlockMode) {
        prefs(context).edit().putString(KEY_FB_REELS_MODE, mode.name).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}