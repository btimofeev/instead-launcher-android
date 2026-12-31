/*
 * Copyright (C) 2015-2018 Anton Kolosov https://github.com/instead-hub/instead-android-ng
 * Copyright (c) 2018-2021 Boris Timofeev <btimofeev@emunix.org>
 * Distributed under the MIT License (license terms are at http://opensource.org/licenses/MIT).
 */

package org.emunix.instead.ui

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Point
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.ImageButton
import android.widget.RelativeLayout
import android.widget.Toast
import dagger.hilt.android.AndroidEntryPoint
import org.emunix.instead.R
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_BOTTOM_CENTER
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_BOTTOM_LEFT
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_BOTTOM_RIGHT
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_LEFT
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_RIGHT
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_TOP_CENTER
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_TOP_LEFT
import org.emunix.instead.core_preferences.preferences_provider.PreferencesProvider.Companion.KEYBOARD_BUTTON_TOP_RIGHT
import org.emunix.instead.core_storage_api.data.Storage
import org.emunix.instead_api.GameDefaultsApi
import org.libsdl.app.SDLActivity
import org.libsdl.app.SDLSurface
import java.util.*
import javax.inject.Inject

@AndroidEntryPoint
internal class InsteadActivity: SDLActivity() {

    @Inject lateinit var preferenceProvider: PreferencesProvider
    @Inject lateinit var storage: Storage
    @Inject lateinit var gameDefaultsApi: GameDefaultsApi

    private var game : String? = ""
    private var playFromBeginning = false

    private var isTelevision = false

    private val tvOkKeyCodes = intArrayOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
    )

    private val tvDpadKeyCodes = mapOf(
            KeyEvent.KEYCODE_DPAD_UP to intArrayOf(0, -1),
            KeyEvent.KEYCODE_DPAD_DOWN to intArrayOf(0, 1),
            KeyEvent.KEYCODE_DPAD_LEFT to intArrayOf(-1, 0),
            KeyEvent.KEYCODE_DPAD_RIGHT to intArrayOf(1, 0),
    )

    private var mouseMode = false

    private lateinit var keyboardButton : ImageButton

    private var prefBackButton: String = ""

    override fun getLibraries(): Array<String> {
        return arrayOf(
                "SDL3",
                "SDL3_image",
                "SDL3_mixer",
                "SDL3_ttf",
                "luajit",
                "charset",
                "iconv",
                "instead")
    }

    override fun getArguments(): Array<String> {
        val args : Array<String> = Array(14){""}
        args[0] = storage.getDataDirectory().absolutePath
        args[1] = storage.getAppFilesDirectory().absolutePath
        args[2] = storage.getGamesDirectory().absolutePath
        args[3] = storage.getUserThemesDirectory().absolutePath
        args[4] = Locale.getDefault().language
        args[5] = if (preferenceProvider.isMusicEnabled) "y" else "n"
        args[6] = if (preferenceProvider.isCursorEnabled || gameDefaultsApi.isTelevision()) "y" else "n"
        args[7] = if (preferenceProvider.isOwnGameThemeEnabled) "y" else "n"
        args[8] = gameDefaultsApi.resolveTheme()
        args[9] = if (preferenceProvider.isHiresEnabled) "y" else "n"
        args[10] = gameDefaultsApi.resolveTextScale()
        args[11] = if (playFromBeginning) "y" else "n"
        args[12] = game ?: ""
        args[13] = if (gameDefaultsApi.isTelevision()) "y" else "n"
        return args
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The following line is to workaround AndroidRuntimeException: requestFeature() must be called before adding content
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE)
        super.onCreate(savedInstanceState)

        window.decorView.setBackgroundColor(Color.BLACK)
        findViewById<View>(android.R.id.content)?.setBackgroundColor(Color.BLACK)

        game = intent.extras?.getString("game_name")
        playFromBeginning = intent.extras?.getBoolean("play_from_beginning", false) ?: false

        isTelevision = gameDefaultsApi.isTelevision()
        prefBackButton = preferenceProvider.backButton
        initKeyboard()
    }

    private fun initKeyboard() {
        val prefKeyboardButton = gameDefaultsApi.resolveKeyboardButtonPosition()
        val keyboardLayout = RelativeLayout(this)
        val rlp = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.MATCH_PARENT,
                RelativeLayout.LayoutParams.MATCH_PARENT)
        keyboardLayout.gravity = getKeyboardButtonGravity(prefKeyboardButton)

        keyboardButton = ImageButton(this)
        keyboardButton.background = null
        keyboardButton.layoutParams = RelativeLayout.LayoutParams(
                RelativeLayout.LayoutParams.WRAP_CONTENT,
                RelativeLayout.LayoutParams.WRAP_CONTENT)
        keyboardButton.setImageResource(R.drawable.ic_keyboard_outline_bluegrey_24dp)
        keyboardButton.setOnClickListener {
            // send the event to INSTEAD so that it shows the keyboard
            onNativeKeyDown(KeyEvent.KEYCODE_F12)
        }

        keyboardLayout.addView(keyboardButton)
        keyboardLayout.setOnApplyWindowInsetsListener { v, insets ->
            applyContainerInsets(v as ViewGroup, insets)
            insets
        }
        addContentView(keyboardLayout, rlp)

        if (prefKeyboardButton == PreferencesProvider.KEYBOARD_DO_NOT_SHOW_BUTTON) {
            keyboardButton.visibility = View.GONE
        }
    }

    override fun createSDLSurface(context: Context): SDLSurface = InsteadSurface(context)

    private inner class InsteadSurface(context: Context) : SDLSurface(context) {
        override fun onApplyWindowInsets(v: View, insets: WindowInsets): WindowInsets {
            val result = super.onApplyWindowInsets(v, insets)
            applyContainerInsets(v.parent as? ViewGroup, insets)
            reportNativeInsets(insets)
            return result
        }

        @Suppress("DEPRECATION")
        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (width > 0 && height > 0) {
                surfaceSize = "${width}x${height}"
            }
            super.surfaceChanged(holder, format, width, height)
            if (!mIsSurfaceReady) return
            val realMetrics = DisplayMetrics()
            try {
                mDisplay.getRealMetrics(realMetrics)
            } catch (_: Exception) {
            }
            if (realMetrics.widthPixels != width || realMetrics.heightPixels != height) {
                val density = realMetrics.densityDpi / DisplayMetrics.DENSITY_DEFAULT.toFloat()
                val rate = mDisplay.refreshRate
                SDLActivity.nativeSetScreenResolution(width, height, width, height, density, rate)
                SDLActivity.onNativeResize()
            }
        }
    }

    private fun applyContainerInsets(container: ViewGroup?, insets: WindowInsets) {
        if (container == null) return
        val applied = appliedInsets(insets)
        if (container.paddingLeft != applied[0] ||
                container.paddingTop != applied[2] ||
                container.paddingRight != applied[1] ||
                container.paddingBottom != applied[3]) {
            container.setPadding(applied[0], applied[2], applied[1], applied[3])
        }
    }

    private fun reportNativeInsets(insets: WindowInsets) {
        val report = if (isFullscreenModeActive()) {
            val combined = combinedInsets(insets)
            val cutout = cutoutInsets(insets)
            intArrayOf(
                    maxOf(0, combined[0] - cutout[0]),
                    maxOf(0, combined[1] - cutout[1]),
                    maxOf(0, combined[2] - cutout[2]),
                    maxOf(0, combined[3] - cutout[3]),
            )
        } else {
            intArrayOf(0, 0, 0, 0)
        }
        onNativeInsetsChanged(report[0], report[1], report[2], report[3])
    }

    private fun appliedInsets(insets: WindowInsets): IntArray =
            if (isFullscreenModeActive()) cutoutInsets(insets) else combinedInsets(insets)

    private fun isFullscreenModeActive(): Boolean = mFullscreenModeActive

    @Suppress("DEPRECATION")
    private fun combinedInsets(insets: WindowInsets): IntArray {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val combined = insets.getInsets(
                    WindowInsets.Type.systemBars() or
                    WindowInsets.Type.systemGestures() or
                    WindowInsets.Type.mandatorySystemGestures() or
                    WindowInsets.Type.tappableElement() or
                    WindowInsets.Type.displayCutout())
            return intArrayOf(combined.left, combined.right, combined.top, combined.bottom)
        }
        val cutout = cutoutInsets(insets)
        return intArrayOf(
                maxOf(insets.systemWindowInsetLeft, cutout[0]),
                maxOf(insets.systemWindowInsetRight, cutout[1]),
                maxOf(insets.systemWindowInsetTop, cutout[2]),
                maxOf(insets.systemWindowInsetBottom, cutout[3]),
        )
    }

    @Suppress("DEPRECATION")
    private fun cutoutInsets(insets: WindowInsets): IntArray {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cutout = insets.getInsets(WindowInsets.Type.displayCutout())
            return intArrayOf(cutout.left, cutout.right, cutout.top, cutout.bottom)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cutout = insets.displayCutout
            return intArrayOf(
                    cutout?.safeInsetLeft ?: 0,
                    cutout?.safeInsetRight ?: 0,
                    cutout?.safeInsetTop ?: 0,
                    cutout?.safeInsetBottom ?: 0,
            )
        }
        return intArrayOf(0, 0, 0, 0)
    }

    private fun getKeyboardButtonGravity(s: String): Int {
        return when (s) {
            KEYBOARD_BUTTON_BOTTOM_LEFT   -> Gravity.BOTTOM or Gravity.LEFT
            KEYBOARD_BUTTON_BOTTOM_CENTER -> Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            KEYBOARD_BUTTON_BOTTOM_RIGHT  -> Gravity.BOTTOM or Gravity.RIGHT
            KEYBOARD_BUTTON_LEFT          -> Gravity.CENTER_VERTICAL or Gravity.LEFT
            KEYBOARD_BUTTON_RIGHT         -> Gravity.CENTER_VERTICAL or Gravity.RIGHT
            KEYBOARD_BUTTON_TOP_LEFT      -> Gravity.TOP or Gravity.LEFT
            KEYBOARD_BUTTON_TOP_CENTER    -> Gravity.CENTER_HORIZONTAL or Gravity.TOP
            KEYBOARD_BUTTON_TOP_RIGHT     -> Gravity.TOP or Gravity.RIGHT
            else -> Gravity.BOTTOM or Gravity.LEFT

        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
            if (isTelevision) dispatchTvKeyEvent(event) else dispatchPhoneKeyEvent(event)

    private fun dispatchPhoneKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) {
            return super.dispatchKeyEvent(event)
        }
        handleBackKey(event) { performBackAction() }
        return true
    }

    private fun dispatchTvKeyEvent(event: KeyEvent): Boolean {
        when (event.keyCode) {
            KeyEvent.KEYCODE_BACK -> handleBackKey(event) {
                if (isLongPress(event)) performBackAction() else toggleFrame()
            }
            in tvOkKeyCodes -> handleTvOkKey(event)
            in tvDpadKeyCodes -> if (!handleMouseModeDpad(event)) {
                return super.dispatchKeyEvent(event)
            }
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun handleBackKey(event: KeyEvent, onBackPressed: () -> Unit) {
        when {
            event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 ->
                keyDispatcherState.startTracking(event, this)
            event.action == KeyEvent.ACTION_UP -> {
                keyDispatcherState.handleUpEvent(event)
                if (event.isTracking && !event.isCanceled) {
                    onBackPressed()
                }
            }
        }
    }

    private fun handleTvOkKey(event: KeyEvent) {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    keyDispatcherState.startTracking(event, this)
                }
            }
            KeyEvent.ACTION_UP -> {
                keyDispatcherState.handleUpEvent(event)
                if (event.isTracking && !event.isCanceled) {
                    if (isLongPress(event)) {
                        toggleInputMode()
                    } else {
                        sendOkClick(event.keyCode)
                    }
                }
            }
        }
    }

    private fun handleMouseModeDpad(event: KeyEvent): Boolean {
        if (!mouseMode || isTextInputActive()) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            val direction = tvDpadKeyCodes.getValue(event.keyCode)
            val speed = (event.repeatCount / SPEED_REPEAT_STEP + 1).coerceAtMost(MAX_CURSOR_SPEED)
            moveCursor(direction[0], direction[1], speed)
        }
        return true
    }

    private fun sendOkClick(keyCode: Int) {
        if (mouseMode) {
            clickCursor(true)
            clickCursor(false)
        } else {
            onNativeKeyDown(keyCode)
            onNativeKeyUp(keyCode)
        }
    }

    private fun toggleInputMode() {
        mouseMode = !mouseMode
        Toast.makeText(
                this,
                if (mouseMode) R.string.input_mode_mouse else R.string.input_mode_links,
                Toast.LENGTH_SHORT,
        ).show()
    }

    private fun isLongPress(event: KeyEvent): Boolean =
            event.eventTime - event.downTime >= ViewConfiguration.getLongPressTimeout()

    private fun performBackAction() {
        if (prefBackButton == PreferencesProvider.BACK_BUTTON_OPEN_MENU) {
            toggleMenu()
        } else {
            // "exit game": SDL3 consumes the back key and forwards it to the
            // game as SDLK_AC_BACK, so finish the activity ourselves.
            finish()
        }
    }

    override fun setOrientationBis(w: Int, h: Int, resizable: Boolean, hint: String) {
        val orientation = when {
            hint.contains("LandscapeRight") && hint.contains("LandscapeLeft") -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            hint.contains("LandscapeRight") -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            hint.contains("LandscapeLeft") -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
            hint.contains("Portrait") && hint.contains("PortraitUpsideDown") -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            hint.contains("Portrait") -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            hint.contains("PortraitUpsideDown") -> ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
            else -> {
                if (!resizable)
                    if (w > h) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    }
                else
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }

        Log.v("SDL", "setOrientation() orientation=$orientation width=$w height=$h resizable=$resizable hint=$hint")
        if (orientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
            mSingleton.requestedOrientation = orientation
        }
    }

    private fun toggleMenu() {
        onNativeKeyDown(KeyEvent.KEYCODE_ESCAPE)
        onNativeKeyUp(KeyEvent.KEYCODE_ESCAPE)
    }

    private fun toggleFrame() {
        onNativeKeyDown(KeyEvent.KEYCODE_TAB)
        onNativeKeyUp(KeyEvent.KEYCODE_TAB)
    }

    private external fun moveCursor(dx: Int, dy: Int, speed: Int)

    private external fun clickCursor(down: Boolean)

    private external fun isTextInputActive(): Boolean

    companion object {
        private const val SPEED_REPEAT_STEP = 4
        private const val MAX_CURSOR_SPEED = 5

        @Volatile
        private var surfaceSize: String? = null

        // This method is called by native instead_launcher.c using JNI.
        @JvmStatic
        fun unlockRotation() {
            mSingleton.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        @JvmStatic
        private fun getScreenSize(): String {
            surfaceSize?.let { return it }
            val display = mSingleton.windowManager.defaultDisplay
            val size = Point()
            display.getSize(size)
            return "${size.x}x${size.y}"
        }
    }

}