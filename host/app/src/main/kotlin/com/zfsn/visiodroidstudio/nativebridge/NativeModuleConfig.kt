package com.zfsn.visiodroidstudio.nativebridge

import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

data class NativeModuleConfigValue(
    val enabled: Boolean,
    val abis: List<String>,
    val language: NativeModuleLanguage,
    val simpleProtectionEnabled: Boolean
)

object NativeModuleConfig {
    val supportedAbis = listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
    const val defaultAbi = "arm64-v8a"

    fun normalizeAbis(values: Collection<String>): List<String> =
        supportedAbis.filter(values::contains).ifEmpty { listOf(defaultAbi) }

    fun readEnabled(json: JSONObject): Boolean = json.optBoolean("nativeModuleEnabled", false)

    fun readLanguage(json: JSONObject): NativeModuleLanguage =
        NativeModuleLanguage.fromName(json.optString("nativeModuleLanguage", ""))

    fun readSimpleProtectionEnabled(json: JSONObject): Boolean =
        readEnabled(json) && json.optBoolean("nativeSimpleProtectionEnabled", false)

    fun readAbis(json: JSONObject): List<String> = normalizeAbis(buildList {
        json.optJSONArray("nativeModuleAbis")?.let { values ->
            for (index in 0 until values.length()) add(values.optString(index))
        }
    })

    fun writeInto(
        json: JSONObject,
        enabled: Boolean,
        abis: Collection<String>,
        simpleProtectionEnabled: Boolean = false,
        language: NativeModuleLanguage = NativeModuleLanguage.C
    ): JSONObject {
        json.put("nativeModuleEnabled", enabled)
        json.put("nativeModuleAbis", JSONArray(normalizeAbis(abis)))
        json.put("nativeSimpleProtectionEnabled", enabled && simpleProtectionEnabled)
        json.put("nativeModuleLanguage", language.name)
        return json
    }

    fun encode(
        enabled: Boolean,
        abis: Collection<String>,
        simpleProtectionEnabled: Boolean = false,
        language: NativeModuleLanguage = NativeModuleLanguage.C
    ): String = buildJsonObject {
        put("nativeModuleEnabled", enabled)
        put("nativeModuleAbis", buildJsonArray {
            normalizeAbis(abis).forEach { add(JsonPrimitive(it)) }
        })
        put("nativeSimpleProtectionEnabled", enabled && simpleProtectionEnabled)
        put("nativeModuleLanguage", language.name)
    }.toString()

    fun decode(content: String): NativeModuleConfigValue {
        val json = runCatching { Json.parseToJsonElement(content) as? JsonObject }.getOrNull()
        val enabled = (json?.get("nativeModuleEnabled") as? JsonPrimitive)?.booleanOrNull ?: false
        val abis = (json?.get("nativeModuleAbis") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.takeIf { value -> value.isString }?.contentOrNull }
            .orEmpty()
        val language = (json?.get("nativeModuleLanguage") as? JsonPrimitive)
            ?.takeIf(JsonPrimitive::isString)
            ?.contentOrNull
        val simpleProtectionEnabled = (json?.get("nativeSimpleProtectionEnabled") as? JsonPrimitive)
            ?.booleanOrNull
            ?: false
        return NativeModuleConfigValue(
            enabled = enabled,
            abis = normalizeAbis(abis),
            language = NativeModuleLanguage.fromName(language),
            simpleProtectionEnabled = enabled && simpleProtectionEnabled
        )
    }

    fun decodeLanguage(content: String): NativeModuleLanguage =
        decode(content).language

    fun ensureProjectFiles(projectDir: File, language: NativeModuleLanguage = NativeModuleLanguage.C) {
        val nativeDir = File(projectDir, "native").apply { mkdirs() }
        File(nativeDir, "vds_native_api.h").takeIf { !it.exists() }?.writeText(apiHeaderSource())
        val sourceName = if (language == NativeModuleLanguage.CPP) "vds_user.cpp" else "vds_user.c"
        File(nativeDir, sourceName).takeIf { !it.exists() }?.writeText(exampleSource(language))
        File(nativeDir, "CMakeLists.txt").writeText(cmakeSource(language))
        File(nativeDir, "README.md").writeText(readmeSource())
    }

    private fun apiHeaderSource(): String = """
        #ifndef VDS_NATIVE_API_H
        #define VDS_NATIVE_API_H

        #ifdef __cplusplus
        extern "C" {
        #endif

        const char *vds_handle(const char *request_json);

        #ifdef __cplusplus
        }
        #endif

        #endif
    """.trimIndent() + "\n"

    private fun exampleSource(language: NativeModuleLanguage): String {
        val includes = if (language == NativeModuleLanguage.CPP) """
            #include "vds_native_api.h"
            #include <cstdio>
            #include <cstring>
            #include <cstdlib>
        """ else """
            #include "vds_native_api.h"
            #include <stdio.h>
            #include <string.h>
            #include <stdlib.h>
        """
        return """
        $includes

        /*
         * VDS C 原生模块示例。固定导出入口 vds_handle：
         *   const char *vds_handle(const char *request_json)
         *
         * 入参和返回值都是 JSON 字符串。返回的指针在下一次调用前必须保持有效，
         * 因此使用 static 缓冲区。支持的 action：
         *   ping               -> {"ok":true,"result":"pong"}
         *   add                -> {"ok":true,"result": <a+b>}
         *   upper              -> {"ok":true,"result": "<大写后的 text>"}
         *   stats              -> {"ok":true,"chars": <n>, "bytes": <n>}
         *   echo (默认)        -> {"ok":true,"echo": <原始请求>}
         *
         * 你可以在此之上自由扩展：调用 SQLite、图像处理、加密算法等 C 库。
         */
        static char response[8192];

        static const char *find_json_string(const char *json, const char *key) {
            static char value[1024];
            char pattern[64];
            snprintf(pattern, sizeof(pattern), "\"%s\":\"", key);
            const char *p = strstr(json, pattern);
            if (!p) return NULL;
            p += strlen(pattern);
            int i = 0;
            while (*p && *p != '"' && i < (int)sizeof(value) - 1) value[i++] = *p++;
            value[i] = '\0';
            return value;
        }

        static long find_json_long(const char *json, const char *key, long fallback) {
            char pattern[64];
            snprintf(pattern, sizeof(pattern), "\"%s\":", key);
            const char *p = strstr(json, pattern);
            if (!p) return fallback;
            p += strlen(pattern);
            while (*p == ' ' || *p == '\t') p++;
            return atol(p);
        }

        const char *vds_handle(const char *request_json) {
            if (!request_json) return "{\"ok\":false,\"error\":{\"code\":\"EMPTY_REQUEST\",\"message\":\"请求为空\"}}";

            const char *action = find_json_string(request_json, "action");
            if (!action) action = "echo";

            if (strcmp(action, "ping") == 0) {
                return "{\"ok\":true,\"result\":\"pong\"}";
            }

            if (strcmp(action, "add") == 0) {
                long a = find_json_long(request_json, "a", 0);
                long b = find_json_long(request_json, "b", 0);
                snprintf(response, sizeof(response), "{\"ok\":true,\"result\":%ld}", a + b);
                return response;
            }

            if (strcmp(action, "upper") == 0) {
                const char *text = find_json_string(request_json, "text");
                if (!text) text = "";
                static char upper[1024];
                int i = 0;
                for (; text[i] && i < (int)sizeof(upper) - 1; i++) {
                    char c = text[i];
                    upper[i] = (c >= 'a' && c <= 'z') ? c - 32 : c;
                }
                upper[i] = '\0';
                snprintf(response, sizeof(response), "{\"ok\":true,\"result\":\"%s\"}", upper);
                return response;
            }

            if (strcmp(action, "stats") == 0) {
                const char *text = find_json_string(request_json, "text");
                if (!text) text = "";
                size_t chars = strlen(text);
                snprintf(response, sizeof(response), "{\"ok\":true,\"chars\":%zu,\"bytes\":%zu}", chars, chars);
                return response;
            }

            snprintf(response, sizeof(response), "{\"ok\":true,\"echo\":%s}", request_json);
            return response;
        }
        """.trimIndent() + "\n"
    }

    private fun cmakeSource(language: NativeModuleLanguage): String {
        val cmakeLanguage = if (language == NativeModuleLanguage.CPP) "CXX" else "C"
        val sourceName = if (language == NativeModuleLanguage.CPP) "vds_user.cpp" else "vds_user.c"
        val cppStandard = if (language == NativeModuleLanguage.CPP) {
            "target_compile_features(vdsuser PRIVATE cxx_std_17)\nset_target_properties(vdsuser PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED YES)"
        } else ""
        return """
        cmake_minimum_required(VERSION 3.22.1)
        project(vdsuser LANGUAGES $cmakeLanguage)
        add_library(vdsuser SHARED $sourceName)
        $cppStandard
        target_compile_options(vdsuser PRIVATE -fvisibility=hidden -fstack-protector-strong -D_FORTIFY_SOURCE=2)
        target_link_options(vdsuser PRIVATE -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack)
        """.trimIndent() + "\n"
    }

    private fun readmeSource(): String = """
        # VDS Native Module

        This module is available only in compiled APK builds. Enable the module, choose C or C++, and select target ABIs in Visual Configuration.

        ## 稳定 C ABI

        ```c
        const char *vds_handle(const char *request_json);
        ```

        Input and output must be JSON objects. The returned text must remain valid until the next call.

        ## Built-in actions

        | action | extra fields            | returns                                         |
        |--------|-------------------------|-------------------------------------------------|
        | ping   | -                       | {"ok":true,"result":"pong"}                      |
        | add    | a, b (numbers)         | {"ok":true,"result": <a+b>}                      |
        | upper  | text (string)          | {"ok":true,"result": "<大写后的文本>"}           |
        | stats  | text (string)          | {"ok":true,"chars": <n>, "bytes": <n>}           |
        | echo   | (default)              | {"ok":true,"echo": <原始请求>}                    |

        ## Page call

        ```js
        const response = await VDSNative.call({ action: "ping" });
        console.log(response);

        const sum = await VDSNative.call({ action: "add", a: 7, b: 35 });

        const upper = await VDSNative.call({ action: "upper", text: "hello world" });
        ```

        `VDSNative.call` works in HTML, JavaScript, PHP-rendered pages, and Node.js-served pages after compiled APK packaging. Editor preview returns a structured availability error.

        ## Extending

        Edit the selected `vds_user.c` or `vds_user.cpp` entry to add your own `action` branch. Language switching preserves both files. You can call C or C++ libraries while keeping the stable C ABI declared by `vds_native_api.h`. Keep responses under 256 KiB and requests under 64 KiB.
    """.trimIndent() + "\n"
}
