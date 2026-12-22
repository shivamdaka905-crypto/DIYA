package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.DiyaViewModel
import com.example.ui.theme.DiyaBackground
import com.example.ui.theme.DiyaBorder
import com.example.ui.theme.DiyaDividerColor
import com.example.ui.theme.DiyaError
import com.example.ui.theme.DiyaErrorTint
import com.example.ui.theme.DiyaGold
import com.example.ui.theme.DiyaGoldBorder
import com.example.ui.theme.DiyaGoldDeep
import com.example.ui.theme.DiyaGoldTint
import com.example.ui.theme.DiyaSurface
import com.example.ui.theme.DiyaSurfaceRaised
import com.example.ui.theme.DiyaTextPrimary
import com.example.ui.theme.DiyaTextSecondary
import com.example.ui.theme.DiyaTextTertiary
import com.example.ui.theme.DiyaTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import org.json.JSONTokener
import kotlin.coroutines.resume

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SmartBrowserDialog(
    initialUrl: String,
    viewModel: DiyaViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val browserSummary by viewModel.browserSummary.collectAsState()
    val isSummarizing by viewModel.isSummarizingPage.collectAsState()
    val pendingQuestion by viewModel.pendingBrowseQuestion.collectAsState()
    val isAgentRunning by viewModel.isBrowserAgentRunning.collectAsState()
    val agentStatus by viewModel.browserAgentStatus.collectAsState()

    var addressText by remember(initialUrl) { mutableStateOf(initialUrl) }
    var currentLoadedUrl by remember(initialUrl) { mutableStateOf(initialUrl) }
    var pageProgress by remember { mutableIntStateOf(100) }
    var aiCommand by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.requestStopBrowserAgent()
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    fun normalizeUrlOrSearch(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.startsWith("http://") || clean.startsWith("https://") -> clean
            clean.contains(".") && !clean.contains(" ") -> "https://$clean"
            else -> "https://www.google.com/search?q=${Uri.encode(clean)}"
        }
    }

    suspend fun evalJsAsync(wv: WebView, script: String): String =
        suspendCancellableCoroutine { cont ->
            wv.post {
                wv.evaluateJavascript(script) { raw ->
                    val decoded = runCatching {
                        JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty()
                    }.getOrDefault(raw.orEmpty())
                    if (cont.isActive) cont.resume(decoded)
                }
            }
        }

    fun extractAndSummarize(question: String, speakResult: Boolean) {
        val wv = webViewRef ?: return
        wv.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})();") { raw ->
            val decoded = runCatching {
                JSONTokener(raw ?: "\"\"").nextValue()?.toString().orEmpty()
            }.getOrDefault(raw.orEmpty())
            viewModel.summarizeOpenWebPage(
                url = wv.url ?: currentLoadedUrl,
                pageText = decoded,
                question = question,
                speakResult = speakResult,
            )
        }
    }

    fun runAutonomousBrowserTask(goal: String) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isEmpty() || isAgentRunning) return
        val wv = webViewRef ?: return
        focusManager.clearFocus()
        viewModel.beginBrowserAgentRun("Page samajh rahi hoon…")

        scope.launch {
            val history = mutableListOf<String>()
            try {
                for (step in 0 until 8) {
                    if (viewModel.isBrowserAgentCancelled()) break

                    val curUrl = wv.url ?: currentLoadedUrl
                    val curTitle = evalJsAsync(wv, "(function(){return document.title||'';})();")
                    val domJson = evalJsAsync(wv, EXTRACT_DOM_JS)

                    viewModel.setBrowserAgentState(true, "Step ${step + 1}: Soch rahi hoon…")
                    val decision = viewModel.decideBrowserAgentStep(
                        goal = cleanGoal,
                        url = curUrl,
                        title = curTitle,
                        domSnapshot = domJson,
                        history = history,
                    )
                    if (viewModel.isBrowserAgentCancelled()) break

                    val tool = decision.optString("tool", "fail").lowercase()
                    val target = decision.optString("target", "")
                    val text = decision.optString("text", "")
                    val url = decision.optString("url", "")
                    val submit = decision.optBoolean("submit", true)
                    val reason = decision.optString("reason", tool)
                    viewModel.setBrowserAgentState(true, "Step ${step + 1}: $reason")

                    when (tool) {
                        "navigate" -> {
                            val next = normalizeUrlOrSearch(url.ifBlank { target })
                            addressText = next
                            currentLoadedUrl = next
                            wv.loadUrl(next)
                            history += "Navigated $next"
                            delay(1700L)
                        }
                        "type" -> {
                            val safeTarget = JSONObject.quote(target)
                            val safeText = JSONObject.quote(text)
                            val res = evalJsAsync(wv, buildTypeJs(safeTarget, safeText, submit))
                            history += "Typed '$text' ($res)"
                            delay(if (submit) 1600L else 600L)
                        }
                        "click" -> {
                            val safeTarget = JSONObject.quote(target)
                            val res = evalJsAsync(wv, buildClickJs(safeTarget))
                            history += "Click '$target' ($res)"
                            delay(1300L)
                        }
                        "scroll_down" -> {
                            evalJsAsync(wv, "window.scrollBy({top: 620, behavior:'smooth'}); 'ok';")
                            history += "Scrolled down"
                            delay(650L)
                        }
                        "scroll_up" -> {
                            evalJsAsync(wv, "window.scrollBy({top: -620, behavior:'smooth'}); 'ok';")
                            history += "Scrolled up"
                            delay(650L)
                        }
                        "back" -> {
                            wv.goBack()
                            history += "Went back"
                            delay(1000L)
                        }
                        "read" -> {
                            extractAndSummarize(cleanGoal, speakResult = true)
                            viewModel.setBrowserAgentState(false, null)
                            return@launch
                        }
                        "done" -> {
                            if (reason.isNotBlank()) {
                                viewModel.setBrowserSummaryFromAgent(reason, speakResult = true)
                            }
                            viewModel.setBrowserAgentState(false, null)
                            return@launch
                        }
                        else -> {
                            viewModel.setBrowserSummaryFromAgent(reason.ifBlank { "Kaam poora nahi ho paaya." }, speakResult = false)
                            viewModel.setBrowserAgentState(false, null)
                            return@launch
                        }
                    }
                }
                if (!viewModel.isBrowserAgentCancelled()) {
                    viewModel.setBrowserSummaryFromAgent("Task complete (${history.size} steps)!", speakResult = false)
                }
            } catch (e: Exception) {
                viewModel.setBrowserSummaryFromAgent("Browser agent error: ${e.localizedMessage}", speakResult = false)
            } finally {
                viewModel.setBrowserAgentState(false, null)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
            color = DiyaBackground,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Clean Browser Toolbar + Address Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DiyaSurface)
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = { webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = DiyaTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { webViewRef?.goForward() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward", tint = DiyaTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        singleLine = true,
                        placeholder = { Text("URL ya Google search…", style = MaterialTheme.typography.bodySmall, color = DiyaTextTertiary) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = DiyaTextPrimary),
                        shape = RoundedCornerShape(DiyaTokens.InputRadius),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = DiyaBackground,
                            unfocusedContainerColor = DiyaBackground,
                            focusedBorderColor = DiyaGold,
                            unfocusedBorderColor = DiyaBorder,
                            focusedTextColor = DiyaTextPrimary,
                            unfocusedTextColor = DiyaTextPrimary,
                            cursorColor = DiyaGold,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                val nextUrl = normalizeUrlOrSearch(addressText)
                                addressText = nextUrl
                                currentLoadedUrl = nextUrl
                                webViewRef?.loadUrl(nextUrl)
                                focusManager.clearFocus()
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_address_input"),
                    )
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = DiyaTextSecondary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("browser_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close browser", tint = DiyaTextSecondary, modifier = Modifier.size(20.dp))
                    }
                }
                HorizontalDivider(color = DiyaDividerColor, thickness = 1.dp)

                if (pageProgress < 100 || isSummarizing || isAgentRunning) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = DiyaGold,
                        trackColor = DiyaSurfaceRaised,
                    )
                }

                // Live Autonomous Agent Status Strip + Stop button
                AnimatedVisibility(visible = isAgentRunning && !agentStatus.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DiyaGoldTint)
                            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = agentStatus.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = DiyaGoldDeep,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = DiyaErrorTint,
                            border = BorderStroke(1.dp, DiyaError.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable { viewModel.requestStopBrowserAgent() }
                                .testTag("browser_agent_stop_btn"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = "Stop Agent", tint = DiyaError, modifier = Modifier.size(16.dp))
                                Text("Stop", style = MaterialTheme.typography.labelMedium, color = DiyaError)
                            }
                        }
                    }
                }

                // Hardware-accelerated WebView
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) {
                                        addressText = url
                                        currentLoadedUrl = url
                                    }
                                    val q = pendingQuestion
                                    if (!q.isNullOrBlank()) {
                                        viewModel.consumePendingBrowseQuestion()
                                        extractAndSummarize(q, speakResult = true)
                                    }
                                }
                            }
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = newProgress
                                }
                            }
                            loadUrl(initialUrl)
                            webViewRef = this
                        }
                    },
                    update = { wv -> webViewRef = wv },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )

                // Diya AI Summary Result Card
                AnimatedVisibility(visible = !browserSummary.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DiyaSurface),
                    ) {
                        HorizontalDivider(color = DiyaDividerColor, thickness = 1.dp)
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Diya Browser Agent",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = DiyaGoldDeep,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { browserSummary?.let { viewModel.speakLine(it) } }) {
                                        Icon(Icons.Rounded.VolumeUp, contentDescription = "Speak summary", tint = DiyaGold, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Diya Summary", browserSummary.orEmpty()))
                                            Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
                                        },
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = DiyaTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { viewModel.clearBrowserSummary() }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = DiyaTextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Text(
                                text = browserSummary.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextPrimary,
                            )
                        }
                    }
                }

                // Bottom Smart AI Browser Agent Composer
                HorizontalDivider(color = DiyaDividerColor, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DiyaSurface)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = DiyaGoldTint,
                        border = BorderStroke(1.dp, DiyaGoldBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .clickable(enabled = !isSummarizing && !isAgentRunning) {
                                extractAndSummarize("Is webpage ka crisp summary aur main points batao", speakResult = true)
                            }
                            .testTag("browser_ai_read_btn"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "AI Read", tint = DiyaGoldDeep, modifier = Modifier.size(17.dp))
                            Text("Read", style = MaterialTheme.typography.labelLarge, color = DiyaGoldDeep)
                        }
                    }
                    OutlinedTextField(
                        value = aiCommand,
                        onValueChange = { aiCommand = it },
                        singleLine = true,
                        placeholder = {
                            Text(
                                "Search karo, type karo, click karo…",
                                style = MaterialTheme.typography.bodySmall,
                                color = DiyaTextTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = DiyaTextPrimary),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = DiyaBackground,
                            unfocusedContainerColor = DiyaBackground,
                            focusedBorderColor = DiyaGold,
                            unfocusedBorderColor = DiyaBorder,
                            focusedTextColor = DiyaTextPrimary,
                            unfocusedTextColor = DiyaTextPrimary,
                            cursorColor = DiyaGold,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val cmd = aiCommand.trim()
                                if (cmd.isNotEmpty()) {
                                    aiCommand = ""
                                    runAutonomousBrowserTask(cmd)
                                }
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_ai_command_input"),
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (!isAgentRunning && aiCommand.isNotBlank()) DiyaGold else DiyaGoldTint,
                        modifier = Modifier
                            .size(48.dp)
                            .clickable(enabled = !isAgentRunning && aiCommand.isNotBlank()) {
                                val cmd = aiCommand.trim()
                                aiCommand = ""
                                runAutonomousBrowserTask(cmd)
                            }
                            .testTag("browser_ai_act_btn"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Run AI Browser Action",
                                tint = if (!isAgentRunning && aiCommand.isNotBlank()) Color.White else DiyaGoldDeep,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val EXTRACT_DOM_JS = """
(function() {
  function vis(el) {
    var r = el.getBoundingClientRect();
    return r.width > 0 && r.height > 0;
  }
  var inputs = Array.from(document.querySelectorAll('input,textarea,[contenteditable="true"]'))
    .filter(vis).slice(0, 12).map(function(el) {
      return {
        id: el.id || '',
        name: el.name || '',
        type: el.type || 'text',
        placeholder: el.placeholder || '',
        label: el.getAttribute('aria-label') || '',
        value: (el.value || el.innerText || '').slice(0, 40)
      };
    });
  var actions = Array.from(document.querySelectorAll('a,button,[role="button"],input[type="submit"]'))
    .filter(vis).slice(0, 35).map(function(el) {
      return {
        tag: el.tagName.toLowerCase(),
        text: (el.innerText || el.value || '').trim().slice(0, 60),
        label: (el.getAttribute('aria-label') || '').slice(0, 60),
        id: el.id || '',
        href: el.href ? String(el.href).slice(0, 100) : ''
      };
    }).filter(function(a) { return a.text || a.label || a.id; });
  var text = document.body ? document.body.innerText.replace(/\s+/g, ' ').trim().slice(0, 2600) : '';
  return JSON.stringify({ title: document.title, url: location.href, inputs: inputs, actions: actions, text: text });
})();
"""

private fun buildClickJs(quotedTarget: String): String = """
(function() {
  var q = String($quotedTarget || '').trim().toLowerCase();
  if (!q) return 'empty';
  var el = null;
  try { el = document.getElementById($quotedTarget) || document.querySelector($quotedTarget); } catch(e){}
  if (!el) {
    var els = Array.from(document.querySelectorAll('a,button,[role="button"],input[type="submit"],h3'));
    var best = null, bestScore = 0;
    for (var i = 0; i < els.length; i++) {
      var cur = els[i];
      var r = cur.getBoundingClientRect();
      if (r.width === 0 || r.height === 0) continue;
      var t = (cur.innerText || cur.value || '').trim().toLowerCase();
      var l = (cur.getAttribute('aria-label') || '').trim().toLowerCase();
      var score = 0;
      if (t === q || l === q) score = 100;
      else if (t.indexOf(q) >= 0) score = 60 - Math.min(20, Math.abs(t.length - q.length));
      else if (l.indexOf(q) >= 0) score = 55;
      if (score > bestScore) { bestScore = score; best = cur; }
    }
    el = best;
  }
  if (!el) return 'not_found';
  el.scrollIntoView({ behavior: 'smooth', block: 'center' });
  el.click();
  return 'clicked';
})();
"""

private fun buildTypeJs(quotedTarget: String, quotedText: String, submitEnter: Boolean): String = """
(function() {
  var q = String($quotedTarget || '').trim().toLowerCase();
  var val = String($quotedText || '');
  var inputs = Array.from(document.querySelectorAll('input,textarea,[contenteditable="true"]'));
  var el = null;
  if (q) {
    try { el = document.getElementById($quotedTarget) || document.querySelector($quotedTarget); } catch(e){}
    if (!el) {
      el = inputs.find(function(i) {
        var meta = [i.id, i.name, i.placeholder, i.getAttribute('aria-label'), i.type].join(' ').toLowerCase();
        return meta.indexOf(q) >= 0;
      });
    }
  }
  if (!el) el = inputs.find(function(i) { var r = i.getBoundingClientRect(); return r.width > 0 && r.height > 0 && i.type !== 'hidden'; });
  if (!el) return 'no_input';
  el.focus();
  if (el.isContentEditable) {
    el.innerText = val;
  } else {
    el.value = val;
  }
  el.dispatchEvent(new Event('input', { bubbles: true }));
  el.dispatchEvent(new Event('change', { bubbles: true }));
  if ($submitEnter) {
    var form = el.closest('form');
    if (form) {
      if (typeof form.requestSubmit === 'function') form.requestSubmit();
      else form.submit();
    } else {
      el.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', code: 'Enter', keyCode: 13, which: 13, bubbles: true }));
    }
  }
  return 'typed';
})();
"""
