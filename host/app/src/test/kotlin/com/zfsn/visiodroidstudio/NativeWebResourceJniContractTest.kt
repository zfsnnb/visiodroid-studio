package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 防止 JNI 声明与实现再次不一致：
 * NativeWebResources.kt 里的每个 external fun 都必须在生成的 vdswebres.cpp
 * 中通过 RegisterNatives 注册，模板占位实现也要提供同名符号。
 */
class NativeWebResourceJniContractTest {
    private val root = File(requireNotNull(System.getProperty("user.dir")))
    private val shellMain = File(root, "src/main/assets/shell-source/app/src/main")
    private val nativeWebResources = File(
        shellMain,
        "kotlin/com/example/mycompose/shell/NativeWebResources.kt"
    )
    private val stubCpp = File(shellMain, "cpp/vdswebres.cpp")
    private val generator = File(
        root,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt"
    )

    private fun declaredExternals(): List<String> =
        Regex("""external\s+fun\s+(\w+)\s*\(""")
            .findAll(nativeWebResources.readText())
            .map { it.groupValues[1] }
            .toList()

    private fun generatedRegistrationBody(): String {
        val source = generator.readText()
        val start = source.indexOf("private fun nativeDecryptWebResourcesSource(")
        require(start >= 0) { "未找到 nativeDecryptWebResourcesSource" }
        val end = source.indexOf("private fun ", start + 10)
        return source.substring(start, if (end > start) end else source.length)
    }

    @Test
    fun everyExternalDeclarationIsRegisteredInGeneratedSource() {
        val externals = declaredExternals()
        assertTrue("未解析到 external 声明", externals.isNotEmpty())
        val body = generatedRegistrationBody()

        externals.forEach { name ->
            val camel = name.replaceFirstChar { it.uppercaseChar() }
            assertTrue(
                "生成器缺少方法名混淆：$name",
                body.contains("xorCipherHex(\"$name\"")
            )
            assertTrue(
                "生成器未在 methods[] 中注册：$name",
                Regex("""\{\s*n$camel\s*,""").containsMatchIn(body)
            )
        }
        assertEquals(
            "RegisterNatives 数量必须与 external 声明数量一致",
            externals.size,
            Regex("""methods\[\d+\]\s*=""").findAll(body).count()
        )
        assertTrue(
            body.contains("RegisterNatives(clazz, methods, ${externals.size})")
        )
    }

    @Test
    fun everyExternalDeclarationHasStubSymbol() {
        val cpp = stubCpp.readText()
        declaredExternals().forEach { name ->
            assertTrue(
                "占位实现缺少 JNI 符号：$name",
                cpp.contains("Java_com_example_mycompose_shell_NativeWebResources_${name}(")
            )
        }
    }

    @Test
    fun enabledSignatureIsBoolean() {
        val body = generatedRegistrationBody()
        assertTrue(body.contains("xorCipherHex(\"()Z\""))
        assertTrue(Regex("""nEnabled\s*,\s*sBool""").containsMatchIn(body))
    }
}
