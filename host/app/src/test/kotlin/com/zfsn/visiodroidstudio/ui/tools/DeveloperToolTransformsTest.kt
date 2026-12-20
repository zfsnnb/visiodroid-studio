package com.zfsn.visiodroidstudio.ui.tools

import java.time.ZoneId
import java.security.KeyPairGenerator
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperToolTransformsTest {
    @Test
    fun formatJsonSupportsObjectsArraysAndPrimitives() {
        assertEquals("{\n  \"name\": \"VDS\"\n}", successValue(formatJson("{\"name\":\"VDS\"}")))
        assertEquals("[\n  1,\n  2\n]", successValue(formatJson("[1,2]")))
        assertEquals("true", successValue(formatJson("true")))
    }

    @Test
    fun minifyJsonRemovesFormattingWhitespace() {
        assertEquals("{\"name\":\"VDS\",\"items\":[1,2]}", successValue(minifyJson("{ \"name\": \"VDS\", \"items\": [1, 2] }")))
    }

    @Test
    fun invalidJsonReturnsReadableError() {
        val result = formatJson("{broken}")
        assertTrue(result is ToolTransformResult.Error)
        assertTrue((result as ToolTransformResult.Error).message.isNotBlank())
    }

    @Test
    fun hexUtf8ConverterRoundTripsTextAndReportsInvalidHex() {
        assertEquals("VisioDroid Studio", successValue(hexToUtf8("566973696f44726f69642053747564696f")))
        assertEquals("566973696f44726f69642053747564696f", successValue(utf8ToHex("VisioDroid Studio")))
        assertEquals(ToolTransformResult.Error("HEX 内容格式无效"), hexToUtf8("GG"))
    }

    @Test
    fun jsonLinesParserReportsTheInvalidLineNumber() {
        assertEquals("{\n  \"id\": 1\n}\n[\n  2\n]", successValue(parseJsonLines("{\"id\":1}\n[2]")))
        assertEquals(ToolTransformResult.Error("第 2 行 JSON 无效"), parseJsonLines("{}\n{broken}"))
    }

    @Test
    fun base64RoundTripPreservesUtf8Text() {
        val source = "VisioDroid 开发工具"
        val encoded = successValue(encodeBase64(source))
        assertEquals(source, successValue(decodeBase64(encoded)))
    }

    @Test
    fun invalidBase64ReturnsReadableError() {
        assertEquals(ToolTransformResult.Error("Base64 内容格式无效"), decodeBase64("%%%"))
    }

    @Test
    fun urlRoundTripPreservesUnicodeAndQueryCharacters() {
        val source = "关键词=安卓 开发&页码=1"
        val encoded = successValue(encodeUrl(source))
        assertEquals("%E5%85%B3%E9%94%AE%E8%AF%8D%3D%E5%AE%89%E5%8D%93+%E5%BC%80%E5%8F%91%26%E9%A1%B5%E7%A0%81%3D1", encoded)
        assertEquals(source, successValue(decodeUrl(encoded)))
    }

    @Test
    fun invalidUrlEncodingReturnsReadableError() {
        assertEquals(ToolTransformResult.Error("URL 编码格式无效"), decodeUrl("%ZZ"))
    }

    @Test
    fun hashesMatchKnownUtf8Vectors() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", successValue(generateHash("abc", HashAlgorithm.MD5)))
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", successValue(generateHash("abc", HashAlgorithm.SHA1)))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", successValue(generateHash("abc", HashAlgorithm.SHA256)))
        assertEquals(128, successValue(generateHash("abc", HashAlgorithm.SHA512)).length)
    }

    @Test
    fun emptyHashInputReturnsReadableError() {
        assertEquals(ToolTransformResult.Error("请输入内容"), generateHash("", HashAlgorithm.SHA256))
    }

    @Test
    fun timestampConvertsSecondsAndMillisecondsInSelectedZone() {
        val utc = ZoneId.of("UTC")
        assertEquals("2023-11-14 22:13:20", successValue(timestampToDateTime("1700000000", TimestampUnit.SECONDS, utc)))
        assertEquals("2023-11-14 22:13:20", successValue(timestampToDateTime("1700000000000", TimestampUnit.MILLISECONDS, utc)))
        assertEquals("1700000000", successValue(dateTimeToTimestamp("2023-11-14 22:13:20", TimestampUnit.SECONDS, utc)))
        assertEquals("1700000000000", successValue(dateTimeToTimestamp("2023-11-14 22:13:20", TimestampUnit.MILLISECONDS, utc)))
    }

    @Test
    fun invalidTimestampAndDateReturnReadableErrors() {
        assertEquals(ToolTransformResult.Error("时间戳格式无效"), timestampToDateTime("abc", TimestampUnit.SECONDS, ZoneId.of("UTC")))
        assertEquals(ToolTransformResult.Error("日期格式应为 yyyy-MM-dd HH:mm:ss"), dateTimeToTimestamp("2026/07/13", TimestampUnit.SECONDS, ZoneId.of("UTC")))
    }

    @Test
    fun uuidGeneratorAppliesCountCaseAndHyphenOptions() {
        val standard = successValue(generateUuids(5, uppercase = false, includeHyphens = true)).lines()
        assertEquals(5, standard.size)
        assertTrue(standard.all { it.matches(Regex("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")) })

        val compact = successValue(generateUuids(2, uppercase = true, includeHyphens = false)).lines()
        assertEquals(2, compact.size)
        assertTrue(compact.all { it.matches(Regex("[0-9A-F]{32}")) })
    }

    @Test
    fun jwtDecoderFormatsHeaderAndPayloadWithoutVerifyingSignature() {
        val token = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxMjMiLCJuYW1lIjoiVkRTIn0.signature"
        val output = successValue(decodeJwt(token))
        assertTrue(output.contains("\"alg\": \"HS256\""))
        assertTrue(output.contains("\"name\": \"VDS\""))
    }

    @Test
    fun regexTesterReportsMatchesAndInvalidPatterns() {
        assertEquals("共 2 个匹配\n1. 12 [1..3)\n2. 345 [5..8)", successValue(testRegex("\\d+", "a12 b345", false)))
        assertEquals(ToolTransformResult.Error("正则表达式格式无效"), testRegex("[", "text", false))
    }

    @Test
    fun colorConverterSupportsHexRgbAndHsl() {
        val output = successValue(convertColor("#336699"))
        assertTrue(output.contains("HEX: #336699"))
        assertTrue(output.contains("RGB: 51, 102, 153"))
        assertTrue(output.contains("HSL: 210°, 50%, 40%"))
        assertEquals(ToolTransformResult.Error("颜色格式无效"), convertColor("hello"))
    }

    @Test
    fun passwordGeneratorHonorsLengthAndCharacterSets() {
        val password = successValue(generatePassword(32, true, true, true, false))
        assertEquals(32, password.length)
        assertTrue(password.any(Char::isUpperCase))
        assertTrue(password.any(Char::isLowerCase))
        assertTrue(password.any(Char::isDigit))
    }

    @Test
    fun textStatisticsCountsUnicodeWordsLinesAndBytes() {
        val output = successValue(textStatistics("Hello 世界\nVDS"))
        assertTrue(output.contains("字符数: 12"))
        assertTrue(output.contains("单词数: 3"))
        assertTrue(output.contains("行数: 2"))
        assertTrue(output.contains("UTF-8 字节数: 16"))
    }

    @Test
    fun unixPermissionCalculatorProducesOctalAndSymbolicModes() {
        assertEquals("八进制: 754\n符号: rwxr-xr--", successValue(calculateUnixPermission(7, 5, 4)))
    }

    @Test
    fun cssGradientGeneratorValidatesColorsAndCreatesLinearGradient() {
        assertEquals(
            "background: linear-gradient(135deg, #336699 0%, #FF6B6B 100%);",
            successValue(generateCssGradient("#336699", "#ff6b6b", 135))
        )
        assertEquals(ToolTransformResult.Error("请输入有效的 6 位 HEX 颜色"), generateCssGradient("red", "#ffffff", 90))
    }

    @Test
    fun cssUnitConverterConvertsPxRemAndEmUsingCustomBase() {
        assertEquals("1rem", successValue(convertCssUnit("16", CssUnit.PX, CssUnit.REM, 16.0)))
        assertEquals("24px", successValue(convertCssUnit("1.5", CssUnit.REM, CssUnit.PX, 16.0)))
        assertEquals("2em", successValue(convertCssUnit("32", CssUnit.PX, CssUnit.EM, 16.0)))
        assertEquals(ToolTransformResult.Error("数值格式无效"), convertCssUnit("abc", CssUnit.PX, CssUnit.REM, 16.0))
        assertEquals(ToolTransformResult.Error("换算结果超出支持范围"), convertCssUnit(Double.MAX_VALUE.toString(), CssUnit.REM, CssUnit.PX, 16.0))
    }

    @Test
    fun xmlFormatterIndentsValidXmlAndRejectsInvalidInput() {
        val output = successValue(formatXml("<root><item id=\"1\">VDS</item></root>"))
        assertTrue(output.contains("<root>"))
        assertTrue(output.contains("  <item id=\"1\">VDS</item>"))
        assertEquals(ToolTransformResult.Error("XML 格式无效"), formatXml("<root>"))
    }

    @Test
    fun radixConverterSupportsCommonBasesAndValidatesDigits() {
        assertEquals("FF", successValue(convertRadix("255", NumberBase.DECIMAL, NumberBase.HEXADECIMAL)))
        assertEquals("11111111", successValue(convertRadix("FF", NumberBase.HEXADECIMAL, NumberBase.BINARY)))
        assertEquals(ToolTransformResult.Error("输入内容不符合二进制格式"), convertRadix("102", NumberBase.BINARY, NumberBase.DECIMAL))
    }

    @Test
    fun stringEscapeRoundTripPreservesControlCharactersAndUnicode() {
        val source = "VDS\n\t\"开发\""
        val escaped = successValue(escapeString(source))
        assertEquals("VDS\\n\\t\\\"开发\\\"", escaped)
        assertEquals(source, successValue(unescapeString(escaped)))
    }

    @Test
    fun caseConverterSupportsDeveloperNamingStyles() {
        assertEquals("visioDroidStudio", successValue(convertTextCase("Visio droid_studio", TextCase.CAMEL)))
        assertEquals("visio_droid_studio", successValue(convertTextCase("VisioDroidStudio", TextCase.SNAKE)))
        assertEquals("VISIO-DROID-STUDIO", successValue(convertTextCase("VisioDroidStudio", TextCase.KEBAB_UPPER)))
    }

    @Test
    fun unicodeConverterHandlesSupplementaryCodePoints() {
        assertEquals("U+4F60 U+0041 U+1F600", successValue(textToUnicodeCodePoints("你A😀")))
        assertEquals("你A😀", successValue(unicodeCodePointsToText("U+4F60 U+0041 U+1F600")))
    }

    @Test
    fun semanticVersionComparatorFollowsPrereleaseRules() {
        assertTrue(successValue(compareSemanticVersions("1.0.0-alpha", "1.0.0")).contains("<"))
        assertTrue(successValue(compareSemanticVersions("2.0.0+one", "2.0.0+two")).contains("="))
        assertTrue(successValue(compareSemanticVersions("999999999999999999999.0.0", "2.0.0")).contains(">"))
        assertTrue(successValue(compareSemanticVersions("1.0.0-999999999999999999999", "1.0.0-1000000000000000000000")).contains("<"))
    }

    @Test
    fun ipv4CidrCalculatorProducesNetworkRange() {
        val output = successValue(calculateIpv4Cidr("192.168.1.10/24"))
        assertTrue(output.contains("子网掩码: 255.255.255.0"))
        assertTrue(output.contains("网络地址: 192.168.1.0"))
        assertTrue(output.contains("广播地址: 192.168.1.255"))
    }

    @Test
    fun textDiffReportsChangedLines() {
        val output = successValue(compareTextLines("a\nb", "a\nB"))
        assertTrue(output.contains("- 2 | b"))
        assertTrue(output.contains("+ 2 | B"))
    }

    @Test
    fun urlAnalyzerReportsCoreComponentsAndDecodedParameters() {
        val output = successValue(analyzeUrl("https://example.com:8443/a/b?q=hello%20world&lang=zh#part"))
        assertTrue(output.contains("协议: https"))
        assertTrue(output.contains("主机: example.com"))
        assertTrue(output.contains("端口: 8443"))
        assertTrue(output.contains("q = hello world"))
    }

    @Test
    fun hmacGeneratorMatchesKnownSha256Vector() {
        assertEquals(
            "9c196e32dc0175f86f4b1cb89289d6619de6bee699e4c378e68309ed97a1a6ab",
            successValue(generateHmac("abc", "key", HmacAlgorithm.SHA256))
        )
    }

    @Test
    fun lineProcessorSortsDeduplicatesAndRemovesEmptyLines() {
        assertEquals("a\na\nb", successValue(sortLines("b\na\na", descending = false)))
        assertEquals("b\na", successValue(deduplicateLines("b\na\nb\na")))
        assertEquals("a\nb", successValue(removeEmptyLines("a\n\n  \nb")))
    }

    @Test
    fun dateCalculatorSupportsDifferenceAndDayShift() {
        assertEquals("相差 9 天", successValue(calculateDateDifference("2026-07-01", "2026-07-10")))
        assertEquals("2026-07-11", successValue(shiftDate("2026-07-01", 10)))
    }

    @Test
    fun certificateInspectorRejectsInvalidPem() {
        assertEquals(ToolTransformResult.Error("证书格式无效"), inspectCertificate("not a certificate"))
    }

    @Test
    fun htmlEntityCodecRoundTripsReservedCharacters() {
        val source = "<div class=\"x\">Tom & Jerry</div>"
        val encoded = successValue(encodeHtmlEntities(source))
        assertEquals("&lt;div class=&quot;x&quot;&gt;Tom &amp; Jerry&lt;/div&gt;", encoded)
        assertEquals(source, successValue(decodeHtmlEntities(encoded)))
        assertEquals("<AA'", successValue(decodeHtmlEntities("&#60;&#x41;&#X41;&apos;")))
    }

    @Test
    fun aesGcmRoundTripRejectsTamperingAndInvalidParameters() {
        val key = Base64.getEncoder().encodeToString(ByteArray(16) { it.toByte() })
        val nonce = Base64.getEncoder().encodeToString(ByteArray(12) { (it + 16).toByte() })
        val encrypted = successValue(encryptAesGcm("本地秘密", key, nonce))

        assertEquals("本地秘密", successValue(decryptAesGcm(encrypted, key, nonce)))

        val tampered = Base64.getDecoder().decode(encrypted).also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        assertEquals(
            ToolTransformResult.Error("解密失败，请检查密文、密钥和 nonce"),
            decryptAesGcm(Base64.getEncoder().encodeToString(tampered), key, nonce)
        )
        assertTrue(encryptAesGcm("text", Base64.getEncoder().encodeToString(ByteArray(15)), nonce) is ToolTransformResult.Error)
        assertTrue(encryptAesGcm("text", key, Base64.getEncoder().encodeToString(ByteArray(11))) is ToolTransformResult.Error)
    }

    @Test
    fun aesGcmNonceGeneratorProducesUniqueTwelveByteValues() {
        val first = Base64.getDecoder().decode(generateAesGcmNonce())
        val second = Base64.getDecoder().decode(generateAesGcmNonce())

        assertEquals(12, first.size)
        assertEquals(12, second.size)
        assertTrue(!first.contentEquals(second))
    }

    @Test
    fun securityTransformsRejectOversizedInputsBeforeCryptography() {
        val oversized = "a".repeat(1_048_577)
        val key = Base64.getEncoder().encodeToString(ByteArray(16))
        val nonce = Base64.getEncoder().encodeToString(ByteArray(12))

        assertTrue(encryptAesGcm(oversized, key, nonce) is ToolTransformResult.Error)
        assertTrue(decryptAesGcm(oversized, key, nonce) is ToolTransformResult.Error)
        assertTrue(derivePbkdf2(oversized, "c2FsdA==", 1, 32) is ToolTransformResult.Error)
        assertTrue(inspectPemKey(oversized) is ToolTransformResult.Error)
        assertTrue(verifyDigest(oversized, "0".repeat(64), HashAlgorithm.SHA256) is ToolTransformResult.Error)
    }

    @Test
    fun pbkdf2MatchesKnownSha256VectorAndEnforcesResourceBounds() {
        val salt = Base64.getEncoder().encodeToString("salt".toByteArray())
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            successValue(derivePbkdf2("password", salt, iterations = 1, outputLengthBytes = 32))
        )
        assertTrue(derivePbkdf2("password", salt, iterations = 1_000_001, outputLengthBytes = 32) is ToolTransformResult.Error)
        assertTrue(derivePbkdf2("password", salt, iterations = 1, outputLengthBytes = 65) is ToolTransformResult.Error)
    }

    @Test
    fun pemInspectorReportsOnlyRsaPublicAndPrivateMetadata() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val publicBody = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pair.public.encoded)
        val privateBody = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(pair.private.encoded)
        val publicPem = "-----BEGIN PUBLIC KEY-----\n$publicBody\n-----END PUBLIC KEY-----"
        val privatePem = "-----BEGIN PRIVATE KEY-----\n$privateBody\n-----END PRIVATE KEY-----"

        val publicInfo = successValue(inspectPemKey(publicPem))
        assertTrue(publicInfo.contains("类型: RSA 公钥"))
        assertTrue(publicInfo.contains("格式: X.509"))
        assertTrue(publicInfo.contains("密钥长度: 2048 位"))

        val privateInfo = successValue(inspectPemKey(privatePem))
        assertTrue(privateInfo.contains("类型: RSA 私钥"))
        assertTrue(privateInfo.contains("格式: PKCS#8"))
        assertTrue(privateInfo.contains("密钥长度: 2048 位"))
        assertTrue(!privateInfo.contains(privateBody.take(32)))
        assertTrue(inspectPemKey("-----BEGIN RSA PRIVATE KEY-----\nAA==\n-----END RSA PRIVATE KEY-----") is ToolTransformResult.Error)
    }

    @Test
    fun digestVerificationIsCaseInsensitiveAndValidatesHexLength() {
        val expected = "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD"
        assertEquals("摘要匹配", successValue(verifyDigest("abc", expected, HashAlgorithm.SHA256)))
        assertEquals("摘要不匹配", successValue(verifyDigest("abd", expected, HashAlgorithm.SHA256)))
        assertTrue(verifyDigest("abc", "abcd", HashAlgorithm.SHA256) is ToolTransformResult.Error)
        assertTrue(verifyDigest("abc", "g".repeat(64), HashAlgorithm.SHA256) is ToolTransformResult.Error)
    }

    @Test
    fun httpHeaderAnalyzerNormalizesNamesAndPreservesRepeatedValues() {
        val output = successValue(analyzeHttpHeaders("content-type: application/json\nX-Trace: one\nx-trace: two"))
        assertTrue(output.contains("Content-Type: application/json"))
        assertTrue(output.contains("X-Trace: one, two"))
        assertTrue(output.contains("共 2 个 Header"))
        assertTrue(analyzeHttpHeaders("broken header") is ToolTransformResult.Error)
    }

    @Test
    fun dotenvAndJsonConversionRoundTripQuotedUnicodeValues() {
        val json = successValue(dotenvToJson("APP_NAME=\"VDS 工具\"\nDEBUG=true\n# comment"))
        assertTrue(json.contains("\"APP_NAME\": \"VDS 工具\""))
        val dotenv = successValue(jsonToDotenv(json))
        assertTrue(dotenv.contains("APP_NAME=\"VDS 工具\""))
        assertTrue(dotenv.contains("DEBUG=true"))
        assertTrue(dotenvToJson("1INVALID=value") is ToolTransformResult.Error)
    }

    @Test
    fun cronNormalizerCompactsValidFiveAndSixFieldExpressions() {
        assertEquals("*/5 * * * 1-5", successValue(normalizeCronFields("  */5   * * *  1-5  ")))
        assertEquals("0 */10 * * * *", successValue(normalizeCronFields("0  */10 * * * *")))
        assertTrue(normalizeCronFields("* * *") is ToolTransformResult.Error)
    }

    @Test
    fun urlPathNormalizerResolvesDotSegmentsAndDuplicateSeparators() {
        assertEquals("/api/v1/users/", successValue(normalizeUrlPath("//api/./v1/temp/../users//")))
        assertEquals("https://example.com/a/c?q=1#result", successValue(normalizeUrlPath("https://example.com//a/b/../c?q=1#result")))
    }

    @Test
    fun cookieParserPreservesValuesAndReportsFlags() {
        assertEquals(
            "session = abc=123\ntheme = dark\nSecure = (flag)\nHttpOnly = (flag)",
            successValue(parseCookieHeader("session=abc=123; theme=dark; Secure; HttpOnly"))
        )
        assertTrue(parseCookieHeader(" ; ") is ToolTransformResult.Error)
    }

    @Test
    fun byteCapacityConverterSupportsRawBytesAndBinaryUnits() {
        val bytes = successValue(convertByteCapacity("1536"))
        assertTrue(bytes.contains("字节: 1536 B"))
        assertTrue(bytes.contains("KiB: 1.5 KiB"))
        assertTrue(successValue(convertByteCapacity("1.5 MiB")).contains("字节: 1572864 B"))
        assertTrue(convertByteCapacity("-1 KB") is ToolTransformResult.Error)
    }

    @Test
    fun userAgentSummaryIdentifiesBrowserSystemAndDevice() {
        val output = successValue(summarizeUserAgent("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"))
        assertTrue(output.contains("浏览器: Chrome 126.0.0.0"))
        assertTrue(output.contains("系统: Android 14"))
        assertTrue(output.contains("设备: 移动设备"))
        assertTrue(summarizeUserAgent("") is ToolTransformResult.Error)
    }

    @Test
    fun jsonPointerSupportsEscapesArraysRootAndErrors() {
        val json = """{"a/b":{"m~n":["zero",{"ok":true}]}}"""
        assertEquals("true", successValue(queryJsonPointer("/a~1b/m~0n/1/ok\n$json")))
        assertEquals(json, successValue(queryJsonPointer("\n$json")))
        assertEquals("1", successValue(queryJsonPointer("/name \n{\"name \":1}")))
        assertTrue(queryJsonPointer("a/b\n$json") is ToolTransformResult.Error)
        assertTrue(queryJsonPointer("/a~2b\n$json") is ToolTransformResult.Error)
        assertEquals(ToolTransformResult.Error("数组索引超出范围：4"), queryJsonPointer("/a~1b/m~0n/4\n$json"))
    }

    @Test
    fun recursiveJsonKeySortProducesStablePrettyOutput() {
        assertEquals(
            "{\n  \"a\": {\n    \"c\": 3,\n    \"d\": 4\n  },\n  \"b\": [\n    {\n      \"x\": 1,\n      \"y\": 2\n    }\n  ]\n}",
            successValue(sortJsonKeys("""{"b":[{"y":2,"x":1}],"a":{"d":4,"c":3}}"""))
        )
        assertTrue(sortJsonKeys("{broken}") is ToolTransformResult.Error)
    }

    @Test
    fun lineEndingToolDetectsAndConvertsAllThreeStyles() {
        assertEquals("LF: 1\nCRLF: 1\nCR: 1\n类型: 混合", successValue(detectLineEndings("a\r\nb\nc\rd")))
        assertEquals("a\nb\nc\nd", successValue(convertLineEndings("a\r\nb\nc\rd", LineEnding.LF)))
        assertEquals("a\r\nb\r\nc\r\nd", successValue(convertLineEndings("a\nb\nc\nd", LineEnding.CRLF)))
        assertEquals("a\rb\rc\rd", successValue(convertLineEndings("a\r\nb\nc\rd", LineEnding.CR)))
        assertTrue(detectLineEndings("single line") is ToolTransformResult.Error)
    }

    @Test
    fun whitespaceVisualizationDistinguishesSpaceTabCrAndLf() {
        assertEquals("a·→b␍␊\nc", successValue(visualizeWhitespace("a \tb\r\nc")))
        assertEquals("\\·\\→\\␍\\␊\\\\", successValue(visualizeWhitespace("·→␍␊\\")))
        assertTrue(visualizeWhitespace("") is ToolTransformResult.Error)
    }

    @Test
    fun textChunkingSupportsCharactersUtf8BytesAndLinesWithValidation() {
        assertEquals("ab\n---\n😀c", successValue(chunkText("ab😀c", ChunkMode.CHARACTERS, 2)))
        assertEquals("你\n---\na\n---\n好", successValue(chunkText("你a好", ChunkMode.UTF8_BYTES, 3)))
        assertEquals("a\nb\n---\nc", successValue(chunkText("a\nb\nc", ChunkMode.LINES, 2)))
        assertTrue(chunkText("abc", ChunkMode.CHARACTERS, 0) is ToolTransformResult.Error)
        assertTrue(chunkText("😀", ChunkMode.UTF8_BYTES, 3) is ToolTransformResult.Error)
    }

    @Test
    fun crc32AndAdler32MatchKnownVectors() {
        assertEquals("cbf43926", successValue(calculateCrc32("123456789")))
        assertEquals("11e60398", successValue(calculateAdler32("Wikipedia")))
        assertTrue(calculateCrc32("") is ToolTransformResult.Error)
        assertTrue(calculateAdler32("") is ToolTransformResult.Error)
    }

    @Test
    fun base64UrlSafeCodecHandlesUtf8AndOptionalPadding() {
        val source = "VDS? 中文"
        val encoded = successValue(encodeBase64UrlSafe(source))
        assertTrue(!encoded.contains('+') && !encoded.contains('/') && !encoded.contains('='))
        assertEquals(source, successValue(decodeBase64UrlSafe(encoded)))
        assertEquals("f", successValue(decodeBase64UrlSafe("Zg==")))
        assertEquals("f", successValue(decodeBase64UrlSafe("Zg")))
        assertTrue(decodeBase64UrlSafe("a") is ToolTransformResult.Error)
        assertTrue(decodeBase64UrlSafe("_w") is ToolTransformResult.Error)
    }

    @Test
    fun markdownEscaperEscapesSpecialCharactersWithoutDoubleEscaping() {
        val source = "# [VDS](url) *ok* + item! | a\\b"
        val escaped = successValue(escapeMarkdown(source))
        assertEquals("\\# \\[VDS\\]\\(url\\) \\*ok\\* \\+ item\\! \\| a\\\\b", escaped)
        assertEquals(escaped, successValue(escapeMarkdown(escaped)))
        assertTrue(escapeMarkdown("") is ToolTransformResult.Error)
    }

    @Test
    fun urlComposerBuildsAndLegalizesComponents() {
        val input = "scheme=https\nhost=example.com\nport=8443\npath=/a b/中文\nquery=q=hello world&lang=zh\nfragment=结果"
        assertEquals(
            "https://example.com:8443/a%20b/%E4%B8%AD%E6%96%87?q=hello%20world&lang=zh#%E7%BB%93%E6%9E%9C",
            successValue(composeUrl(input))
        )
        assertEquals("https://example.com/", successValue(composeUrl("scheme=https\nhost=example.com")))
        assertEquals("https://xn--fsqu00a.xn--0zwm56d/", successValue(composeUrl("scheme=https\nhost=例子.测试")))
        assertEquals("https://[2001:db8::1]/", successValue(composeUrl("scheme=https\nhost=[2001:db8::1]")))
        assertTrue(composeUrl("scheme=https\nhost=example.com\nhost=other.example") is ToolTransformResult.Error)
        assertTrue(composeUrl("scheme=1http\nhost=example.com") is ToolTransformResult.Error)
        assertTrue(composeUrl("scheme=https\nhost=\nport=70000") is ToolTransformResult.Error)
    }

    @Test
    fun base32CodecMatchesRfc4648AndRoundTripsUtf8() {
        assertEquals("MZXW6===", successValue(encodeBase32("foo")))
        assertEquals("foo", successValue(decodeBase32("mzxw6")))
        val source = "VDS 开发工具"
        assertEquals(source, successValue(decodeBase32(successValue(encodeBase32(source)))))
        assertTrue(decodeBase32("MZXW6!") is ToolTransformResult.Error)
    }

    @Test
    fun base58CodecPreservesLeadingZeroBytesAndRejectsAmbiguousCharacters() {
        assertEquals("StV1DL6CwTryKyV", successValue(encodeBase58("hello world")))
        assertEquals("hello world", successValue(decodeBase58("StV1DL6CwTryKyV")))
        assertEquals("1", successValue(encodeBase58("\u0000")))
        assertEquals("\u0000", successValue(decodeBase58("1")))
        assertTrue(decodeBase58("0OIl") is ToolTransformResult.Error)
    }

    @Test
    fun ulidGeneratorProducesSortableCanonicalIdentifiers() {
        val values = successValue(generateUlids(20)).lines()
        assertEquals(20, values.size)
        assertEquals(20, values.toSet().size)
        assertTrue(values.all { it.matches(Regex("[0-9A-HJKMNP-TV-Z]{26}")) })
        assertEquals(values.sorted(), values)
        assertTrue(generateUlids(0) is ToolTransformResult.Error)
        assertTrue(generateUlids(101) is ToolTransformResult.Error)
    }

    @Test
    fun nanoIdGeneratorHonorsCountLengthAndUrlSafeAlphabet() {
        val values = successValue(generateNanoIds(count = 12, length = 24)).lines()
        assertEquals(12, values.size)
        assertEquals(12, values.toSet().size)
        assertTrue(values.all { it.matches(Regex("[A-Za-z0-9_-]{24}")) })
        assertTrue(generateNanoIds(1, 0) is ToolTransformResult.Error)
        assertTrue(generateNanoIds(101, 21) is ToolTransformResult.Error)
    }

    @Test
    fun ipv6ToolCompressesExpandsAndClassifiesWithoutDns() {
        val documentation = successValue(analyzeIpv6("2001:0db8:0000:0000:0000:ff00:0042:8329"))
        assertTrue(documentation.contains("压缩: 2001:db8::ff00:42:8329"))
        assertTrue(documentation.contains("展开: 2001:0db8:0000:0000:0000:ff00:0042:8329"))
        assertTrue(documentation.contains("分类: 文档地址"))
        assertTrue(successValue(analyzeIpv6("::1")).contains("分类: 回环地址"))
        assertTrue(analyzeIpv6("example.com") is ToolTransformResult.Error)
        assertTrue(analyzeIpv6("2001:::1") is ToolTransformResult.Error)
    }

    @Test
    fun timeZoneConverterHandlesNamedZonesAndDst() {
        assertEquals(
            "2026-07-26 20:00:00",
            successValue(convertTimeZone("2026-07-26 12:00:00", "UTC", "Asia/Shanghai"))
        )
        assertEquals(
            "2026-01-15 07:00:00",
            successValue(convertTimeZone("2026-01-15 12:00:00", "UTC", "America/New_York"))
        )
        assertTrue(convertTimeZone("2026/07/26", "UTC", "Asia/Shanghai") is ToolTransformResult.Error)
        assertTrue(convertTimeZone("2026-07-26 12:00:00", "Mars/Base", "UTC") is ToolTransformResult.Error)
    }

    @Test
    fun basicSqlFormatterPreservesLiteralsAndAddsReadableClauses() {
        assertEquals(
            "SELECT id, name\nFROM users\nWHERE name = 'from here'\nAND active = 1\nORDER BY name;",
            successValue(formatSqlBasic("select id,name from users where name='from here' and active=1 order by name;"))
        )
        assertEquals(
            "INSERT INTO logs(id, message)\nVALUES (1, 'select value');",
            successValue(formatSqlBasic("insert into logs(id,message) values(1,'select value');"))
        )
        assertTrue(formatSqlBasic("") is ToolTransformResult.Error)
        assertTrue(formatSqlBasic("select 'unterminated") is ToolTransformResult.Error)
    }

    private fun successValue(result: ToolTransformResult): String {
        assertTrue(result is ToolTransformResult.Success)
        return (result as ToolTransformResult.Success).value
    }
}
