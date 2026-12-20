package com.zfsn.visiodroidstudio.data

/**
 * 屏幕方向枚举
 *
 * 对应 AndroidManifest 中 android:screenOrientation 的合法值。
 * ApkProjectConfig.kt 中通过 `Orientation.values()` 遍历显示选项。
 *
 * 用法：
 *   var selectedOrientation by remember { mutableStateOf(Orientation.AUTO) }
 */
enum class Orientation(
    val displayName: String,
    val description: String,
    /** 写入 AndroidManifest 的属性值 */
    val manifestValue: String
) {
    AUTO(
        displayName   = "自动",
        description   = "跟随系统/传感器自动旋转",
        manifestValue = "unspecified"
    ),
    PORTRAIT(
        displayName   = "竖屏",
        description   = "强制竖向显示",
        manifestValue = "portrait"
    ),
    LANDSCAPE(
        displayName   = "横屏",
        description   = "强制横向显示",
        manifestValue = "landscape"
    ),
    REVERSE_PORTRAIT(
        displayName   = "反转竖屏",
        description   = "倒置竖屏",
        manifestValue = "reversePortrait"
    ),
    REVERSE_LANDSCAPE(
        displayName   = "反转横屏",
        description   = "倒置横屏",
        manifestValue = "reverseLandscape"
    ),
    SENSOR_PORTRAIT(
        displayName   = "传感器竖屏",
        description   = "传感器控制，只允许竖屏方向",
        manifestValue = "sensorPortrait"
    ),
    SENSOR_LANDSCAPE(
        displayName   = "传感器横屏",
        description   = "传感器控制，只允许横屏方向",
        manifestValue = "sensorLandscape"
    );
}
