/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.glimpse.ext

import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import org.lineageos.glimpse.utils.EditSaveBehavior
import java.security.MessageDigest

// All files access dialog dismissed
private const val MANAGE_MEDIA_PERMISSION_DIALOG_DISMISSED_KEY =
    "manage_media_permission_dialog_dismissed"
private const val MANAGE_MEDIA_PERMISSION_DIALOG_DISMISSED_DEFAULT = false
var SharedPreferences.manageMediaPermissionDialogDismissed: Boolean
    get() = getBoolean(
        MANAGE_MEDIA_PERMISSION_DIALOG_DISMISSED_KEY,
        MANAGE_MEDIA_PERMISSION_DIALOG_DISMISSED_DEFAULT
    )
    set(value) = edit {
        putBoolean(MANAGE_MEDIA_PERMISSION_DIALOG_DISMISSED_KEY, value)
    }

// Double-tap to seek video
private const val DOUBLE_TAP_SEEK_ENABLED_KEY = "double_tap_to_seek_enabled"
private const val DOUBLE_TAP_SEEK_ENABLED_DEFAULT = false
var SharedPreferences.doubleTapToSeekEnabled: Boolean
    get() = getBoolean(
        DOUBLE_TAP_SEEK_ENABLED_KEY,
        DOUBLE_TAP_SEEK_ENABLED_DEFAULT
    )
    set(value) = edit {
        putBoolean(DOUBLE_TAP_SEEK_ENABLED_KEY, value)
    }

// Double-tap seek time in seconds (5, 10, 15, 30)
private const val DOUBLE_TAP_SEEK_TIME_KEY = "double_tap_to_seek_seconds"
private const val DOUBLE_TAP_SEEK_TIME_DEFAULT = 10
var SharedPreferences.doubleTapToSeekSeconds: Int
    get() = getInt(DOUBLE_TAP_SEEK_TIME_KEY, DOUBLE_TAP_SEEK_TIME_DEFAULT)
    set(value) = edit {
        putInt(DOUBLE_TAP_SEEK_TIME_KEY, value)
    }

// Hide native video seek buttons
private const val HIDE_NATIVE_SEEK_BUTTONS_KEY = "hide_native_seek_buttons"
private const val HIDE_NATIVE_SEEK_BUTTONS_DEFAULT = false
var SharedPreferences.hideNativeSeekButtons: Boolean
    get() = getBoolean(
        HIDE_NATIVE_SEEK_BUTTONS_KEY,
        HIDE_NATIVE_SEEK_BUTTONS_DEFAULT
    )
    set(value) = edit {
        putBoolean(HIDE_NATIVE_SEEK_BUTTONS_KEY, value)
    }

// Edge tap navigation (tap on screen edges to navigate media)
private const val EDGE_TAP_NAVIGATION_ENABLED_KEY = "edge_tap_navigation_enabled"
private const val EDGE_TAP_NAVIGATION_ENABLED_DEFAULT = false
var SharedPreferences.edgeTapNavigationEnabled: Boolean
    get() = getBoolean(
        EDGE_TAP_NAVIGATION_ENABLED_KEY,
        EDGE_TAP_NAVIGATION_ENABLED_DEFAULT
    )
    set(value) = edit {
        putBoolean(EDGE_TAP_NAVIGATION_ENABLED_KEY, value)
    }

// Quick select photos by date
private const val QUICK_SELECT_DATE_ENABLED_KEY = "quick_select_date_enabled"
private const val QUICK_SELECT_DATE_ENABLED_DEFAULT = true
var SharedPreferences.quickSelectDateEnabled: Boolean
    get() = getBoolean(
        QUICK_SELECT_DATE_ENABLED_KEY,
        QUICK_SELECT_DATE_ENABLED_DEFAULT
    )
    set(value) = edit {
        putBoolean(QUICK_SELECT_DATE_ENABLED_KEY, value)
    }

// Remember last playback position for videos
private const val REMEMBER_VIDEO_PLAYBACK_POSITION_ENABLED_KEY =
    "remember_video_playback_position_enabled"
private const val REMEMBER_VIDEO_PLAYBACK_POSITION_ENABLED_DEFAULT = false
private const val VIDEO_PLAYBACK_POSITION_PREFIX = "video_playback_position_"
var SharedPreferences.rememberVideoPlaybackPositionEnabled: Boolean
    get() = getBoolean(
        REMEMBER_VIDEO_PLAYBACK_POSITION_ENABLED_KEY,
        REMEMBER_VIDEO_PLAYBACK_POSITION_ENABLED_DEFAULT
    )
    set(value) = edit {
        putBoolean(REMEMBER_VIDEO_PLAYBACK_POSITION_ENABLED_KEY, value)
    }

fun SharedPreferences.getVideoPlaybackPosition(uri: Uri): Long =
    getLong(videoPlaybackPositionKey(uri), 0L)

fun SharedPreferences.setVideoPlaybackPosition(uri: Uri, positionMs: Long) = edit {
    putLong(videoPlaybackPositionKey(uri), positionMs)
}

fun SharedPreferences.removeVideoPlaybackPosition(uri: Uri) = edit {
    remove(videoPlaybackPositionKey(uri))
}

private fun videoPlaybackPositionKey(uri: Uri): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())
    val hash = digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    return "$VIDEO_PLAYBACK_POSITION_PREFIX$hash"
}

// Default behaviour when saving an edited image (module 4)
private const val EDIT_SAVE_BEHAVIOR_KEY = "edit_save_behavior"
var SharedPreferences.editSaveBehavior: EditSaveBehavior
    get() = EditSaveBehavior.fromKey(getString(EDIT_SAVE_BEHAVIOR_KEY, null))
    set(value) = edit {
        putString(EDIT_SAVE_BEHAVIOR_KEY, value.key)
    }

// Preferred video playback speed remembered across sessions (module 1)
private const val VIDEO_PLAYBACK_SPEED_KEY = "video_playback_speed"
private const val VIDEO_PLAYBACK_SPEED_DEFAULT = 1.0f
var SharedPreferences.videoPlaybackSpeed: Float
    get() = getFloat(VIDEO_PLAYBACK_SPEED_KEY, VIDEO_PLAYBACK_SPEED_DEFAULT)
    set(value) = edit {
        putFloat(VIDEO_PLAYBACK_SPEED_KEY, value)
    }

// Long-press to fast-forward a video (press-and-hold speed). The value is the
// speed applied while the video is held; releasing restores the previous speed.
private const val LONG_PRESS_SPEED_ENABLED_KEY = "long_press_speed_enabled"
private const val LONG_PRESS_SPEED_ENABLED_DEFAULT = true
var SharedPreferences.longPressSpeedEnabled: Boolean
    get() = getBoolean(LONG_PRESS_SPEED_ENABLED_KEY, LONG_PRESS_SPEED_ENABLED_DEFAULT)
    set(value) = edit {
        putBoolean(LONG_PRESS_SPEED_ENABLED_KEY, value)
    }

// Stored as a String because ListPreference persists entry values as strings.
private const val LONG_PRESS_SPEED_KEY = "long_press_speed"
private const val LONG_PRESS_SPEED_DEFAULT = 2.0f
var SharedPreferences.longPressSpeed: Float
    get() = getString(LONG_PRESS_SPEED_KEY, null)?.toFloatOrNull() ?: LONG_PRESS_SPEED_DEFAULT
    set(value) = edit {
        putString(LONG_PRESS_SPEED_KEY, value.toString())
    }

// Ordinary albums pinned by their MediaStore album URI, not by display name.
var SharedPreferences.pinnedAlbumUris: Set<String>
    get() = getStringSet("pinned_album_uris", emptySet())?.toSet() ?: emptySet()
    set(value) = edit { putStringSet("pinned_album_uris", value.toSet()) }

// Image toolbox chip opacity, stored as percent (30..100), default 100% opaque.
private const val TOOLBOX_CHIP_OPACITY_KEY = "toolbox_chip_opacity"
private const val TOOLBOX_CHIP_OPACITY_DEFAULT_PERCENT = 100
var SharedPreferences.toolboxChipOpacityPercent: Int
    get() = getInt(TOOLBOX_CHIP_OPACITY_KEY, TOOLBOX_CHIP_OPACITY_DEFAULT_PERCENT)
    set(value) = edit {
        putInt(TOOLBOX_CHIP_OPACITY_KEY, value.coerceIn(30, 100))
    }

/** Chip opacity as 0.30..1.00, derived from the persisted percent value. */
val SharedPreferences.toolboxChipOpacity: Float
    get() = (toolboxChipOpacityPercent / 100f).coerceIn(0.3f, 1.0f)
