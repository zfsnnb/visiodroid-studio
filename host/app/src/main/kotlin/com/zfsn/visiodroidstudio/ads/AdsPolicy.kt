package com.zfsn.visiodroidstudio.ads

import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class AdsPolicy(
    val enabled: Boolean,
    val splashEnabled: Boolean,
    val splashDelaySeconds: Int,
    val interstitialEnabled: Boolean,
    val rewardedEnabled: Boolean,
    val bannerEnabled: Boolean,
    val normalPackagingEnabled: Boolean,
    val compilePackagingEnabled: Boolean,
    val successTriggerCount: Int,
    val cooldownSeconds: Int,
    val developerDisplayName: String,
    val virtualAmountPerReward: String,
    val appId: String,
    val splashId: String,
    val interstitialId: String,
    val rewardedId: String,
    val bannerId: String
) {
    companion object {
        fun safeDefault() = AdsPolicy(
            enabled = false,
            splashEnabled = false,
            splashDelaySeconds = 0,
            interstitialEnabled = false,
            rewardedEnabled = false,
            bannerEnabled = false,
            normalPackagingEnabled = false,
            compilePackagingEnabled = false,
            successTriggerCount = 5,
            cooldownSeconds = 600,
            developerDisplayName = "",
            virtualAmountPerReward = "0.00",
            appId = "",
            splashId = "",
            interstitialId = "",
            rewardedId = "",
            bannerId = ""
        )
    }
}

object AdsPolicyJson {
    fun parse(json: String): AdsPolicy? = runCatching {
        val ads = JsonParser.parseString(json).asJsonObject.getAsJsonObject("ads") ?: return null
        AdsPolicy(
            enabled = ads.boolean("enabled", false),
            splashEnabled = ads.boolean("splashEnabled", false),
            splashDelaySeconds = ads.integer("splashDelaySeconds", 0).coerceIn(0, 30),
            interstitialEnabled = ads.boolean("interstitialEnabled", false),
            rewardedEnabled = ads.boolean("rewardedEnabled", false),
            bannerEnabled = ads.boolean("bannerEnabled", false),
            normalPackagingEnabled = ads.boolean("normalPackagingEnabled", false),
            compilePackagingEnabled = ads.boolean("compilePackagingEnabled", false),
            successTriggerCount = ads.integer("successTriggerCount", 5).coerceIn(1, 100),
            cooldownSeconds = ads.integer("cooldownSeconds", 600).coerceIn(0, 86_400),
            developerDisplayName = ads.text("developerDisplayName").take(80),
            virtualAmountPerReward = ads.text("virtualAmountPerReward").takeIf { it.matches(Regex("\\d{1,6}\\.\\d{2}")) } ?: "0.00",
            appId = ads.id("appId"),
            splashId = ads.id("splash"),
            interstitialId = ads.id("interstitial"),
            rewardedId = ads.id("rewarded"),
            bannerId = ads.id("banner")
        )
    }.getOrNull()

    fun encode(policy: AdsPolicy): String {
        val ads = JsonObject().apply {
            addProperty("enabled", policy.enabled)
            addProperty("splashEnabled", policy.splashEnabled)
            addProperty("splashDelaySeconds", policy.splashDelaySeconds)
            addProperty("interstitialEnabled", policy.interstitialEnabled)
            addProperty("rewardedEnabled", policy.rewardedEnabled)
            addProperty("bannerEnabled", policy.bannerEnabled)
            addProperty("normalPackagingEnabled", policy.normalPackagingEnabled)
            addProperty("compilePackagingEnabled", policy.compilePackagingEnabled)
            addProperty("successTriggerCount", policy.successTriggerCount)
            addProperty("cooldownSeconds", policy.cooldownSeconds)
            addProperty("developerDisplayName", policy.developerDisplayName)
            addProperty("virtualAmountPerReward", policy.virtualAmountPerReward)
            addProperty("appId", policy.appId)
            addProperty("splash", policy.splashId)
            addProperty("interstitial", policy.interstitialId)
            addProperty("rewarded", policy.rewardedId)
            addProperty("banner", policy.bannerId)
        }
        return JsonObject().apply { add("ads", ads) }.toString()
    }

    private fun JsonObject.boolean(name: String, fallback: Boolean) = get(name)?.takeUnless { it.isJsonNull }?.asBoolean ?: fallback
    private fun JsonObject.integer(name: String, fallback: Int) = get(name)?.takeUnless { it.isJsonNull }?.asInt ?: fallback
    private fun JsonObject.text(name: String) = get(name)?.takeUnless { it.isJsonNull }?.asString?.trim().orEmpty()
    private fun JsonObject.id(name: String) = text(name).takeIf { it.matches(Regex("\\d{1,32}")) }.orEmpty()
}

object AdsRewardDecision {
    fun shouldGrant(isReward: Boolean): Boolean = isReward
}
