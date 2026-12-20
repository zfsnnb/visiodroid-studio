package com.zfsn.visiodroidstudio

object AndroidPermissionCatalog {
    data class PermissionInfo(
        val name: String,
        val title: String,
        val category: String,
        val description: String
    )

    val permissions: List<String> = listOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.ACCESS_WIFI_STATE",
        "android.permission.CHANGE_WIFI_STATE",
        "android.permission.CHANGE_NETWORK_STATE",
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.VIBRATE",
        "android.permission.WAKE_LOCK",
        "android.permission.FOREGROUND_SERVICE",
        "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
        "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
        "android.permission.FOREGROUND_SERVICE_LOCATION",
        "android.permission.FOREGROUND_SERVICE_CAMERA",
        "android.permission.FOREGROUND_SERVICE_MICROPHONE",
        "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE",
        "android.permission.FOREGROUND_SERVICE_HEALTH",
        "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION",
        "android.permission.FOREGROUND_SERVICE_PHONE_CALL",
        "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING",
        "android.permission.FOREGROUND_SERVICE_SHORT_SERVICE",
        "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
        "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.MANAGE_EXTERNAL_STORAGE",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.MODIFY_AUDIO_SETTINGS",
        "android.permission.ACCESS_MEDIA_LOCATION",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION",
        "android.permission.ACCESS_BACKGROUND_LOCATION",
        "android.permission.ACCESS_LOCATION_EXTRA_COMMANDS",
        "android.permission.NEARBY_WIFI_DEVICES",
        "android.permission.UWB_RANGING",
        "android.permission.READ_PHONE_STATE",
        "android.permission.READ_BASIC_PHONE_STATE",
        "android.permission.READ_PHONE_NUMBERS",
        "android.permission.CALL_PHONE",
        "android.permission.READ_CALL_LOG",
        "android.permission.WRITE_CALL_LOG",
        "android.permission.ADD_VOICEMAIL",
        "android.permission.USE_SIP",
        "android.permission.ANSWER_PHONE_CALLS",
        "android.permission.ACCEPT_HANDOVER",
        "android.permission.READ_CONTACTS",
        "android.permission.WRITE_CONTACTS",
        "android.permission.GET_ACCOUNTS",
        "android.permission.SEND_SMS",
        "android.permission.READ_SMS",
        "android.permission.RECEIVE_SMS",
        "android.permission.RECEIVE_MMS",
        "android.permission.RECEIVE_WAP_PUSH",
        "android.permission.BLUETOOTH",
        "android.permission.BLUETOOTH_ADMIN",
        "android.permission.BLUETOOTH_CONNECT",
        "android.permission.BLUETOOTH_SCAN",
        "android.permission.BLUETOOTH_ADVERTISE",
        "android.permission.NFC",
        "android.permission.NFC_TRANSACTION_EVENT",
        "android.permission.USE_FINGERPRINT",
        "android.permission.USE_BIOMETRIC",
        "android.permission.BODY_SENSORS",
        "android.permission.BODY_SENSORS_BACKGROUND",
        "android.permission.ACTIVITY_RECOGNITION",
        "android.permission.HIGH_SAMPLING_RATE_SENSORS",
        "android.permission.health.READ_HEART_RATE",
        "android.permission.health.READ_STEPS",
        "android.permission.health.READ_DISTANCE",
        "android.permission.health.READ_ACTIVE_CALORIES_BURNED",
        "android.permission.health.READ_TOTAL_CALORIES_BURNED",
        "android.permission.health.READ_SLEEP",
        "android.permission.health.WRITE_HEART_RATE",
        "android.permission.health.WRITE_STEPS",
        "android.permission.health.WRITE_DISTANCE",
        "android.permission.health.WRITE_ACTIVE_CALORIES_BURNED",
        "android.permission.health.WRITE_TOTAL_CALORIES_BURNED",
        "android.permission.health.WRITE_SLEEP",
        "android.permission.REQUEST_INSTALL_PACKAGES",
        "android.permission.REQUEST_DELETE_PACKAGES",
        "android.permission.QUERY_ALL_PACKAGES",
        "android.permission.GET_PACKAGE_SIZE",
        "android.permission.KILL_BACKGROUND_PROCESSES",
        "android.permission.PACKAGE_USAGE_STATS",
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.WRITE_SETTINGS",
        "android.permission.DISABLE_KEYGUARD",
        "android.permission.SET_ALARM",
        "android.permission.SCHEDULE_EXACT_ALARM",
        "android.permission.USE_EXACT_ALARM",
        "android.permission.READ_CALENDAR",
        "android.permission.WRITE_CALENDAR",
        "android.permission.READ_SYNC_SETTINGS",
        "android.permission.WRITE_SYNC_SETTINGS",
        "android.permission.READ_SYNC_STATS",
        "android.permission.BROADCAST_STICKY",
        "android.permission.RECEIVE_BOOT_COMPLETED",
        "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
        "android.permission.TRANSMIT_IR",
        "android.permission.CHANGE_CONFIGURATION",
        "android.permission.EXPAND_STATUS_BAR",
        "android.permission.SET_WALLPAPER",
        "android.permission.SET_WALLPAPER_HINTS",
        "android.permission.ACCESS_NOTIFICATION_POLICY",
        "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
        "android.permission.BIND_ACCESSIBILITY_SERVICE",
        "android.permission.BIND_AUTOFILL_SERVICE",
        "android.permission.BIND_QUICK_SETTINGS_TILE",
        "android.permission.BIND_VPN_SERVICE",
        "android.permission.BIND_WALLPAPER",
        "android.permission.MEDIA_CONTENT_CONTROL",
        "android.permission.CAPTURE_AUDIO_OUTPUT",
        "android.permission.CAPTURE_VIDEO_OUTPUT",
        "android.permission.CAPTURE_SECURE_VIDEO_OUTPUT",
        "android.permission.REORDER_TASKS",
        "android.permission.GET_TASKS",
        "android.permission.REAL_GET_TASKS",
        "android.permission.SET_PROCESS_LIMIT",
        "android.permission.GET_ACCOUNTS_PRIVILEGED",
        "android.permission.AUTHENTICATE_ACCOUNTS",
        "android.permission.MANAGE_ACCOUNTS",
        "android.permission.USE_CREDENTIALS",
        "android.permission.READ_PROFILE",
        "android.permission.WRITE_PROFILE",
        "android.permission.READ_SOCIAL_STREAM",
        "android.permission.WRITE_SOCIAL_STREAM",
        "android.permission.READ_USER_DICTIONARY",
        "android.permission.WRITE_USER_DICTIONARY",
        "android.permission.ACCESS_CHECKIN_PROPERTIES",
        "android.permission.DIAGNOSTIC",
        "android.permission.DUMP",
        "android.permission.READ_LOGS",
        "android.permission.SET_DEBUG_APP",
        "android.permission.SET_ANIMATION_SCALE",
        "android.permission.SET_TIME",
        "android.permission.SET_TIME_ZONE",
        "android.permission.SIGNAL_PERSISTENT_PROCESSES",
        "android.permission.STATUS_BAR",
        "android.permission.UPDATE_DEVICE_STATS",
        "android.permission.WRITE_APN_SETTINGS",
        "android.permission.WRITE_GSERVICES"
    ).distinct().sorted()

    val permissionInfos: List<PermissionInfo> = permissions.map(::describePermission)

    private fun describePermission(permission: String): PermissionInfo {
        val shortName = permission.substringAfterLast('.')
        val category = when {
            permission.startsWith("android.permission.health.") -> "健康与健身"
            shortName.contains("WIFI") || shortName.contains("NETWORK") || shortName.contains("INTERNET") || shortName.contains("NFC") || shortName.contains("BLUETOOTH") || shortName.contains("UWB") -> "网络与连接"
            shortName.contains("STORAGE") || shortName.contains("MEDIA") || shortName.contains("EXTERNAL") -> "文件与媒体"
            shortName.contains("CAMERA") || shortName.contains("AUDIO") || shortName.contains("MICROPHONE") || shortName.contains("RECORD") -> "相机与音频"
            shortName.contains("LOCATION") -> "位置"
            shortName.contains("PHONE") || shortName.contains("CALL") || shortName.contains("SMS") || shortName.contains("CONTACT") || shortName.contains("ACCOUNT") -> "通信与账号"
            shortName.contains("SENSOR") || shortName.contains("ACTIVITY") || shortName.contains("BIOMETRIC") || shortName.contains("FINGERPRINT") -> "生物与传感器"
            shortName.contains("PACKAGE") || shortName.contains("INSTALL") || shortName.contains("TASK") -> "应用管理"
            shortName.contains("SERVICE") || shortName.contains("BOOT") || shortName.contains("WAKE") || shortName.contains("BATTERY") -> "后台保活"
            shortName.contains("SETTING") || shortName.contains("STATUS") || shortName.contains("KEYGUARD") || shortName.contains("WALLPAPER") -> "系统设置"
            else -> "系统能力"
        }
        val title = chinesePermissionTitle(permission, shortName)
        val description = when (permission) {
            "android.permission.INTERNET" -> "访问网络和数据传输"
            "android.permission.ACCESS_NETWORK_STATE" -> "获取网络连接状态"
            "android.permission.ACCESS_WIFI_STATE" -> "获取 Wi-Fi 状态"
            "android.permission.NEARBY_WIFI_DEVICES" -> "发现并连接附近的 Wi-Fi 设备"
            "android.permission.UWB_RANGING" -> "使用超宽带测量附近设备的距离与方向"
            "android.permission.POST_NOTIFICATIONS" -> "发送通知栏消息"
            "android.permission.CAMERA" -> "拍摄照片和视频"
            "android.permission.RECORD_AUDIO" -> "录制音频和语音"
            "android.permission.ACCESS_FINE_LOCATION" -> "获取高精度地理位置"
            "android.permission.ACCESS_COARSE_LOCATION" -> "获取大致地理位置"
            "android.permission.ACCESS_BACKGROUND_LOCATION" -> "在后台获取位置信息"
            "android.permission.READ_EXTERNAL_STORAGE" -> "读取设备外部存储空间"
            "android.permission.WRITE_EXTERNAL_STORAGE" -> "写入设备外部存储空间"
            "android.permission.MANAGE_EXTERNAL_STORAGE" -> "管理所有文件及文件夹"
            "android.permission.READ_MEDIA_IMAGES" -> "访问相册图片"
            "android.permission.READ_MEDIA_VIDEO" -> "访问设备视频"
            "android.permission.READ_MEDIA_AUDIO" -> "访问设备音频"
            "android.permission.REQUEST_INSTALL_PACKAGES" -> "请求安装其他应用"
            "android.permission.SYSTEM_ALERT_WINDOW" -> "显示系统级悬浮窗；属于特殊权限，声明后还需要用户在系统设置中手动开启"
            "android.permission.WAKE_LOCK" -> "阻止设备屏幕休眠或 CPU 睡眠"
            "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" -> "忽略系统电池优化限制"
            "android.permission.FOREGROUND_SERVICE" -> "运行持续可见的前台服务"
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC" -> "运行数据上传、下载和同步任务"
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK" -> "在后台持续播放音频或视频"
            "android.permission.FOREGROUND_SERVICE_LOCATION" -> "以前台服务持续获取位置"
            "android.permission.FOREGROUND_SERVICE_CAMERA" -> "以前台服务持续使用相机"
            "android.permission.FOREGROUND_SERVICE_MICROPHONE" -> "以前台服务持续使用麦克风"
            "android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" -> "以前台服务保持与外部设备连接"
            "android.permission.FOREGROUND_SERVICE_HEALTH" -> "以前台服务持续处理健康与健身数据"
            "android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION" -> "以前台服务录制或共享屏幕内容"
            "android.permission.FOREGROUND_SERVICE_PHONE_CALL" -> "以前台服务维持通话功能"
            "android.permission.FOREGROUND_SERVICE_REMOTE_MESSAGING" -> "以前台服务转发跨设备消息"
            "android.permission.FOREGROUND_SERVICE_SHORT_SERVICE" -> "运行短时且必须尽快完成的前台任务"
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE" -> "运行具有明确特殊用途的前台任务"
            "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED" -> "运行受系统豁免的关键前台任务"
            "android.permission.RECEIVE_BOOT_COMPLETED" -> "设备开机后自动启动"
            "android.permission.READ_PHONE_STATE" -> "读取手机状态和身份识别码"
            "android.permission.READ_BASIC_PHONE_STATE" -> "读取基础通话与网络状态"
            "android.permission.CALL_PHONE" -> "直接拨打电话"
            "android.permission.SEND_SMS" -> "发送短信"
            "android.permission.READ_CONTACTS" -> "读取通讯录联系人"
            "android.permission.BLUETOOTH" -> "连接配对的蓝牙设备"
            "android.permission.USE_FINGERPRINT", "android.permission.USE_BIOMETRIC" -> "使用指纹或面容等生物识别"
            "android.permission.health.READ_HEART_RATE" -> "读取 Health Connect 中的心率记录"
            "android.permission.health.READ_STEPS" -> "读取 Health Connect 中的步数记录"
            "android.permission.health.READ_DISTANCE" -> "读取 Health Connect 中的运动距离"
            "android.permission.health.READ_ACTIVE_CALORIES_BURNED" -> "读取 Health Connect 中的活动消耗热量"
            "android.permission.health.READ_TOTAL_CALORIES_BURNED" -> "读取 Health Connect 中的总消耗热量"
            "android.permission.health.READ_SLEEP" -> "读取 Health Connect 中的睡眠记录"
            "android.permission.health.WRITE_HEART_RATE" -> "向 Health Connect 写入心率记录"
            "android.permission.health.WRITE_STEPS" -> "向 Health Connect 写入步数记录"
            "android.permission.health.WRITE_DISTANCE" -> "向 Health Connect 写入运动距离"
            "android.permission.health.WRITE_ACTIVE_CALORIES_BURNED" -> "向 Health Connect 写入活动消耗热量"
            "android.permission.health.WRITE_TOTAL_CALORIES_BURNED" -> "向 Health Connect 写入总消耗热量"
            "android.permission.health.WRITE_SLEEP" -> "向 Health Connect 写入睡眠记录"
            else -> if (title.any { it in '\u4e00'..'\u9fff' }) "允许应用${title}" else "使用系统能力，具体行为由应用调用"
        }
        return PermissionInfo(permission, title, category, description)
    }

    /** 权限中文名称：优先使用规范中文名，避免权限中心出现大量英文条目。 */
    private fun chinesePermissionTitle(permission: String, shortName: String): String {
        if (permission.startsWith("android.permission.health.")) {
            return when (shortName) {
                "READ_HEART_RATE" -> "读取心率数据"
                "READ_STEPS" -> "读取步数数据"
                "READ_DISTANCE" -> "读取运动距离"
                "READ_ACTIVE_CALORIES_BURNED" -> "读取活动消耗热量"
                "READ_TOTAL_CALORIES_BURNED" -> "读取总消耗热量"
                "READ_SLEEP" -> "读取睡眠数据"
                "WRITE_HEART_RATE" -> "写入心率数据"
                "WRITE_STEPS" -> "写入步数数据"
                "WRITE_DISTANCE" -> "写入运动距离"
                "WRITE_ACTIVE_CALORIES_BURNED" -> "写入活动消耗热量"
                "WRITE_TOTAL_CALORIES_BURNED" -> "写入总消耗热量"
                "WRITE_SLEEP" -> "写入睡眠数据"
                else -> "健康数据权限"
            }
        }
        return when (shortName) {
            "INTERNET" -> "访问网络"
            "ACCESS_NETWORK_STATE" -> "读取网络状态"
            "ACCESS_WIFI_STATE" -> "读取 Wi-Fi 状态"
            "CHANGE_WIFI_STATE" -> "切换 Wi-Fi 状态"
            "CHANGE_NETWORK_STATE" -> "切换网络状态"
            "POST_NOTIFICATIONS" -> "发送通知"
            "VIBRATE" -> "控制振动"
            "WAKE_LOCK" -> "保持设备唤醒"
            "FOREGROUND_SERVICE" -> "运行前台服务"
            "FOREGROUND_SERVICE_DATA_SYNC" -> "前台数据同步"
            "FOREGROUND_SERVICE_MEDIA_PLAYBACK" -> "前台媒体播放"
            "FOREGROUND_SERVICE_LOCATION" -> "前台定位"
            "FOREGROUND_SERVICE_CAMERA" -> "前台使用相机"
            "FOREGROUND_SERVICE_MICROPHONE" -> "前台使用麦克风"
            "FOREGROUND_SERVICE_CONNECTED_DEVICE" -> "前台连接外部设备"
            "FOREGROUND_SERVICE_HEALTH" -> "前台健康服务"
            "FOREGROUND_SERVICE_MEDIA_PROJECTION" -> "前台录屏"
            "FOREGROUND_SERVICE_PHONE_CALL" -> "前台通话"
            "FOREGROUND_SERVICE_REMOTE_MESSAGING" -> "前台远程消息"
            "FOREGROUND_SERVICE_SHORT_SERVICE" -> "前台短时任务"
            "FOREGROUND_SERVICE_SPECIAL_USE" -> "前台特殊用途"
            "FOREGROUND_SERVICE_SYSTEM_EXEMPTED" -> "系统豁免前台服务"
            "READ_EXTERNAL_STORAGE" -> "读取外部存储"
            "WRITE_EXTERNAL_STORAGE" -> "写入外部存储"
            "MANAGE_EXTERNAL_STORAGE" -> "管理所有文件"
            "READ_MEDIA_IMAGES" -> "读取图片"
            "READ_MEDIA_VIDEO" -> "读取视频"
            "READ_MEDIA_AUDIO" -> "读取音频"
            "READ_MEDIA_VISUAL_USER_SELECTED" -> "读取用户选择的图片和视频"
            "CAMERA" -> "使用相机"
            "RECORD_AUDIO" -> "录制音频"
            "MODIFY_AUDIO_SETTINGS" -> "调整音频设置"
            "ACCESS_MEDIA_LOCATION" -> "读取照片位置信息"
            "ACCESS_FINE_LOCATION" -> "精确定位"
            "ACCESS_COARSE_LOCATION" -> "大致定位"
            "ACCESS_BACKGROUND_LOCATION" -> "后台定位"
            "ACCESS_LOCATION_EXTRA_COMMANDS" -> "扩展定位指令"
            "NEARBY_WIFI_DEVICES" -> "发现附近 Wi-Fi 设备"
            "UWB_RANGING" -> "超宽带测距"
            "READ_PHONE_STATE" -> "读取手机状态"
            "READ_BASIC_PHONE_STATE" -> "读取基础手机状态"
            "READ_PHONE_NUMBERS" -> "读取本机号码"
            "CALL_PHONE" -> "拨打电话"
            "READ_CALL_LOG" -> "读取通话记录"
            "WRITE_CALL_LOG" -> "写入通话记录"
            "ADD_VOICEMAIL" -> "添加语音留言"
            "USE_SIP" -> "使用 SIP 通话"
            "ANSWER_PHONE_CALLS" -> "接听电话"
            "ACCEPT_HANDOVER" -> "接续其他应用通话"
            "READ_CONTACTS" -> "读取联系人"
            "WRITE_CONTACTS" -> "修改联系人"
            "GET_ACCOUNTS" -> "获取账号列表"
            "SEND_SMS" -> "发送短信"
            "READ_SMS" -> "读取短信"
            "RECEIVE_SMS" -> "接收短信"
            "RECEIVE_MMS" -> "接收彩信"
            "RECEIVE_WAP_PUSH" -> "接收 WAP 推送"
            "BLUETOOTH" -> "使用蓝牙"
            "BLUETOOTH_ADMIN" -> "管理蓝牙"
            "BLUETOOTH_CONNECT" -> "连接蓝牙设备"
            "BLUETOOTH_SCAN" -> "扫描蓝牙设备"
            "BLUETOOTH_ADVERTISE" -> "蓝牙广播"
            "NFC" -> "使用 NFC"
            "NFC_TRANSACTION_EVENT" -> "NFC 交易事件"
            "USE_FINGERPRINT" -> "使用指纹识别"
            "USE_BIOMETRIC" -> "使用生物识别"
            "BODY_SENSORS" -> "读取身体传感器"
            "BODY_SENSORS_BACKGROUND" -> "后台读取身体传感器"
            "ACTIVITY_RECOGNITION" -> "识别运动状态"
            "HIGH_SAMPLING_RATE_SENSORS" -> "高采样率传感器"
            "REQUEST_INSTALL_PACKAGES" -> "安装应用"
            "REQUEST_DELETE_PACKAGES" -> "卸载应用"
            "QUERY_ALL_PACKAGES" -> "查询已安装应用"
            "GET_PACKAGE_SIZE" -> "获取应用大小"
            "KILL_BACKGROUND_PROCESSES" -> "结束后台进程"
            "PACKAGE_USAGE_STATS" -> "读取应用使用情况"
            "SYSTEM_ALERT_WINDOW" -> "显示悬浮窗"
            "WRITE_SETTINGS" -> "修改系统设置"
            "DISABLE_KEYGUARD" -> "解除锁屏"
            "SET_ALARM" -> "设置闹钟"
            "SCHEDULE_EXACT_ALARM" -> "定时精确闹钟"
            "USE_EXACT_ALARM" -> "使用精确闹钟"
            "READ_CALENDAR" -> "读取日历"
            "WRITE_CALENDAR" -> "写入日历"
            "READ_SYNC_SETTINGS" -> "读取同步设置"
            "WRITE_SYNC_SETTINGS" -> "修改同步设置"
            "READ_SYNC_STATS" -> "读取同步统计"
            "BROADCAST_STICKY" -> "发送黏性广播"
            "RECEIVE_BOOT_COMPLETED" -> "开机自启"
            "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" -> "忽略电池优化"
            "TRANSMIT_IR" -> "红外遥控"
            "CHANGE_CONFIGURATION" -> "修改系统配置"
            "EXPAND_STATUS_BAR" -> "展开状态栏"
            "SET_WALLPAPER" -> "设置壁纸"
            "SET_WALLPAPER_HINTS" -> "调整壁纸尺寸"
            "ACCESS_NOTIFICATION_POLICY" -> "管理勿扰模式"
            "BIND_NOTIFICATION_LISTENER_SERVICE" -> "读取通知栏内容"
            "BIND_ACCESSIBILITY_SERVICE" -> "无障碍服务"
            "BIND_AUTOFILL_SERVICE" -> "自动填充服务"
            "BIND_QUICK_SETTINGS_TILE" -> "快捷设置磁贴"
            "BIND_VPN_SERVICE" -> "VPN 服务"
            "BIND_WALLPAPER" -> "壁纸服务"
            "MEDIA_CONTENT_CONTROL" -> "控制媒体播放"
            "CAPTURE_AUDIO_OUTPUT" -> "捕获系统音频"
            "CAPTURE_VIDEO_OUTPUT" -> "捕获系统视频"
            "CAPTURE_SECURE_VIDEO_OUTPUT" -> "捕获安全视频"
            "REORDER_TASKS" -> "调整任务顺序"
            "GET_TASKS" -> "读取运行任务"
            "REAL_GET_TASKS" -> "读取真实任务列表"
            "SET_PROCESS_LIMIT" -> "限制后台进程"
            "GET_ACCOUNTS_PRIVILEGED" -> "读取系统账号"
            "AUTHENTICATE_ACCOUNTS" -> "账号认证"
            "MANAGE_ACCOUNTS" -> "管理账号"
            "USE_CREDENTIALS" -> "使用账号凭据"
            "READ_PROFILE" -> "读取个人资料"
            "WRITE_PROFILE" -> "修改个人资料"
            "READ_SOCIAL_STREAM" -> "读取社交动态"
            "WRITE_SOCIAL_STREAM" -> "写入社交动态"
            "READ_USER_DICTIONARY" -> "读取用户词典"
            "WRITE_USER_DICTIONARY" -> "修改用户词典"
            "ACCESS_CHECKIN_PROPERTIES" -> "访问签入属性"
            "DIAGNOSTIC" -> "运行诊断"
            "DUMP" -> "导出系统状态"
            "READ_LOGS" -> "读取系统日志"
            "SET_DEBUG_APP" -> "设置调试应用"
            "SET_ANIMATION_SCALE" -> "修改动画速度"
            "SET_TIME" -> "设置系统时间"
            "SET_TIME_ZONE" -> "设置时区"
            "SIGNAL_PERSISTENT_PROCESSES" -> "控制常驻进程"
            "STATUS_BAR" -> "控制系统状态栏"
            "UPDATE_DEVICE_STATS" -> "更新设备统计"
            "WRITE_APN_SETTINGS" -> "修改 APN 设置"
            "WRITE_GSERVICES" -> "修改 Google 服务配置"
            else -> shortName.lowercase().split('_').joinToString(" ") { part ->
                part.replaceFirstChar { char -> char.uppercase() }
            }
        }
    }
}
