package ge.usltd.autoconnect

import android.net.Network
import android.os.Bundle
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import ge.usltd.autoconnect.ui.theme.AutoConnectColors
import ge.usltd.autoconnect.ui.theme.JetBrainsMonoFontFamily
import ge.usltd.autoconnect.ui.theme.WifiAutoConnectorTheme

class LoginActivity : ComponentActivity() {
    private var attemptId = -1L
    private var reported = false
    private var engine: LoginEngine? = null
    private val journal = StringBuilder()

    private var statusText by mutableStateOf("Waiting for Wi-Fi")
    private var logText by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        attemptId = intent.getLongExtra("attemptId", -1L)
        val requested = intent.getParcelableExtra("network", Network::class.java)
        val fast = intent.getBooleanExtra("fast", false)
        if (requested == null || !MonitorService.owns(attemptId)) {
            reported = true
            MonitorService.complete(attemptId, false, "Invalid or expired Activity request")
            finish()
            return
        }
        visible = this
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                stop("Stopped by user")
            }
        })

        setContent {
            WifiAutoConnectorTheme {
                val scrollState = rememberScrollState()
                LaunchedEffect(logText) {
                    scrollState.animateScrollTo(scrollState.maxValue)
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { stop("Stopped by user") },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AutoConnectColors.Button,
                                contentColor = AutoConnectColors.Blue
                            ),
                            modifier = Modifier.testTag("login_stop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_stop)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.action_stop))
                        }
                    }

                    SelectionContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(AutoConnectColors.LogBg)
                            .border(1.dp, AutoConnectColors.Line, RoundedCornerShape(8.dp))
                            .verticalScroll(scrollState)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = logText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).also { browser ->
                                if (engine == null && !reported) {
                                    engine = LoginEngine(
                                        context = this@LoginActivity,
                                        browser = browser,
                                        attemptId = attemptId,
                                        requested = requested,
                                        fast = fast,
                                        host = object : LoginEngine.Host {
                                            override fun stage(line: String) {
                                                if (journal.length > 65_000) {
                                                    journal.delete(0, 20_000)
                                                }
                                                journal.append(line)
                                                logText = journal.toString()
                                            }

                                            override fun state(value: String) {
                                                statusText = value
                                            }

                                            override fun result(ok: Boolean, reason: String) {
                                                reported = true
                                                MonitorService.complete(attemptId, ok, reason)
                                                finish()
                                            }
                                        }
                                    ).also { it.start() }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, AutoConnectColors.Line, RoundedCornerShape(8.dp))
                    )
                }
            }
        }
    }

    private fun stop(reason: String) {
        if (!reported) {
            engine?.end(reason, false)
        }
    }

    override fun onStop() {
        super.onStop()
        stop("App left foreground — test cancelled")
    }

    override fun onDestroy() {
        stop("Activity closed")
        if (visible === this) visible = null
        super.onDestroy()
    }

    companion object {
        private var visible: LoginActivity? = null

        fun abort(id: Long, reason: String) {
            val a = visible ?: return
            if (a.attemptId == id) a.stop(reason)
        }
    }
}
