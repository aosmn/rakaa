package com.rakaa.wear

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.google.android.horologist.compose.layout.AppScaffold
import com.rakaa.wear.navigation.EXTRA_TILE_PRAYER_TYPE
import com.rakaa.wear.navigation.RakaaNavHost
import com.rakaa.wear.session.SessionButtonSignal
import com.rakaa.wear.ui.theme.RakaaTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var sessionButtonSignal: SessionButtonSignal

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RakaaTheme {
                AppScaffold {
                    RakaaNavHost(tilePrayerTypeExtra = intent.getStringExtra(EXTRA_TILE_PRAYER_TYPE))
                }
            }
        }
    }

    /**
     * m4-04, `DESIGN-WEAROS.md` §1 priority 2: the hardware stem button ends a
     * session as a manual override -- the one input touch-lock (m4-02)
     * deliberately doesn't consume, since key events and pointer events are
     * separate systems in Compose/Android.
     *
     * `KEYCODE_STEM_1`/`_2`/`_3` (the customizable side buttons), not
     * `KEYCODE_STEM_PRIMARY` -- that one is the reserved power/app-launcher
     * button and isn't reliably interceptable by a foreground app (`PLAN.md`
     * §6 risk 3: "Samsung reserves some buttons"). A real watch typically has
     * only one physical stem, mapped to whichever of these three codes that
     * model uses; handling all three is what makes this work across devices
     * without per-device configuration. [SessionButtonSignal] relays the
     * press onward -- if no session is running, it's a harmless no-op there.
     */
    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent?,
    ): Boolean {
        if (event?.repeatCount == 0 && keyCode in SESSION_END_KEY_CODES) {
            sessionButtonSignal.onButtonPressed()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private companion object {
        val SESSION_END_KEY_CODES =
            setOf(KeyEvent.KEYCODE_STEM_1, KeyEvent.KEYCODE_STEM_2, KeyEvent.KEYCODE_STEM_3)
    }
}
