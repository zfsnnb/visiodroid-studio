package com.example.mycompose.shell

import org.json.JSONObject
import org.mariuszgromada.math.mxparser.Argument
import org.mariuszgromada.math.mxparser.Expression
import org.mariuszgromada.math.mxparser.License
import org.mariuszgromada.math.mxparser.mXparser

/**
 * MxParserEngine — mXparser 数学表达式解析引擎（Shell 模块）
 *
 * 原理：纯词法树与 AST 算法解析，零反射，100% 不生成字节码，
 *       完全兼容 Android ART，无需任何 DEX 热加载。
 *
 * 库：org.mariuszgromada.math:MathParser.org-mXparser:6.1.1
 *
 * 特性：
 *   - 支持四则运算、幂运算、三角/双曲函数、对数、统计、矩阵等 500+ 内置函数
 *   - 支持常量 pi、e、[phi] 等；支持自定义参数（变量）
 *   - 每个 Expression 实例独立创建，天然线程安全，无共享可变状态
 *   - 整数结果自动去除 ".0" 后缀；浮点结果保留最多 15 位有效数字
 *
 * JS 调用示例（通过 AndroidBridge）：
 *   // 简单表达式
 *   var r = JSON.parse(VDS.evalMath("2 + 3 * sin(pi)"));
 *   console.log(r.returnValue); // "0"
 *
 *   // 带变量
 *   var r2 = JSON.parse(VDS.evalMathWithArgs("x^2 + y", JSON.stringify({x:3, y:5})));
 *   console.log(r2.returnValue); // "14"
 */
object MxParserEngine {

    init {
        // 声明非商业用途以抑制 mXparser 授权警告输出
        License.iConfirmNonCommercialUse("VisioDroidStudio")
        // 关闭所有控制台打印（授权提示、调试信息等）
        mXparser.consolePrintln(false)
    }

    // ── 公开 API ─────────────────────────────────────────────────────────────

    /**
     * 计算一个纯数学表达式（无变量）。
     *
     * @param expression 表达式字符串，例如 "2+3*sin(pi)" 或 "sqrt(144)/2"
     * @return ScriptResult，result 以字符串存储于 returnValue；
     *         若表达式无效或结果为 NaN 则 success=false 并附 error 说明
     */
    fun evaluate(expression: String): ScriptResult {
        return try {
            val e = Expression(expression)
            val result = e.calculate()
            buildResult(e, result)
        } catch (e: Exception) {
            ScriptResult(
                success     = false,
                output      = "",
                returnValue = "",
                error       = "计算异常 [${e.javaClass.simpleName}]: ${e.message}"
            )
        }
    }

    /**
     * 带自定义变量的表达式计算。
     *
     * @param expression 表达式字符串，例如 "x^2 + y"
     * @param args       变量 Map，key=变量名（合法标识符），value=Double 数值
     * @return ScriptResult
     */
    fun evaluateWithArgs(expression: String, args: Map<String, Double>): ScriptResult {
        return try {
            val argArray = args.map { (k, v) -> Argument(k, v) }.toTypedArray()
            val e = Expression(expression, *argArray)
            val result = e.calculate()
            buildResult(e, result)
        } catch (e: Exception) {
            ScriptResult(
                success     = false,
                output      = "",
                returnValue = "",
                error       = "计算异常 [${e.javaClass.simpleName}]: ${e.message}"
            )
        }
    }

    // ── 内部工具 ─────────────────────────────────────────────────────────────

    /**
     * 根据 calculate() 结果构建 ScriptResult。
     * NaN 触发 checkSyntax() 获取详细错误信息。
     */
    private fun buildResult(e: Expression, result: Double): ScriptResult {
        return if (result.isNaN()) {
            e.checkSyntax()
            val errMsg = e.errorMessage?.trim()?.ifBlank { null }
                ?: "表达式无效或计算结果为 NaN"
            ScriptResult(
                success     = false,
                output      = "",
                returnValue = "",
                error       = "表达式错误: $errMsg"
            )
        } else {
            val formatted = formatDouble(result)
            ScriptResult(
                success     = true,
                output      = formatted,
                returnValue = formatted
            )
        }
    }

    /**
     * 将 Double 格式化为可读字符串：
     *   - 整数值（如 6.0, -3.0）→ "6", "-3"（不带小数点）
     *   - 无穷大 → "Infinity" / "-Infinity"
     *   - 其他浮点 → 保留最多 15 位有效数字，去除末尾多余零
     */
    internal fun formatDouble(value: Double): String {
        if (value.isInfinite()) return if (value > 0) "Infinity" else "-Infinity"
        if (value == Math.floor(value) && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
            return value.toLong().toString()
        }
        // %.15g 确保精度，trimEnd 去冗余尾零
        val s = "%.15g".format(value).trimEnd('0').trimEnd('.')
        return s.ifBlank { "0" }
    }
}
