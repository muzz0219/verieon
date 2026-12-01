package com.mozammil.verieon.ui.share

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.mozammil.verieon.model.Track

/**
 * Share intents (1 Dec 2026, fix/share-as-card).
 *
 * Three ways out, one card:
 * - System share sheet (ACTION_SEND): every app on the phone —
 *   WhatsApp, Telegram, Facebook, X, Messenger, SMS, copy link.
 *   Always available; the only path that needs no setup at all.
 * - Instagram Stories: Meta's "Sharing to Stories" intent
 *   (com.instagram.share.ADD_TO_STORY) with the card as background
 *   + sticker and content_url = the song link. Needs a Facebook
 *   App ID (BuildConfig.SHARING_FACEBOOK_APP_ID, free at
 *   developers.facebook.com, no review for story sharing) and the
 *   Instagram app; hidden otherwise.
 * - Snapchat: see [snapchatShareIntent] — the plain image share
 *   Snapchat accepts today, with the Creative Kit upgrade path
 *   documented there.
 *
 * HONEST LIMIT, all three: the card is SILENT. Instagram's audio
 * preview is a Spotify-only partnership; no other app gets it.
 * The link is what plays — tapping it opens Verieon (deep link)
 * or YouTube (landing page fallback).
 */
object ShareIntents {
    const val INSTAGRAM_PACKAGE = "com.instagram.android"
    const val SNAPCHAT_PACKAGE = "com.snapchat.android"
    const val INSTAGRAM_STORY_ACTION = "com.instagram.share.ADD_TO_STORY"

    /**
     * System share sheet: the card image + the song link as text.
     * The caller wraps this in Intent.createChooser. Works with
     * every app on the phone; no account, ID or review needed.
     */
    fun systemShareIntent(cardUri: Uri, track: Track): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, cardUri)
            putExtra(Intent.EXTRA_TEXT, ShareLinks.shareCaption(track))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    /**
     * Instagram Stories (Meta "Sharing to Stories", no SDK): the
     * 1080x1920 card as the story background AND the movable
     * sticker, content_url = the song link (the sticker can open
     * it), source_application = the Facebook App ID. Colours are
     * Verieon dark so a letterboxed edge never shows a white bar.
     * Android 11+ needs the <queries> entry for this action (see
     * AndroidManifest.xml) or resolveActivity always returns null.
     */
    fun instagramStoryIntent(cardUri: Uri, track: Track, facebookAppId: String): Intent =
        Intent(INSTAGRAM_STORY_ACTION).apply {
            setDataAndType(cardUri, "image/png")
            putExtra("source_application", facebookAppId)
            putExtra("interactive_asset_uri", cardUri)
            putExtra("content_url", ShareLinks.songUrl(track.videoId))
            putExtra("top_background_color", "#0B0B0F")
            putExtra("bottom_background_color", "#0B0B0F")
            setPackage(INSTAGRAM_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    /**
     * Snapchat share.
     *
     * What this ships: the card image + caption sent to Snapchat's
     * camera/preview through the plain ACTION_SEND contract every
     * Android app honours. That genuinely works today with no SDK
     * and no review.
     *
     * What it is NOT (yet): the full Creative Kit share — a branded
     * sticker overlay + a tappable attachment-URL sticker. That
     * needs Snap's code-only Creative Kit contract (the intent
     * extras in Snap's GitHub sample — NOT reproduced here from
     * memory, because a wrong extra is a dead button) AND a Snap
     * Kit developer app whose attachment-URL domain is whitelisted
     * by Snap's review. The plumbing is ready: SNAP_KIT_CLIENT_ID
     * is a BuildConfig field and this option stays hidden until it
     * is set, so the Creative Kit path slots in here without
     * restructuring. The link sticker also needs the allowlist;
     * until then the caption carries the song link as text.
     */
    fun snapchatShareIntent(cardUri: Uri, track: Track): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, cardUri)
            putExtra(Intent.EXTRA_TEXT, ShareLinks.snapchatCaption(track))
            setPackage(SNAPCHAT_PACKAGE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    fun isAppInstalled(packageManager: PackageManager, packageName: String): Boolean =
        packageManager.getLaunchIntentForPackage(packageName) != null

    /**
     * Instagram option: only when the Facebook App ID is configured
     * AND Instagram is installed AND it answers the story intent.
     * Without the App ID the story share cannot attribute the card,
     * so the option hides instead of opening a dead share.
     */
    fun canShareToInstagram(packageManager: PackageManager, facebookAppId: String): Boolean {
        if (facebookAppId.isBlank()) return false
        if (!isAppInstalled(packageManager, INSTAGRAM_PACKAGE)) return false
        val probe = Intent(INSTAGRAM_STORY_ACTION).apply {
            setPackage(INSTAGRAM_PACKAGE)
        }
        return packageManager.queryIntentActivities(probe, 0).isNotEmpty()
    }

    /**
     * Snapchat option: only when the Snap Kit client ID is
     * configured AND Snapchat is installed. The ID is the gate for
     * the Creative Kit upgrade (see [snapchatShareIntent]); without
     * a registered Snap Kit app the option hides.
     */
    fun canShareToSnapchat(packageManager: PackageManager, snapKitClientId: String): Boolean {
        if (snapKitClientId.isBlank()) return false
        return isAppInstalled(packageManager, SNAPCHAT_PACKAGE)
    }
}
