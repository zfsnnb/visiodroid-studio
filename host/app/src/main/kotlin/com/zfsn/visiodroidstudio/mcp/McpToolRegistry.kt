package com.zfsn.visiodroidstudio.mcp

import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.coroutines.CancellationException

object McpToolRegistry {
    val inputFields: Map<String, Set<String>> = linkedMapOf(
        "project_info" to emptySet(),
        "list_files" to setOf("path", "depth", "maxResults"),
        "read_file" to setOf("path", "startLine", "endLine"),
        "write_file" to setOf("path", "content", "expectedVersion"),
        "create_directory" to setOf("path"),
        "move_path" to setOf("source", "destination"),
        "search_text" to setOf("query", "path", "glob", "maxResults"),
        "file_info" to setOf("path"),
        "apply_patch" to setOf("path", "context", "replacement", "expectedVersion"),
        "list_project_diagnostics" to emptySet(),
        "list_directory" to setOf("path", "maxResults"),
        "search_paths" to setOf("pattern", "path", "maxResults"),
        "read_files" to setOf("paths"),
        "file_hash" to setOf("path"),
        "text_stats" to setOf("path"),
        "directory_tree" to setOf("path", "depth", "maxResults"),
        "project_config_summary" to emptySet(),
        "copy_file" to setOf("source", "destination"),
        "batch_patch" to setOf("patches"),
        "create_directories" to setOf("paths"),
        "write_template" to setOf("path", "template", "variables"),
        "read_file_head_tail" to setOf("path", "headLines", "tailLines"),
        "read_file_range" to setOf("path", "startLine", "endLine"),
        "compare_files" to setOf("leftPath", "rightPath"),
        "list_recent_files" to setOf("path", "sinceEpochMillis", "maxResults"),
        "search_definitions" to setOf("name", "path", "maxResults"),
        "read_json" to setOf("path"),
        "write_json" to setOf("path", "value", "expectedVersion"),
        "batch_read_ranges" to setOf("ranges"),
        "project_dependency_summary" to emptySet(),
        "replace_text" to setOf("path", "oldText", "newText", "expectedVersion"),
        "delete_path" to setOf("path", "recursive", "expectedVersion")
    )
    val requiredFields: Map<String, Set<String>> = linkedMapOf(
        "project_info" to emptySet(),
        "list_files" to emptySet(),
        "read_file" to setOf("path"),
        "write_file" to setOf("path", "content"),
        "create_directory" to setOf("path"),
        "move_path" to setOf("source", "destination"),
        "search_text" to setOf("query"),
        "file_info" to setOf("path"),
        "apply_patch" to setOf("path", "context", "replacement", "expectedVersion"),
        "list_project_diagnostics" to emptySet(),
        "list_directory" to emptySet(),
        "search_paths" to setOf("pattern"),
        "read_files" to setOf("paths"),
        "file_hash" to setOf("path"),
        "text_stats" to setOf("path"),
        "directory_tree" to emptySet(),
        "project_config_summary" to emptySet(),
        "copy_file" to setOf("source", "destination"),
        "batch_patch" to setOf("patches"),
        "create_directories" to setOf("paths"),
        "write_template" to setOf("path", "template", "variables"),
        "read_file_head_tail" to setOf("path", "headLines", "tailLines"),
        "read_file_range" to setOf("path", "startLine", "endLine"),
        "compare_files" to setOf("leftPath", "rightPath"),
        "list_recent_files" to setOf("sinceEpochMillis"),
        "search_definitions" to setOf("name"),
        "read_json" to setOf("path"),
        "write_json" to setOf("path", "value"),
        "batch_read_ranges" to setOf("ranges"),
        "project_dependency_summary" to emptySet(),
        "replace_text" to setOf("path", "oldText", "newText", "expectedVersion"),
        "delete_path" to setOf("path")
    )
    val toolNames: Set<String> = requiredFields.keys

    fun register(server: Server, workspace: McpProjectWorkspace) {
        server.addTool(name = "project_info", description = "获取当前授权 VDS 项目信息", inputSchema = schema(emptySet())) {
            toolCall {
                it.arguments.requireOnly(inputFields.getValue("project_info"))
                buildJsonObject {
                    put("name", workspace.root.name)
                    put("root", ".")
                    put("readOnly", false)
                }
            }
        }
        server.addTool(
            name = "list_files",
            description = "列出授权项目内的文件",
            inputSchema = schema(inputFields.getValue("list_files"), integerFields = setOf("depth", "maxResults"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("list_files"))
                val result = workspace.listFiles(
                    request.arguments.string("path").orEmpty(),
                    request.arguments.integer("depth") ?: Int.MAX_VALUE,
                    request.arguments.integer("maxResults") ?: 2_000
                )
                buildJsonObject {
                    put("truncated", result.truncated)
                    put("files", JsonArray(result.entries.map { entry ->
                        buildJsonObject {
                            put("path", entry.path)
                            put("size", entry.size)
                            put("modifiedAt", entry.modifiedAtEpochMillis)
                        }
                    }))
                }
            }
        }
        server.addTool(
            name = "read_file",
            description = "读取授权项目内的 UTF-8 文本文件并返回版本摘要",
            inputSchema = schema(inputFields.getValue("read_file"), requiredFields.getValue("read_file"), setOf("startLine", "endLine"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("read_file"))
                val result = workspace.readFile(
                    request.arguments.requiredString("path"),
                    request.arguments.integer("startLine"),
                    request.arguments.integer("endLine")
                )
                buildJsonObject {
                    put("path", result.path)
                    put("content", result.content)
                    put("version", result.version)
                    put("size", result.size)
                    put("truncated", result.truncated)
                }
            }
        }
        server.addTool(
            name = "write_file",
            description = "原子写入 UTF-8 文本；覆盖文件时需传入当前版本摘要",
            inputSchema = schema("path", "content", "expectedVersion", required = requiredFields.getValue("write_file"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("write_file"))
                val result = workspace.writeFile(
                    request.arguments.requiredString("path"),
                    request.arguments.requiredString("content"),
                    request.arguments.string("expectedVersion")
                )
                buildJsonObject {
                    put("path", result.path)
                    put("version", result.version)
                }
            }
        }
        server.addTool(
            name = "create_directory",
            description = "在授权项目内创建目录",
            inputSchema = schema("path", required = requiredFields.getValue("create_directory"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("create_directory"))
                buildJsonObject { put("path", workspace.createDirectory(request.arguments.requiredString("path"))) }
            }
        }
        server.addTool(
            name = "move_path",
            description = "在授权项目内移动文件或目录",
            inputSchema = schema("source", "destination", required = requiredFields.getValue("move_path"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("move_path"))
                buildJsonObject {
                    put("path", workspace.movePath(
                        request.arguments.requiredString("source"),
                        request.arguments.requiredString("destination")
                    ))
                }
            }
        }
        server.addTool(
            name = "search_text",
            description = "搜索授权项目内的 UTF-8 文本文件",
            inputSchema = schema(inputFields.getValue("search_text"), requiredFields.getValue("search_text"), setOf("maxResults"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("search_text"))
                val result = workspace.searchText(
                    request.arguments.requiredString("query"),
                    request.arguments.string("path").orEmpty(),
                    request.arguments.string("glob"),
                    request.arguments.integer("maxResults") ?: 200
                )
                buildJsonObject {
                    put("truncated", result.truncated)
                    put("matches", JsonArray(result.matches.map { match ->
                        buildJsonObject {
                            put("path", match.path)
                            put("line", match.line)
                            put("preview", match.preview)
                        }
                    }))
                }
            }
        }
        server.addTool(
            name = "file_info",
            description = "获取授权项目内文件或目录的信息",
            inputSchema = schema("path", required = requiredFields.getValue("file_info"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("file_info"))
                val info = workspace.fileInfo(request.arguments.requiredString("path"))
                buildJsonObject {
                    put("path", info.path)
                    put("type", info.type)
                    put("size", info.size)
                    put("modifiedAt", info.modifiedAtEpochMillis)
                }
            }
        }
        server.addTool(
            name = "apply_patch",
            description = "按版本和上下文校验后原子修改文本文件",
            inputSchema = schema(
                "path", "context", "replacement", "expectedVersion",
                required = requiredFields.getValue("apply_patch")
            )
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("apply_patch"))
                val result = workspace.applyPatch(
                    request.arguments.requiredString("path"),
                    request.arguments.requiredString("context"),
                    request.arguments.requiredString("replacement"),
                    request.arguments.requiredString("expectedVersion")
                )
                buildJsonObject {
                    put("path", result.path)
                    put("version", result.version)
                    put("replacements", result.replacements)
                }
            }
        }
        server.addTool(name = "list_project_diagnostics", description = "列出授权项目的结构诊断", inputSchema = schema(emptySet())) {
            toolCall {
                it.arguments.requireOnly(inputFields.getValue("list_project_diagnostics"))
                buildJsonObject {
                    put("diagnostics", JsonArray(workspace.projectDiagnostics().map { diagnostic ->
                        buildJsonObject {
                            put("code", diagnostic.code)
                            put("message", diagnostic.message)
                            diagnostic.path?.let { put("path", it) }
                        }
                    }))
                }
            }
        }
        server.addTool(
            name = "list_directory",
            description = "只读列出授权项目内目录的直接子项",
            inputSchema = schema(inputFields.getValue("list_directory"), integerFields = setOf("maxResults"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("list_directory"))
                val result = workspace.listDirectory(request.arguments.string("path").orEmpty(), request.arguments.integer("maxResults") ?: 2_000)
                buildJsonObject {
                    put("truncated", result.truncated)
                    put("entries", JsonArray(result.entries.map { entry -> buildJsonObject {
                        put("path", entry.path); put("size", entry.size); put("modifiedAt", entry.modifiedAtEpochMillis)
                    } }))
                }
            }
        }
        server.addTool(
            name = "search_paths",
            description = "按 glob 只读搜索授权项目路径",
            inputSchema = schema(inputFields.getValue("search_paths"), requiredFields.getValue("search_paths"), setOf("maxResults"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("search_paths"))
                val result = workspace.searchPaths(
                    request.arguments.requiredString("pattern"), request.arguments.string("path").orEmpty(),
                    request.arguments.integer("maxResults") ?: 200
                )
                buildJsonObject { put("truncated", result.truncated); put("matches", JsonArray(result.matches.map(::JsonPrimitive))) }
            }
        }
        server.addTool(
            name = "read_files",
            description = "只读批量读取最多 20 个 UTF-8 文件，总量最多 2 MiB",
            inputSchema = schema(inputFields.getValue("read_files"), requiredFields.getValue("read_files"), arrayFields = setOf("paths"))
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("read_files"))
                val result = workspace.readFiles(request.arguments.stringList("paths"))
                buildJsonObject {
                    put("totalBytes", result.totalBytes)
                    put("truncated", result.truncated)
                    put("budgetBytes", result.budgetBytes)
                    put("remainingBytes", result.remainingBytes)
                    put("files", JsonArray(result.files.map { item -> buildJsonObject {
                        put("path", item.path); put("success", item.success)
                        item.content?.let { put("content", it) }; item.version?.let { put("version", it) }
                        item.size?.let { put("size", it) }; item.truncated?.let { put("truncated", it) }
                        item.error?.let { put("error", it) }
                    } }))
                }
            }
        }
        server.addTool(name = "file_hash", description = "流式计算最大 16 MiB 普通文件的固定 SHA-256", inputSchema = schema("path", required = requiredFields.getValue("file_hash"))) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("file_hash"))
                workspace.fileHash(request.arguments.requiredString("path")).let { buildJsonObject {
                put("path", it.path); put("algorithm", it.algorithm); put("hash", it.hash); put("size", it.size)
            } } }
        }
        server.addTool(name = "text_stats", description = "统计 UTF-8 文本的行、词、字符和字节数", inputSchema = schema("path", required = requiredFields.getValue("text_stats"))) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("text_stats"))
                workspace.textStats(request.arguments.requiredString("path")).let { buildJsonObject {
                put("path", it.path); put("lines", it.lines); put("words", it.words); put("characters", it.characters); put("bytes", it.bytes)
            } } }
        }
        server.addTool(
            name = "directory_tree", description = "生成有深度和条目预算的只读目录树",
            inputSchema = schema(inputFields.getValue("directory_tree"), integerFields = setOf("depth", "maxResults"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("directory_tree"))
            workspace.directoryTree(request.arguments.string("path").orEmpty(), request.arguments.integer("depth") ?: 4, request.arguments.integer("maxResults") ?: 2_000).let {
                buildJsonObject { put("tree", it.tree); put("truncated", it.truncated) }
            }
        } }
        server.addTool(name = "project_config_summary", description = "只读汇总常见项目配置", inputSchema = schema(emptySet())) {
            toolCall {
                it.arguments.requireOnly(inputFields.getValue("project_config_summary"))
                workspace.projectConfigSummary().let { summary -> buildJsonObject {
                summary.projectName?.let { put("projectName", it) }
                put("projectType", summary.projectType)
                put("configFiles", JsonArray(summary.configFiles.map(::JsonPrimitive)))
                put("entryPoints", JsonArray(summary.entryPoints.map(::JsonPrimitive)))
            } } }
        }
        server.addTool(name = "copy_file", description = "复制普通文件到尚不存在的项目内目标", inputSchema = schema("source", "destination", required = requiredFields.getValue("copy_file"))) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("copy_file"))
                buildJsonObject { put("path", workspace.copyFile(request.arguments.requiredString("source"), request.arguments.requiredString("destination"))) }
            }
        }
        server.addTool(
            name = "batch_patch", description = "预验证最多 10 项版本和上下文后逐文件原子提交；失败时补偿恢复整批文件",
            inputSchema = patchSchema()
        ) { request ->
            toolCall {
                request.arguments.requireOnly(inputFields.getValue("batch_patch"))
                val result = workspace.batchPatch(request.arguments.patchItems())
                buildJsonObject { put("files", JsonArray(result.files.map { item -> buildJsonObject {
                    put("path", item.path); put("version", item.version); put("replacements", item.replacements)
                } })) }
            }
        }
        server.addTool(
            name = "create_directories", description = "批量创建最多 20 个项目内目录",
            inputSchema = schema(inputFields.getValue("create_directories"), requiredFields.getValue("create_directories"), arrayFields = setOf("paths"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("create_directories"))
            buildJsonObject { put("paths", JsonArray(workspace.createDirectories(request.arguments.stringList("paths")).map(::JsonPrimitive))) }
        } }
        server.addTool(
            name = "write_template", description = "安全替换 {{name}} 变量并写入尚不存在的最大 1 MiB 文件",
            inputSchema = schema(inputFields.getValue("write_template"), requiredFields.getValue("write_template"), objectFields = setOf("variables"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("write_template"))
            workspace.writeTemplate(
                request.arguments.requiredString("path"), request.arguments.requiredString("template"), request.arguments.stringMap("variables")
            ).let { buildJsonObject { put("path", it.path); put("version", it.version) } }
        } }
        server.addTool(
            name = "read_file_head_tail", description = "读取文件头尾各 1 到 200 行并避免重复",
            inputSchema = schema(inputFields.getValue("read_file_head_tail"), requiredFields.getValue("read_file_head_tail"), setOf("headLines", "tailLines"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("read_file_head_tail"))
            workspace.readFileHeadTail(
                request.arguments.requiredString("path"), request.arguments.integer("headLines") ?: 0, request.arguments.integer("tailLines") ?: 0
            ).let { result -> buildJsonObject {
                put("path", result.path); put("lines", JsonArray(result.lines.map(::JsonPrimitive)))
                put("version", result.version); put("totalLines", result.totalLines); put("truncated", result.truncated)
            } }
        } }
        server.addTool(
            name = "read_file_range", description = "按明确起止行读取 UTF-8 文件并返回版本",
            inputSchema = schema(inputFields.getValue("read_file_range"), requiredFields.getValue("read_file_range"), setOf("startLine", "endLine"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("read_file_range"))
            workspace.readFileRange(
                request.arguments.requiredString("path"), request.arguments.requiredInteger("startLine"),
                request.arguments.requiredInteger("endLine")
            ).let { result -> buildJsonObject {
                put("path", result.path); put("content", result.content); put("version", result.version)
                put("size", result.size); put("truncated", result.truncated)
            } }
        } }
        server.addTool(
            name = "compare_files", description = "比较两个项目内 UTF-8 文件的版本和首个差异行",
            inputSchema = schema(inputFields.getValue("compare_files"), requiredFields.getValue("compare_files"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("compare_files"))
            workspace.compareFiles(
                request.arguments.requiredString("leftPath"), request.arguments.requiredString("rightPath")
            ).let { result -> buildJsonObject {
                put("leftPath", result.leftPath); put("rightPath", result.rightPath); put("different", result.different)
                put("leftVersion", result.leftVersion); put("rightVersion", result.rightVersion)
                result.firstDifferentLine?.let { put("firstDifferentLine", it) }
            } }
        } }
        server.addTool(
            name = "list_recent_files", description = "按修改时间列出项目内最近文件",
            inputSchema = schema(
                inputFields.getValue("list_recent_files"), requiredFields.getValue("list_recent_files"),
                integerFields = setOf("sinceEpochMillis", "maxResults")
            )
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("list_recent_files"))
            workspace.listRecentFiles(
                request.arguments.string("path").orEmpty(), request.arguments.requiredLong("sinceEpochMillis"),
                request.arguments.integer("maxResults") ?: 200
            ).let { result -> buildJsonObject {
                put("truncated", result.truncated)
                put("files", JsonArray(result.entries.map { entry -> buildJsonObject {
                    put("path", entry.path); put("size", entry.size); put("modifiedAt", entry.modifiedAtEpochMillis)
                } }))
            } }
        } }
        server.addTool(
            name = "search_definitions", description = "搜索 Kotlin、Java 等文本中的具名定义",
            inputSchema = schema(
                inputFields.getValue("search_definitions"), requiredFields.getValue("search_definitions"), setOf("maxResults")
            )
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("search_definitions"))
            workspace.searchDefinitions(
                request.arguments.requiredString("name"), request.arguments.string("path").orEmpty(),
                request.arguments.integer("maxResults") ?: 200
            ).let { result -> buildJsonObject {
                put("truncated", result.truncated)
                put("matches", JsonArray(result.matches.map { match -> buildJsonObject {
                    put("path", match.path); put("line", match.line); put("preview", match.preview)
                } }))
            } }
        } }
        server.addTool(
            name = "read_json", description = "解析项目内 JSON 文件并返回版本",
            inputSchema = schema(inputFields.getValue("read_json"), requiredFields.getValue("read_json"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("read_json"))
            workspace.readJson(request.arguments.requiredString("path")).let { result -> buildJsonObject {
                put("path", result.path); put("value", result.value); put("version", result.version)
            } }
        } }
        server.addTool(
            name = "write_json", description = "按版本原子写入 JSON 对象",
            inputSchema = schema(
                inputFields.getValue("write_json"), requiredFields.getValue("write_json"), objectFields = setOf("value")
            )
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("write_json"))
            workspace.writeJson(
                request.arguments.requiredString("path"), request.arguments.requiredObject("value"),
                request.arguments.string("expectedVersion")
            ).let { result -> buildJsonObject { put("path", result.path); put("version", result.version) } }
        } }
        server.addTool(
            name = "batch_read_ranges", description = "按总量预算批量读取最多 20 个文件范围",
            inputSchema = rangeBatchSchema()
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("batch_read_ranges"))
            workspace.batchReadRanges(request.arguments.rangeItems()).let { result -> buildJsonObject {
                put("totalBytes", result.totalBytes); put("budgetBytes", result.budgetBytes)
                put("ranges", JsonArray(result.ranges.map { item -> buildJsonObject {
                    put("path", item.path); put("success", item.success); item.content?.let { put("content", it) }
                    item.version?.let { put("version", it) }; item.error?.let { put("error", it) }
                } }))
            } }
        } }
        server.addTool(name = "project_dependency_summary", description = "汇总受预算保护的项目依赖声明", inputSchema = schema(emptySet())) { request ->
            toolCall {
                request.arguments.requireOnly(emptySet())
                workspace.projectDependencySummary().let { result -> buildJsonObject {
                put("files", JsonArray(result.files.map(::JsonPrimitive)))
                put("dependencies", JsonArray(result.dependencies.map(::JsonPrimitive))); put("truncated", result.truncated)
                } }
            }
        }
        server.addTool(
            name = "replace_text", description = "按版本摘要替换授权项目内文本，适合开发修改",
            inputSchema = schema(inputFields.getValue("replace_text"), requiredFields.getValue("replace_text"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("replace_text"))
            workspace.replaceText(
                request.arguments.requiredString("path"), request.arguments.requiredString("oldText"),
                request.arguments.string("newText") ?: "", request.arguments.requiredString("expectedVersion")
            ).let { buildJsonObject { put("path", it.path); put("version", it.version); put("replacements", it.replacements) } }
        } }
        server.addTool(
            name = "delete_path", description = "删除授权项目内普通文件或显式递归目录",
            inputSchema = schema(inputFields.getValue("delete_path"), requiredFields.getValue("delete_path"), booleanFields = setOf("recursive"))
        ) { request -> toolCall {
            request.arguments.requireOnly(inputFields.getValue("delete_path"))
            workspace.deletePath(
                request.arguments.requiredString("path"), request.arguments.boolean("recursive") ?: false,
                request.arguments.string("expectedVersion")
            ).let { buildJsonObject { put("path", it.path); put("type", it.type); put("deletedEntries", it.deletedEntries) } }
        } }
    }

    private fun schema(vararg names: String, required: Set<String> = emptySet()): ToolSchema =
        schema(names.toSet(), required)

    private fun schema(
        names: Set<String>,
        required: Set<String> = emptySet(),
        integerFields: Set<String> = emptySet(),
        arrayFields: Set<String> = emptySet(),
        objectFields: Set<String> = emptySet(),
        booleanFields: Set<String> = emptySet()
    ): ToolSchema = ToolSchema(
        properties = buildJsonObject {
            names.forEach { name ->
                put(name, buildJsonObject {
                    put("type", when (name) { in integerFields -> "integer"; in arrayFields -> "array"; in objectFields -> "object"; in booleanFields -> "boolean"; else -> "string" })
                    when (name) {
                        "depth" -> { put("minimum", 0); put("maximum", 32) }
                        "maxResults" -> { put("minimum", 1); put("maximum", if (names.contains("depth")) 2_000 else 200) }
                        "startLine", "endLine" -> { put("minimum", 1); put("maximum", Int.MAX_VALUE) }
                        "headLines", "tailLines" -> { put("minimum", 1); put("maximum", MAX_HEAD_TAIL_LINES) }
                        "sinceEpochMillis" -> put("minimum", 0)
                    }
                    if (name in arrayFields) {
                        put("minItems", 1)
                        put("maxItems", when (name) {
                            "paths" -> if (names == inputFields.getValue("read_files")) {
                                MAX_READ_FILES
                            } else {
                                MAX_CREATE_DIRECTORIES
                            }
                            else -> MAX_BATCH_RANGES
                        })
                        put("items", buildJsonObject { put("type", "string"); put("maxLength", MAX_STRING_LENGTH) })
                    }
                    if (name in objectFields) {
                        put("maxProperties", MAX_OBJECT_PROPERTIES)
                        put("additionalProperties", buildJsonObject { put("type", "string"); put("maxLength", MAX_STRING_LENGTH) })
                    }
                    if (name !in integerFields && name !in arrayFields && name !in objectFields && name !in booleanFields) put("maxLength", MAX_STRING_LENGTH)
                })
            }
        },
        required = required.toList()
    )

    internal fun toolCall(block: () -> JsonObject): CallToolResult = try {
        textResult(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: McpWorkspaceException) {
        CallToolResult(content = listOf(TextContent(buildJsonObject {
            put("code", error.code)
            put("message", error.message ?: "工具调用失败")
        }.toString())), isError = true)
    } catch (error: IllegalArgumentException) {
        CallToolResult(content = listOf(TextContent(buildJsonObject {
            put("code", "invalid_request")
            put("message", "参数格式无效")
        }.toString())), isError = true)
    } catch (_: Exception) {
        CallToolResult(content = listOf(TextContent(buildJsonObject {
            put("code", "internal_error")
            put("message", "操作失败")
        }.toString())), isError = true)
    }

    private fun textResult(value: JsonObject): CallToolResult =
        CallToolResult(content = listOf(TextContent(value.toString())))

    private fun JsonObject?.string(name: String): String? {
        val value = this?.get(name) ?: return null
        val primitive = runCatching { value.jsonPrimitive }.getOrElse {
            throw McpWorkspaceException("参数 $name 必须是字符串")
        }
        if (!primitive.isString) throw McpWorkspaceException("参数 $name 必须是字符串")
        return primitive.content
    }

    private fun JsonObject?.integer(name: String): Int? {
        val value = this?.get(name) ?: return null
        val primitive = runCatching { value.jsonPrimitive }.getOrElse {
            throw McpWorkspaceException("参数 $name 必须是整数")
        }
        if (primitive.isString) throw McpWorkspaceException("参数 $name 必须是整数")
        return primitive.intOrNull ?: throw McpWorkspaceException("参数 $name 必须是整数")
    }

    private fun JsonObject?.requiredInteger(name: String): Int =
        integer(name) ?: throw McpWorkspaceException("缺少参数：$name")

    private fun JsonObject?.requiredLong(name: String): Long {
        val value = this?.get(name) ?: throw McpWorkspaceException("缺少参数：$name")
        val primitive = runCatching { value.jsonPrimitive }.getOrElse {
            throw McpWorkspaceException("参数 $name 必须是整数")
        }
        if (primitive.isString) throw McpWorkspaceException("参数 $name 必须是整数")
        return primitive.longOrNull ?: throw McpWorkspaceException("参数 $name 必须是整数")
    }

    private fun JsonObject?.boolean(name: String): Boolean? {
        val value = this?.get(name) ?: return null
        val primitive = runCatching { value.jsonPrimitive }.getOrElse { throw McpWorkspaceException("参数 $name 必须是布尔值") }
        if (primitive.isString) throw McpWorkspaceException("参数 $name 必须是布尔值")
        return primitive.content.toBooleanStrictOrNull() ?: throw McpWorkspaceException("参数 $name 必须是布尔值")
    }

    private fun JsonObject?.requiredObject(name: String): JsonObject = try {
        this?.get(name)?.jsonObject ?: throw McpWorkspaceException("缺少参数：$name")
    } catch (_: IllegalArgumentException) {
        throw McpWorkspaceException("参数 $name 必须是 JSON 对象")
    }

    private fun JsonObject?.requireOnly(allowed: Set<String>) {
        val unknown = this?.keys.orEmpty() - allowed
        if (unknown.isNotEmpty()) throw McpWorkspaceException("未知参数：${unknown.sorted().joinToString()}")
    }

    private fun JsonObject?.requiredString(name: String): String =
        string(name)?.takeIf(String::isNotBlank) ?: throw McpWorkspaceException("缺少参数：$name")

    private fun JsonObject?.stringList(name: String): List<String> = try {
        this?.get(name)?.jsonArray?.map { value ->
            val primitive = value.jsonPrimitive
            if (!primitive.isString) throw McpWorkspaceException("参数 $name 必须是字符串数组")
            primitive.content
        } ?: throw McpWorkspaceException("缺少参数：$name")
    } catch (_: IllegalArgumentException) {
        throw McpWorkspaceException("参数 $name 必须是字符串数组")
    }

    private fun JsonObject?.stringMap(name: String): Map<String, String> = try {
        this?.get(name)?.jsonObject?.mapValues { (_, value) ->
            val primitive = value.jsonPrimitive
            if (!primitive.isString) throw McpWorkspaceException("参数 $name 必须是字符串对象")
            primitive.content
        }
            ?: throw McpWorkspaceException("缺少参数：$name")
    } catch (_: IllegalArgumentException) {
        throw McpWorkspaceException("参数 $name 必须是字符串对象")
    }

    private fun JsonObject?.patchItems(): List<McpBatchPatchItem> = try {
        this?.get("patches")?.jsonArray?.map { value ->
            val item = value.jsonObject
            item.requireOnly(setOf("path", "context", "replacement", "expectedVersion"))
            McpBatchPatchItem(
                item.requiredString("path"), item.requiredString("context"),
                item.string("replacement") ?: throw McpWorkspaceException("缺少参数：replacement"),
                item.requiredString("expectedVersion")
            )
        } ?: throw McpWorkspaceException("缺少参数：patches")
    } catch (error: McpWorkspaceException) {
        throw error
    } catch (_: IllegalArgumentException) {
        throw McpWorkspaceException("参数 patches 格式无效")
    }

    private fun patchSchema(): ToolSchema = ToolSchema(
        properties = buildJsonObject {
            put("patches", buildJsonObject {
                put("type", "array"); put("minItems", 1); put("maxItems", MAX_BATCH_PATCHES)
                put("items", buildJsonObject {
                    put("type", "object"); put("additionalProperties", false)
                    put("properties", buildJsonObject {
                        listOf("path", "context", "replacement", "expectedVersion").forEach { name ->
                            put(name, buildJsonObject { put("type", "string") })
                        }
                    })
                    put("required", JsonArray(listOf("path", "context", "replacement", "expectedVersion").map(::JsonPrimitive)))
                })
            })
        },
        required = listOf("patches")
    )

    private fun JsonObject?.rangeItems(): List<McpFileRangeRequest> = try {
        this?.get("ranges")?.jsonArray?.map { value ->
            val item = value.jsonObject
            item.requireOnly(setOf("path", "startLine", "endLine"))
            McpFileRangeRequest(
                item.requiredString("path"), item.requiredInteger("startLine"), item.requiredInteger("endLine")
            )
        } ?: throw McpWorkspaceException("缺少参数：ranges")
    } catch (error: McpWorkspaceException) {
        throw error
    } catch (_: IllegalArgumentException) {
        throw McpWorkspaceException("参数 ranges 格式无效")
    }

    private fun rangeBatchSchema(): ToolSchema = ToolSchema(
        properties = buildJsonObject {
            put("ranges", buildJsonObject {
                put("type", "array"); put("minItems", 1); put("maxItems", MAX_BATCH_RANGES)
                put("items", buildJsonObject {
                    put("type", "object"); put("additionalProperties", false)
                    put("properties", buildJsonObject {
                        put("path", buildJsonObject { put("type", "string") })
                        listOf("startLine", "endLine").forEach { name ->
                            put(name, buildJsonObject { put("type", "integer") })
                        }
                    })
                    put("required", JsonArray(listOf("path", "startLine", "endLine").map(::JsonPrimitive)))
                })
            })
        },
        required = listOf("ranges")
    )

    private const val MAX_STRING_LENGTH = 1024 * 1024
    private const val MAX_OBJECT_PROPERTIES = 1_000
    private const val MAX_READ_FILES = 20
    private const val MAX_CREATE_DIRECTORIES = 20
    private const val MAX_HEAD_TAIL_LINES = 200
    private const val MAX_BATCH_PATCHES = 10
    private const val MAX_BATCH_RANGES = 20

}
