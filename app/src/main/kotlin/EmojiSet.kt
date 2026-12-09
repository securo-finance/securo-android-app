package com.usesecuro.securoapp

import android.app.Application
import androidx.emoji2.text.DefaultEmojiCompatConfig
import androidx.emoji2.text.EmojiCompat

/**
 * One emoji set on every phone. A category's emoji is chosen on the web or on another phone, and
 * each maker draws emoji its own way (some differ in shape, color or meaning), so the same 🍔 could
 * look like a different category here. EmojiCompat loads the Noto Color Emoji font from the
 * platform's downloadable-fonts provider (nothing is bundled in the APK) and, with replace-all,
 * draws every emoji with it, not only the ones the system font lacks. Compose text picks it up on
 * its own. Without a provider (no Google Play services) [DefaultEmojiCompatConfig.create] returns
 * `null` and the system font stays, as before.
 */
internal fun Application.initEmojiSet() {
    val config = DefaultEmojiCompatConfig.create(this) ?: return
    EmojiCompat.init(
        config
            .setReplaceAll(true)
            // Loads now, on EmojiCompat's own background thread, so the first list already has it.
            .setMetadataLoadStrategy(EmojiCompat.LOAD_STRATEGY_DEFAULT),
    )
}
