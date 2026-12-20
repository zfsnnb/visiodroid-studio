# =============================================================================
#  proguard-rules.pro  ——  VisioDroid Studio 专属混淆规则（完整版）
#  在 build.gradle.kts 的 proguardFiles(...) 中加载
# =============================================================================

# ── R8 全局强混淆参数（DEX 静态保护强度）─────────────────────────────────
# 提高优化轮数与激进度：允许访问权限收紧（public→private）、合并接口、
# 收缩类/字段/方法名。注意：不设 -dontshrink，保证最小化体积。
-optimizationpasses 6
-overloadaggressively
-allowaccessmodification
-mergeinterfacesaggressively
# 混淆字典：使用更难读的命名空间（可选，保持默认 a/b/c 亦可）
# -obfuscationdictionary obfuscation_dict.txt
# 移除源文件行号（仅保留 SourceFile 属性用于崩溃定位）
-renamesourcefileattribute SourceFile

# 保留反射、注解、泛型和崩溃定位所需元数据
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# WebView 通过运行时注解发现 JavaScript 方法。保留方法名、参数描述符及所在类名。
-keepclasseswithmembers,allowoptimization,includedescriptorclasses class * {
    @android.webkit.JavascriptInterface <methods>;
}

# =============================================================================
# BeanShell (bsh) 核心防混淆规则
# =============================================================================
-keep class bsh.** { *; }
-keepclassmembers class bsh.** { *; }
-dontwarn bsh.**
-dontwarn javax.script.**

# =============================================================================
# Janino 3.1.12 动态 Java 编译执行引擎
# Janino SimpleCompiler 通过反射加载编译器内部组件；commons-compiler 为其
# 公共 API 包。JaninoScriptEngine 由 Bridge 反射实例化并持有，必须保留。
# =============================================================================
-keep class org.codehaus.janino.** { *; }
-keep class org.codehaus.commons.compiler.** { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.JaninoScriptEngine { *; }
-dontwarn org.codehaus.janino.**
-dontwarn org.codehaus.commons.compiler.**

# =============================================================================
# dalvik-dx 运行时 dexer：CfTranslator 通过反射访问 dx 内部结构，必须整包保留。
# =============================================================================
-keep class com.android.dx.** { *; }
-dontwarn com.android.dx.**

# =============================================================================
# LuaJ (org.luaj) 核心防混淆规则
# =============================================================================
-keep class org.luaj.** { *; }
-keepclassmembers class org.luaj.** { *; }
-dontwarn org.luaj.**

# =============================================================================
# Mozilla Rhino (org.mozilla.javascript) 核心防混淆规则
# =============================================================================
-keep class org.mozilla.javascript.** { *; }
-keepclassmembers class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-keep class org.mozilla.classfile.** { *; }
-keepclassmembers class org.mozilla.classfile.** { *; }

# =============================================================================
# Google apksig（APK 签名库）
# apksig 通过反射和字符串类名加载内部组件，混淆后会崩溃
# =============================================================================
-keep class com.android.apksig.** { *; }
-keepclassmembers class com.android.apksig.** { *; }
-dontwarn com.android.apksig.**

# =============================================================================
# OkHttp3（网络请求，UserAuthManager 使用）
# =============================================================================
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# =============================================================================
# 项目运行时边界（编辑器、JS Bridge、脚本引擎、插件 API、APK 构建）
# =============================================================================

# Release 广告协调器由 AdsSdkCoordinatorFactory 通过完整类名反射加载。
-keep class com.zfsn.visiodroidstudio.ads.ReleaseHjAdsCoordinator { *; }
-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.AndroidBridge* {
    @android.webkit.JavascriptInterface <methods>;
}

-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.PreviewConsoleBridge {
    @android.webkit.JavascriptInterface <methods>;
}

-keep class com.zfsn.visiodroidstudio.ui.editor.BshScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.BshSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.LuaScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.LuaSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.RhinoScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.RhinoSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.ScriptResult { *; }

# 统一兜底后续新增的 Engine / ScriptEngine / Session，避免扩展后漏配规则。
-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.**ScriptEngine { *; }
-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.**Engine { *; }
-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.**Session { *; }

# Rhino 通过 javaToJS 暴露公开方法；@Keep 是主保护，这里提供规则级兜底。
-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.plugin.PluginAPI { public <methods>; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers,allowoptimization,includedescriptorclasses class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}

# ApkBuilder 用到反射调用证书生成，保留相关类
-keep class com.zfsn.visiodroidstudio.ApkBuilder { *; }
-keep class com.zfsn.visiodroidstudio.ApkBuilder$* { *; }

# Native security bridge uses RegisterNatives.
# 仅保留 native 方法名与签名（JNI 按名绑定），其余方法/字段允许 R8 混淆，
# 防止 DEX 层安全逻辑被一眼定位。类名保留（RegisterNatives 用 FindClass）。
-keep,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.NativeSecurityBridge {
    native <methods>;
}
# RuntimeSecurityGuard / ProtectedBuildBlockedException 无反射依赖，可整体混淆。
-keepclassmembers,allowoptimization,includedescriptorclasses class com.zfsn.visiodroidstudio.ui.editor.node.EmbeddedNodeRuntime {
    native <methods>;
}

# 编辑器主题通过字段名字符串读取这些常量。
-keepclassmembers,allowoptimization class io.github.rosemoe.sora.widget.schemes.EditorColorScheme {
    public static <fields>;
}

# 第一方枚举值会持久化为字符串并通过 valueOf 恢复。
-keepclassmembers,allowoptimization enum com.zfsn.visiodroidstudio.** {
    <fields>;
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# =============================================================================
# Java 安全 / 密码学（ApkBuilder 用到 KeyStore、X509Certificate 等）
# =============================================================================
-keep class java.security.** { *; }
-keep class javax.security.** { *; }
-keep class javax.crypto.** { *; }
-dontwarn sun.security.**
-keep class sun.security.x509.** { *; }

# =============================================================================
# BouncyCastle（Android 系统内置，ApkBuilder 通过反射调用）
# =============================================================================
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# =============================================================================
# Android 通用基础规则
# =============================================================================
# Kotlin 协程
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**

# Ktor JVM 包含 IntelliJ/JDWP 调试探测。Android 没有 java.lang.management，
# Release 中固定关闭该桌面探测路径，并忽略其不可达字节码引用。
-assumevalues class io.ktor.util.debug.IntellijIdeaDebugDetector {
    public final boolean isDebuggerConnected() return false;
}
-dontwarn java.lang.management.**

# Parcelable 序列化
-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}

# 枚举
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Gson（JSON 序列化）
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# Coil（图片加载）
-dontwarn coil.**

# commons-compress（ZIP 操作）
-dontwarn org.apache.commons.compress.**
-keep class org.apache.commons.compress.** { *; }

# =============================================================================
# AndroidJSEngine（Google 官方 V8 沙盒引擎）
# JavaScriptSandbox 通过 AIDL / ServiceConnection 反射加载，混淆后会直接崩溃
# =============================================================================
-keep class androidx.javascriptengine.** { *; }
-keepclassmembers class androidx.javascriptengine.** { *; }
-dontwarn androidx.javascriptengine.**

# Guava ListenableFuture（JavaScriptSandbox.createConnectedInstanceAsync 返回类型）
-keep class com.google.common.util.concurrent.** { *; }
-dontwarn com.google.common.util.concurrent.**
-dontwarn com.google.common.**

# Bundled advertising AARs provide their own consumer ProGuard rules.
# Kuaishou exposes manifest components and dynamically loads implementation classes.
-keep class com.kwad.** { *; }
-dontwarn com.kwad.**

# =============================================================================
# 聚合广告 SDK 整体保留（app/libs/*.aar，仅 releaseImplementation 生效）
#
# 背景：gradle.properties 里 android.enableR8.fullMode=true，R8 会做激进的类合并、
# 重命名与成员裁剪，并默认假定代码中不存在反射。这些 SDK 内部大量使用
# 「字符串类名 + 反射」加载实现类、渠道适配器与 provider，一旦被重命名或裁剪，
# 静态初始化块取不到目标就抛 NullPointerException，表现为启动即崩：
#
#   java.lang.ExceptionInInitializerError
#     at com.hzhj.libs.ej.c.<clinit>
#   Caused by: java.lang.NullPointerException
#     at com.hzhj.libs.i4.a.n
#     at com.hzhj.libs.ii.a.<clinit>
#
# 栈中的单字母类名（ej.c / i4.a / ii.a）即 R8 重命名的产物。上方 com.kwad 规则
# 已按同样思路修过快手一家，这里补齐主 SDK 与其余渠道，避免同类崩溃。
# 广告业务代码本身未作任何改动，此处只加保护、不改行为。
# =============================================================================

# HJ 聚合广告主 SDK（com.hzhj.openads.* 公共 API 与 com.hzhj.libs.* 内部实现）
-keep class com.hzhj.** { *; }
-keepclassmembers class com.hzhj.** { *; }
-dontwarn com.hzhj.**

# WindMill 聚合层（com.mobads.vivatb.WindMillAd / WMNetworkConfig）
-keep class com.mobads.** { *; }
-keepclassmembers class com.mobads.** { *; }
-dontwarn com.mobads.**

# MainServerManager provider 所属包（main manifest 中以 tools:node="remove" 移除组件，
# 但实现类仍被 SDK 反射引用）
-keep class com.byazt.** { *; }
-keepclassmembers class com.byazt.** { *; }
-dontwarn com.byazt.**

# 广点通（GDTFileProvider 在 release manifest 中声明）
-keep class com.qq.e.** { *; }
-keepclassmembers class com.qq.e.** { *; }
-dontwarn com.qq.e.**

# 穿山甲（TTFileProvider 在 release manifest 中声明，TT_PANGOLIN 权限）
-keep class com.bytedance.sdk.** { *; }
-keepclassmembers class com.bytedance.sdk.** { *; }
-dontwarn com.bytedance.sdk.**

# OAID / 设备标识服务（清单中声明 com.asus.msa 组件）
-keep class com.asus.msa.** { *; }
-keep class com.bun.** { *; }
-dontwarn com.asus.msa.**
-dontwarn com.bun.**

# ── 广告 SDK 5.6.1.2.0 新增聚合方与适配层 ─────────────────────────────
# 以下包由新版 SDK 引入，内部大量使用反射、动态代理与 JNI 回调，
# R8 fullMode 下若不 keep 会在运行时抛 ClassNotFoundException / NoSuchMethodError。

# 倍孜（Beizi）
-dontwarn com.beizi.**
-keep class com.beizi.fusion.** { *; }
-keep class com.beizi.ad.** { *; }

# 聚合层适配（hj.* / windmill）
-dontwarn com.hj.**
-keep class com.hj.bz.** { *; }
-keep class com.hj.gdt.** { *; }
-keep class com.hj.ks.** { *; }
-keep class com.hj.sig.** { *; }
-dontwarn com.windmill.**
-keep class com.windmill.** { *; }
-keep interface com.windmill.** { *; }

# Octopus
-dontwarn com.octopus.ad.**
-keep class com.octopus.ad.** { *; }

# 百度联盟
-dontwarn com.baidu.mobads.**
-keep class com.baidu.mobads.** { *; }

# 快手 / 快手联盟
-keep class com.kwai.** { *; }
-keep class com.kwad.** { *; }
-keep class com.kuaishou.weapon.** { *; }
-keep class com.yxcorp.** { *; }
-dontwarn com.kwai.**
-dontwarn com.kwad.**
-dontwarn com.ksad.**

# 穿山甲扩展（安全组件与埋点）
-keep class com.bytedance.embed_dr.** { *; }
-keep class com.bytedance.embedapplog.** { *; }
-keep public interface com.bytedance.sdk.openadsdk.downloadnew.** { *; }
-keep class com.byazt.** { *; }
-keep class com.byakv.** { *; }
-keep class com.byted.** { *; }
-keep class com.volcengine.** { *; }

# OAID 补充（华为 / 三星 / 中兴 / 网易 / 可选适配）
-dontwarn com.huawei.**
-keep class com.huawei.hms.ads.identifier.** { *; }
-keep class com.samsung.android.deviceidservice.** { *; }
-keep class com.zui.opendeviceidlibrary.** { *; }
-keep class XI.** { *; }
-keep class org.json.** { *; }
-keep public class com.netease.nis.sdkwrapper.Utils { public <methods>; }

# 可选聚合方（当前包未内置，保留 dontwarn 以免引用时报错）
-dontwarn com.sigmob.**
-dontwarn com.czhj.**
-dontwarn com.octopus.**
-dontwarn com.meishu.**
-dontwarn aegon.chrome.**

# 上述 SDK 的 JNI 回调、Parcelable CREATOR 与枚举反射入口。
# R8 fullMode 会裁剪未被显式引用的这些成员，SDK 反射访问时即失败。
-keepclasseswithmembernames class com.hzhj.**,com.mobads.**,com.byazt.**,com.qq.e.**,com.bytedance.sdk.** {
    native <methods>;
}
-keepclassmembers class com.hzhj.**,com.mobads.**,com.byazt.**,com.qq.e.**,com.bytedance.sdk.** implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator *;
}
-keepclassmembers enum com.hzhj.**,com.mobads.**,com.byazt.**,com.qq.e.**,com.bytedance.sdk.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# 项目侧的广告协调层：ReleaseHjAdsCoordinator 内的匿名监听器由 SDK 回调，
# 监听器方法名必须与 SDK 编译期签名一致。
-keep class com.zfsn.visiodroidstudio.ads.** { *; }
-keepclassmembers class com.zfsn.visiodroidstudio.ads.** { *; }

# V8ScriptEngine / V8Session
-keep class com.zfsn.visiodroidstudio.ui.editor.V8ScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.V8Session { *; }

# =============================================================================
# mXparser（org.mariuszgromada.math:MathParser.org-mXparser:6.1.1）
# 纯 AST 解析，无反射，但内部通过类名字符串查找函数/常量注册表，
# 混淆后查找失败会导致所有内置函数/常量失效。
# =============================================================================
-keep class org.mariuszgromada.math.mxparser.** { *; }
-keepclassmembers class org.mariuszgromada.math.mxparser.** { *; }
-dontwarn org.mariuszgromada.math.mxparser.**

# MxParserEngine 本身
-keep class com.zfsn.visiodroidstudio.ui.editor.MxParserEngine { *; }

# =============================================================================
# Apache Commons JEXL3（org.apache.commons:commons-jexl3:3.3）
# JEXL3 内部通过反射解析并调用注入对象的方法（JexlArithmetic / Uberspect 机制），
# 混淆后方法名变更会导致所有对 MapContext 注入对象的方法调用失败。
# 同时，JexlEngine / JexlScript / JexlContext 等核心 API 类名必须保留，
# 以保证 JexlBuilder 的服务加载（ServiceLoader）和内部反射正常工作。
# =============================================================================
-keep class org.apache.commons.jexl3.** { *; }
-keepclassmembers class org.apache.commons.jexl3.** { *; }
-dontwarn org.apache.commons.jexl3.**

# commons-jexl3 依赖 commons-logging，保留以避免 ClassNotFoundException
-keep class org.apache.commons.logging.** { *; }
-dontwarn org.apache.commons.logging.**

# JexlScriptEngine / JexlSession 本身（含 PrintHelper 内部类）
-keep class com.zfsn.visiodroidstudio.ui.editor.JexlScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.JexlScriptEngine$* { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.JexlSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.JexlSession$* { *; }

# JEXL3 内部 introspection / internal 包（ServiceLoader 与反射调用路径）
-keepclassmembers class org.apache.commons.jexl3.introspection.** { *; }
-keepclassmembers class org.apache.commons.jexl3.internal.** { *; }

# ── Thymeleaf 模板引擎 ────────────────────────────────────────────────────────

# =============================================================================
# JUEL — Java Unified EL（de.odysseus.juel:juel-impl:2.2.7）
# =============================================================================
# JUEL 通过 ServiceLoader（META-INF/services/javax.el.ExpressionFactory）
# 在运行时动态加载 ExpressionFactoryImpl，R8 静态分析看不到调用链，
# 必须用 -keep 阻止整个类被 shrink/混淆。
# javax.el.* 接口（juel-api）同样须保留，反射时按名称查找。
-keep class de.odysseus.el.** { *; }
-keepclassmembers class de.odysseus.el.** { *; }
-dontwarn de.odysseus.el.**

-keep class javax.el.** { *; }
-keepclassmembers class javax.el.** { *; }
-dontwarn javax.el.**

# Thymeleaf 在运行时通过反射 + ServiceLoader 加载方言、处理器、表达式求值器，
# 若类被 R8 混淆或 shrink，会导致 NoClassDefFoundError / TemplateProcessingException。
-keep class org.thymeleaf.** { *; }
-keepclassmembers class org.thymeleaf.** { *; }
-dontwarn org.thymeleaf.**

# OGNL 表达式引擎（th:* 表达式求值核心，通过反射访问对象属性）
-keep class ognl.** { *; }
-keepclassmembers class ognl.** { *; }
-dontwarn ognl.**

# attoparser HTML/XML DOM 解析器
-keep class org.attoparser.** { *; }
-keepclassmembers class org.attoparser.** { *; }
-dontwarn org.attoparser.**

# unbescape HTML 转义/反转义库
-keep class org.unbescape.** { *; }
-keepclassmembers class org.unbescape.** { *; }
-dontwarn org.unbescape.**

# SLF4J 日志门面（Thymeleaf 使用，nop 实现无实际输出）
-keep class org.slf4j.** { *; }
-dontwarn org.slf4j.**

# ThymeleafScriptEngine（editor 模块，Kotlin object 单例）及其内部类
-keep class com.zfsn.visiodroidstudio.ui.editor.ThymeleafScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.ThymeleafScriptEngine$* { *; }

# ThymeleafSession 及其内部类
-keep class com.zfsn.visiodroidstudio.ui.editor.ThymeleafSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.ThymeleafSession$* { *; }

# ── Javassist（Thymeleaf 传递依赖，Android 不支持 java.lang.Module）────────────
# Thymeleaf → OGNL → Javassist，Javassist 内部引用 Java 9 模块 API，
# Android ART 没有 java.lang.Module，R8 报 Missing class 但实际运行时不会走到该路径。
-dontwarn javassist.**
-keep class javassist.** { *; }
-dontwarn java.lang.Module
# 通用：忽略所有 Java 9+ 模块相关缺失类警告
-dontwarn java.lang.instrument.ClassFileTransformer
-dontwarn sun.misc.SignalHandler

# =============================================================================
# Liqp Liquid 模板引擎（nl.big-o:liqp:0.9.2.3）
# =============================================================================
# Liqp 通过 ANTLR 4 自动生成的 Lexer/Parser 进行词法、语法解析；
# 标签（Tag）/ 过滤器（Filter）的查找以「类名 + SimpleName」形式注册到内部 Map，
# 一旦类名/方法名被 R8 混淆，标签与过滤器全部失效，渲染时抛 RuntimeException。
# 同时 Liqp 通过 ServiceLoader 加载 SPI（liqp.tags.Tag / liqp.filters.Filter），
# 静态分析无法追踪调用链，必须用 -keep 阻止 shrink。
-keep class liqp.** { *; }
-keepclassmembers class liqp.** { *; }
-dontwarn liqp.**

# ANTLR 4 运行时（Liqp 解析器依赖）
# ATN 序列化数据通过反射加载，类被 shrink 会直接 NPE
-keep class org.antlr.v4.runtime.** { *; }
-keepclassmembers class org.antlr.v4.runtime.** { *; }
-dontwarn org.antlr.v4.runtime.**

# Liqp 可选 YAML / JSON 数据源（已在 gradle 中 exclude snakeyaml/jackson-yaml）
# 保险起见仍忽略相关警告，避免 R8 报 Missing class
-dontwarn org.snakeyaml.**
-dontwarn org.yaml.snakeyaml.**
-dontwarn com.fasterxml.jackson.dataformat.yaml.**
# Jackson core / databind（Liqp 内部用于对象 → JSON 字符串过滤器）
-keep class com.fasterxml.jackson.core.** { *; }
-keep class com.fasterxml.jackson.databind.** { *; }
-keep class com.fasterxml.jackson.annotation.** { *; }
-dontwarn com.fasterxml.jackson.**

# LiquidScriptEngine（editor 模块，Kotlin object 单例）及其内部类
-keep class com.zfsn.visiodroidstudio.ui.editor.LiquidScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.LiquidScriptEngine$* { *; }

# LiquidSession 及其内部类
-keep class com.zfsn.visiodroidstudio.ui.editor.LiquidSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.LiquidSession$* { *; }


# =============================================================================
# Apache FreeMarker 模板引擎（org.freemarker:freemarker:2.3.34）
# =============================================================================
-keep class freemarker.** { *; }
-keepclassmembers class freemarker.** { *; }
-dontwarn freemarker.**
-dontwarn java.beans.**

# FreemarkerScriptEngine（Kotlin object 单例）及其内部类
-keep class com.zfsn.visiodroidstudio.ui.editor.FreemarkerScriptEngine { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.FreemarkerScriptEngine$* { *; }

# FreemarkerSession 及其内部类
-keep class com.zfsn.visiodroidstudio.ui.editor.FreemarkerSession { *; }
-keep class com.zfsn.visiodroidstudio.ui.editor.FreemarkerSession$* { *; }

# =============================================================================
# MCP Ktor CIO Server engine + Model Context Protocol SDK
# Android ART 首次加载 Ktor CIO Server 的类时，字节码验证和编译延迟会导致
# LinkageError（如 NoClassDefFoundError）。保留这些类防止 R8 shrink/混淆
# 引发运行时类找不到，配合应用启动时预热降低首次启动失败概率。
# =============================================================================
-keep class io.ktor.** { *; }
-keepclassmembers class io.ktor.** { *; }
-keep class io.modelcontextprotocol.** { *; }
-keepclassmembers class io.modelcontextprotocol.** { *; }

# Kotlin 标准库正则/模板相关类，防止混淆后 Pattern.compile 失败
-keep class kotlin.text.** { *; }
-keepclassmembers class kotlin.text.** { *; }
-keepclassmembers class * {
    public static java.util.regex.Pattern compile(java.lang.String);
}

-dontwarn io.ktor.**
-dontwarn io.modelcontextprotocol.**