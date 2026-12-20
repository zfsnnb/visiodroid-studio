package com.zfsn.visiodroidstudio.ui.editor.database

internal object PublishEligibility {
    data class Claim<P>(val existingProcess: P?)

    inline fun <I, P> claim(
        requestGeneration: Long,
        requestIdentity: I,
        currentGeneration: Long,
        requestedIdentity: I?,
        currentProcess: () -> P?,
    ): Claim<P>? {
        if (currentGeneration != requestGeneration || requestedIdentity != requestIdentity) return null
        return Claim(currentProcess())
    }
}
