package com.zfsn.visiodroidstudio.mcp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.zfsn.visiodroidstudio.MainActivity

class McpManagerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).setAction(ACTION_OPEN_MCP))
        finish()
    }

    companion object {
        const val ACTION_OPEN_MCP = "vds.action.OPEN_MCP"
    }
}
