package com.zfsn.visiodroidstudio.ui.expressive

import android.content.Context
import android.widget.Toast as PlatformToast

object Toast {
    const val LENGTH_SHORT: Int = PlatformToast.LENGTH_SHORT
    const val LENGTH_LONG: Int = PlatformToast.LENGTH_LONG

    fun makeText(context: Context, text: CharSequence, duration: Int): PlatformToast {
        return PlatformToast.makeText(context, text, duration)
    }

    fun makeText(context: Context, resId: Int, duration: Int): PlatformToast {
        return PlatformToast.makeText(context, resId, duration)
    }
}
