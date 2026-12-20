# Add project specific ProGuard rules here.

# ── R8 全局强混淆参数（DEX 静态保护强度，与宿主一致）─────────────────────
-optimizationpasses 6
-overloadaggressively
-allowaccessmodification
-mergeinterfacesaggressively
-renamesourcefileattribute SourceFile

# ── AndroidBridge（JS 接口）────────────────────────────────────────────────────
# 保留 JavaScript Interface 类，防止 R8/ProGuard 混淆后
# WebView.addJavascriptInterface 的方法无法被 JS 调用。
-keepclassmembers class com.example.mycompose.shell.AndroidBridge {
    public *;
}

# 保留反射、注解、泛型和内部类元数据
-keepattributes Signature,RuntimeVisibleAnnotations,RuntimeInvisibleAnnotations,AnnotationDefault,InnerClasses,EnclosingMethod

# 保留所有带 @JavascriptInterface 注解的方法及所在类名
-keepclasseswithmembers,allowoptimization,includedescriptorclasses class * {
    @android.webkit.JavascriptInterface <methods>;
}

# 壳桥接类显式兜底，覆盖 VDSMedia/VDSSensor/VDSNet/VDSSys/VDSUI 等扩展桥。
-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.AndroidBridge* {
    @android.webkit.JavascriptInterface <methods>;
}

# 保留 AppCompatActivity 相关类（防止混淆裁剪）
-keep class androidx.appcompat.app.AppCompatActivity { *; }

# ── BeanShell 引擎 ─────────────────────────────────────────────────────────────
-keep class bsh.** { *; }
-dontwarn bsh.**

# ── Janino 3.1.12 动态 Java 编译执行引擎 ────────────────────────────────────────
# Janino SimpleCompiler 通过反射加载编译器内部组件；commons-compiler 为其公共 API 包。
# JaninoScriptEngine 由 Bridge 反射实例化并持有，必须保留。
-keep class org.codehaus.janino.** { *; }
-keep class org.codehaus.commons.compiler.** { *; }
-keep class com.example.mycompose.shell.JaninoScriptEngine { *; }
-dontwarn org.codehaus.janino.**
-dontwarn org.codehaus.commons.compiler.**

# =============================================================================
# dalvik-dx 运行时 dexer：CfTranslator 通过反射访问 dx 内部结构，必须整包保留。
# =============================================================================
-keep class com.android.dx.** { *; }
-dontwarn com.android.dx.**

# ── LuaJ 引擎 ─────────────────────────────────────────────────────────────────
-keep class org.luaj.** { *; }
-dontwarn org.luaj.**

# ── Mozilla Rhino 引擎 ────────────────────────────────────────────────────────
-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**

# ── LocalServer / ScriptEngine 类 ────────────────────────────────────────────
-keep class com.example.mycompose.shell.LocalServer { *; }
-keep class com.example.mycompose.shell.BshScriptEngine { *; }
-keep class com.example.mycompose.shell.BshSession { *; }
-keep class com.example.mycompose.shell.LuaScriptEngine { *; }
-keep class com.example.mycompose.shell.LuaSession { *; }
-keep class com.example.mycompose.shell.RhinoScriptEngine { *; }
-keep class com.example.mycompose.shell.RhinoSession { *; }
-keep class com.example.mycompose.shell.ScriptResult { *; }

# Keep the JNI bridge class name and native method signatures.
-keep class com.example.mycompose.shell.EmbeddedNodeRuntime { *; }
-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.EmbeddedNodeRuntime {
    native <methods>;
}
-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.NativeWebResources {
    native <methods>;
}
-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.NativeModuleRuntime {
    native <methods>;
}
-keepclasseswithmembernames class * {
    native <methods>;
}

#-keepattributes SourceFile,LineNumberTable
#-renamesourcefileattribute SourceFile
-keep class javax.script.** {*;}
-dontwarn javax.script.**

# ── AndroidJSEngine（Google V8 沙盒引擎） ────────────────────────────────────
# JavaScriptSandbox 通过 AIDL / ServiceConnection 反射加载，混淆后会崩溃
-keep class androidx.javascriptengine.** { *; }
-keepclassmembers class androidx.javascriptengine.** { *; }
-dontwarn androidx.javascriptengine.**

# Guava ListenableFuture（JavaScriptSandbox 返回类型依赖）
-keep class com.google.common.util.concurrent.** { *; }
-dontwarn com.google.common.util.concurrent.**
-dontwarn com.google.common.**

# V8ScriptEngine / V8Session 本身
-keep class com.example.mycompose.shell.V8ScriptEngine { *; }
-keep class com.example.mycompose.shell.V8Session { *; }

# ── mXparser（org.mariuszgromada.math:MathParser.org-mXparser:6.1.1）─────────
# 纯 AST 解析，无反射，但内部通过类名字符串查找函数/常量注册表，
# 混淆后查找失败会导致所有内置函数/常量失效。
-keep class org.mariuszgromada.math.mxparser.** { *; }
-keepclassmembers class org.mariuszgromada.math.mxparser.** { *; }
-dontwarn org.mariuszgromada.math.mxparser.**

# MxParserEngine 本身
-keep class com.example.mycompose.shell.MxParserEngine { *; }

# =============================================================================
# Apache Commons JEXL3（org.apache.commons:commons-jexl3:3.3）
# =============================================================================
# 【修复说明】原规则用 -keepclassmembers，只保留成员但允许 R8 删除整个类（shrinking）。
# 必须改为 -keep，才能同时阻止 shrinking（类被裁掉）和 obfuscation（名称被改掉）。
# JEXL3 内部通过反射 + ServiceLoader 加载 internal/introspection 包的实现类，
# 若这些类被 R8 判定为"不可达"直接删除，运行时就抛 NoClassDefFoundError。
# =============================================================================

# 1. JEXL3 全部公开 API 包（JexlEngine、JexlBuilder、MapContext 等）
-keep class org.apache.commons.jexl3.** { *; }
-keepclassmembers class org.apache.commons.jexl3.** { *; }
-dontwarn org.apache.commons.jexl3.**

# 2. ★ 关键修复：internal 包必须用 -keep（而非 -keepclassmembers）
#    JexlEngine 初始化时通过 ServiceLoader / 反射实例化这些内部类，
#    R8 静态分析看不到调用链，会把整个类 shrink 掉。
-keep class org.apache.commons.jexl3.internal.** { *; }
-keepclassmembers class org.apache.commons.jexl3.internal.** { *; }
-dontwarn org.apache.commons.jexl3.internal.**

# 3. ★ 关键修复：introspection 包同上，Uberspect 机制依赖反射调用注入对象方法
-keep class org.apache.commons.jexl3.introspection.** { *; }
-keepclassmembers class org.apache.commons.jexl3.introspection.** { *; }
-dontwarn org.apache.commons.jexl3.introspection.**

# 4. commons-logging（JEXL3 依赖，缺失会 ClassNotFoundException）
-keep class org.apache.commons.logging.** { *; }
-dontwarn org.apache.commons.logging.**

# 5. JexlScriptEngine（Kotlin object 单例）及其内部类
#    Kotlin object 编译后生成 INSTANCE 字段 + companion，必须保留类本身
-keep class com.example.mycompose.shell.JexlScriptEngine { *; }
-keep class com.example.mycompose.shell.JexlScriptEngine$* { *; }

# 6. JexlSession 及其内部类
-keep class com.example.mycompose.shell.JexlSession { *; }
-keep class com.example.mycompose.shell.JexlSession$* { *; }

# 7. PrintHelper（JexlScriptEngine 的内部类，JEXL 通过反射调用 call() 方法）
#    若被混淆，脚本内 print(...) / println(...) 将静默失败或抛异常
-keep class com.example.mycompose.shell.JexlScriptEngine$PrintHelper { *; }
-keepclassmembers class com.example.mycompose.shell.JexlScriptEngine$PrintHelper {
    public *;
}

# 8. ScriptResult（JexlScriptEngine 返回类型，toJson() 等方法可能经反射调用）
-keep class com.example.mycompose.shell.ScriptResult { *; }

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

# ThymeleafScriptEngine（Kotlin object 单例）及其内部类
-keep class com.example.mycompose.shell.ThymeleafScriptEngine { *; }
-keep class com.example.mycompose.shell.ThymeleafScriptEngine$* { *; }

# ThymeleafSession 及其内部类
-keep class com.example.mycompose.shell.ThymeleafSession { *; }
-keep class com.example.mycompose.shell.ThymeleafSession$* { *; }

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

# LiquidScriptEngine（Kotlin object 单例）及其内部类
-keep class com.example.mycompose.shell.LiquidScriptEngine { *; }
-keep class com.example.mycompose.shell.LiquidScriptEngine$* { *; }

# LiquidSession 及其内部类
-keep class com.example.mycompose.shell.LiquidSession { *; }
-keep class com.example.mycompose.shell.LiquidSession$* { *; }


# =============================================================================
# Apache FreeMarker 模板引擎（org.freemarker:freemarker:2.3.34）
# =============================================================================
# FreeMarker 内部通过反射加载 TemplateLoader / ObjectWrapper / TemplateExceptionHandler
# 等接口实现；Configuration、Template、Environment 三大核心类均有大量反射字段访问。
# StringTemplateLoader 通过内部 Map 管理模板条目，名称被混淆后 getTemplate() 找不到模板。
# 必须用 -keep 阻止整个包被 shrink / obfuscate。
-keep class freemarker.** { *; }
-keepclassmembers class freemarker.** { *; }
-dontwarn freemarker.**

# FreeMarker 依赖 java.beans（BeanWrapper），Android API 26+ 已支持，无需额外处理
# 但 R8 可能对 java.beans.* 报 Missing class，添加 dontwarn 消除警告
-dontwarn java.beans.**

# FreemarkerScriptEngine（Kotlin object 单例）及其内部类
-keep class com.example.mycompose.shell.FreemarkerScriptEngine { *; }
-keep class com.example.mycompose.shell.FreemarkerScriptEngine$* { *; }

# FreemarkerSession 及其内部类
-keep class com.example.mycompose.shell.FreemarkerSession { *; }
-keep class com.example.mycompose.shell.FreemarkerSession$* { *; }

# 预置壳 APK 需要在 Manifest 注入前就保留 ShellApplication：
# 该类仅由运行期 Manifest 的 android:name 引用，R8 静态分析看不到调用点。
-keep class com.example.mycompose.shell.ShellApplication { *; }
