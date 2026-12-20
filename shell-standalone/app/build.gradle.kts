plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val vdsMinSdk = providers.gradleProperty("vdsMinSdk").map { it.toInt().coerceIn(26, 36) }.getOrElse(26)
val vdsTargetSdk = providers.gradleProperty("vdsTargetSdk").map { it.toInt().coerceIn(vdsMinSdk, 36) }.getOrElse(28)
val vdsNdkVersion = providers.gradleProperty("vdsNdkVersion").orElse("29.0.14206865").get()
// 统一使用根目录 debug.p12（PKCS12，密码/别名均为 123456）
val vdsSigningStoreFile = rootProject.file("debug.p12")

android {
    namespace  = "com.example.mycompose.shell"
    compileSdk = 36
    ndkVersion = vdsNdkVersion
    defaultConfig {
        applicationId = "com.visiodroid.shell.template"
        minSdk = vdsMinSdk
        targetSdk = vdsTargetSdk
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // 新增：和主项目对齐，开启ART预编译优化支持
        manifestPlaceholders["profileable"] = "true"
    }

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/cpp/Android.mk")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = vdsSigningStoreFile
            storeType = "PKCS12"
            storePassword = "123456"
            keyAlias = "123456"
            keyPassword = "123456"
            // VDS_SIGNING_FLAGS_START
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
            // VDS_SIGNING_FLAGS_END
        }
    }

    buildTypes {
        release {
            // 新增：和主项目对齐的全量优化+签名绑定
            isMinifyEnabled   = true
            isShrinkResources = true
            // 核心优化：开启ART预编译支持，不影响包安全性
            isProfileable = true
            // 关闭调试模式，强制R8全量优化，减少JIT解释执行
            isDebuggable = false
            signingConfig = signingConfigs.getByName("release")
            // 强化Proguard优化级别，最大化静态预编译
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("releaseFast") {
            initWith(getByName("release"))
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            isDebuggable = true
        }
        create("debugOptimized") {
            initWith(getByName("debug"))
            isDebuggable = true
            isMinifyEnabled = false
            isShrinkResources = false
            matchingFallbacks += listOf("debug")
        }
    }
    // VDS_SIGNING_BINDING
    buildTypes.configureEach {
        signingConfig = signingConfigs.getByName("release")
    }

    // 新增：和主项目对齐的bundle配置（ART 内嵌 profile 用）
    bundle {
        language { enableSplit = false }
        density  { enableSplit = false }
        abi      { enableSplit = false }
    }

    splits {
        abi {
            isEnable = false
        }
    }

    buildFeatures {
        compose = true
    }
    compileOptions {
        // 新增：和主项目对齐，开启核心库脱糖支持
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
            // 新增：和主项目对齐的Kotlin编译强优化，减少运行时开销
            freeCompilerArgs.addAll(
                "-Xno-param-assertions",
                "-Xno-call-assertions",
                "-Xno-receiver-assertions",
                "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
                "-opt-in=androidx.compose.animation.ExperimentalAnimationApi"
            )
        }
    }
    // Rhino 包含与 Android 冲突的类，补充主项目的排除规则，避免打包冲突
    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += setOf(
                "**/libvdswebres.so",
                "**/libvdsnode.so",
                "**/libnode.so",
                "**/libc++_shared.so"
            )
        }
        resources {
            excludes += setOf(
                "META-INF/LICENSE.md",
                "META-INF/LICENSE-notice.md",
                "META-INF/NOTICE.md",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/*.kotlin_module"
            )
        }
    }
}
dependencies {
    // ── Compose / AndroidX ────────────────────────────────────────────────────
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    // 新增：和主项目对齐，ART预编译核心依赖（baseline 生效必备）
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // ── ★ 三大脚本引擎 ────────────────────────────────────────────────────────
    // BeanShell 2.0b6 — Java 脚本引擎（VDS.runJava / createSession 等）
    implementation("org.apache-extras.beanshell:bsh:2.0b6")
    // LuaJ 3.0.1 — Lua 5.2 脚本引擎（VDS.runLua / createLuaSession 等）
    // 使用 luaj-jse 变体（包含 JsePlatform.standardGlobals()）
    implementation("org.luaj:luaj-jse:3.0.1")
    // Mozilla Rhino 1.7.15 — JavaScript ES5 脚本引擎（VDS.runRhino / createRhinoSession 等）
    // 解释模式运行（optimizationLevel=-1），无需 DEX 生成，完全兼容 Android
    implementation("org.mozilla:rhino:1.7.15")
    // Janino 3.1.12 — 轻量 Java 编译器/表达式求值引擎（VDS.runCode 内联编译）
    implementation("org.codehaus.janino:janino:3.1.12")
    // dalvik-dx 14.0.0_r21 — 运行时 class → DEX 转换（Janino 动态执行链路）
    // 不使用 com.android.tools:r8，因为把 R8 作为 app 运行时依赖会导致
    // Release 构建期 R8 处理自身 jar 时崩溃（内部 NPE）。
    implementation("com.jakewharton.android.repackaged:dalvik-dx:14.0.0_r21")
    // ── mXparser 数学表达式解析引擎 ──────────────────────────────────────────
    // 纯词法树/AST 算法，零反射，零字节码生成，完全兼容 Android ART
    implementation("org.mariuszgromada.math:MathParser.org-mXparser:6.1.1")
// Chrome V8 沙盒引擎（最新稳定版）
implementation("androidx.javascriptengine:javascriptengine:1.1.0")

// Guava（ListenableFuture 等，最新稳定版）
implementation("com.google.guava:guava:33.6.0-android")

    // ── Debug ─────────────────────────────────────────────────────────────────
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    // 新增：和主项目对齐，核心库脱糖支持
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.4")
        // Apache 官方出品，基于 AST 抽象语法树纯解释执行，语法极像 JS（ES5 子集）
    // 零字节码生成，零 DEX 热加载，完全兼容 Android ART
    implementation("org.apache.commons:commons-jexl3:3.3")
    implementation("commons-logging:commons-logging:1.3.4")
    // ── JUEL（Java Unified EL）表达式引擎 ────────────────────────────────────
    // 标准 Java 统一表达式语言（JSR-341）独立实现，纯 AST 树解析与反射读取，无动态编译
    // juel-api：javax.el.* 接口；juel-impl：ExpressionFactoryImpl 实现；juel-spi：自动服务注册
    implementation("de.odysseus.juel:juel-api:2.2.7")
    implementation("de.odysseus.juel:juel-impl:2.2.7")
    implementation("de.odysseus.juel:juel-spi:2.2.7")
        // ── Thymeleaf HTML 模板引擎 ────────────────────────────────────────────────
    // 纯 Java 字符串 + DOM 树解析，零字节码生成，完全兼容 Android ART
    implementation("org.thymeleaf:thymeleaf:3.1.3.RELEASE") {
        // Javassist 仅用于 Java 9 模块代理，Android ART 不支持 java.lang.Module，
        // 排除后完全不影响 Thymeleaf 字符串/DOM 模板渲染功能。
        exclude(group = "org.javassist", module = "javassist")
    }
    // Thymeleaf 依赖的 OGNL 表达式库（th:* 表达式求值核心）
    implementation("ognl:ognl:3.4.3")
    // Thymeleaf 依赖的 attoparser（HTML/XML DOM 解析器）
    implementation("org.attoparser:attoparser:2.0.7.RELEASE")
    // Thymeleaf 依赖的 unbescape（HTML 转义/反转义）
    implementation("org.unbescape:unbescape:1.1.6.RELEASE")
    // SLF4J（Thymeleaf 日志门面，使用 nop 实现避免引入 logback 等重型依赖）
    implementation("org.slf4j:slf4j-nop:2.0.13")
    // ── Liqp Liquid 模板引擎 ─────────────────────────────────────────────────
    // 纯 Java + ANTLR 词法/语法解析，零字节码生成，完全兼容 Android ART
    // 排除可选依赖：snakeyaml-engine（仅用于 YAML 数据源，模板渲染不需要）、
    //              jackson-dataformat-yaml（同理）。Jackson core 保留供 JSON 渲染使用。
    implementation("nl.big-o:liqp:0.9.2.3") {
        exclude(group = "org.snakeyaml", module = "snakeyaml-engine")
        exclude(group = "com.fasterxml.jackson.dataformat", module = "jackson-dataformat-yaml")
    }
    // ANTLR 4 运行时（Liqp 解析器依赖，显式声明确保版本一致）
    implementation("org.antlr:antlr4-runtime:4.13.2")
    // ── Apache FreeMarker 模板引擎 ────────────────────────────────────────────
    // 纯 Java FTL 解析与渲染，零依赖，零字节码生成，完全兼容 Android ART
    // 支持 ${var}、<#if>/<#list>/<#assign>/<#macro> 指令、内建函数、空值处理等完整 FTL 语法
        // ── Apache FreeMarker 模板引擎（GAE 沙盒版）────────────────────────────────
    // ⚠ 必须用 freemarker-gae 而非 freemarker：
    //   标准版内部 TemplateNodeModel 接口继承了 javax.swing.tree.TreeNode，
    //   Android ART 没有 Swing，类加载时直接抛 NoClassDefFoundError。
    //   freemarker-gae 是官方专为受限 JVM（GAE/Android）裁剪的变体，去掉了全部
    //   Swing/AWT 依赖，FTL 模板渲染功能完整保留，完全兼容 Android ART。
    implementation("org.freemarker:freemarker-gae:2.3.34")
}
