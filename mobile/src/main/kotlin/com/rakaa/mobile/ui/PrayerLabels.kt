package com.rakaa.mobile.ui

import androidx.annotation.StringRes
import com.rakaa.mobile.R
import com.rakaa.wear.detection.light.CounterPrayer

@get:StringRes
val CounterPrayer.labelRes: Int
    get() =
        when (this) {
            CounterPrayer.Fajr -> R.string.prayer_fajr
            CounterPrayer.Dhuhr -> R.string.prayer_dhuhr
            CounterPrayer.Asr -> R.string.prayer_asr
            CounterPrayer.Maghrib -> R.string.prayer_maghrib
            CounterPrayer.Isha -> R.string.prayer_isha
            CounterPrayer.Witr -> R.string.prayer_witr
            CounterPrayer.Other -> R.string.prayer_other
        }
