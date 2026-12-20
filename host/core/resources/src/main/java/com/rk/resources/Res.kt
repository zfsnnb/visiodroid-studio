package com.rk.resources

import android.app.Application
import android.content.Context
import android.graphics.drawable.Drawable
import android.content.res.Configuration
import androidx.core.content.ContextCompat
import kotlinx.coroutines.DelicateCoroutinesApi
import java.util.Locale

typealias drawables = R.drawable

typealias strings = R.string

typealias plurals = R.plurals

@OptIn(DelicateCoroutinesApi::class)
object Res {
    @JvmField var application: Application? = null
}

/** Returns a context whose resource locale is always Simplified Chinese. */
fun Context.withSimplifiedChineseResources(): Context {
    val configuration = Configuration(resources.configuration)
    configuration.setLocale(Locale.SIMPLIFIED_CHINESE)
    return createConfigurationContext(configuration)
}

inline fun Int.getString(context: Context = Res.application!!): String {
    return ContextCompat.getString(context, this)
}

inline fun Int.getFilledString(vararg args: Any?, context: Context = Res.application!!): String {
    return this.getString(context).fillPlaceholders(*args)
}

inline fun String.fillPlaceholders(vararg args: Any?): String {
    return String.format(this, *args)
}

inline fun Int.getDrawable(context: Context = Res.application!!): Drawable? {
    return ContextCompat.getDrawable(context, this)
}

inline fun Int.getQuantityString(quantity: Int, vararg formatArgs: Any?, context: Context = Res.application!!): String {
    return context.resources.getQuantityString(this, quantity, *formatArgs)
}
