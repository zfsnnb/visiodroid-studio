package com.zfsn.visiodroidstudio

import android.content.Intent
import android.os.Bundle
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.zfsn.visiodroidstudio.manager.ProjectManager
import com.zfsn.visiodroidstudio.ui.theme.ComposeEmptyActivityTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

private object ProjectCreationTelemetry {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun record(context: android.content.Context) {
        scope.launch {
            runCatching { UserAuthManager.recordTaskEvent(context.applicationContext, "project_created") }
        }
    }
}

class CreateProjectActivity : ComponentActivity() {
    
    private lateinit var projectManager: ProjectManager
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        projectManager = ProjectManager(this)
        setContent {
            ComposeEmptyActivityTheme {
                ProjectConfigScreen(
                    onBackClick = { finish() },
                    onProjectCreated = ::createProject,
                    onProjectImported = ::finishWithProjectPath
                )
            }
        }
    }

    private fun createProject(projectInfo: ProjectInfo, onProjectCreationFailed: () -> Unit) {
        lifecycleScope.launch {
            try {
                projectManager.initializeProjectDirectory(projectInfo.homeDirectory)
                val result = projectManager.createProject(projectInfo)
                
                val projectPath = result.projectPath
                if (result.success && !projectPath.isNullOrBlank()) {
                    finishWithProjectPath(projectPath)
                    // Telemetry is non-critical. Return to the project list first;
                    // the network request must never delay the creation result.
                    ProjectCreationTelemetry.record(applicationContext)
                    Toast.makeText(applicationContext, "项目创建成功: ${projectInfo.appName}", Toast.LENGTH_SHORT).show()
                } else {
                    onProjectCreationFailed()
                    Toast.makeText(this@CreateProjectActivity, "创建失败: ${result.message}", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                onProjectCreationFailed()
                Toast.makeText(this@CreateProjectActivity, "创建出错: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun finishWithProjectPath(projectPath: String) {
        setResult(
            RESULT_OK,
            Intent().putExtra(EXTRA_CREATED_PROJECT_PATH, projectPath)
        )
        finish()
    }

    companion object {
        const val EXTRA_CREATED_PROJECT_PATH = "createdProjectPath"
    }
}
