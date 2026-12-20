package com.zfsn.visiodroidstudio.ui.editor

import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Javascript
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ripple
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionIconActions
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionPlacement
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.ArrayDeque
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.Divider


private const val CONSOLE_BRIDGE_NAME = "VDSConsole"

private fun escapeForScriptTag(text: String): String = text.replace("</", "<\\/")

private fun JSONArray.toStringList(): List<String> = buildList(length()) {
    for (i in 0 until length()) add(opt(i)?.toString().orEmpty())
}

private fun JSONObject.toStringMap(): Map<String, String> = buildMap {
    val iterator = keys()
    while (iterator.hasNext()) {
        val key = iterator.next()
        put(key, opt(key)?.toString().orEmpty())
    }
}

fun buildConsoleSupportScript(consoleEnabled: Boolean, configJson: String = "{}"): String {
    if (!consoleEnabled) return ""
    return "<script>${escapeForScriptTag(buildConsoleBootstrapScript(configJson))}</script>"
}

fun buildConsoleBootstrapScript(configJson: String = "{}"): String = """
(function(){
  try {
    if (window.__vds_console_ready__) return;
    var bridge = window.$CONSOLE_BRIDGE_NAME;
    if (!bridge || typeof bridge.post !== 'function') return;

    var config = {};
    try { config = JSON.parse(${JSONObject.quote(configJson)}); } catch (e) {}
    var options = {
      captureGlobalErrors:    config.captureGlobalErrors !== false,
      overrideConsole:        config.overrideConsole !== false,
      autoRefreshElements:    config.autoRefreshElements !== false,
      resourcesEnabled:       config.resourcesEnabled !== false,
      autoShowOnError:        config.autoShowOnError !== false,
      showNonEnumerable:      config.showNonEnumerable === true,
      getAccessorValues:      config.getAccessorValues === true,
      captureEventListeners:  config.captureEventListeners === true,
      showExtraInfo:          config.showExtraInfo !== false,
      asyncRendering:         config.asyncRendering !== false,
      enableJsExecution:      config.enableJsExecution !== false,
      enabled:                config.consoleEnabled !== false,
      panelOpen:              config.panelOpen === true,
      snapshotNeeded:         config.snapshotNeeded === true,
      sourceNeeded:           config.sourceNeeded === true
    };

    var original = {
      log: console.log ? console.log.bind(console) : null,
      info: console.info ? console.info.bind(console) : null,
      warn: console.warn ? console.warn.bind(console) : null,
      error: console.error ? console.error.bind(console) : null,
      debug: console.debug ? console.debug.bind(console) : null,
      trace: console.trace ? console.trace.bind(console) : null,
      clear: console.clear ? console.clear.bind(console) : null
    };
    var destroyers = [];
    var perfTimerId = 0;
    var perfRafId = 0;
    var observer = null;
    var mutationTimer = 0; // 防抖定时器，用于合并 MutationObserver 回调

    function safeStringify(value) {
      try {
        if (value === undefined) return 'undefined';
        if (value === null) return 'null';
        var type = typeof value;
        if (type === 'string') return value;
        if (type === 'number' || type === 'boolean' || type === 'bigint') return String(value);
        if (type === 'function') return '[Function ' + (value.name || 'anonymous') + ']';
        if (type === 'symbol') return value.toString();

        var seen = new WeakSet();

        // 自定义递归序列化，支持 showNonEnumerable / getAccessorValues
        function serialize(val, depth) {
          if (depth > 5) return '[Nested...]';
          if (val === null) return null;
          if (val === undefined) return 'undefined';
          var t = typeof val;
          if (t === 'function') return '[Function ' + (val.name || 'anonymous') + ']';
          if (t === 'symbol') return val.toString();
          if (t === 'bigint') return val.toString() + 'n';
          if (t !== 'object') return val;
          if (seen.has(val)) return '[Circular]';
          seen.add(val);
          if (Array.isArray(val)) {
            return val.map(function(item) { return serialize(item, depth + 1); });
          }
          var keys;
          try {
            keys = options.showNonEnumerable
              ? Object.getOwnPropertyNames(val)
              : Object.keys(val);
          } catch(e) { keys = []; }
          var result = {};
          for (var i = 0; i < keys.length; i++) {
            var k = keys[i];
            try {
              var desc = Object.getOwnPropertyDescriptor(val, k);
              if (desc && !('value' in desc) && typeof desc.get === 'function') {
                if (options.getAccessorValues) {
                  try { result[k] = serialize(desc.get.call(val), depth + 1); }
                  catch(e) { result[k] = '[Getter Error: ' + (e.message || '?') + ']'; }
                } else {
                  result[k] = '[Getter]';
                }
              } else {
                result[k] = serialize(val[k], depth + 1);
              }
            } catch(e) { result[k] = '[inaccessible]'; }
          }
          return result;
        }

        return JSON.stringify(serialize(value, 0), null, 2);
      } catch (e) {
        try { return String(value); } catch (err) { return '[Unserializable]'; }
      }
    }

    var postQueue = [];
    var postQueueBytes = 0;
    var postFlushTimer = 0;
    function post(obj) {
      if (!options.enabled) return;
      var payload = '';
      try { payload = JSON.stringify(obj); } catch (e) { return; }
      if (!payload || payload.length > 1048576) return;
      if (options.asyncRendering) {
        if (postQueue.length >= 128 || postQueueBytes + payload.length > 4194304) return;
        postQueue.push(payload);
        postQueueBytes += payload.length;
        if (!postFlushTimer) {
          postFlushTimer = setTimeout(function() {
            postFlushTimer = 0;
            var batch = postQueue.splice(0, postQueue.length);
            postQueueBytes = 0;
            for (var i = 0; i < batch.length; i++) {
              try { bridge.post(batch[i]); } catch(e) {}
            }
          }, 16);
        }
      } else {
        try { bridge.post(payload); } catch (e) {}
      }
    }

    function postEntry(level, args, source) {
      try {
        var list = Array.prototype.slice.call(args).map(safeStringify);
        post({ kind: 'entry', level: level, ts: Date.now(), source: source || '', text: list.join(' '), args: list });
      } catch (e) {}
    }

    function getDomPath(el) {
      try {
        var parts = [];
        var node = el;
        while (node && node.nodeType === 1 && parts.length < 6) {
          var name = node.tagName ? node.tagName.toLowerCase() : 'node';
          var index = 1;
          var prev = node.previousElementSibling;
          while (prev) {
            if (prev.tagName === node.tagName) index++;
            prev = prev.previousElementSibling;
          }
          parts.unshift(name + ':nth-of-type(' + index + ')');
          node = node.parentElement;
        }
        return parts.join(' > ');
      } catch (e) {
        return '';
      }
    }

    function collectDomElements() {
      var out = [];
      try {
        var nodes = document.querySelectorAll('body *');
        var limit = Math.min(nodes.length, 250);
        for (var i = 0; i < limit; i++) {
          var el = nodes[i];
          if (!el || !el.tagName) continue;
          var rect = null;
          try { rect = el.getBoundingClientRect(); } catch(e) {}
          var styles = {}, attrs = {};
          try {
            var computed = window.getComputedStyle(el);
            ['display','position','color','background-color','font-size','margin','padding','border','box-sizing','overflow','z-index'].forEach(function(key) {
              styles[key] = computed.getPropertyValue(key) || '';
            });
            Array.prototype.forEach.call(el.attributes || [], function(attr) { attrs[attr.name] = attr.value; });
          } catch(e) {}
          out.push({
            tag: el.tagName.toLowerCase(),
            id: el.id || '',
            cls: typeof el.className === 'string' ? el.className : '',
            text: (el.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 120),
            path: getDomPath(el),
            width: rect ? Math.round(rect.width) : 0,
            height: rect ? Math.round(rect.height) : 0,
            x: rect ? Math.round(rect.left) : 0,
            y: rect ? Math.round(rect.top) : 0,
            computedStyle: styles,
            attributes: attrs
          });
        }
      } catch (e) {}
      return out;
    }

    function collectStorage(storage) {
      var items = [];
      try {
        for (var i = 0; i < storage.length; i++) {
          var key = storage.key(i);
          items.push({ key: key, value: storage.getItem(key) });
        }
      } catch (e) {}
      return items;
    }

    function inspectValue(value, depth, seen) {
      if (depth > 6) return '[Max depth]';
      if (value === null || value === undefined) return value === undefined ? 'undefined' : null;
      var type = typeof value;
      if (type === 'string') return value.slice(0, 4096);
      if (type === 'number' || type === 'boolean') return value;
      if (type === 'bigint' || type === 'symbol' || type === 'function') return String(value).slice(0, 4096);
      if (seen.indexOf(value) >= 0) return '[Circular]';
      seen.push(value);
      var out = Array.isArray(value) ? [] : {};
      try {
        Object.keys(value).slice(0, 100).forEach(function(key) {
          try { out[String(key).slice(0, 4096)] = inspectValue(value[key], depth + 1, seen); }
          catch (e) { out[String(key).slice(0, 4096)] = '[Unreadable]'; }
        });
      } catch (e) { return String(value).slice(0, 4096); }
      seen.pop();
      return out;
    }

    function storageObject(storage) {
      var out = {};
      try {
        for (var i = 0; i < Math.min(storage.length, 100); i++) {
          var key = storage.key(i);
          var raw = storage.getItem(key);
          try { out[key] = JSON.parse(raw); } catch (e) { out[key] = raw; }
        }
      } catch (e) {}
      return out;
    }

    function collectDebugObjects() {
      return [
        { name: 'localStorage', value: inspectValue(storageObject(window.localStorage), 0, []) },
        { name: 'sessionStorage', value: inspectValue(storageObject(window.sessionStorage), 0, []) },
        { name: 'window.__VDS_DEBUG_OBJECTS__', value: inspectValue(window.__VDS_DEBUG_OBJECTS__ || {}, 0, []) }
      ];
    }

    function collectResources() {
      var items = [];
      try {
        var entries = performance.getEntriesByType ? performance.getEntriesByType('resource') : [];
        for (var i = 0; i < entries.length; i++) {
          var entry = entries[i];
          items.push({
            name: entry.name || '',
            method: 'GET',
            status: '-',
            type: entry.initiatorType || '',
            size: String(entry.transferSize || 0),
            time: String(Math.round(entry.duration || 0)) + 'ms'
          });
        }
      } catch (e) {}
      return items;
    }

    function collectLinkedAssets() {
      var scripts = [], styles = [];
      try {
        var scriptTags = document.querySelectorAll('script[src]');
        for (var i = 0; i < scriptTags.length; i++) {
          var s = scriptTags[i];
          var flags = [];
          if (s.async) flags.push('async');
          if (s.defer) flags.push('defer');
          scripts.push({ key: s.src, value: (flags.length ? flags.join(' ') + ' · ' : '') + (s.type || 'text/javascript') });
        }
        var linkTags = document.querySelectorAll('link[rel="stylesheet"]');
        for (var j = 0; j < linkTags.length; j++) {
          var l = linkTags[j];
          styles.push({ key: l.href, value: 'media: ' + (l.media || 'all') });
        }
      } catch (e) {}
      return { scripts: scripts, styles: styles };
    }

    function collectInfo() {
      var nav = navigator;
      var info = {
        '页面地址': location.href || '',
        '页面标题': document.title || '',
        '浏览器UA': nav.userAgent || '',
        '平台': nav.platform || '',
        '语言': nav.language || '',
        '在线状态': nav.onLine ? '在线' : '离线',
        '页面协议': location.protocol || ''
      };
      if (options.showExtraInfo) {
        info['Cookie支持'] = String(nav.cookieEnabled);
        info['屏幕分辨率'] = (screen.width || 0) + ' × ' + (screen.height || 0);
        info['视口尺寸'] = window.innerWidth + ' × ' + window.innerHeight;
        info['像素密度'] = String(window.devicePixelRatio || 1) + 'x';
        info['CPU核心数'] = nav.hardwareConcurrency ? String(nav.hardwareConcurrency) + ' 核' : '未知';
        info['设备内存'] = nav.deviceMemory ? String(nav.deviceMemory) + ' GB' : '未知';
        info['时区'] = (Intl.DateTimeFormat().resolvedOptions().timeZone || '未知');
        info['文档字符集'] = document.characterSet || '';
        info['DOM节点总数'] = String(document.querySelectorAll('*').length);
        info['脚本标签数'] = String(document.querySelectorAll('script').length);
        info['样式标签数'] = String(document.querySelectorAll('link[rel=stylesheet],style').length);
        info['图片标签数'] = String(document.querySelectorAll('img').length);
        info['链接标签数'] = String(document.querySelectorAll('a').length);
      }
      try {
        if (performance.memory && performance.memory.usedJSHeapSize) {
          info['JS堆内存(已用)'] = (performance.memory.usedJSHeapSize / 1024 / 1024).toFixed(1) + ' MB';
          info['JS堆内存(总量)'] = (performance.memory.totalJSHeapSize / 1024 / 1024).toFixed(1) + ' MB';
          if (options.showExtraInfo) info['JS堆内存(上限)'] = (performance.memory.jsHeapSizeLimit / 1024 / 1024).toFixed(1) + ' MB';
        }
      } catch (e) {}
      try {
        var timing = performance.timing;
        if (timing) {
          var loadTime = timing.loadEventEnd - timing.navigationStart;
          var domReady = timing.domContentLoadedEventEnd - timing.navigationStart;
          if (loadTime > 0) info['页面加载耗时'] = loadTime + ' ms';
          if (domReady > 0) info['DOM就绪耗时'] = domReady + ' ms';
        }
      } catch(e) {}
      // captureEventListeners：附加事件监听器统计
      if (options.captureEventListeners && Object.keys(trackedListeners).length > 0) {
        try {
          var elKeys = Object.keys(trackedListeners).filter(function(k) { return trackedListeners[k] > 0; });
          if (elKeys.length > 0) {
            info['事件监听器'] = elKeys.slice(0, 20).map(function(k) { return k + '(' + trackedListeners[k] + ')'; }).join('  ');
          }
        } catch(e) {}
      }
      return info;
    }

    function collectSource() {
      try { return document.documentElement ? document.documentElement.outerHTML : ''; } catch (e) { return ''; }
    }

    function sendSnapshot(includeSource, explicitRequest) {
      if (!options.enabled || document.hidden || (!explicitRequest && !options.panelOpen)) return;
      try {
        var assets = collectLinkedAssets();
        post({
          kind: 'snapshot',
          ts: Date.now(),
          url: location.href || '',
          title: document.title || '',
          info: collectInfo(),
          elements: collectDomElements(),
          resources: options.resourcesEnabled ? collectResources() : [],
          linkedScripts: assets.scripts,
          linkedStyles: assets.styles,
          objects: collectDebugObjects(),
          storage: {
            localStorage: collectStorage(window.localStorage),
            sessionStorage: collectStorage(window.sessionStorage),
            cookies: (document.cookie || '').split(';').map(function(item){ return item.trim(); }).filter(Boolean).map(function(item){
              var idx = item.indexOf('=');
              return idx >= 0 ? { key: item.slice(0, idx), value: item.slice(idx + 1) } : { key: item, value: '' };
            })
          },
          source: includeSource ? collectSource() : undefined
        });
      } catch (e) {}
    }

    function runtimeActive() {
      return options.enabled && options.panelOpen && !document.hidden;
    }

    function performanceSamplingActive() {
      return options.enabled && !document.hidden;
    }

    function stopPerfTimer() {
      if (perfTimerId) clearInterval(perfTimerId);
      perfTimerId = 0;
      if (perfRafId && window.cancelAnimationFrame) cancelAnimationFrame(perfRafId);
      perfRafId = 0;
    }

    function startPerfTimer() {
      if (!performanceSamplingActive() || perfTimerId) return;
      var lastTs = Date.now();
      var frameCount = 0;
      function countFrame() {
        if (!performanceSamplingActive()) { perfRafId = 0; return; }
        frameCount++;
        perfRafId = requestAnimationFrame ? requestAnimationFrame(countFrame) : 0;
      }
      if (window.requestAnimationFrame) perfRafId = requestAnimationFrame(countFrame);
      perfTimerId = setInterval(function() {
        if (!performanceSamplingActive()) { stopPerfTimer(); return; }
        try {
          var now = Date.now();
          var delta = now - lastTs;
          var fps = delta > 0 ? (frameCount * 1000 / delta) : 0;
          frameCount = 0;
          lastTs = now;
          var memoryMb = 0;
          try {
            if (performance.memory && performance.memory.usedJSHeapSize) {
              memoryMb = performance.memory.usedJSHeapSize / 1024 / 1024;
            }
          } catch (e) {}
          post({ kind: 'perf', ts: now, fps: fps, memoryMb: memoryMb });
        } catch (e) {}
      }, 1000);
    }

    function stopSnapshotCollection() {
      if (observer) observer.disconnect();
      clearTimeout(mutationTimer);
      mutationTimer = 0;
    }

    function scheduleSnapshot(includeSource, explicitRequest) {
      clearTimeout(mutationTimer);
      if (!options.enabled || document.hidden || (!explicitRequest && !options.panelOpen)) return;
      mutationTimer = setTimeout(function() {
        mutationTimer = 0;
        sendSnapshot(includeSource, explicitRequest);
      }, explicitRequest ? 0 : 800);
    }

    function startSnapshotCollection() {
      if (!runtimeActive() || !options.autoRefreshElements || !window.MutationObserver) return;
      if (!observer) {
        observer = new MutationObserver(function() {
          scheduleSnapshot(options.sourceNeeded, false);
        });
      }
      try { observer.observe(document.documentElement || document.body, { subtree: true, childList: true, attributes: true, characterData: true }); } catch (e) {}
    }

    function syncRuntime() {
      if (performanceSamplingActive()) {
        startPerfTimer();
      } else {
        stopPerfTimer();
      }
      if (runtimeActive()) {
        startSnapshotCollection();
        if (options.snapshotNeeded) scheduleSnapshot(options.sourceNeeded, false);
      } else {
        stopSnapshotCollection();
      }
    }

    function onVisibilityChange() { syncRuntime(); }
    document.addEventListener('visibilitychange', onVisibilityChange);
    destroyers.push(function() {
      stopPerfTimer();
      stopSnapshotCollection();
      document.removeEventListener('visibilitychange', onVisibilityChange);
    });

    if (options.overrideConsole) {
      console.log = function(){ postEntry('LOG', arguments, 'console.log'); if (original.log) original.log.apply(console, arguments); };
      console.info = function(){ postEntry('INFO', arguments, 'console.info'); if (original.info) original.info.apply(console, arguments); };
      console.warn = function(){ postEntry('WARN', arguments, 'console.warn'); if (original.warn) original.warn.apply(console, arguments); };
      console.error = function(){ postEntry('ERROR', arguments, 'console.error'); if (original.error) original.error.apply(console, arguments); };
      console.debug = function(){ postEntry('DEBUG', arguments, 'console.debug'); if (original.debug) original.debug.apply(console, arguments); };
      console.trace = function(){ postEntry('DEBUG', arguments, 'console.trace'); if (original.trace) original.trace.apply(console, arguments); };
      console.clear = function(){ try { bridge.clear(); } catch (e) {} if (original.clear) original.clear.apply(console, arguments); };
    }

    var onWindowError = null;
    var onUnhandledRejection = null;
    if (options.captureGlobalErrors) {
      onWindowError = function(e) {
        try {
          var msg = e && e.message ? e.message : 'unknown error';
          var extra = [];
          if (e && e.filename) extra.push(e.filename + ':' + e.lineno + ':' + e.colno);
          if (e && e.error && e.error.stack) extra.push(String(e.error.stack));
          postEntry('ERROR', [msg].concat(extra), 'window.error');
          if (options.autoShowOnError && window.__vds_console_open__) window.__vds_console_open__(true);
        } catch (err) {}
      };
      onUnhandledRejection = function(e) {
        try {
          var reason = e && e.reason;
          var text = reason && reason.stack ? reason.stack : safeStringify(reason);
          postEntry('ERROR', [text], 'unhandledrejection');
          if (options.autoShowOnError && window.__vds_console_open__) window.__vds_console_open__(true);
        } catch (err) {}
      };
      window.addEventListener('error', onWindowError);
      window.addEventListener('unhandledrejection', onUnhandledRejection);
      destroyers.push(function() {
        window.removeEventListener('error', onWindowError);
        window.removeEventListener('unhandledrejection', onUnhandledRejection);
      });
    }

    var networkSequence = 0;
    function boundedBody(value) {
      if (value === undefined || value === null) return '';
      if (typeof value === 'string') return value.slice(0, 4096);
      try { return JSON.stringify(value).slice(0, 4096); } catch(e) { return String(value).slice(0, 4096); }
    }
    if (window.fetch) {
      var originalFetch = window.fetch.bind(window);
      window.fetch = function() {
        var req = arguments[0];
        var url = '';
        var method = 'GET';
        var startTs = Date.now();
        var requestId = 'fetch-' + startTs + '-' + (++networkSequence);
        var requestHeaders = {};
        var requestBody = '';
        try {
          url = typeof req === 'string' ? req : (req && req.url ? req.url : '');
          method = (arguments[1] && arguments[1].method) || (req && req.method) || 'GET';
          var headerSource = (arguments[1] && arguments[1].headers) || (req && req.headers);
          if (headerSource && typeof Headers !== 'undefined') new Headers(headerSource).forEach(function(value, key) { requestHeaders[key] = value; });
          requestBody = boundedBody(arguments[1] && arguments[1].body);
          post({ kind: 'network', requestId: requestId, phase: 'request', ts: startTs, name: url, method: method, status: 'pending', type: 'fetch', size: '-', time: '-', requestHeaders: requestHeaders, requestBody: requestBody });
          if (!requestBody && req && typeof req.clone === 'function') {
            req.clone().text().then(function(text) {
              post({ kind: 'network', requestId: requestId, phase: 'request', ts: startTs, name: url, method: method, status: 'pending', type: 'fetch', size: '-', time: '-', requestHeaders: requestHeaders, requestBody: boundedBody(text) });
            }).catch(function(){});
          }
        } catch (e) {}
        return originalFetch.apply(this, arguments).then(function(resp) {
          try {
            var elapsed = Date.now() - startTs;
            var size = resp.headers.get('content-length') || '-';
            var responseHeaders = {};
            try { resp.headers.forEach(function(value, key) { responseHeaders[key] = value; }); } catch(e) {}
            var responseBase = { kind: 'network', requestId: requestId, phase: 'response', ts: Date.now(), name: url, method: method, status: String(resp.status), type: 'fetch', size: size, time: elapsed + 'ms', responseHeaders: responseHeaders };
            post(responseBase);
            resp.clone().text().then(function(text) {
              responseBase.responseBody = boundedBody(text);
              post(responseBase);
            }).catch(function(){});
          } catch (e) {}
          return resp;
        }).catch(function(err) {
          try { post({ kind: 'network', requestId: requestId, phase: 'error', ts: Date.now(), name: url, method: method, status: 'ERR', type: 'fetch', size: '-', time: (Date.now() - startTs) + 'ms', error: String(err) }); } catch (e) {}
          throw err;
        });
      };
      destroyers.push(function(){ window.fetch = originalFetch; });
    }

    if (window.XMLHttpRequest && window.XMLHttpRequest.prototype) {
      var XHR = window.XMLHttpRequest.prototype;
      var open = XHR.open;
      var send = XHR.send;
      var setRequestHeader = XHR.setRequestHeader;
      XHR.open = function(method, url) { this.__vds_method = method; this.__vds_url = url; this.__vds_start = 0; this.__vds_headers = {}; this.__vds_request_id = 'xhr-' + Date.now() + '-' + (++networkSequence); return open.apply(this, arguments); };
      XHR.setRequestHeader = function(name, value) { this.__vds_headers[name] = value; return setRequestHeader.apply(this, arguments); };
      XHR.send = function() {
        var xhr = this;
        var method = xhr.__vds_method || 'GET';
        var url = xhr.__vds_url || '';
        xhr.__vds_start = Date.now();
        var requestBody = boundedBody(arguments[0]);
        post({ kind: 'network', requestId: xhr.__vds_request_id, phase: 'request', ts: Date.now(), name: url, method: method, status: 'pending', type: 'xhr', size: '-', time: '-', requestHeaders: xhr.__vds_headers || {}, requestBody: requestBody });
        function done() {
          cleanup();
          var elapsed = Date.now() - (xhr.__vds_start || Date.now());
          var size = xhr.getResponseHeader ? (xhr.getResponseHeader('content-length') || '-') : '-';
          var responseHeaders = {};
          try {
            (xhr.getAllResponseHeaders() || '').trim().split(/[\r\n]+/).forEach(function(line) {
              var index = line.indexOf(':');
              if (index > 0) responseHeaders[line.slice(0, index).trim().toLowerCase()] = line.slice(index + 1).trim();
            });
          } catch(e) {}
          var responseBody = '';
          try {
            if (!xhr.responseType || xhr.responseType === 'text') responseBody = boundedBody(xhr.responseText);
            else if (xhr.responseType === 'json') responseBody = boundedBody(xhr.response);
            else responseBody = '[responseType=' + xhr.responseType + ']';
          } catch(e) { responseBody = '[unavailable]'; }
          post({ kind: 'network', requestId: xhr.__vds_request_id, phase: 'response', ts: Date.now(), name: url, method: method, status: String(xhr.status), type: 'xhr', size: size, time: elapsed + 'ms', responseHeaders: responseHeaders, responseBody: responseBody });
        }
        function fail() {
          cleanup();
          var elapsed = Date.now() - (xhr.__vds_start || Date.now());
          post({ kind: 'network', requestId: xhr.__vds_request_id, phase: 'error', ts: Date.now(), name: url, method: method, status: 'ERR', type: 'xhr', size: '-', time: elapsed + 'ms', error: 'XHR failed' });
        }
        function cleanup() { xhr.removeEventListener('load', done); xhr.removeEventListener('error', fail); xhr.removeEventListener('abort', fail); xhr.removeEventListener('timeout', fail); }
        xhr.addEventListener('load', done);
        xhr.addEventListener('error', fail);
        xhr.addEventListener('abort', fail);
        xhr.addEventListener('timeout', fail);
        return send.apply(this, arguments);
      };
      destroyers.push(function(){ XHR.open = open; XHR.send = send; XHR.setRequestHeader = setRequestHeader; });
    }

    // ★ captureEventListeners：通过 monkey-patch 追踪页面事件监听器
    var trackedListeners = {}; // key = "target:type", value = count
    var trackedListenerKeyCount = 0;
    var maxTrackedListenerKeys = 256;
    var knownTrackedEventTypes = {
      click:1, dblclick:1, contextmenu:1, input:1, change:1, submit:1,
      keydown:1, keyup:1, keypress:1, focus:1, blur:1, focusin:1, focusout:1,
      pointerdown:1, pointerup:1, pointermove:1, pointercancel:1,
      mousedown:1, mouseup:1, mousemove:1, mouseenter:1, mouseleave:1, wheel:1,
      touchstart:1, touchend:1, touchmove:1, touchcancel:1,
      scroll:1, resize:1, load:1, error:1, unhandledrejection:1,
      visibilitychange:1, DOMContentLoaded:1, beforeunload:1,
      animationstart:1, animationend:1, animationiteration:1,
      transitionstart:1, transitionend:1, dragstart:1, dragend:1, dragover:1, drop:1
    };
    if (options.captureEventListeners && typeof EventTarget !== 'undefined' && EventTarget.prototype) {
      var origAddEL   = EventTarget.prototype.addEventListener;
      var origRemoveEL = EventTarget.prototype.removeEventListener;
      EventTarget.prototype.addEventListener = function(type, listener, opts) {
        try {
          var t = this;
          var targetId = '';
          if (t === window) targetId = 'window';
          else if (t === document) targetId = 'document';
          else if (t.id) targetId = '#' + t.id;
          else if (t.tagName) targetId = '<' + t.tagName.toLowerCase() + '>';
          else targetId = 'node';
          if (knownTrackedEventTypes[type]) {
            var key = targetId + ':' + type;
            if (trackedListeners[key]) trackedListeners[key]++;
            else if (trackedListenerKeyCount < maxTrackedListenerKeys) {
              trackedListeners[key] = 1;
              trackedListenerKeyCount++;
            }
          }
        } catch(e) {}
        return origAddEL.apply(this, arguments);
      };
      EventTarget.prototype.removeEventListener = function(type, listener, opts) {
        try {
          var t = this;
          var targetId = '';
          if (t === window) targetId = 'window';
          else if (t === document) targetId = 'document';
          else if (t.id) targetId = '#' + t.id;
          else if (t.tagName) targetId = '<' + t.tagName.toLowerCase() + '>';
          else targetId = 'node';
          var key = targetId + ':' + type;
          if (trackedListeners[key]) {
            trackedListeners[key]--;
            if (trackedListeners[key] <= 0) {
              delete trackedListeners[key];
              trackedListenerKeyCount = Math.max(0, trackedListenerKeyCount - 1);
            }
          }
        } catch(e) {}
        return origRemoveEL.apply(this, arguments);
      };
      destroyers.push(function() {
        try {
          EventTarget.prototype.addEventListener    = origAddEL;
          EventTarget.prototype.removeEventListener = origRemoveEL;
        } catch(e) {}
      });
    }

    window.__vds_console_snapshot__ = function() { scheduleSnapshot(true, true); };
    window.__vds_console_exec__ = function(code) {
      if (!options.enableJsExecution) {
        throw new Error('[VDS] JS 执行已被禁用（设置中已关闭"启用 JS 执行"）');
      }
      return window.eval(code);
    };
    window.__vds_console_configure__ = function(next) {
      try {
        next = next || {};
        if (typeof next.consoleEnabled === 'boolean') options.enabled = next.consoleEnabled;
        if (typeof next.panelOpen === 'boolean') options.panelOpen = next.panelOpen;
        if (typeof next.snapshotNeeded === 'boolean') options.snapshotNeeded = next.snapshotNeeded;
        if (typeof next.sourceNeeded === 'boolean') options.sourceNeeded = next.sourceNeeded;
        syncRuntime();
      } catch (e) {}
    };
    window.__vds_console_open__ = function(opened) {
      try { window.__vds_console_configure__({ panelOpen: !!opened }); } catch (e) {}
    };
    window.__vds_console_destroy__ = function() {
      try {
        console.log = original.log || console.log;
        console.info = original.info || console.info;
        console.warn = original.warn || console.warn;
        console.error = original.error || console.error;
        console.debug = original.debug || console.debug;
        console.trace = original.trace || console.trace;
        console.clear = original.clear || console.clear;
        if (observer) observer.disconnect();
        try { clearTimeout(mutationTimer); } catch(e) {}
        try { if (postFlushTimer) clearTimeout(postFlushTimer); postFlushTimer = 0; postQueue = []; postQueueBytes = 0; } catch(e) {}
        destroyers.forEach(function(fn){ try { fn(); } catch (e) {} });
        delete window.__vds_console_ready__;
        delete window.__vds_console_snapshot__;
        delete window.__vds_console_exec__;
        delete window.__vds_console_open__;
        delete window.__vds_console_configure__;
      } catch (e) {}
    };

    window.__vds_console_ready__ = true;
    syncRuntime();
  } catch (e) {}
})();
""".trimIndent()

fun buildConsoleDestroyScript(): String = """
(function(){
  try { if (window.__vds_console_destroy__) window.__vds_console_destroy__(); } catch (e) {}
})();
""".trimIndent()

fun buildConsoleRequestSnapshotScript(): String = """
(function(){
  try { if (window.__vds_console_snapshot__) window.__vds_console_snapshot__(); } catch (e) {}
})();
""".trimIndent()

fun buildConsoleRuntimeConfigScript(
    consoleEnabled: Boolean,
    panelOpen: Boolean,
    snapshotNeeded: Boolean,
    sourceNeeded: Boolean
): String {
    val config = JSONObject()
        .put("consoleEnabled", consoleEnabled)
        .put("panelOpen", panelOpen)
        .put("snapshotNeeded", snapshotNeeded)
        .put("sourceNeeded", sourceNeeded)
        .toString()
    return """
(function(){
  try { if (window.__vds_console_configure__) window.__vds_console_configure__($config); } catch (e) {}
})();
""".trimIndent()
}

fun buildConsoleEvalScript(code: String): String {
    // 将代码按行拆分，每行用JSON序列化，再在JS端join还原，避免注释或特殊字符破坏JSON
    val lines = code.lines()
    val jsonLines = JSONArray().also { arr -> lines.forEach { arr.put(it) } }.toString()
    return """
(function(){
  try {
    if (!window.__vds_console_exec__) return;
    var lines = $jsonLines;
    var src = lines.join('\n');
    var result = window.eval(src);
    if (result !== undefined) {
      try {
        var output;
        if (result === null) output = 'null';
        else if (typeof result === 'object') {
          output = JSON.stringify(result, function(k,v){
            if (typeof v === 'function') return '[Function ' + (v.name||'anonymous') + ']';
            if (typeof v === 'undefined') return 'undefined';
            return v;
          }, 2);
        } else { output = String(result); }
        console.log('< ' + output);
      } catch(se) { console.log('< ' + String(result)); }
    }
  } catch (e) { try { console.error(e && e.message ? e.message : String(e)); } catch (err) {} }
})();
""".trimIndent()
}

// ★ 修复：清空日志后重新注入bootstrap脚本，使新日志可以立即触发，无需退出重进
fun buildConsoleReinjectScript(configJson: String): String = """
(function(){
  try {
    if (window.__vds_console_destroy__) window.__vds_console_destroy__();
  } catch(e) {}
  ${buildConsoleBootstrapScript(configJson)}
})();
""".trimIndent()

// ★ 高亮指定文字的注入脚本
fun buildHighlightScript(text: String): String {
    if (text.isBlank()) {
        return """
(function(){
  try {
    document.querySelectorAll('[data-vds-highlight]').forEach(function(el) {
      var parent = el.parentNode;
      if (parent) { parent.replaceChild(document.createTextNode(el.textContent || ''), el); parent.normalize(); }
    });
  } catch(e) {}
})();
""".trimIndent()
    }
    // 直接用JSONObject.quote序列化文字为JSON字符串字面量，在JS中直接赋值（不需要JSON.parse）
    val jsonText = JSONObject.quote(text)
    return """
(function(){
  try {
    // 先清除旧高亮
    document.querySelectorAll('[data-vds-highlight]').forEach(function(el) {
      var parent = el.parentNode;
      if (parent) { parent.replaceChild(document.createTextNode(el.textContent || ''), el); parent.normalize(); }
    });
    var searchText = $jsonText;
    if (!searchText) return;
    var walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, null, false);
    var nodes = [];
    var node;
    while ((node = walker.nextNode())) {
      if (node.nodeValue && node.nodeValue.indexOf(searchText) >= 0 && node.parentElement && node.parentElement.tagName !== 'SCRIPT' && node.parentElement.tagName !== 'STYLE') {
        nodes.push(node);
      }
    }
    nodes.forEach(function(textNode) {
      var parts = textNode.nodeValue.split(searchText);
      if (parts.length < 2) return;
      var frag = document.createDocumentFragment();
      parts.forEach(function(part, i) {
        if (i > 0) {
          var mark = document.createElement('mark');
          mark.setAttribute('data-vds-highlight', '1');
          mark.style.cssText = 'background:#FFD700;color:#000;padding:1px 2px;border-radius:2px;';
          mark.textContent = searchText;
          frag.appendChild(mark);
        }
        if (part) frag.appendChild(document.createTextNode(part));
      });
      textNode.parentNode.replaceChild(frag, textNode);
    });
    if (nodes.length > 0) {
      console.log('[VDS] 高亮完成，共标注 ' + nodes.length + ' 处');
    }
  } catch(e) { console.error('[VDS] 高亮失败:', e && e.message ? e.message : String(e)); }
})();
""".trimIndent()
}

fun buildConsoleSettingsJson(state: PreviewConsoleState): String {
    return JSONObject().apply {
        put("asyncRendering", state.asyncRendering)
        put("enableJsExecution", state.enableJsExecution)
        put("captureGlobalErrors", state.captureGlobalErrors)
        put("overrideConsole", state.overrideConsole)
        put("autoRefreshElements", state.autoRefreshElements)
        put("resourcesEnabled", state.resourcesEnabled)
        put("autoShowOnError", state.autoShowOnError)
        put("showExtraInfo", state.showExtraInfo)
        put("showNonEnumerable", state.showNonEnumerable)
        put("getAccessorValues", state.getAccessorValues)
        put("captureEventListeners", state.captureEventListeners)
        put("hideDevtoolsWhenClosed", state.hideDevtoolsWhenClosed)
        put("showLineNumbers", state.showLineNumbers)
        put("maxLogs", if (state.unlimitedLogs) -1 else state.maxLogs)
    }.toString()
}

fun recordSvgCacheCleared(state: PreviewConsoleState) {
    state.addSystemLog("已清理 SVG/WebView 缓存并刷新页面")
}

enum class PreviewConsoleLevel { LOG, INFO, WARN, ERROR, DEBUG, NETWORK, SYSTEM }

enum class PreviewConsoleTab(val label: String) {
    LOG("日志"), ELEMENTS("元素"), OBJECTS("对象"), NETWORK("网络"), RESOURCES("资源"), SOURCE("源码"), INFO("信息"), DIAGNOSTICS("诊断"), SNIPPET("片段"), MONITOR("监控"), HIGHLIGHT("高亮"), SETTINGS("设置")
}

enum class PreviewConsoleThemeMode(val label: String) { AUTO("跟随系统"), LIGHT("亮色"), DARK("暗色") }

data class PreviewConsoleEntry(
    val id: Long = System.nanoTime(),
    val level: PreviewConsoleLevel,
    val text: String,
    val source: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val args: List<String> = emptyList()
)

data class PreviewNetworkEntry(
    val id: Long = System.nanoTime(),
    val name: String,
    val method: String,
    val status: String,
    val type: String,
    val size: String,
    val time: String,
    val source: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val requestId: String = id.toString(),
    val phase: String = "response",
    val requestHeaders: Map<String, String> = emptyMap(),
    val responseHeaders: Map<String, String> = emptyMap(),
    val requestBody: String = "",
    val responseBody: String = "",
    val error: String = ""
)

data class PreviewDomElement(
    val id: Long = System.nanoTime(),
    val tag: String,
    val elementId: String,
    val classes: String,
    val text: String,
    val path: String,
    val width: Int = 0,
    val height: Int = 0,
    val x: Int = 0,
    val y: Int = 0,
    val computedStyle: Map<String, String> = emptyMap(),
    val attributes: Map<String, String> = emptyMap()
)

data class PreviewKeyValueItem(val key: String, val value: String)

data class PreviewStorageSection(val title: String, val items: List<PreviewKeyValueItem>)

data class PreviewInfoItem(val key: String, val value: String)

data class PreviewPerfSample(val timestamp: Long, val fps: Float, val memoryMb: Float)

// 预置代码片段分类
data class SnippetCategory(val name: String, val snippets: List<SnippetItem>)
data class SnippetItem(val name: String, val code: String)

val PRESET_SNIPPET_CATEGORIES = listOf(
    SnippetCategory("DOM 操作", listOf(
        SnippetItem("查询所有元素", """
// 列出页面所有元素及其层级
var elements = document.querySelectorAll('*');
console.log('共 ' + elements.length + ' 个元素');
Array.from(elements).slice(0, 20).forEach(function(el) {
  console.log(el.tagName.toLowerCase() + (el.id ? '#' + el.id : '') + (el.className ? '.' + el.className.split(' ').join('.') : ''));
});
""".trim()),
        SnippetItem("修改页面样式", """
// 给所有段落添加高亮边框
document.querySelectorAll('p').forEach(function(el) {
  el.style.border = '2px solid #ff6b6b';
  el.style.padding = '4px';
});
console.log('已标注 ' + document.querySelectorAll('p').length + ' 个 <p> 元素');
""".trim()),
        SnippetItem("获取表单数据", """
// 收集页面所有 input 的值
var inputs = document.querySelectorAll('input, textarea, select');
inputs.forEach(function(input) {
  console.log('[' + input.type + '] ' + (input.name || input.id || '未命名') + ' = ' + input.value);
});
""".trim()),
        SnippetItem("查找最大元素", """
// 找出页面中面积最大的元素
var maxArea = 0, maxEl = null;
document.querySelectorAll('*').forEach(function(el) {
  var r = el.getBoundingClientRect();
  var area = r.width * r.height;
  if (area > maxArea) { maxArea = area; maxEl = el; }
});
if (maxEl) {
  console.log('最大元素:', maxEl.tagName, maxEl.id ? '#' + maxEl.id : '', Math.round(maxArea) + 'px²');
}
""".trim())
    )),
    SnippetCategory("存储 & Cookie", listOf(
        SnippetItem("查看 localStorage", """
// 输出所有 localStorage 条目
if (localStorage.length === 0) {
  console.log('localStorage 为空');
} else {
  for (var i = 0; i < localStorage.length; i++) {
    var key = localStorage.key(i);
    console.log(key + ' :', localStorage.getItem(key));
  }
}
""".trim()),
        SnippetItem("写入测试数据", """
// 写入并读取一条测试数据
localStorage.setItem('vds_test', JSON.stringify({ ts: Date.now(), val: 'hello VDS' }));
console.log('写入成功:', localStorage.getItem('vds_test'));
""".trim()),
        SnippetItem("清除所有存储", """
// 清除 localStorage 和 sessionStorage
localStorage.clear();
sessionStorage.clear();
console.warn('已清除所有本地存储');
""".trim()),
        SnippetItem("输出所有 Cookie", """
// 解析并打印全部 Cookie
var cookies = document.cookie.split(';').map(function(c){ return c.trim(); }).filter(Boolean);
if (cookies.length === 0) {
  console.log('暂无 Cookie');
} else {
  cookies.forEach(function(c){ console.log(c); });
}
""".trim())
    )),
    SnippetCategory("性能检测", listOf(
        SnippetItem("页面加载耗时", """
// 输出页面各阶段性能时间（兼容新旧 API）
var entries = performance.getEntriesByType('navigation');
if (entries && entries.length > 0) {
  var nav = entries[0];
  console.log('DNS解析:', Math.round(nav.domainLookupEnd - nav.domainLookupStart) + 'ms');
  console.log('TCP连接:', Math.round(nav.connectEnd - nav.connectStart) + 'ms');
  console.log('首字节(TTFB):', Math.round(nav.responseStart) + 'ms');
  console.log('DOM可交互:', Math.round(nav.domInteractive) + 'ms');
  console.log('DOM解析完成:', Math.round(nav.domContentLoadedEventEnd) + 'ms');
  console.log('页面全加载:', Math.round(nav.loadEventEnd) + 'ms');
} else if (performance.timing) {
  var t = performance.timing;
  var start = t.navigationStart;
  console.log('DNS解析:', (t.domainLookupEnd - t.domainLookupStart) + 'ms');
  console.log('首字节(TTFB):', (t.responseStart - start) + 'ms');
  console.log('DOM解析:', (t.domContentLoadedEventEnd - start) + 'ms');
  console.log('页面全加载:', (t.loadEventEnd - start) + 'ms');
} else {
  console.warn('当前环境不支持 Navigation Timing API');
}
""".trim()),
        SnippetItem("资源加载列表", """
// 列出所有加载的资源及耗时
var entries = performance.getEntriesByType('resource');
entries.slice(0, 15).forEach(function(e) {
  var name = e.name.split('/').pop().slice(0, 30);
  console.log('[' + e.initiatorType + '] ' + name + ' - ' + Math.round(e.duration) + 'ms (' + Math.round(e.transferSize / 1024) + 'KB)');
});
console.log('共 ' + entries.length + ' 条资源记录');
""".trim()),
        SnippetItem("内存快照", """
// 输出当前 JS 堆内存使用情况
if (performance.memory) {
  var m = performance.memory;
  console.log('已使用:', (m.usedJSHeapSize / 1048576).toFixed(2) + ' MB');
  console.log('已分配:', (m.totalJSHeapSize / 1048576).toFixed(2) + ' MB');
  console.log('上限:', (m.jsHeapSizeLimit / 1048576).toFixed(2) + ' MB');
  console.log('使用率:', ((m.usedJSHeapSize / m.jsHeapSizeLimit) * 100).toFixed(1) + '%');
} else {
  console.warn('当前环境不支持 performance.memory');
}
""".trim()),
        SnippetItem("检测内存泄漏", """
// 多次采样对比内存增长（需要支持 performance.memory 的环境）
if (!performance.memory) {
  console.warn('当前环境不支持 performance.memory，无法检测内存泄漏');
} else {
  var _leakSamples = [];
  var _leakCount = 0;
  var _leakTimer = setInterval(function() {
    var mb = (performance.memory.usedJSHeapSize / 1048576).toFixed(2);
    _leakSamples.push(parseFloat(mb));
    console.log('采样 #' + (++_leakCount) + ': ' + mb + ' MB');
    if (_leakCount >= 5) {
      clearInterval(_leakTimer);
      var delta = _leakSamples[_leakSamples.length-1] - _leakSamples[0];
      console.log(delta > 1 ? '⚠️ 可能存在内存增长: +' + delta.toFixed(2) + ' MB' : '✅ 内存稳定');
    }
  }, 500);
}
""".trim())
    )),
    SnippetCategory("网络 & API", listOf(
        SnippetItem("发送 GET 请求", """
// 发送一个测试 GET 请求
fetch('https://httpbin.org/get?source=vds')
  .then(function(r) { return r.json(); })
  .then(function(data) { console.log('响应:', JSON.stringify(data, null, 2)); })
  .catch(function(e) { console.error('请求失败:', e.message); });
""".trim()),
        SnippetItem("发送 POST 请求", """
// 发送一个测试 POST 请求
fetch('https://httpbin.org/post', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ app: 'VDS', ts: Date.now() })
}).then(function(r) { return r.json(); })
  .then(function(data) { console.log('POST 响应状态:', data.url); })
  .catch(function(e) { console.error('POST 失败:', e.message); });
""".trim()),
        SnippetItem("检查网络状态", """
// 检测当前网络连通性
console.log('在线状态:', navigator.onLine ? '在线 ✅' : '离线 ❌');
if (navigator.connection) {
  var c = navigator.connection;
  console.log('连接类型:', c.effectiveType || '未知');
  console.log('下行速度:', c.downlink ? c.downlink + ' Mbps' : '未知');
  console.log('往返延迟:', c.rtt ? c.rtt + ' ms' : '未知');
} else {
  console.log('Network Information API 不可用');
}
""".trim())
    )),
    SnippetCategory("安全检测", listOf(
        SnippetItem("XSS 注入检测", """
// 检测常见 XSS 漏洞点：未编码的内联事件和可疑标签
var risks = [];
document.querySelectorAll('[onclick],[onload],[onerror],[onmouseover]').forEach(function(el) {
  risks.push('内联事件: ' + el.tagName + ' ' + el.outerHTML.slice(0, 80));
});
document.querySelectorAll('a[href^="javascript:"]').forEach(function(el) {
  risks.push('JS伪协议链接: ' + el.href.slice(0, 60));
});
document.querySelectorAll('iframe, object, embed').forEach(function(el) {
  risks.push('嵌入标签: ' + el.tagName + ' src=' + (el.src || el.data || '?'));
});
if (risks.length === 0) {
  console.log('✅ 未检测到明显 XSS 风险点');
} else {
  console.warn('⚠️ 发现 ' + risks.length + ' 个潜在风险点:');
  risks.forEach(function(r) { console.warn(r); });
}
""".trim()),
        SnippetItem("HTTPS / 混合内容检测", """
// 检测页面协议及混合内容（HTTP资源）
console.log('页面协议:', location.protocol);
if (location.protocol !== 'https:') {
  console.warn('⚠️ 当前页面未使用 HTTPS，传输内容可能被截获');
} else {
  console.log('✅ 页面使用 HTTPS');
}
var httpResources = performance.getEntriesByType('resource')
  .filter(function(e) { return e.name.startsWith('http://'); });
if (httpResources.length > 0) {
  console.warn('⚠️ 发现 ' + httpResources.length + ' 个混合内容(HTTP)资源:');
  httpResources.slice(0, 10).forEach(function(e) { console.warn(e.name); });
} else {
  console.log('✅ 未发现混合内容');
}
""".trim()),
        SnippetItem("敏感信息泄漏检测", """
// 检测本地存储中是否含疑似敏感键
var keywords = ['token','secret','password','passwd','auth','apikey','credential','private','key'];
var found = [];
[localStorage, sessionStorage].forEach(function(store, idx) {
  var label = idx === 0 ? 'localStorage' : 'sessionStorage';
  try {
    for (var i = 0; i < store.length; i++) {
      var k = store.key(i); var kl = k.toLowerCase();
      if (keywords.some(function(kw) { return kl.includes(kw); })) {
        found.push(label + '.' + k + ' = ' + String(store.getItem(k)).slice(0, 40));
      }
    }
  } catch(e) {}
});
if (found.length === 0) { console.log('✅ 未检测到疑似敏感存储键'); }
else { console.warn('⚠️ 发现 ' + found.length + ' 个疑似敏感键:'); found.forEach(function(f) { console.warn(f); }); }
""".trim()),
        SnippetItem("第三方脚本检测", """
// 列出所有外部第三方脚本来源及 SRI 完整性检查
var currentHost = location.hostname;
var scripts = Array.from(document.querySelectorAll('script[src]'));
var thirdParty = scripts.filter(function(s) {
  try { return new URL(s.src).hostname !== currentHost; } catch(e) { return false; }
});
console.log('总脚本数:', scripts.length, '| 第三方:', thirdParty.length);
if (thirdParty.length === 0) { console.log('✅ 未引入第三方脚本'); }
else {
  thirdParty.forEach(function(s) {
    var flags = [(s.async ? 'async' : ''), (s.defer ? 'defer' : ''), (s.integrity ? 'SRI✅' : '无SRI⚠️')].filter(Boolean).join(', ');
    console.warn('[第三方] ' + s.src.slice(0, 80) + ' [' + flags + ']');
  });
}
""".trim()),
        SnippetItem("CSP / 安全 meta 标签检查", """
// 检测页面安全相关 meta 标签配置
var checks = [
  { sel: 'meta[http-equiv="Content-Security-Policy"]', label: 'CSP' },
  { sel: 'meta[name="referrer"]', label: 'Referrer-Policy' },
  { sel: 'meta[http-equiv="X-Content-Type-Options"]', label: 'X-Content-Type-Options' },
  { sel: 'meta[name="robots"]', label: 'Robots' }
];
checks.forEach(function(c) {
  var el = document.querySelector(c.sel);
  if (el) console.log('✅ ' + c.label + ':', el.getAttribute('content') || el.getAttribute('value') || '已设置');
  else console.warn('⚠️ ' + c.label + ': 未设置（建议在服务端响应头配置）');
});
console.log('提示：完整响应头检测需在 Network 面板查看');
""".trim())
    )),
    SnippetCategory("调试工具", listOf(
        SnippetItem("触发测试日志", """
// 批量触发各类型日志用于测试
console.log('普通日志 - LOG');
console.info('信息日志 - INFO');
console.warn('警告日志 - WARN ⚠️');
console.error('错误日志 - ERROR ❌');
console.debug('调试日志 - DEBUG');
console.log('对象:', { name: 'VDS', version: '1.0', active: true });
console.log('数组:', [1, 2, 3, 'hello', null, undefined]);
""".trim()),
        SnippetItem("触发错误测试", """
// 触发一个未捕获的错误
setTimeout(function() {
  throw new Error('这是一条测试错误，用于验证错误捕获功能');
}, 100);
console.warn('已安排一个测试错误，100ms 后触发');
""".trim()),
        SnippetItem("打印环境信息", """
// 完整打印当前运行环境
console.log('=== 运行环境 ===');
console.log('URL:', location.href);
console.log('标题:', document.title);
console.log('UA:', navigator.userAgent);
console.log('语言:', navigator.language);
console.log('时区:', Intl.DateTimeFormat().resolvedOptions().timeZone);
console.log('屏幕:', screen.width + 'x' + screen.height, '@' + window.devicePixelRatio + 'x');
console.log('视口:', window.innerWidth + 'x' + window.innerHeight);
""".trim()),
        SnippetItem("测量代码耗时", """
// 使用 performance.now() 精确测量代码执行时间
var start = performance.now();
// ——— 在这里放要测量的代码 ———
var arr = [];
for (var i = 0; i < 100000; i++) arr.push(Math.random());
arr.sort();
// ——————————————————————————
var end = performance.now();
console.log('执行耗时:', (end - start).toFixed(3) + ' ms');
""".trim())
    ))
)

@Stable
class PreviewConsoleState {
    val logs = mutableStateListOf<PreviewConsoleEntry>()
    val network = mutableStateListOf<PreviewNetworkEntry>()
    val elements = mutableStateListOf<PreviewDomElement>()
    val objects = mutableStateListOf<DebugObjectNode>()
    val storage = mutableStateListOf<PreviewStorageSection>()
    val info = mutableStateListOf<PreviewInfoItem>()
    val perf = mutableStateListOf<PreviewPerfSample>()

    var currentTab by mutableStateOf(PreviewConsoleTab.LOG)
    var logLevelFilter by mutableStateOf<PreviewConsoleLevel?>(null)
    var query by mutableStateOf("")
    var paused by mutableStateOf(false)
    // ★ 修复：expanded 控制面板展开/收起（浮动按钮↔面板）
    var expanded by mutableStateOf(false)
    var buttonOffset by mutableStateOf(Offset.Zero)

    // ★ 新增：用于通知外部重新注入脚本（清空日志后使用）
    var reinjectTrigger by mutableIntStateOf(0)

    var themeMode by mutableStateOf(PreviewConsoleThemeMode.AUTO)
    var opacity by mutableFloatStateOf(0.96f)
    var heightFraction by mutableFloatStateOf(0.78f)
    var rememberPosition by mutableStateOf(true)
    var maxLogs by mutableIntStateOf(500)
    var unlimitedLogs by mutableStateOf(false)

    var asyncRendering by mutableStateOf(true)
    var enableJsExecution by mutableStateOf(true)
    var captureGlobalErrors by mutableStateOf(true)
    var overrideConsole by mutableStateOf(true)
    var autoShowOnError by mutableStateOf(true)
    var showExtraInfo by mutableStateOf(true)
    var showNonEnumerable by mutableStateOf(false)
    var getAccessorValues by mutableStateOf(false)
    // lazyEvaluation 已移除：V8级深度懒式求值在当前JS注入方案下无法实现
    var captureEventListeners by mutableStateOf(false)
    var resourcesEnabled by mutableStateOf(true)
    var hideDevtoolsWhenClosed by mutableStateOf(false)
    var autoRefreshElements by mutableStateOf(true)
    var showLineNumbers by mutableStateOf(true)

    var currentUrl by mutableStateOf("")
    var currentTitle by mutableStateOf("")
    var sourceText by mutableStateOf("")
    var snippetText by mutableStateOf("")
    var currentFps by mutableFloatStateOf(0f)
    var currentMemoryMb by mutableFloatStateOf(0f)

    // ★ 新增设置项
    var showTimestamp by mutableStateOf(true)
    var showSource by mutableStateOf(true)
    var networkFullUrl by mutableStateOf(false)
    var showPendingRequests by mutableStateOf(true)
    var highlightErrorRequests by mutableStateOf(true)
    var pauseOnBackground by mutableStateOf(false)
    var autoScrollLogs by mutableStateOf(true)
    var highlightText by mutableStateOf("")
    var copyFeedbackToken by mutableIntStateOf(0)
    var copyFeedbackVisible by mutableStateOf(false)

    // ★ 修复：清空日志后触发重新注入，确保新日志立即可用
    fun clearLogs() {
        logs.clear()
        reinjectTrigger++
    }

    fun clearAll() {
        logs.clear(); network.clear(); elements.clear(); objects.clear(); storage.clear(); info.clear(); perf.clear()
        currentUrl = ""; currentTitle = ""; sourceText = ""; currentFps = 0f; currentMemoryMb = 0f
        reinjectTrigger++
    }

    fun updateMaxLogs(value: Int) {
        maxLogs = value.coerceAtLeast(1)
        trimCollections()
    }

    fun addLog(entry: PreviewConsoleEntry) {
        if (paused && pauseOnBackground) return
        logs.add(entry)
        trimCollections()
    }

    fun addSystemLog(text: String, source: String = "VisioDroid") {
        addLog(
            PreviewConsoleEntry(
                level = PreviewConsoleLevel.SYSTEM,
                text = text,
                source = source,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun addWarningLog(text: String, source: String = "VisioDroid") {
        addLog(
            PreviewConsoleEntry(
                level = PreviewConsoleLevel.WARN,
                text = text,
                source = source,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    fun addNetwork(entry: PreviewNetworkEntry) {
        if (paused && pauseOnBackground) return
        val existingIndex = network.indexOfFirst { it.requestId == entry.requestId }
        if (existingIndex >= 0) {
            val existing = network[existingIndex]
            val merged = mergeDebugNetworkEntry(existing.toParsed(), entry.toParsed())
            network[existingIndex] = entry.copy(
                name = merged.name, method = merged.method, status = merged.status, type = merged.type,
                size = merged.size, time = merged.time, source = merged.source, timestamp = merged.timestamp,
                phase = merged.phase, requestHeaders = merged.requestHeaders, responseHeaders = merged.responseHeaders,
                requestBody = merged.requestBody, responseBody = merged.responseBody, error = merged.error
            )
        } else {
            network.add(entry)
        }
        trimCollections()
    }

    private fun PreviewNetworkEntry.toParsed() = DebugParsedNetworkEntry(
        requestId, phase, timestamp, name, method, status, type, size, time, source,
        requestHeaders, responseHeaders, requestBody, responseBody, error
    )

    fun addPerf(sample: PreviewPerfSample) {
        perf.add(sample)
        if (perf.size > 120) perf.subList(0, perf.size - 120).clear()
        currentFps = sample.fps
        currentMemoryMb = sample.memoryMb
    }

    fun setSnapshot(
        url: String,
        title: String,
        infoItems: List<PreviewInfoItem>,
        domElements: List<PreviewDomElement>,
        storageSections: List<PreviewStorageSection>,
        source: String
    ) {
        currentUrl = url
        currentTitle = title
        info.clear(); info.addAll(infoItems)
        elements.clear(); elements.addAll(domElements)
        storage.clear(); storage.addAll(storageSections)
        sourceText = source
    }

    private fun trimCollections() {
        val limit = if (unlimitedLogs) Int.MAX_VALUE else maxLogs
        // ★ 性能修复：用 subList(0, excess).clear() 批量删除，避免逐条 removeAt(0) 的 O(n²) 开销
        if (logs.size > limit) {
            val excess = logs.size - limit
            logs.subList(0, excess).clear()
        }
        if (network.size > limit) {
            val excess = network.size - limit
            network.subList(0, excess).clear()
        }
    }
}

class PreviewConsoleBridge(
    private val state: PreviewConsoleState,
    private val isEnabled: () -> Boolean
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val parserExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "vds-preview-console-parser").apply { isDaemon = true }
    }
    private val generation = AtomicLong(0L)
    private val enabled = AtomicBoolean(isEnabled())
    private val queueLock = Any()
    private val pendingMain = ArrayDeque<PendingConsoleMutation>()
    private var queuedItems = 0
    private var queuedBytes = 0L
    private var mainFlushScheduled = false
    @Volatile private var currentPageUrl: String = ""

    internal fun onPageUrl(url: String) {
        currentPageUrl = url
    }

    fun setEnabled(value: Boolean) {
        if (enabled.getAndSet(value) != value) generation.incrementAndGet()
    }

    fun invalidatePending() {
        generation.incrementAndGet()
    }

    fun close() {
        enabled.set(false)
        generation.incrementAndGet()
        parserExecutor.shutdownNow()
        synchronized(queueLock) {
            pendingMain.clear()
            queuedItems = 0
            queuedBytes = 0L
            mainFlushScheduled = false
        }
    }

    @JavascriptInterface
    fun post(payload: String?) {
        if (!isTrustedPreviewTopLevelUrl(currentPageUrl)) return
        if (!isEnabled() || !enabled.get() || payload.isNullOrBlank() || payload.length > DEBUG_BRIDGE_PAYLOAD_LIMIT) return
        val payloadBytes = payload.toByteArray(Charsets.UTF_8).size
        if (payloadBytes > DEBUG_BRIDGE_PAYLOAD_LIMIT || !reserve(payloadBytes)) return
        submit(generation.get(), payloadBytes) { parseMutation(payload) }
    }

    @JavascriptInterface
    fun clear() {
        if (!isTrustedPreviewTopLevelUrl(currentPageUrl)) return
        clearLogs()
    }

    fun clearLogs() {
        if (!isEnabled() || !enabled.get()) return
        submitControl { consoleState -> consoleState.clearLogs() }
    }

    fun clearAll() {
        if (!isEnabled() || !enabled.get()) return
        submitControl { consoleState -> consoleState.clearAll() }
    }

    private fun reserve(bytes: Int): Boolean = synchronized(queueLock) {
        if (queuedItems >= DEBUG_BRIDGE_QUEUE_LIMIT || queuedBytes + bytes > DEBUG_BRIDGE_QUEUED_BYTES_LIMIT) {
            false
        } else {
            queuedItems++
            queuedBytes += bytes
            true
        }
    }

    private fun release(bytes: Int) = synchronized(queueLock) {
        queuedItems = (queuedItems - 1).coerceAtLeast(0)
        queuedBytes = (queuedBytes - bytes).coerceAtLeast(0L)
    }

    private fun submit(
        workGeneration: Long,
        bytes: Int,
        parse: () -> ((PreviewConsoleState) -> Unit)?
    ) {
        try {
            parserExecutor.execute {
                val mutation = runCatching { parse() }.getOrNull()
                enqueueMain(PendingConsoleMutation(workGeneration, bytes, reserved = true, isControl = false, mutation = mutation))
            }
        } catch (_: RejectedExecutionException) {
            release(bytes)
        }
    }

    private fun submitControl(mutation: (PreviewConsoleState) -> Unit) {
        val controlGeneration = generation.incrementAndGet()
        try {
            parserExecutor.execute {
                enqueueMain(PendingConsoleMutation(controlGeneration, 0, reserved = false, isControl = true, mutation = mutation))
            }
        } catch (_: RejectedExecutionException) {
            Unit
        }
    }

    private fun enqueueMain(pending: PendingConsoleMutation) {
        val shouldSchedule = synchronized(queueLock) {
            pendingMain.addLast(pending)
            if (mainFlushScheduled) false else {
                mainFlushScheduled = true
                true
            }
        }
        if (shouldSchedule) mainHandler.post { flushMainBatch() }
    }

    private fun flushMainBatch() {
        val batch = synchronized(queueLock) {
            buildList {
                repeat(minOf(MAX_BRIDGE_APPLY_BATCH, pendingMain.size)) {
                    add(pendingMain.removeFirst())
                }
            }
        }
        try {
            Snapshot.withMutableSnapshot {
                batch.forEach { pending ->
                    if (pending.isControl ||
                        (pending.generation == generation.get() && enabled.get() && isEnabled())
                    ) {
                        runCatching { pending.mutation?.invoke(state) }
                    }
                }
            }
        } catch (_: Throwable) {
            Unit
        } finally {
            batch.filter { it.reserved }.forEach { release(it.bytes) }
        }
        val hasMore = synchronized(queueLock) {
            if (pendingMain.isEmpty()) {
                mainFlushScheduled = false
                false
            } else {
                true
            }
        }
        if (hasMore) mainHandler.post { flushMainBatch() }
    }

    private fun parseMutation(payload: String): ((PreviewConsoleState) -> Unit)? {
        val json = JSONObject(payload)
        val parsed = DebugPayloadParser.parse(json.toDebugMap())
        return when (json.optString("kind", "entry")) {
            "entry" -> {
                val level = runCatching {
                    PreviewConsoleLevel.valueOf(json.optString("level", "LOG").uppercase(Locale.ROOT))
                }.getOrDefault(PreviewConsoleLevel.LOG)
                val args = json.optJSONArray("args")?.toStringList().orEmpty()
                val entry = PreviewConsoleEntry(
                    level = level,
                    text = json.optString("text").ifBlank { args.joinToString(" ") }.ifBlank { "(empty)" },
                    source = json.optString("source"),
                    timestamp = json.optLong("ts", System.currentTimeMillis()),
                    args = args
                )
                val mutation: (PreviewConsoleState) -> Unit = { consoleState ->
                    consoleState.addLog(entry)
                    if (level == PreviewConsoleLevel.ERROR && consoleState.autoShowOnError) consoleState.expanded = true
                }
                mutation
            }
            "network" -> {
                val entry = (parsed as? DebugPayloadUpdate.Network)?.entry ?: return null
                val networkEntry = PreviewNetworkEntry(
                    name = entry.name, method = entry.method, status = entry.status,
                    type = entry.type, size = entry.size, time = entry.time,
                    source = entry.source, timestamp = entry.timestamp,
                    requestId = entry.requestId, phase = entry.phase,
                    requestHeaders = entry.requestHeaders, responseHeaders = entry.responseHeaders,
                    requestBody = entry.requestBody, responseBody = entry.responseBody,
                    error = entry.error
                )
                val mutation: (PreviewConsoleState) -> Unit = { consoleState -> consoleState.addNetwork(networkEntry) }
                mutation
            }
            "perf" -> {
                val sample = PreviewPerfSample(
                    json.optLong("ts", System.currentTimeMillis()),
                    json.optDouble("fps", 0.0).toFloat(),
                    json.optDouble("memoryMb", 0.0).toFloat()
                )
                val mutation: (PreviewConsoleState) -> Unit = { consoleState -> consoleState.addPerf(sample) }
                mutation
            }
            "snapshot" -> {
                    val objects = (parsed as? DebugPayloadUpdate.Snapshot)?.objects.orEmpty()
                    val infoObj = json.optJSONObject("info")
                    val infoItems = if (infoObj != null) {
                        infoObj.toStringMap().map { (k, v) -> PreviewInfoItem(k, v) }
                    } else emptyList()
                    val elements = json.optJSONArray("elements")?.let { array ->
                        buildList {
                            for (i in 0 until array.length()) {
                                val item = array.optJSONObject(i) ?: continue
                                add(
                                    PreviewDomElement(
                                        tag = item.optString("tag"),
                                        elementId = item.optString("id"),
                                        classes = item.optString("cls"),
                                        text = item.optString("text"),
                                        path = item.optString("path"),
                                        width = item.optInt("width"),
                                        height = item.optInt("height"),
                                        x = item.optInt("x"),
                                        y = item.optInt("y"),
                                        computedStyle = item.optJSONObject("computedStyle")?.toStringMap().orEmpty(),
                                        attributes = item.optJSONObject("attributes")?.toStringMap().orEmpty()
                                    )
                                )
                            }
                        }
                    }.orEmpty()
                    val storageJson = json.optJSONObject("storage")
                    val linkedScripts = json.optJSONArray("linkedScripts")?.toKeyValueList().orEmpty()
                    val linkedStyles = json.optJSONArray("linkedStyles")?.toKeyValueList().orEmpty()
                    val perfResources = json.optJSONArray("resources")?.let { arr ->
                        buildList {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                val name = item.optString("name")
                                val type = item.optString("type")
                                val size = item.optString("size", "-")
                                val time = item.optString("time", "-")
                                add(PreviewKeyValueItem(name, "$type  $size  $time"))
                            }
                        }
                    }.orEmpty()
                    val storageSections = buildList {
                        if (linkedScripts.isNotEmpty()) add(PreviewStorageSection("脚本文件 (${linkedScripts.size})", linkedScripts))
                        if (linkedStyles.isNotEmpty()) add(PreviewStorageSection("样式文件 (${linkedStyles.size})", linkedStyles))
                        if (perfResources.isNotEmpty()) add(PreviewStorageSection("性能资源 (${perfResources.size})", perfResources))
                        add(PreviewStorageSection("本地存储 localStorage", storageJson?.optJSONArray("localStorage")?.toKeyValueList().orEmpty()))
                        add(PreviewStorageSection("会话存储 sessionStorage", storageJson?.optJSONArray("sessionStorage")?.toKeyValueList().orEmpty()))
                        add(PreviewStorageSection("Cookie 列表", storageJson?.optJSONArray("cookies")?.toKeyValueList().orEmpty()))
                    }
                    val url = json.optString("url")
                    val title = json.optString("title")
                    val source = json.optString("source")
                    val mutation: (PreviewConsoleState) -> Unit = { consoleState ->
                        consoleState.objects.clear()
                        consoleState.objects.addAll(objects)
                        consoleState.setSnapshot(
                            url.ifBlank { consoleState.currentUrl },
                            title.ifBlank { consoleState.currentTitle },
                            infoItems,
                            elements,
                            storageSections,
                            source.ifBlank { consoleState.sourceText }
                        )
                    }
                    mutation
            }
            else -> null
        }
    }
}

private data class PendingConsoleMutation(
    val generation: Long,
    val bytes: Int,
    val reserved: Boolean,
    val isControl: Boolean,
    val mutation: ((PreviewConsoleState) -> Unit)?
)

private const val DEBUG_BRIDGE_PAYLOAD_LIMIT = 1_048_576
private const val DEBUG_BRIDGE_QUEUE_LIMIT = 128
private const val DEBUG_BRIDGE_QUEUED_BYTES_LIMIT = 4L * 1_048_576L
private const val MAX_BRIDGE_APPLY_BATCH = 32

private fun JSONObject.toDebugMap(depth: Int = 0): Map<String, Any?> {
    if (depth >= DEBUG_DEPTH_LIMIT) return emptyMap()
    return buildMap {
    val iterator = keys()
    var count = 0
    while (iterator.hasNext() && count < DEBUG_CHILD_LIMIT) {
        val key = iterator.next()
        put(key.take(DEBUG_FIELD_LIMIT), opt(key).toDebugValue(depth + 1))
        count++
    }
    }
}

private fun Any?.toDebugValue(depth: Int): Any? = when (this) {
    null, JSONObject.NULL -> null
    is JSONObject -> toDebugMap(depth)
    is JSONArray -> if (depth >= DEBUG_DEPTH_LIMIT) emptyList<Any?>() else buildList {
        for (index in 0 until minOf(length(), DEBUG_CHILD_LIMIT)) add(opt(index).toDebugValue(depth + 1))
    }
    is String -> take(DEBUG_FIELD_LIMIT)
    is Number, is Boolean -> this
    else -> toString().take(DEBUG_FIELD_LIMIT)
}

private fun JSONArray.toKeyValueList(): List<PreviewKeyValueItem> = buildList(length()) {
    for (i in 0 until length()) {
        val obj = optJSONObject(i)
        if (obj != null) add(PreviewKeyValueItem(obj.optString("key"), obj.optString("value")))
    }
}

// 性能：使用 ConcurrentHashMap 缓存时间字符串，避免重复格式化相同秒级时间戳
// computeIfAbsent 是原子操作，解决 SimpleDateFormat 非线程安全和 getOrPut 竞态问题
private val TIME_CACHE = java.util.concurrent.ConcurrentHashMap<Long, String>(128)
private val TIME_FORMATTER_LOCAL = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
private fun formatTime(timestamp: Long): String {
    val key = timestamp / 1000L
    // computeIfAbsent 是原子操作，避免 getOrPut 的竞态条件
    if (TIME_CACHE.size > 3600) TIME_CACHE.clear()
    return TIME_CACHE.computeIfAbsent(key) {
        TIME_FORMATTER_LOCAL.get()!!.format(Date(timestamp))
    }
}

private fun themeIsDark(mode: PreviewConsoleThemeMode, isEditorDark: Boolean): Boolean = when (mode) {
    PreviewConsoleThemeMode.AUTO -> isEditorDark
    PreviewConsoleThemeMode.LIGHT -> false
    PreviewConsoleThemeMode.DARK -> true
}

// ── 亮色/暗色专用颜色 ──────────────────────────────────────────────────────────
private object DarkColors {
    val background     = Color(0xFF0F1115)
    val surface        = Color(0xFF1A1D23)
    val surfaceVariant = Color(0xFF22262E)
    val outline        = Color(0xFF3A3F4A)
    val onSurface      = Color(0xFFE8EAF0)
    val onSurfaceVar   = Color(0xFF9AA0AD)
    val primary        = Color(0xFF7B9EFF)
    val primaryCont    = Color(0xFF1E2D50)
    val error          = Color(0xFFFF6B6B)
    val errorCont      = Color(0xFF3D1515)
    val warn           = Color(0xFFFFB347)
    val warnCont       = Color(0xFF3D2B00)
    val info           = Color(0xFF64D8CB)
    val infoCont       = Color(0xFF0A2E2C)
    val debug          = Color(0xFFBB86FC)
    val debugCont      = Color(0xFF1E0E3A)
    val system         = Color(0xFF6EC16A)
    val systemCont     = Color(0xFF0E2B0D)
}

private object LightColors {
    val background     = Color(0xFFF0F2F8)
    val surface        = Color(0xFFFFFFFF)
    val surfaceVariant = Color(0xFFEEF0F8)
    val outline        = Color(0xFFCDD0E0)
    val onSurface      = Color(0xFF1A1D2E)
    val onSurfaceVar   = Color(0xFF5C6275)
    val primary        = Color(0xFF2A52CC)
    val primaryCont    = Color(0xFFDDE4FF)
    val error          = Color(0xFFCC2222)
    val errorCont      = Color(0xFFFFE8E8)
    val warn           = Color(0xFFB05C00)
    val warnCont       = Color(0xFFFFF0D0)
    val info           = Color(0xFF007B72)
    val infoCont       = Color(0xFFD0F5F2)
    val debug          = Color(0xFF6200EA)
    val debugCont      = Color(0xFFEDE0FF)
    val system         = Color(0xFF1A7A18)
    val systemCont     = Color(0xFFD0F5CE)
}

private const val CONSOLE_PREFS_NAME = "preview_console_prefs"

@androidx.compose.runtime.Stable
private data class ThemeColors(
    val background: Color, val surface: Color, val surfaceVariant: Color,
    val outline: Color, val onSurface: Color, val onSurfaceVar: Color,
    val primary: Color, val primaryCont: Color,
    val error: Color, val errorCont: Color,
    val warn: Color, val warnCont: Color,
    val info: Color, val infoCont: Color,
    val debug: Color, val debugCont: Color,
    val system: Color, val systemCont: Color
)

private fun resolveThemeColors(dark: Boolean): ThemeColors = if (dark) ThemeColors(
    DarkColors.background, DarkColors.surface, DarkColors.surfaceVariant,
    DarkColors.outline, DarkColors.onSurface, DarkColors.onSurfaceVar,
    DarkColors.primary, DarkColors.primaryCont,
    DarkColors.error, DarkColors.errorCont,
    DarkColors.warn, DarkColors.warnCont,
    DarkColors.info, DarkColors.infoCont,
    DarkColors.debug, DarkColors.debugCont,
    DarkColors.system, DarkColors.systemCont
) else ThemeColors(
    LightColors.background, LightColors.surface, LightColors.surfaceVariant,
    LightColors.outline, LightColors.onSurface, LightColors.onSurfaceVar,
    LightColors.primary, LightColors.primaryCont,
    LightColors.error, LightColors.errorCont,
    LightColors.warn, LightColors.warnCont,
    LightColors.info, LightColors.infoCont,
    LightColors.debug, LightColors.debugCont,
    LightColors.system, LightColors.systemCont
)

private fun PreviewConsoleState.restoreFromPrefs(prefs: SharedPreferences) {
    themeMode = runCatching { PreviewConsoleThemeMode.valueOf(prefs.getString("themeMode", themeMode.name) ?: themeMode.name) }
        .getOrDefault(themeMode)
    opacity = prefs.getFloat("opacity", opacity)
    heightFraction = prefs.getFloat("heightFraction", heightFraction)
    rememberPosition = prefs.getBoolean("rememberPosition", rememberPosition)
    maxLogs = prefs.getInt("maxLogs", maxLogs)
    unlimitedLogs = prefs.getBoolean("unlimitedLogs", unlimitedLogs)
    asyncRendering = prefs.getBoolean("asyncRendering", asyncRendering)
    enableJsExecution = prefs.getBoolean("enableJsExecution", enableJsExecution)
    captureGlobalErrors = prefs.getBoolean("captureGlobalErrors", captureGlobalErrors)
    overrideConsole = prefs.getBoolean("overrideConsole", overrideConsole)
    autoShowOnError = prefs.getBoolean("autoShowOnError", autoShowOnError)
    showExtraInfo = prefs.getBoolean("showExtraInfo", showExtraInfo)
    showNonEnumerable = prefs.getBoolean("showNonEnumerable", showNonEnumerable)
    getAccessorValues = prefs.getBoolean("getAccessorValues", getAccessorValues)
    captureEventListeners = prefs.getBoolean("captureEventListeners", captureEventListeners)
    resourcesEnabled = prefs.getBoolean("resourcesEnabled", resourcesEnabled)
    hideDevtoolsWhenClosed = prefs.getBoolean("hideDevtoolsWhenClosed", hideDevtoolsWhenClosed)
    autoRefreshElements = prefs.getBoolean("autoRefreshElements", autoRefreshElements)
    showLineNumbers = prefs.getBoolean("showLineNumbers", showLineNumbers)
    showTimestamp = prefs.getBoolean("showTimestamp", showTimestamp)
    showSource = prefs.getBoolean("showSource", showSource)
    networkFullUrl = prefs.getBoolean("networkFullUrl", networkFullUrl)
    showPendingRequests = prefs.getBoolean("showPendingRequests", showPendingRequests)
    highlightErrorRequests = prefs.getBoolean("highlightErrorRequests", highlightErrorRequests)
    pauseOnBackground = prefs.getBoolean("pauseOnBackground", pauseOnBackground)
    autoScrollLogs = prefs.getBoolean("autoScrollLogs", autoScrollLogs)
}

private fun PreviewConsoleState.saveToPrefs(prefs: SharedPreferences) {
    prefs.edit()
        .putString("themeMode", themeMode.name)
        .putFloat("opacity", opacity)
        .putFloat("heightFraction", heightFraction)
        .putBoolean("rememberPosition", rememberPosition)
        .putInt("maxLogs", maxLogs)
        .putBoolean("unlimitedLogs", unlimitedLogs)
        .putBoolean("asyncRendering", asyncRendering)
        .putBoolean("enableJsExecution", enableJsExecution)
        .putBoolean("captureGlobalErrors", captureGlobalErrors)
        .putBoolean("overrideConsole", overrideConsole)
        .putBoolean("autoShowOnError", autoShowOnError)
        .putBoolean("showExtraInfo", showExtraInfo)
        .putBoolean("showNonEnumerable", showNonEnumerable)
        .putBoolean("getAccessorValues", getAccessorValues)
        .putBoolean("captureEventListeners", captureEventListeners)
        .putBoolean("resourcesEnabled", resourcesEnabled)
        .putBoolean("hideDevtoolsWhenClosed", hideDevtoolsWhenClosed)
        .putBoolean("autoRefreshElements", autoRefreshElements)
        .putBoolean("showLineNumbers", showLineNumbers)
        .putBoolean("showTimestamp", showTimestamp)
        .putBoolean("showSource", showSource)
        .putBoolean("networkFullUrl", networkFullUrl)
        .putBoolean("showPendingRequests", showPendingRequests)
        .putBoolean("highlightErrorRequests", highlightErrorRequests)
        .putBoolean("pauseOnBackground", pauseOnBackground)
        .putBoolean("autoScrollLogs", autoScrollLogs)
        .apply()
}

private fun networkCopyText(entry: PreviewNetworkEntry): String = buildString {
    append("[").append(formatTime(entry.timestamp)).append("] ")
    append(entry.method).append(' ')
    append(entry.status).append(' ')
    append(entry.name)
    if (entry.type.isNotBlank()) append(" [").append(entry.type).append(']')
    if (entry.size.isNotBlank() && entry.size != "-") append("\n大小: ").append(entry.size)
    if (entry.time.isNotBlank() && entry.time != "-") append("\n耗时: ").append(entry.time)
    if (entry.source.isNotBlank()) append("\n来源: ").append(entry.source)
    if (entry.requestHeaders.isNotEmpty()) append("\n请求头: ").append(entry.requestHeaders)
    if (entry.responseHeaders.isNotEmpty()) append("\n响应头: ").append(entry.responseHeaders)
    if (entry.requestBody.isNotBlank()) append("\n请求体: ").append(entry.requestBody)
    if (entry.responseBody.isNotBlank()) append("\n响应体: ").append(entry.responseBody)
    if (entry.error.isNotBlank()) append("\n错误: ").append(entry.error)
}

private fun PreviewConsoleState.debugNetworkExchanges(): List<DebugNetworkExchange> =
    network.map { entry ->
        DebugNetworkExchange(
            requestId = entry.requestId,
            request = DebugNetworkRequest(entry.method, entry.name, entry.requestHeaders, entry.timestamp, entry.requestBody),
            response = entry.status.toIntOrNull()?.let { DebugNetworkResponse(it, entry.responseHeaders, entry.timestamp, entry.responseBody) },
            timing = entry.time.removeSuffix("ms").toLongOrNull()?.let(::DebugNetworkTiming),
            error = entry.error.takeIf(String::isNotBlank)?.let { DebugNetworkError(it, entry.timestamp) }
        )
    }

private fun PreviewConsoleState.diagnosticExport(): String = buildDiagnosticExport(
    network = debugNetworkExchanges(),
    metadata = info.associate { it.key to it.value },
    elements = elements.map {
        DebugElementInspection(it.path, it.computedStyle, DebugBoxModel(it.x.toDouble(), it.y.toDouble(), it.width.toDouble(), it.height.toDouble()), it.attributes)
    },
    objects = objects.toList()
)

// ★ 性能修复：函数调用 OutlinedTextFieldDefaults.colors 是 @Composable，
// 因此整个函数也标注 @Composable，由 Compose 运行时负责在 tc 不变时跳过重组。
@Composable
private fun consoleTextFieldColors(tc: ThemeColors) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = tc.onSurface,
    unfocusedTextColor = tc.onSurface,
    disabledTextColor = tc.onSurface.copy(alpha = 0.38f),
    cursorColor = tc.primary,
    errorCursorColor = tc.error,
    focusedBorderColor = tc.primary.copy(alpha = 0.8f),
    unfocusedBorderColor = tc.outline.copy(alpha = 0.8f),
    disabledBorderColor = tc.outline.copy(alpha = 0.45f),
    errorBorderColor = tc.error,
    focusedLeadingIconColor = tc.onSurfaceVar,
    unfocusedLeadingIconColor = tc.onSurfaceVar,
    disabledLeadingIconColor = tc.onSurfaceVar.copy(alpha = 0.45f),
    errorLeadingIconColor = tc.error,
    focusedTrailingIconColor = tc.onSurfaceVar,
    unfocusedTrailingIconColor = tc.onSurfaceVar,
    disabledTrailingIconColor = tc.onSurfaceVar.copy(alpha = 0.45f),
    errorTrailingIconColor = tc.error,
    focusedLabelColor = tc.primary,
    unfocusedLabelColor = tc.onSurfaceVar,
    disabledLabelColor = tc.onSurfaceVar.copy(alpha = 0.45f),
    errorLabelColor = tc.error,
    focusedPlaceholderColor = tc.onSurfaceVar.copy(alpha = 0.72f),
    unfocusedPlaceholderColor = tc.onSurfaceVar.copy(alpha = 0.72f),
    disabledPlaceholderColor = tc.onSurfaceVar.copy(alpha = 0.45f),
    errorPlaceholderColor = tc.error.copy(alpha = 0.72f),
    focusedContainerColor = tc.surface.copy(alpha = 0.96f),
    unfocusedContainerColor = tc.surface.copy(alpha = 0.96f),
    disabledContainerColor = tc.surface.copy(alpha = 0.65f),
    errorContainerColor = tc.errorCont.copy(alpha = 0.35f)
)

/**
 * ★ 性能修复：控制台各标签页共用的搜索框。
 *
 * 输入框内部维护自己的文本状态，外部只拿到防抖后的结果，因此每次按键
 * 不会触发整个标签页（以及其中的过滤和列表）重组；打字时只有这个输入框重组。
 * 输入框被移出组合（收起搜索）时通知外部清空条件，避免收起后仍被旧条件过滤。
 */
@Composable
private fun ConsoleSearchField(
    placeholder: String,
    tc: ThemeColors,
    debounceMillis: Long = 200,
    onQueryChange: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    val latestOnQueryChange by rememberUpdatedState(onQueryChange)

    LaunchedEffect(text, debounceMillis) {
        if (debounceMillis > 0) delay(debounceMillis)
        latestOnQueryChange(text.trim())
    }

    DisposableEffect(Unit) {
        onDispose { latestOnQueryChange("") }
    }

    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        leadingIcon = {
            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
        },
        trailingIcon = if (text.isNotEmpty()) {
            {
                IconButton(onClick = { text = "" }) {
                    Icon(Icons.Default.Clear, contentDescription = "清除", modifier = Modifier.size(16.dp))
                }
            }
        } else null,
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
        textStyle = MaterialTheme.typography.bodySmall.copy(color = tc.onSurface),
        colors = consoleTextFieldColors(tc)
    )
}

// ─────────────────────────────────────────────
// Main panel composable
// ─────────────────────────────────────────────
@Composable
fun PreviewConsolePanel(
    state: PreviewConsoleState,
    modifier: Modifier = Modifier,
    // ★ 修复：onClose 现在表示"真正关闭控制台（禁用）"，叉号只收起面板
    onClose: (() -> Unit)? = null,
    onRequestRefresh: (() -> Unit)? = null,
    onExecuteScript: ((String) -> Unit)? = null,
    onReload: (() -> Unit)? = null,
    onClearSvgCache: (() -> Unit)? = null,
    onReinjectScript: ((String) -> Unit)? = null,
    onHighlightText: ((String) -> Unit)? = null,
    onClearLogs: (() -> Unit)? = null,
    onClearAll: (() -> Unit)? = null,
    onOpenFpsOverlay: (() -> Unit)? = null,
    onOpenPerformanceOverlay: (() -> Unit)? = null,
    isEditorDarkTheme: Boolean = false
) {
    val dark = themeIsDark(state.themeMode, isEditorDarkTheme)
    val tc = resolveThemeColors(dark)
    val context = LocalContext.current

    fun showCopyFeedback() {
        state.copyFeedbackVisible = true
        state.copyFeedbackToken++
    }

    LaunchedEffect(state.copyFeedbackToken) {
        if (state.copyFeedbackVisible) {
            delay(1200)
            state.copyFeedbackVisible = false
        }
    }

    // ★ 持久化按钮位置 - 使用SharedPreferences跨会话保存
    val prefs = remember { context.getSharedPreferences(CONSOLE_PREFS_NAME, Context.MODE_PRIVATE) }
    var prefsReady by remember { mutableStateOf(false) }

    LaunchedEffect(prefs) {
        state.restoreFromPrefs(prefs)
        prefsReady = true
    }

    LaunchedEffect(
        state.themeMode,
        state.opacity,
        state.heightFraction,
        state.rememberPosition,
        state.maxLogs,
        state.unlimitedLogs,
        state.asyncRendering,
        state.enableJsExecution,
        state.captureGlobalErrors,
        state.overrideConsole,
        state.autoShowOnError,
        state.showExtraInfo,
        state.showNonEnumerable,
        state.getAccessorValues,
        state.captureEventListeners,
        state.resourcesEnabled,
        state.hideDevtoolsWhenClosed,
        state.autoRefreshElements,
        state.showLineNumbers,
        state.showTimestamp,
        state.showSource,
        state.networkFullUrl,
        state.showPendingRequests,
        state.highlightErrorRequests,
        state.pauseOnBackground,
        state.autoScrollLogs
    ) {
        if (prefsReady) state.saveToPrefs(prefs)
    }

    // ★ 修复：监听 reinjectTrigger，清空日志后重新注入脚本
    LaunchedEffect(state.reinjectTrigger) {
        if (state.reinjectTrigger > 0 && onReinjectScript != null) {
            val configJson = buildConsoleSettingsJson(state)
            onReinjectScript(buildConsoleReinjectScript(configJson))
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val buttonSize = 54.dp
        val buttonSizePx = with(density) { buttonSize.toPx() }
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val maxX = containerWidthPx - buttonSizePx
        val maxY = containerHeightPx - buttonSizePx

        if (state.buttonOffset == Offset.Zero) {
            // ★ 尝试从SharedPreferences加载上次保存的位置
            val savedX = prefs.getFloat("btn_x", -1f)
            val savedY = prefs.getFloat("btn_y", -1f)
            if (savedX >= 0f && savedY >= 0f && state.rememberPosition) {
                state.buttonOffset = Offset(
                    savedX.coerceIn(0f, maxX.coerceAtLeast(0f)),
                    savedY.coerceIn(0f, maxY.coerceAtLeast(0f))
                )
            } else {
                val marginPx = with(density) { 96.dp.toPx() }
                state.buttonOffset = Offset(maxX.coerceAtLeast(0f), (maxY - marginPx).coerceAtLeast(0f))
            }
        }

        fun persistButtonPosition() {
            if (prefsReady && state.rememberPosition && state.buttonOffset != Offset.Zero) {
                prefs.edit()
                    .putFloat("btn_x", state.buttonOffset.x)
                    .putFloat("btn_y", state.buttonOffset.y)
                    .apply()
            }
        }

        LaunchedEffect(prefsReady, state.rememberPosition) {
            if (!prefsReady) return@LaunchedEffect
            if (!state.rememberPosition) {
                prefs.edit().remove("btn_x").remove("btn_y").apply()
                state.buttonOffset = Offset.Zero
            } else {
                val savedX = prefs.getFloat("btn_x", -1f)
                val savedY = prefs.getFloat("btn_y", -1f)
                if (savedX >= 0f && savedY >= 0f && state.buttonOffset == Offset.Zero) {
                    state.buttonOffset = Offset(savedX, savedY)
                }
            }
        }

        // ── 浮动触发按钮 ──────────────────────────────────────────────
        if (!state.expanded) {
            Surface(
                modifier = Modifier
                    .offset {
                        androidx.compose.ui.unit.IntOffset(
                            state.buttonOffset.x.roundToInt(),
                            state.buttonOffset.y.roundToInt()
                        )
                    }
                    .size(buttonSize)
                    .clip(CircleShape)
                    .pointerInput(prefsReady, state.rememberPosition) {
                        detectDragGestures(
                            onDragEnd = ::persistButtonPosition,
                            onDragCancel = ::persistButtonPosition,
                            onDrag = { _, dragAmount ->
                                state.buttonOffset = Offset(
                                    (state.buttonOffset.x + dragAmount.x).coerceIn(0f, maxX.coerceAtLeast(0f)),
                                    (state.buttonOffset.y + dragAmount.y).coerceIn(0f, maxY.coerceAtLeast(0f))
                                )
                            }
                        )
                    }
                    .combinedClickable(
                        onClick = { state.expanded = true },
                        onLongClick = { state.currentTab = PreviewConsoleTab.LOG }
                    ),
                shape = CircleShape,
                shadowElevation = 12.dp,
                color = tc.primary.copy(alpha = 0.95f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Settings, contentDescription = "打开调试工具", tint = Color.White)
                }
            }
        }

        // ── 面板遮罩 + 主体 ──────────────────────────────────────────
        AnimatedVisibility(
            visible = state.expanded,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 背景遮罩（点击收起）
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (dark) Color.Black.copy(alpha = 0.35f)
                            else Color.Black.copy(alpha = 0.15f)
                        )
                        .combinedClickable(onClick = { state.expanded = false })
                )

                // 面板主体
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(
                            with(density) {
                                (containerHeightPx * state.heightFraction.coerceIn(0.4f, 1f)).toDp()
                            }
                        )
                        .border(
                            1.dp,
                            tc.outline.copy(alpha = 0.25f),
                            RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                        ),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    color = tc.surface.copy(alpha = state.opacity),
                    shadowElevation = 24.dp
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(modifier = Modifier.fillMaxSize()) {

                            // ── 顶部标题栏 ───────────────────────────────
                            PanelHeader(
                                state = state,
                                tc = tc,
                                onRequestRefresh = onRequestRefresh,
                                onCopied = ::showCopyFeedback,
                                // ★ 修复：叉号只收起面板，不关闭控制台
                                onCollapse = { state.expanded = false },
                                onClose = onClose
                            )

                            HorizontalDivider(color = tc.outline.copy(alpha = 0.15f))

                            // ── 标签栏 ───────────────────────────────────
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(tc.background.copy(alpha = 0.3f))
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                PreviewConsoleTab.entries.forEach { tab ->
                                    TabChip(
                                        label = tab.label,
                                        selected = state.currentTab == tab,
                                        badge = null,
                                        tc = tc,
                                        onClick = { state.currentTab = tab }
                                    )
                                }
                            }

                            HorizontalDivider(color = tc.outline.copy(alpha = 0.1f))

                            // ── 标签内容区 ───────────────────────────────
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(tc.background.copy(alpha = 0.1f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                when (state.currentTab) {
                                    PreviewConsoleTab.LOG      -> LogTab(state, tc, onRequestRefresh, onClearLogs, ::showCopyFeedback)
                                    PreviewConsoleTab.ELEMENTS -> ElementsTab(state, tc, onRequestRefresh, ::showCopyFeedback)
                                    PreviewConsoleTab.OBJECTS  -> ObjectsTab(state, tc)
                                    PreviewConsoleTab.NETWORK  -> NetworkTab(state, tc, ::showCopyFeedback)
                                    PreviewConsoleTab.RESOURCES -> ResourcesTab(state, tc, onClearSvgCache)
                                    PreviewConsoleTab.SOURCE   -> SourceTab(state, tc, dark, ::showCopyFeedback)
                                    PreviewConsoleTab.INFO     -> InfoTab(state, tc)
                                    PreviewConsoleTab.DIAGNOSTICS -> DiagnosticsTab(state, tc)
                                    PreviewConsoleTab.SNIPPET  -> SnippetTab(state, tc, onExecuteScript)
                                    PreviewConsoleTab.MONITOR  -> MonitorTab(state, tc, onOpenFpsOverlay, onOpenPerformanceOverlay)
                                    PreviewConsoleTab.HIGHLIGHT -> HighlightTab(state, tc, onHighlightText)
                                    PreviewConsoleTab.SETTINGS -> SettingsTab(state, tc, dark, onReload, onClearAll)
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = state.copyFeedbackVisible,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                            enter = VdsMotion.fadeEnter,
                            exit = VdsMotion.fadeExit
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = tc.primary.copy(alpha = 0.94f),
                                shadowElevation = 8.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.CopyAll, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text("已复制到剪贴板", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 顶部标题栏
// ─────────────────────────────────────────────
@Composable
private fun PanelHeader(
    state: PreviewConsoleState,
    tc: ThemeColors,
    onRequestRefresh: (() -> Unit)?,
    onCopied: (() -> Unit)?,
    onCollapse: () -> Unit,
    onClose: (() -> Unit)?
) {
    val clipboard = LocalClipboardManager.current
    // ★ 性能修复：用 derivedStateOf 隔离对 state.logs 的读取，
    // 确保只有计数值真正变化时才触发 Header 重组，而不是每次 logs 内容变化都重绘整个标题栏
    val errorCount by remember { derivedStateOf { state.logs.count { it.level == PreviewConsoleLevel.ERROR } } }
    val warnCount  by remember { derivedStateOf { state.logs.count { it.level == PreviewConsoleLevel.WARN } } }
    val logCount   by remember { derivedStateOf { state.logs.size } }
    val netCount   by remember { derivedStateOf { state.network.size } }
    val elemCount  by remember { derivedStateOf { state.elements.size } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(tc.surface)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 拖动指示器
        Icon(
            Icons.Default.DragIndicator,
            contentDescription = null,
            tint = tc.onSurfaceVar.copy(alpha = 0.4f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))

        // 标题信息
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "VDS 调试工具",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = tc.onSurface
                )
                // ★ 修复：错误/警告计数显示在标题旁，不在日志内容里
                if (errorCount > 0) {
                    Surface(shape = RoundedCornerShape(4.dp), color = tc.errorCont) {
                        Text(
                            "✕$errorCount",
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = tc.error
                        )
                    }
                }
                if (warnCount > 0) {
                    Surface(shape = RoundedCornerShape(4.dp), color = tc.warnCont) {
                        Text(
                            "⚠$warnCount",
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = tc.warn
                        )
                    }
                }
            }
            Text(
                "$logCount 日志 · $netCount 网络 · $elemCount 元素",
                fontSize = 10.sp,
                color = tc.onSurfaceVar
            )
        }

        // 刷新按钮
        ConsoleIconButton(onClick = { onRequestRefresh?.invoke() }, tc = tc, contentDesc = "刷新") {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.onSurfaceVar)
        }

        // 暂停/继续按钮
        ConsoleIconButton(
            onClick = { state.paused = !state.paused },
            tc = tc, contentDesc = if (state.paused) "继续" else "暂停"
        ) {
            Icon(
                if (state.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = if (state.paused) tc.warn else tc.onSurfaceVar
            )
        }

        // 复制按钮
        ConsoleIconButton(
            onClick = {
                val copied = state.diagnosticExport()
                clipboard.setText(AnnotatedString(copied))
                onCopied?.invoke()
            },
            tc = tc, contentDesc = "导出脱敏诊断"
        ) {
            Icon(Icons.Default.CopyAll, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.onSurfaceVar)
        }

        // ★ 修复：叉号 = 收起面板（不关闭控制台）
        ConsoleIconButton(onClick = onCollapse, tc = tc, contentDesc = "收起面板") {
            Icon(Icons.Default.ExpandLess, contentDescription = null, modifier = Modifier.size(18.dp), tint = tc.onSurfaceVar)
        }

        // 如果有 onClose（真正关闭控制台），显示关闭按钮
        if (onClose != null) {
            ConsoleIconButton(onClick = onClose, tc = tc, contentDesc = "关闭控制台") {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.error.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun ConsoleIconButton(
    onClick: () -> Unit,
    tc: ThemeColors,
    contentDesc: String,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
        modifier = Modifier.size(32.dp)
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

// ─────────────────────────────────────────────
// 标签 Chip
// ─────────────────────────────────────────────
@Composable
private fun TabChip(label: String, selected: Boolean, badge: Int? = null, tc: ThemeColors, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) tc.primaryCont else tc.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, tc.primary.copy(alpha = 0.4f)) else null
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label,
                modifier = Modifier.padding(
                    start = 10.dp,
                    end = if (badge != null && badge > 0) 18.dp else 10.dp,
                    top = 5.dp,
                    bottom = 5.dp
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) tc.primary else tc.onSurfaceVar,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
            if (badge != null && badge > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 4.dp, y = (-4).dp)
                ) {
                    Badge(containerColor = tc.error) {
                        Text(
                            if (badge > 99) "99+" else badge.toString(),
                            fontSize = 7.sp,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 日志标签
// ─────────────────────────────────────────────
@Composable
private fun LogTab(
    state: PreviewConsoleState,
    tc: ThemeColors,
    onRequestRefresh: (() -> Unit)?,
    onClearLogs: (() -> Unit)?,
    onCopied: (() -> Unit)?
) {
    var showSearch by remember { mutableStateOf(false) }
    var appliedQuery by remember { mutableStateOf("") }

    // 搜索词已经由输入框内部防抖，这里只负责过滤条件
    val queryLower = remember(appliedQuery) { appliedQuery.lowercase(Locale.getDefault()) }

    // ★ 性能修复：过滤结果只在“日志内容 / 搜索词 / 级别”真正变化时重算。
    // 之前的 remember 只把 query 和级别当 key，日志追加时 derivedStateOf 内部读 state.logs
    // 会失效，导致每次新日志都全量重扫几百条；改成把 logs 快照一起参与 key。
    val logsSnapshot = state.logs.toList()
    val filtered = remember(queryLower, state.logLevelFilter, logsSnapshot) {
        logsSnapshot.filter { entry ->
            val matchesQuery = queryLower.isBlank() ||
                entry.text.contains(queryLower, ignoreCase = true) ||
                entry.source.contains(queryLower, ignoreCase = true)
            val matchesLevel = state.logLevelFilter == null || state.logLevelFilter == entry.level
            matchesQuery && matchesLevel
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {

        // 过滤工具栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            LevelFilterChip("全部", state.logLevelFilter == null, null, tc) { state.logLevelFilter = null }
            LevelFilterChip("错误", state.logLevelFilter == PreviewConsoleLevel.ERROR, tc.errorCont, tc) { state.logLevelFilter = PreviewConsoleLevel.ERROR }
            LevelFilterChip("警告", state.logLevelFilter == PreviewConsoleLevel.WARN, tc.warnCont, tc) { state.logLevelFilter = PreviewConsoleLevel.WARN }
            LevelFilterChip("信息", state.logLevelFilter == PreviewConsoleLevel.INFO, tc.infoCont, tc) { state.logLevelFilter = PreviewConsoleLevel.INFO }
            LevelFilterChip("调试", state.logLevelFilter == PreviewConsoleLevel.DEBUG, tc.debugCont, tc) { state.logLevelFilter = PreviewConsoleLevel.DEBUG }
            Spacer(Modifier.weight(1f))
            ConsoleIconButton(
                onClick = { showSearch = !showSearch },
                tc = tc, contentDesc = "搜索"
            ) {
                Icon(
                    Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp),
                    tint = if (showSearch || appliedQuery.isNotBlank()) tc.primary else tc.onSurfaceVar
                )
            }
            ConsoleIconButton(onClick = { onClearLogs?.invoke() ?: state.clearLogs() }, tc = tc, contentDesc = "清空日志") {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.onSurfaceVar)
            }
        }

        // 可折叠搜索框
        AnimatedVisibility(
            visible = showSearch,
            enter = VdsMotion.fadeEnter + expandVertically(),
            exit = VdsMotion.fadeExit + shrinkVertically()
        ) {
            ConsoleSearchField(
                placeholder = "搜索日志…",
                tc = tc,
                onQueryChange = { appliedQuery = it }
            )
        }

        // 日志列表
        if (filtered.isEmpty()) {
            EmptyState(if (appliedQuery.isNotBlank() || state.logLevelFilter != null) "无匹配日志" else "暂无日志\n触发任意 console 输出即可显示", tc)
        } else {
            // ★ 性能：用 scrollToItem 代替 animateScrollToItem，避免日志频繁到来时动画帧堆积卡顿
            val listState = rememberLazyListState()
            LaunchedEffect(filtered.size, state.autoScrollLogs) {
                if (state.autoScrollLogs && filtered.isNotEmpty()) {
                    listState.scrollToItem(filtered.size - 1)
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                items(filtered, key = { it.id }, contentType = { "log" }) { LogRow(it, tc, state.showTimestamp, state.showSource, onCopied) }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 级别过滤 Chip
// ─────────────────────────────────────────────
@Composable
private fun LevelFilterChip(label: String, selected: Boolean, color: Color?, tc: ThemeColors, onClick: () -> Unit) {
    val bg = when {
        selected && color != null -> color
        selected -> tc.primaryCont
        else -> tc.surfaceVariant.copy(alpha = 0.6f)
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = bg
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) tc.onSurface else tc.onSurfaceVar,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

// ─────────────────────────────────────────────
// 日志行
// ─────────────────────────────────────────────
@Composable
private fun LogRow(entry: PreviewConsoleEntry, tc: ThemeColors, showTimestamp: Boolean = true, showSource: Boolean = true, onCopied: (() -> Unit)? = null) {
    // 避免每次重组都分配 Pair 对象，拆成两个独立 when
    val containerColor = when (entry.level) {
        PreviewConsoleLevel.ERROR   -> tc.errorCont
        PreviewConsoleLevel.WARN    -> tc.warnCont
        PreviewConsoleLevel.INFO    -> tc.infoCont
        PreviewConsoleLevel.DEBUG   -> tc.debugCont
        PreviewConsoleLevel.SYSTEM  -> tc.systemCont
        else                        -> tc.surfaceVariant
    }
    val indicatorColor = when (entry.level) {
        PreviewConsoleLevel.ERROR   -> tc.error
        PreviewConsoleLevel.WARN    -> tc.warn
        PreviewConsoleLevel.INFO    -> tc.info
        PreviewConsoleLevel.DEBUG   -> tc.debug
        PreviewConsoleLevel.SYSTEM  -> tc.system
        else                        -> tc.outline
    }

    val levelLabel = when (entry.level) {
        PreviewConsoleLevel.ERROR  -> "ERR"
        PreviewConsoleLevel.WARN   -> "WARN"
        PreviewConsoleLevel.INFO   -> "INFO"
        PreviewConsoleLevel.DEBUG  -> "DBG"
        PreviewConsoleLevel.SYSTEM -> "SYS"
        else                       -> "LOG"
    }

    val clipboard = LocalClipboardManager.current

    val interactionSource = remember(entry.id) { MutableInteractionSource() }
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                onClick = {},
                onLongClick = {
                    val copyText = buildString {
                        append("[${formatTime(entry.timestamp)}] ${entry.level} ${entry.source}\n")
                        append(entry.text)
                    }
                    clipboard.setText(AnnotatedString(copyText))
                    onCopied?.invoke()
                }
            )
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp, end = 10.dp, top = 7.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // 顶部元信息行
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(shape = RoundedCornerShape(3.dp), color = indicatorColor.copy(alpha = 0.2f)) {
                        Text(
                            levelLabel,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 9.sp,
                            color = indicatorColor
                        )
                    }
                    if (showTimestamp) {
                        Text(
                            formatTime(entry.timestamp),
                            fontSize = 10.sp,
                            color = tc.onSurfaceVar
                        )
                    }
                    if (showSource && entry.source.isNotBlank()) {
                        Text(
                            entry.source,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = tc.onSurfaceVar.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                SelectionContainer {
                    Text(
                        entry.text.ifBlank { "(empty)" },
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = if (entry.level == PreviewConsoleLevel.SYSTEM) null else FontFamily.Monospace,
                        color = tc.onSurface
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 元素标签
// ─────────────────────────────────────────────
@Composable
private fun ElementsTab(state: PreviewConsoleState, tc: ThemeColors, onRequestRefresh: (() -> Unit)?, onCopied: (() -> Unit)? = null) {
    var showSearch by remember { mutableStateOf(false) }
    var appliedQuery by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var expandedElementId by remember { mutableStateOf<Long?>(null) }

    // ★ 使用 state.elements.size 作为 key：SnapshotStateList 对象引用不变，
    // 用 list 本身做 key 会导致内容更新后 tagOptions 不刷新
    val tagOptions = remember(state.elements.size) {
        state.elements.map { it.tag }.distinct().sorted().take(20)
    }

    val queryLower = remember(appliedQuery) { appliedQuery.lowercase(java.util.Locale.getDefault()) }
    val filtered by remember(queryLower, selectedTag, state.elements.size) {
        derivedStateOf {
            state.elements.filter { el ->
                val matchQuery = queryLower.isBlank() ||
                        el.tag.contains(queryLower, ignoreCase = true) ||
                        el.elementId.contains(queryLower, ignoreCase = true) ||
                        el.classes.contains(queryLower, ignoreCase = true) ||
                        el.text.contains(queryLower, ignoreCase = true) ||
                        el.path.contains(queryLower, ignoreCase = true)
                val matchTag = selectedTag == null || el.tag == selectedTag
                matchQuery && matchTag
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "${filtered.size} / ${state.elements.size} 元素",
                style = MaterialTheme.typography.labelSmall,
                color = tc.onSurfaceVar,
                modifier = Modifier.weight(1f)
            )
            ConsoleIconButton(onClick = { showSearch = !showSearch }, tc = tc, contentDesc = "搜索") {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp), tint = if (showSearch) tc.primary else tc.onSurfaceVar)
            }
            ConsoleIconButton(onClick = { onRequestRefresh?.invoke() }, tc = tc, contentDesc = "刷新元素") {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.onSurfaceVar)
            }
        }

        AnimatedVisibility(visible = showSearch, enter = VdsMotion.fadeEnter + expandVertically(), exit = VdsMotion.fadeExit + shrinkVertically()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ConsoleSearchField(
                    placeholder = "标签、ID、类名、文本…",
                    tc = tc,
                    onQueryChange = { appliedQuery = it }
                )
                // 标签类型快速过滤
                if (tagOptions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        LevelFilterChip("全部", selectedTag == null, null, tc) { selectedTag = null }
                        tagOptions.forEach { tag ->
                            LevelFilterChip("<$tag>", selectedTag == tag, tc.primaryCont, tc) {
                                selectedTag = if (selectedTag == tag) null else tag
                            }
                        }
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            EmptyState("暂无元素数据\n点击刷新后显示", tc)
        } else {
            val clipboard = LocalClipboardManager.current
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(filtered, key = { it.id }, contentType = { "element" }) { item ->
                    Surface(
                        color = tc.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                interactionSource = remember(item.id) { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                onClick = { expandedElementId = if (expandedElementId == item.id) null else item.id },
                                onLongClick = {
                                    val copyText = buildString {
                                        append("<${item.tag}>")
                                        if (item.elementId.isNotBlank()) append(" #${item.elementId}")
                                        if (item.classes.isNotBlank()) append(" .${item.classes.replace(" ", ".")}")
                                        append("\n路径: ${item.path}")
                                        if (item.text.isNotBlank()) append("\n文本: ${item.text}")
                                        if (item.width > 0 || item.height > 0) append("\n尺寸: ${item.width}×${item.height} @ (${item.x},${item.y})")
                                    }
                                    clipboard.setText(AnnotatedString(copyText))
                                    onCopied?.invoke()
                                }
                            )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = RoundedCornerShape(4.dp), color = tc.primaryCont) {
                                    Text(
                                        "<${item.tag}>",
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = tc.primary
                                    )
                                }
                                if (item.elementId.isNotBlank()) {
                                    Text("#${item.elementId}", fontSize = 11.sp, color = tc.info, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (item.classes.isNotBlank()) {
                                    Text(
                                        ".${item.classes.replace(" ", ".")}",
                                        fontSize = 10.sp,
                                        color = tc.onSurfaceVar,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                // 尺寸信息
                                if (item.width > 0 || item.height > 0) {
                                    Text(
                                        "${item.width}×${item.height}",
                                        fontSize = 9.sp,
                                        color = tc.onSurfaceVar.copy(alpha = 0.6f),
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                            Text(
                                item.path.ifBlank { "-" },
                                style = MaterialTheme.typography.labelSmall,
                                color = tc.onSurfaceVar,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.text.isNotBlank()) {
                                SelectionContainer {
                                    Text(
                                        item.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = tc.onSurfaceVar
                                    )
                                }
                            }
                            if (expandedElementId == item.id) {
                                if (item.attributes.isNotEmpty()) Text(
                                    "属性: " + item.attributes.entries.joinToString { "${it.key}=${it.value}" },
                                    fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace
                                )
                                if (item.computedStyle.isNotEmpty()) Text(
                                    "计算样式: " + item.computedStyle.entries.joinToString { "${it.key}: ${it.value}" },
                                    fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    "盒模型: x=${item.x}, y=${item.y}, width=${item.width}, height=${item.height}",
                                    fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ObjectsTab(state: PreviewConsoleState, tc: ThemeColors) {
    if (state.objects.isEmpty()) {
        EmptyState("暂无对象数据\n刷新页面后显示", tc)
        return
    }
    val expandedPaths = remember { mutableStateOf(setOf<String>()) }
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        state.objects.forEachIndexed { index, node ->
            objectNodeItems(node, index.toString(), 0, expandedPaths.value).forEach { row ->
                item(key = row.path, contentType = "object-node") {
                    Surface(
                        onClick = {
                            if (row.node.children.isNotEmpty()) {
                                expandedPaths.value = if (row.path in expandedPaths.value) {
                                    expandedPaths.value - row.path
                                } else {
                                    expandedPaths.value + row.path
                                }
                            }
                        },
                        color = tc.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = (8 + row.depth * 14).dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (row.node.children.isNotEmpty()) Icon(
                                if (row.path in expandedPaths.value) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                contentDescription = null, modifier = Modifier.size(14.dp), tint = tc.onSurfaceVar
                            )
                            Text(row.node.name, fontSize = 11.sp, color = tc.primary, fontFamily = FontFamily.Monospace)
                            Text(": ${row.node.type}", fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace)
                            row.node.value?.let { Text(" = $it", fontSize = 10.sp, color = tc.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, fontFamily = FontFamily.Monospace) }
                        }
                    }
                }
            }
        }
    }
}

private data class DebugObjectRow(val node: DebugObjectNode, val path: String, val depth: Int)

private fun objectNodeItems(
    node: DebugObjectNode,
    path: String,
    depth: Int,
    expandedPaths: Set<String>
): List<DebugObjectRow> = buildList {
    add(DebugObjectRow(node, path, depth))
    if (path in expandedPaths) node.children.forEachIndexed { index, child ->
        addAll(objectNodeItems(child, "$path/$index", depth + 1, expandedPaths))
    }
}

// ─────────────────────────────────────────────
// 网络标签
// ─────────────────────────────────────────────
@Composable
private fun NetworkTab(state: PreviewConsoleState, tc: ThemeColors, onCopied: (() -> Unit)? = null) {
    val clipboard = LocalClipboardManager.current
    var showSearch by remember { mutableStateOf(false) }
    var appliedQuery by remember { mutableStateOf("") }
    var methodFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf<String?>(null) }
    var expandedRequestId by remember { mutableStateOf<String?>(null) }

    val queryLower = remember(appliedQuery) { appliedQuery.lowercase(Locale.getDefault()) }
    // ★ 性能修复：用 derivedStateOf 包裹过滤逻辑，避免 state.network 每次更新都触发整个 NetworkTab 重组
    val filtered by remember(queryLower, methodFilter, statusFilter, state.showPendingRequests) {
        derivedStateOf {
        state.network.filter {
            val matchQuery = queryLower.isBlank() ||
                    it.name.lowercase(Locale.getDefault()).contains(queryLower) ||
                    it.method.lowercase(Locale.getDefault()).contains(queryLower) ||
                    it.status.lowercase(Locale.getDefault()).contains(queryLower)
            val matchMethod = methodFilter == null || it.method.equals(methodFilter, ignoreCase = true)
            // showPendingRequests=false 时直接过滤掉 pending 条目（不显示）
            val matchPending = state.showPendingRequests || it.status != "pending"
            val matchStatus = when (statusFilter) {
                "错误" -> it.status == "ERR" || it.status.startsWith("4") || it.status.startsWith("5")
                "成功" -> it.status.startsWith("2")
                else -> true
            }
            matchQuery && matchMethod && matchPending && matchStatus
        }
        }
    }
    // ★ 性能修复：统计数据同样用 derivedStateOf 隔离
    val totalReqs by remember { derivedStateOf { state.network.count { it.status != "pending" } } }
    val errReqs   by remember { derivedStateOf { state.network.count { it.status == "ERR" || it.status.startsWith("4") || it.status.startsWith("5") } } }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // 统计行
        if (totalReqs > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${filtered.size} 个请求", fontSize = 10.sp, color = tc.onSurfaceVar)
                if (errReqs > 0) {
                    Text("$errReqs 个错误", fontSize = 10.sp, color = tc.error)
                }
                Spacer(Modifier.weight(1f))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 方法过滤
            Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                LevelFilterChip("全部", methodFilter == null && statusFilter == null, null, tc) { methodFilter = null; statusFilter = null }
                listOf("GET", "POST", "PUT", "DELETE").forEach { m ->
                    LevelFilterChip(m, methodFilter == m, tc.primaryCont, tc) { methodFilter = if (methodFilter == m) null else m }
                }
                LevelFilterChip("错误", statusFilter == "错误", tc.errorCont, tc) { statusFilter = if (statusFilter == "错误") null else "错误" }
                LevelFilterChip("成功", statusFilter == "成功", tc.infoCont, tc) { statusFilter = if (statusFilter == "成功") null else "成功" }
            }
            ConsoleIconButton(onClick = { showSearch = !showSearch }, tc = tc, contentDesc = "搜索") {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp), tint = if (showSearch) tc.primary else tc.onSurfaceVar)
            }
            ConsoleIconButton(onClick = { state.network.clear() }, tc = tc, contentDesc = "清空网络记录") {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.onSurfaceVar)
            }
        }

        AnimatedVisibility(visible = showSearch, enter = VdsMotion.fadeEnter + expandVertically(), exit = VdsMotion.fadeExit + shrinkVertically()) {
            ConsoleSearchField(
                placeholder = "URL、方法、状态码…",
                tc = tc,
                onQueryChange = { appliedQuery = it }
            )
        }

        if (filtered.isEmpty()) {
            EmptyState(if (appliedQuery.isNotBlank() || methodFilter != null) "无匹配请求" else "暂无网络请求\nfetch / XHR 请求会在这里显示", tc)
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(filtered, key = { it.id }, contentType = { "network" }) { item ->
                    val isError = item.status == "ERR" || item.status.startsWith("4") || item.status.startsWith("5")
                    val isPending = item.status == "pending"
                    val statusColor = when {
                        isError   -> tc.error
                        isPending -> tc.warn
                        item.status.startsWith("2") -> tc.info
                        else      -> tc.onSurfaceVar
                    }
                    val bgColor = when {
                        isError && state.highlightErrorRequests -> tc.errorCont
                        isPending -> tc.warnCont
                        else -> tc.surfaceVariant
                    }
                    Surface(
                        color = bgColor,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                interactionSource = remember(item.id) { MutableInteractionSource() },
                                indication = ripple(bounded = true),
                                onClick = { expandedRequestId = if (expandedRequestId == item.requestId) null else item.requestId },
                                onLongClick = {
                                    clipboard.setText(AnnotatedString(networkCopyText(item)))
                                    onCopied?.invoke()
                                }
                            )
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = RoundedCornerShape(3.dp), color = tc.primary.copy(alpha = 0.15f)) {
                                    Text(item.method, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = tc.primary)
                                }
                                Surface(shape = RoundedCornerShape(3.dp), color = statusColor.copy(alpha = 0.15f)) {
                                    Text(item.status, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = statusColor)
                                }
                                Text(item.type, fontSize = 10.sp, color = tc.onSurfaceVar)
                                Spacer(Modifier.weight(1f))
                                Text(formatTime(item.timestamp), fontSize = 10.sp, color = tc.onSurfaceVar)
                            }
                            SelectionContainer {
                                val displayName = if (state.networkFullUrl) item.name
                                    else item.name.substringAfterLast('/').let { n -> if (n.isBlank()) item.name else n }
                                Text(
                                    displayName.ifBlank { item.name.ifBlank { "(unknown)" } },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = if (state.networkFullUrl) 3 else 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = FontFamily.Monospace,
                                    color = tc.onSurface
                                )
                            }
                            if (!state.networkFullUrl && item.name.contains('/')) {
                                Text(
                                    item.name,
                                    fontSize = 9.sp,
                                    color = tc.onSurfaceVar.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (item.size != "-") Text("大小: ${item.size}", fontSize = 10.sp, color = tc.onSurfaceVar)
                                if (item.time != "-") Text("耗时: ${item.time}", fontSize = 10.sp, color = tc.onSurfaceVar)
                            }
                            if (expandedRequestId == item.requestId) {
                                Text("请求 ID: ${item.requestId}", fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace)
                                if (item.requestHeaders.isNotEmpty()) Text("请求头: ${item.requestHeaders}", fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace)
                                if (item.responseHeaders.isNotEmpty()) Text("响应头: ${item.responseHeaders}", fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace)
                                if (item.requestBody.isNotBlank()) Text("请求体: ${item.requestBody}", fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace, maxLines = 8, overflow = TextOverflow.Ellipsis)
                                if (item.responseBody.isNotBlank()) Text("响应体: ${item.responseBody}", fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace, maxLines = 8, overflow = TextOverflow.Ellipsis)
                                if (item.error.isNotBlank()) Text("错误: ${item.error}", fontSize = 10.sp, color = tc.error, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 资源标签
// ─────────────────────────────────────────────
@Composable
private fun ResourcesTab(state: PreviewConsoleState, tc: ThemeColors, onClearSvgCache: (() -> Unit)?) {
    if (state.storage.isEmpty()) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ClearSvgCacheButton(tc, onClearSvgCache)
            Box(modifier = Modifier.weight(1f)) {
                EmptyState("暂无资源数据\n刷新页面后显示", tc)
            }
        }
        return
    }

    // ★ 修复：将展开状态提升到 ResourcesTab 级别，storage 刷新时不重置
    // 使用 MutableSet 形式存储，避免整个 Set 对象替换触发不必要的重组
    val expandedSections = remember { mutableStateOf(setOf<String>()) }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { ClearSvgCacheButton(tc, onClearSvgCache) }
        // ★ 修复：不传 state.storage（SnapshotStateList引用稳定但内容变化），
        // 而是直接 items(count) + 索引访问，让 key 稳定，避免 clear+addAll 导致 item 重建
        items(
            count = state.storage.size,
            key = { index -> state.storage.getOrNull(index)?.title ?: index },
            contentType = { "resource-section" }
        ) { index ->
            val section = state.storage.getOrNull(index) ?: return@items
            val isExpanded = section.title in expandedSections.value
            val sectionIcon: androidx.compose.ui.graphics.vector.ImageVector = when {
                section.title.startsWith("脚本") -> Icons.Default.Javascript
                section.title.startsWith("样式") -> Icons.Default.Style
                section.title.startsWith("本地存储") -> Icons.Default.Storage
                section.title.startsWith("会话存储") -> Icons.Default.Folder
                section.title.startsWith("Cookie") -> Icons.Default.Cookie
                section.title.startsWith("性能") -> Icons.Default.Speed
                else -> Icons.Default.Folder
            }
            val sectionColor: Color = when {
                section.title.startsWith("脚本") -> tc.warn
                section.title.startsWith("样式") -> tc.info
                section.title.startsWith("本地存储") -> tc.primary
                section.title.startsWith("会话存储") -> tc.debug
                section.title.startsWith("Cookie") -> Color(0xFFFF9800)
                section.title.startsWith("性能") -> tc.system
                else -> tc.onSurfaceVar
            }
            Surface(
                color = tc.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(0.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    // 标题行（点击展开/收起）
                    Surface(
                        onClick = {
                            expandedSections.value = if (isExpanded)
                                expandedSections.value - section.title
                            else
                                expandedSections.value + section.title
                        },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(sectionIcon, contentDescription = null, modifier = Modifier.size(16.dp), tint = sectionColor)
                            Text(
                                section.title,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                color = tc.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (section.items.isEmpty()) {
                                Text("（空）", fontSize = 10.sp, color = tc.onSurfaceVar)
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = tc.primaryCont
                                ) {
                                    Text(
                                        "${section.items.size}",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        fontSize = 9.sp,
                                        color = tc.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Icon(
                                if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = tc.onSurfaceVar
                            )
                        }
                    }

                    // 内容（展开时显示）
                    AnimatedVisibility(
                        visible = isExpanded && section.items.isNotEmpty(),
                        enter = VdsMotion.fadeEnter + expandVertically(),
                        exit = VdsMotion.fadeExit + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            HorizontalDivider(color = tc.outline.copy(alpha = 0.2f))
                            Spacer(Modifier.height(2.dp))
                            val resClipboard = LocalClipboardManager.current
                            section.items.forEachIndexed { index, item ->
                                Surface(
                                    color = if (index % 2 == 0) tc.surface else Color.Transparent,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = ripple(bounded = true),
                                        onClick = {},
                                        onLongClick = {
                                            resClipboard.setText(AnnotatedString("${item.key}\n${item.value}"))
                                        }
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                item.key.ifBlank { "(无键名)" },
                                                style = MaterialTheme.typography.bodySmall,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                color = tc.onSurface,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        if (item.value.isNotBlank()) {
                                            SelectionContainer {
                                                Text(
                                                    item.value,
                                                    fontSize = 10.sp,
                                                    color = tc.onSurfaceVar,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ClearSvgCacheButton(tc: ThemeColors, onClearSvgCache: (() -> Unit)?) {
    OutlinedButton(
        onClick = { onClearSvgCache?.invoke() },
        enabled = onClearSvgCache != null,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp)
    ) {
        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = tc.primary)
        Spacer(Modifier.width(6.dp))
        Text("清理 SVG 缓存并刷新", color = tc.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ─────────────────────────────────────────────
// 源码标签（带语法高亮）
// ─────────────────────────────────────────────

/**
 * HTML/CSS/JS 源码多语言语法高亮
 * 支持：HTML标签/属性/属性值/注释/DOCTYPE、JS关键字/字符串/数字/注释、CSS选择器/属性/值
 * 已预计算并缓存（由调用方 remember），无需在 LazyColumn 滚动时重算
 */

private val JS_KEYWORDS = setOf(
    "var","let","const","function","return","if","else","for","while","do","switch","case","break",
    "continue","new","delete","typeof","instanceof","in","of","try","catch","finally","throw","class",
    "extends","import","export","default","async","await","true","false","null","undefined","this",
    "super","static","get","set","yield","from","as","void","with"
)
private val CSS_PROPERTIES = setOf(
    "color","background","background-color","font-size","font-weight","font-family","margin","padding",
    "border","display","position","width","height","top","left","right","bottom","flex","grid",
    "overflow","opacity","transition","transform","animation","z-index","cursor","text-align",
    "line-height","border-radius","box-shadow","text-decoration","visibility","float","clear","content"
)

private fun syntaxHighlightHtml(line: String, dark: Boolean): androidx.compose.ui.text.AnnotatedString {
    val bracketColor  = if (dark) Color(0xFF9AA0AD) else Color(0xFF6B7280)  // < > /
    val tagColor      = if (dark) Color(0xFF7B9EFF) else Color(0xFF2A52CC)  // 标签名
    val attrColor     = if (dark) Color(0xFFFFB347) else Color(0xFFB05C00)  // 属性名
    val valueColor    = if (dark) Color(0xFF6EC16A) else Color(0xFF1A7A18)  // 属性值（双引号内）
    val singleQuoteColor = if (dark) Color(0xFF98D982) else Color(0xFF267326) // 单引号字符串
    val commentColor  = if (dark) Color(0xFF6B7280) else Color(0xFF9AA0AD)  // 注释
    val doctypeColor  = if (dark) Color(0xFFBB86FC) else Color(0xFF6200EA)  // DOCTYPE
    val jsKeywordColor = if (dark) Color(0xFFCF8EF4) else Color(0xFF7B2FBE) // JS关键字
    val jsNumberColor  = if (dark) Color(0xFFFF9580) else Color(0xFFCC4400) // 数字
    val cssPropertyColor = if (dark) Color(0xFF64D8CB) else Color(0xFF007B72) // CSS属性名
    val cssValueColor = if (dark) Color(0xFFFFD54F) else Color(0xFF8D6100)  // CSS值
    val defaultColor  = if (dark) Color(0xFFE8EAF0) else Color(0xFF1A1D2E)
    
    // 检测行类型（简单启发式）
    val trimmed = line.trim()
    val isInsideScript = !trimmed.startsWith("<") && !trimmed.startsWith("//") && !trimmed.startsWith("/*") && !trimmed.startsWith("*")
    val isInsideStyle = trimmed.contains(":") && !trimmed.startsWith("<") && (trimmed.endsWith(";") || trimmed.endsWith("{") || trimmed.endsWith("}"))

    return buildAnnotatedString {
        var i = 0
        while (i < line.length) {
            when {
                // HTML comment <!-- ... -->
                line.startsWith("<!--", i) -> {
                    val end = line.indexOf("-->", i + 4).let { if (it < 0) line.length else it + 3 }
                    withStyle(SpanStyle(color = commentColor)) { append(line.substring(i, end)) }
                    i = end
                }
                // DOCTYPE
                line.startsWith("<!", i) && !line.startsWith("<!--", i) -> {
                    val end = line.indexOf('>', i).let { if (it < 0) line.length else it + 1 }
                    withStyle(SpanStyle(color = doctypeColor)) { append(line.substring(i, end)) }
                    i = end
                }
                // Tag: parse < tagName attrs >
                line[i] == '<' -> {
                    val end = line.indexOf('>', i).let { if (it < 0) line.length else it + 1 }
                    val tagContent = line.substring(i, end)
                    // Emit '<' or '</'
                    val nameStart = if (tagContent.startsWith("</")) 2 else 1
                    withStyle(SpanStyle(color = bracketColor)) { append(tagContent.substring(0, nameStart)) }
                    // Tag name
                    val nameEnd = (nameStart until tagContent.length).firstOrNull {
                        tagContent[it] == ' ' || tagContent[it] == '>' || tagContent[it] == '/'
                    } ?: tagContent.length
                    withStyle(SpanStyle(color = tagColor)) { append(tagContent.substring(nameStart, nameEnd)) }
                    // Remaining: attrs and closing >
                    var j = nameEnd
                    while (j < tagContent.length) {
                        when {
                            tagContent[j] == '"' -> {
                                val vEnd = tagContent.indexOf('"', j + 1).let { if (it < 0) tagContent.length else it + 1 }
                                withStyle(SpanStyle(color = valueColor)) { append(tagContent.substring(j, vEnd)) }
                                j = vEnd
                            }
                            tagContent[j] == '>' || (tagContent[j] == '/' && j + 1 < tagContent.length && tagContent[j+1] == '>') -> {
                                withStyle(SpanStyle(color = bracketColor)) { append(tagContent.substring(j, tagContent.length)) }
                                j = tagContent.length
                            }
                            tagContent[j] == '=' || tagContent[j] == ' ' -> {
                                withStyle(SpanStyle(color = defaultColor)) { append(tagContent[j]) }
                                j++
                            }
                            else -> {
                                // attribute name: read until = or space or >
                                val attrEnd = (j until tagContent.length).firstOrNull {
                                    tagContent[it] == '=' || tagContent[it] == ' ' || tagContent[it] == '>' || tagContent[it] == '/'
                                } ?: tagContent.length
                                if (attrEnd > j) {
                                    withStyle(SpanStyle(color = attrColor)) { append(tagContent.substring(j, attrEnd)) }
                                    j = attrEnd
                                } else {
                                    withStyle(SpanStyle(color = defaultColor)) { append(tagContent[j]) }
                                    j++
                                }
                            }
                        }
                    }
                    i = end
                }
                // JS 单行注释 //
                line.startsWith("//", i) -> {
                    withStyle(SpanStyle(color = commentColor)) { append(line.substring(i)) }
                    i = line.length
                }
                // JS 多行注释起始 /*
                line.startsWith("/*", i) -> {
                    val end = line.indexOf("*/", i + 2).let { if (it < 0) line.length else it + 2 }
                    withStyle(SpanStyle(color = commentColor)) { append(line.substring(i, end)) }
                    i = end
                }
                // 单引号字符串
                line[i] == '\'' -> {
                    val end = (i + 1 until line.length).firstOrNull { j ->
                        line[j] == '\'' && line[j - 1] != '\\'
                    }?.let { it + 1 } ?: line.length
                    withStyle(SpanStyle(color = singleQuoteColor)) { append(line.substring(i, end)) }
                    i = end
                }
                // 数字（简单匹配：紧跟非字母的数字序列）
                line[i].isDigit() && (i == 0 || !line[i - 1].isLetter()) -> {
                    val end = (i until line.length).firstOrNull { j ->
                        !line[j].isDigit() && line[j] != '.' && line[j] != 'x' && line[j] != 'X'
                    } ?: line.length
                    withStyle(SpanStyle(color = jsNumberColor)) { append(line.substring(i, end)) }
                    i = end
                }
                // 标识符（可能是 JS 关键字或 CSS 属性）
                line[i].isLetter() || line[i] == '_' || line[i] == '-' -> {
                    // 读出整个词（包含连字符，支持 CSS 属性名）
                    val end = (i until line.length).firstOrNull { j ->
                        val c = line[j]; !c.isLetterOrDigit() && c != '_' && c != '-'
                    } ?: line.length
                    val word = line.substring(i, end)
                    val color = when {
                        JS_KEYWORDS.contains(word) -> jsKeywordColor
                        CSS_PROPERTIES.contains(word) -> cssPropertyColor
                        else -> defaultColor
                    }
                    withStyle(SpanStyle(color = color)) { append(word) }
                    i = end
                }
                else -> {
                    withStyle(SpanStyle(color = defaultColor)) { append(line[i]) }
                    i++
                }
            }
        }
    }
}


@Composable
private fun SourceTab(state: PreviewConsoleState, tc: ThemeColors, dark: Boolean = true, onCopied: (() -> Unit)? = null) {
    val source = state.sourceText
    if (source.isBlank()) {
        EmptyState("暂无源码\n刷新页面后显示", tc)
        return
    }

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var appliedSearchQuery by remember { mutableStateOf("") }
    var syntaxHighlight by remember { mutableStateOf(true) }
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(searchQuery) {
        delay(120)
        appliedSearchQuery = searchQuery.trim()
    }

    val lines = remember(source) { source.lineSequence().toList() }
    val lowerLines = remember(lines) { lines.map { it.lowercase(Locale.getDefault()) } }
    val matchedLines by remember(appliedSearchQuery, lines) {
        derivedStateOf {
            if (appliedSearchQuery.isBlank()) emptySet()
            else {
                val normalized = appliedSearchQuery.lowercase(Locale.getDefault())
                lowerLines.indices.filter { i -> lowerLines[i].contains(normalized) }.toSet()
            }
        }
    }
    val matchCount = matchedLines.size

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // 工具栏
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "共 ${lines.size} 行" + if (matchCount > 0) "  ·  找到 $matchCount 处" else "",
                fontSize = 10.sp,
                color = if (matchCount > 0) tc.primary else tc.onSurfaceVar,
                modifier = Modifier.weight(1f)
            )
            // 语法高亮切换
            Surface(
                onClick = { syntaxHighlight = !syntaxHighlight },
                shape = RoundedCornerShape(6.dp),
                color = if (syntaxHighlight) tc.primaryCont else tc.surfaceVariant
            ) {
                Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(12.dp), tint = if (syntaxHighlight) tc.primary else tc.onSurfaceVar)
                    Text("高亮", fontSize = 9.sp, color = if (syntaxHighlight) tc.primary else tc.onSurfaceVar)
                }
            }
            ConsoleIconButton(
                onClick = { showSearch = !showSearch; if (!showSearch) { searchQuery = ""; appliedSearchQuery = "" } },
                tc = tc, contentDesc = "搜索"
            ) {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = if (showSearch) tc.primary else tc.onSurfaceVar
                )
            }
            ConsoleIconButton(
                onClick = { clipboard.setText(AnnotatedString(source)); onCopied?.invoke() },
                tc = tc, contentDesc = "复制源码"
            ) {
                Icon(Icons.Default.CopyAll, contentDescription = null, modifier = Modifier.size(17.dp), tint = tc.onSurfaceVar)
            }
        }

        AnimatedVisibility(visible = showSearch, enter = VdsMotion.fadeEnter + expandVertically(), exit = VdsMotion.fadeExit + shrinkVertically()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    { IconButton(onClick = { searchQuery = ""; appliedSearchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp)) } }
                } else null,
                placeholder = { Text("搜索源码…", style = MaterialTheme.typography.bodySmall) },
                textStyle = MaterialTheme.typography.bodySmall.copy(color = tc.onSurface),
                colors = consoleTextFieldColors(tc)
            )
        }

        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            items(count = lines.size, key = { index -> index }, contentType = { "source-line" }) { index ->
                val isMatch = index in matchedLines
                val line = lines[index]
                // 性能：仅在高亮模式/主题变化时重算，行内容不变则复用缓存
                val lineText = remember(index, line, syntaxHighlight, dark) {
                    if (syntaxHighlight) syntaxHighlightHtml(line.ifBlank { " " }, dark)
                    else androidx.compose.ui.text.AnnotatedString(line.ifBlank { " " })
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            when {
                                isMatch -> tc.primary.copy(alpha = 0.15f)
                                index % 2 == 0 -> Color.Transparent
                                else -> tc.surfaceVariant.copy(alpha = 0.3f)
                            }
                        ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.showLineNumbers) {
                        Text(
                            (index + 1).toString().padStart(4, ' '),
                            fontSize = 10.sp,
                            color = if (isMatch) tc.primary else tc.onSurfaceVar.copy(alpha = 0.4f),
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.widthIn(min = 30.dp).padding(start = 4.dp)
                        )
                    }
                    SelectionContainer {
                        Text(
                            lineText,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = if (isMatch) tc.onSurface else tc.onSurface.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 本地诊断标签
// ─────────────────────────────────────────────
@Composable
private fun DiagnosticsTab(state: PreviewConsoleState, tc: ThemeColors) {
    val networkExchanges by remember {
        derivedStateOf { state.debugNetworkExchanges() }
    }
    val summary by remember {
        derivedStateOf {
            summarizeDebugHealth(
                network = networkExchanges,
                metadata = state.info.associate { it.key to it.value }
            )
        }
    }
    val details by remember {
        derivedStateOf {
            buildDebugDiagnosticDetails(
                pageTitle = state.currentTitle,
                pageUrl = state.currentUrl,
                network = networkExchanges,
                recentErrors = state.logs.asSequence()
                    .filter { it.level == PreviewConsoleLevel.ERROR }
                    .map { it.text }
                    .toList()
            )
        }
    }
    val rows = listOf(
        "页面状态" to summary.status,
        "网络请求" to summary.totalRequests.toString(),
        "等待响应" to summary.pendingRequests.toString(),
        "失败请求" to summary.failedRequests.toString(),
        "敏感字段预检" to "${summary.sensitiveFieldMatches} 项",
        "导出保护" to "自动脱敏，最大 1 MiB"
    )

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "diagnostic_notice") {
            Surface(
                color = if (summary.status == "状态良好") tc.systemCont else tc.warnCont,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "诊断仅分析当前本地调试会话。复制或导出前仍请核对项目业务数据。",
                    modifier = Modifier.padding(10.dp),
                    color = if (summary.status == "状态良好") tc.system else tc.warn,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        items(rows, key = { it.first }, contentType = { "diagnostic-row" }) { (label, value) ->
            Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = tc.onSurfaceVar, style = MaterialTheme.typography.bodySmall)
                    Text(value, color = tc.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item(key = "page_overview", contentType = "diagnostic-section") {
            DiagnosticSectionTitle("页面概览", tc)
            Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(details.pageTitle, color = tc.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text(details.pageUrl, color = tc.onSurfaceVar, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
        item(key = "recent_errors", contentType = "diagnostic-section") {
            DiagnosticSectionTitle("最近错误", tc, actionLabel = "查看日志") {
                state.currentTab = PreviewConsoleTab.LOG
                state.logLevelFilter = PreviewConsoleLevel.ERROR
            }
            if (details.recentErrors.isEmpty()) {
                DiagnosticEmptyRow("当前会话暂无错误", tc)
            } else {
                details.recentErrors.forEach { error -> DiagnosticIssueRow("错误", error, tc.error, tc) }
            }
        }
        item(key = "network_issues", contentType = "diagnostic-section") {
            DiagnosticSectionTitle("异常网络请求", tc, actionLabel = "查看网络") {
                state.currentTab = PreviewConsoleTab.NETWORK
            }
            if (details.networkIssues.isEmpty()) {
                DiagnosticEmptyRow("当前会话暂无失败或等待请求", tc)
            } else {
                details.networkIssues.forEach { issue ->
                    DiagnosticIssueRow(
                        issue.status,
                        "${issue.method} ${issue.url}\n${issue.detail}",
                        if (issue.status == "等待") tc.warn else tc.error,
                        tc
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagnosticSectionTitle(
    title: String,
    tc: ThemeColors,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = tc.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.weight(1f))
        if (actionLabel != null) {
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text(actionLabel, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DiagnosticEmptyRow(text: String, tc: ThemeColors) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        color = tc.onSurfaceVar,
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun DiagnosticIssueRow(label: String, detail: String, accent: Color, tc: ThemeColors) {
    Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Text(label, color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
            Text(detail, color = tc.onSurface, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        }
    }
}

// ─────────────────────────────────────────────
// 信息标签
// ─────────────────────────────────────────────
@Composable
private fun InfoTab(state: PreviewConsoleState, tc: ThemeColors) {
    if (state.info.isEmpty()) {
        EmptyState("暂无页面信息\n刷新页面后显示", tc)
        return
    }

    // 信息键的中文友好显示已在JS端处理，这里直接展示
    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        items(state.info, key = { it.key }, contentType = { "info-item" }) { item ->
            Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(7.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        item.key,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = tc.primary,
                        modifier = Modifier.widthIn(min = 90.dp, max = 120.dp)
                    )
                    SelectionContainer {
                        Text(
                            item.value.ifBlank { "—" },
                            style = MaterialTheme.typography.bodySmall,
                            color = tc.onSurface,
                            fontFamily = if (item.key.contains("UA") || item.key.contains("地址")) FontFamily.Monospace else null,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// 片段标签（重构：带预置分类）
// ─────────────────────────────────────────────
@Composable
private fun SnippetTab(state: PreviewConsoleState, tc: ThemeColors, onExecuteScript: ((String) -> Unit)?) {
    var selectedCategory by remember { mutableStateOf<SnippetCategory?>(null) }
    var showPresets by remember { mutableStateOf(false) }
    var editorValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(state.snippetText))
    }
    val editorBringIntoViewRequester = remember { BringIntoViewRequester() }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(editorValue.text, editorValue.composition) {
        if (editorValue.composition == null && state.snippetText != editorValue.text) {
            delay(300)
            state.snippetText = editorValue.text
        }
    }

    Column(modifier = Modifier.imePadding().fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {

        // 顶部工具栏
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            PluginContributionIconActions(
                placement = PluginContributionPlacement.CONSOLE_ACTION,
                contextFlags = setOf("always", "console")
            )
            Surface(
                onClick = { showPresets = !showPresets },
                shape = RoundedCornerShape(8.dp),
                color = if (showPresets) tc.primaryCont else tc.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp), tint = if (showPresets) tc.primary else tc.onSurfaceVar)
                    Text("预置片段", style = MaterialTheme.typography.labelSmall, color = if (showPresets) tc.primary else tc.onSurfaceVar)
                }
            }
            Spacer(Modifier.weight(1f))
            Surface(
                onClick = { editorValue = TextFieldValue(""); state.snippetText = "" },
                shape = RoundedCornerShape(8.dp),
                color = tc.surfaceVariant
            ) {
                Text("清空", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall, color = tc.onSurfaceVar)
            }
        }

        // 预置片段浏览器
        AnimatedVisibility(visible = showPresets, enter = VdsMotion.fadeEnter + expandVertically(), exit = VdsMotion.fadeExit + shrinkVertically()) {
            Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 分类选择
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PRESET_SNIPPET_CATEGORIES.forEach { cat ->
                            LevelFilterChip(cat.name, selectedCategory?.name == cat.name, tc.primaryCont, tc) {
                                selectedCategory = if (selectedCategory?.name == cat.name) null else cat
                            }
                        }
                    }
                    // 片段列表
                    selectedCategory?.let { cat ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            cat.snippets.forEach { snippet ->
                                Surface(
                                    onClick = {
                                        state.snippetText = snippet.code
                                        editorValue = TextFieldValue(snippet.code)
                                        showPresets = false
                                    },
                                    color = tc.surface,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, tc.outline.copy(alpha = 0.2f))
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(snippet.name, style = MaterialTheme.typography.bodySmall, color = tc.onSurface, modifier = Modifier.weight(1f))
                                        Text("使用", fontSize = 10.sp, color = tc.primary)
                                    }
                                }
                            }
                        }
                    } ?: Text("选择分类查看可用片段", fontSize = 11.sp, color = tc.onSurfaceVar, modifier = Modifier.padding(vertical = 4.dp))
                }
            }
        }

        // 代码编辑区
        OutlinedTextField(
            value = editorValue,
            onValueChange = { editorValue = it },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .heightIn(min = 160.dp)
                .bringIntoViewRequester(editorBringIntoViewRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) coroutineScope.launch {
                        delay(180)
                        editorBringIntoViewRequester.bringIntoView()
                    }
                },
            label = { Text("JavaScript 代码") },
            minLines = 5,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = tc.onSurface),
            colors = consoleTextFieldColors(tc)
        )

        // 执行按钮
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                enabled = onExecuteScript != null && state.enableJsExecution && editorValue.text.isNotBlank(),
                onClick = {
                    state.snippetText = editorValue.text
                    onExecuteScript?.invoke(editorValue.text)
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("执行")
            }
            if (!state.enableJsExecution) {
                Text("JS 执行已禁用", fontSize = 10.sp, color = tc.error)
            }
        }
    }
}

// ─────────────────────────────────────────────
// 监控标签
// ─────────────────────────────────────────────
@Composable
private fun MonitorTab(
    state: PreviewConsoleState,
    tc: ThemeColors,
    onOpenFpsOverlay: (() -> Unit)?,
    onOpenPerformanceOverlay: (() -> Unit)?
) {
    val fpsColor = when {
        state.currentFps <= 0f -> tc.onSurfaceVar
        state.currentFps < 30f -> tc.error
        state.currentFps < 48f -> tc.warn
        else -> tc.system
    }
    // ★ 性能修复：用 derivedStateOf 隔离，避免每次 logs 变化都重绘整个监控面板
    val errCount  by remember { derivedStateOf { state.logs.count { it.level == PreviewConsoleLevel.ERROR } } }
    val warnCount by remember { derivedStateOf { state.logs.count { it.level == PreviewConsoleLevel.WARN } } }
    val logCount  by remember { derivedStateOf { state.logs.size } }
    val netCount  by remember { derivedStateOf { state.network.size } }
    val elemCount by remember { derivedStateOf { state.elements.size } }
    val recentSamples by remember { derivedStateOf { state.perf.reversed().take(60) } }
    val perfCount by remember { derivedStateOf { state.perf.size } }

    // ★ 整个监控面板放入单一 LazyColumn，实现整体上下滑动
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // OOM 预警：内存 > 80% 时显示
        item(key = "oom_warning") {
            val memLimit = remember { 
                try { Runtime.getRuntime().maxMemory() / 1024f / 1024f } catch(e: Exception) { 0f }
            }
            val memUsed = remember(state.currentMemoryMb) { state.currentMemoryMb }
            val oomRisk = memLimit > 0f && memUsed > 0f && (memUsed / memLimit) > 0.80f
            if (oomRisk) {
                Surface(color = tc.errorCont, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("⚠️", fontSize = 16.sp)
                        Column {
                            Text("OOM 风险：内存占用过高", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tc.error)
                            Text(String.format(java.util.Locale.getDefault(), "已用 %.1f MB / 限制 %.0f MB（%.0f%%）", memUsed, memLimit, memUsed / memLimit * 100), fontSize = 10.sp, color = tc.error.copy(alpha = 0.8f))
                        }
                    }
                }
            }
        }
        
        // 实时帧率大卡片
        item(key = "fps_card") {
            Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("当前帧率", fontSize = 10.sp, color = tc.onSurfaceVar)
                        Text(
                            if (state.currentFps <= 0f) "--"
                            else String.format(Locale.getDefault(), "%.1f", state.currentFps),
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            color = fpsColor
                        )
                        Text("FPS  ·  参考阈值: 60", fontSize = 10.sp, color = tc.onSurfaceVar)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(
                                    when {
                                        state.currentFps <= 0f -> tc.outline.copy(alpha = 0.2f)
                                        state.currentFps < 30f -> tc.errorCont
                                        state.currentFps < 48f -> tc.warnCont
                                        else -> tc.systemCont
                                    },
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                when {
                                    state.currentFps <= 0f -> "--"
                                    state.currentFps >= 55f -> "顺滑"
                                    state.currentFps >= 45f -> "良好"
                                    state.currentFps >= 30f -> "卡顿"
                                    else -> "掉帧"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = fpsColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        item(key = "overlay_actions") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onOpenFpsOverlay?.invoke() }, enabled = onOpenFpsOverlay != null, modifier = Modifier.weight(1f)) {
                    Text("FPS 胶囊")
                }
                OutlinedButton(onClick = { onOpenPerformanceOverlay?.invoke() }, enabled = onOpenPerformanceOverlay != null, modifier = Modifier.weight(1f)) {
                    Text("悬浮性能图")
                }
            }
        }

        // 指标卡片行 1
        item(key = "metrics_row1") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("内存", String.format(Locale.getDefault(), "%.1f MB", state.currentMemoryMb), tc, modifier = Modifier.weight(1f))
                MetricCard("日志数", "$logCount", tc, modifier = Modifier.weight(1f))
                MetricCard("网络请求", "$netCount", tc, modifier = Modifier.weight(1f))
            }
        }

        // 指标卡片行 2
        item(key = "metrics_row2") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCard("错误", "$errCount", tc, accentColor = if (errCount > 0) tc.error else null, modifier = Modifier.weight(1f))
                MetricCard("警告", "$warnCount", tc, accentColor = if (warnCount > 0) tc.warn else null, modifier = Modifier.weight(1f))
                MetricCard("元素数", "$elemCount", tc, modifier = Modifier.weight(1f))
            }
        }

        // FPS + 内存折线图
        item(key = "chart") {
            Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(180.dp)) {
                Box {
                    val primaryColor = tc.primary
                    val warnColor = tc.warn
                    PerformanceChart(
                        samples = state.perf,
                        modifier = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 24.dp, bottom = 18.dp)
                    )
                    // 顶部标题
                    Text(
                        "实时性能图表",
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 6.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tc.onSurfaceVar
                    )
                    // 图例
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(modifier = Modifier.size(7.dp).background(tc.primary, CircleShape))
                            Text("FPS (${String.format(Locale.getDefault(), "%.0f", state.currentFps)})", fontSize = 9.sp, color = tc.onSurfaceVar)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(modifier = Modifier.size(7.dp).background(tc.warn, CircleShape))
                            Text("内存 (${String.format(Locale.getDefault(), "%.1f", state.currentMemoryMb)}MB)", fontSize = 9.sp, color = tc.onSurfaceVar)
                        }
                    }
                }
            }
        }

        // 最近性能记录标题
        item(key = "records_header") {
            Text(
                "最近性能记录 ($perfCount 条)",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = tc.onSurfaceVar
            )
        }

        // 性能样本列表（直接作为 LazyColumn items，避免嵌套滚动）
        items(recentSamples, key = { it.timestamp }, contentType = { "perf" }) { sample ->
            val sampleFpsColor = when {
                sample.fps < 30f -> tc.error
                sample.fps < 48f -> tc.warn
                else -> tc.primary
            }
            Surface(
                color = tc.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(formatTime(sample.timestamp), fontSize = 10.sp, color = tc.onSurfaceVar, fontFamily = FontFamily.Monospace, modifier = Modifier.width(64.dp))
                    Text(String.format(Locale.getDefault(), "%.1f fps", sample.fps), fontSize = 10.sp, color = sampleFpsColor, modifier = Modifier.width(70.dp))
                    Text(String.format(Locale.getDefault(), "%.1f MB", sample.memoryMb), fontSize = 10.sp, color = tc.warn)
                }
            }
        }

        item(key = "bottom_spacer") { Spacer(Modifier.height(8.dp)) }
    }
}

// ─────────────────────────────────────────────
// 高亮标签 - 在页面中高亮指定文字
// ─────────────────────────────────────────────
@Composable
private fun HighlightTab(state: PreviewConsoleState, tc: ThemeColors, onHighlightText: ((String) -> Unit)?) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 说明
        Surface(color = tc.primaryCont, shape = RoundedCornerShape(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(14.dp), tint = tc.primary)
                Text("在预览页面中高亮显示指定文字", fontSize = 11.sp, color = tc.primary)
            }
        }

        // 输入框
        OutlinedTextField(
            value = state.highlightText,
            onValueChange = { state.highlightText = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("要高亮的文字") },
            placeholder = { Text("输入要在页面中高亮的文本…") },
            trailingIcon = if (state.highlightText.isNotBlank()) {
                { IconButton(onClick = { state.highlightText = "" }) { Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(16.dp)) } }
            } else null,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = tc.onSurface),
            colors = consoleTextFieldColors(tc)
        )

        // 操作按钮
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = onHighlightText != null && state.highlightText.isNotBlank(),
                onClick = { onHighlightText?.invoke(state.highlightText) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Highlight, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("高亮显示")
            }
            Surface(
                onClick = {
                    state.highlightText = ""
                    onHighlightText?.invoke("")
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(50),
                color = tc.errorCont,
                border = BorderStroke(1.dp, tc.error.copy(alpha = 0.6f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("清除高亮", color = tc.error, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

    }
}

// ─────────────────────────────────────────────
// 设置标签
// ─────────────────────────────────────────────
@Composable
private fun SettingsTab(
    state: PreviewConsoleState,
    tc: ThemeColors,
    isEditorDark: Boolean,
    onReload: (() -> Unit)?,
    onClearAll: (() -> Unit)?
) {
    // ★ 性能：改用 LazyColumn 代替 Column+verticalScroll，设置页内容较多，LazyColumn 惰性渲染避免一次性测量所有 item
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 快速操作
        item(key = "quick_actions") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    state.themeMode = PreviewConsoleThemeMode.AUTO; state.opacity = 0.96f
                    state.heightFraction = 0.78f; state.rememberPosition = true
                    state.maxLogs = 500; state.unlimitedLogs = false; state.asyncRendering = true
                    state.enableJsExecution = true; state.captureGlobalErrors = true
                    state.overrideConsole = true; state.autoShowOnError = true
                    state.showExtraInfo = true; state.showNonEnumerable = false
                    state.getAccessorValues = false
                    state.captureEventListeners = false; state.resourcesEnabled = true
                    state.hideDevtoolsWhenClosed = false; state.autoRefreshElements = true
                    state.showLineNumbers = true; state.showTimestamp = true
                    state.showSource = true; state.networkFullUrl = false
                    onReload?.invoke()
                },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("重置")
            }
            OutlinedButton(
                onClick = { onClearAll?.invoke() ?: state.clearAll() },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, Modifier.size(16.dp), tint = tc.error)
                Spacer(Modifier.width(6.dp))
                Text("清空全部数据", color = tc.error, maxLines = 1)
            }
        }
        }

        // 外观设置
        item(key = "section_appearance") {
        SettingsSection("外观", tc) {
            Text("主题模式", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tc.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                PreviewConsoleThemeMode.entries.forEach { mode ->
                    ToggleChip(mode.label, state.themeMode == mode, tc) { if (it) state.themeMode = mode }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                String.format(Locale.getDefault(), "透明度  %.0f%%", state.opacity * 100),
                fontSize = 10.sp, color = tc.onSurfaceVar
            )
            Slider(value = state.opacity, onValueChange = { state.opacity = it }, valueRange = 0.4f..1f)
            Text(
                String.format(Locale.getDefault(), "面板高度  %.0f%%", state.heightFraction * 100),
                fontSize = 10.sp, color = tc.onSurfaceVar
            )
            Slider(
                value = state.heightFraction,
                onValueChange = { state.heightFraction = it.coerceIn(0.4f, 1f) },
                valueRange = 0.4f..1f
            )
            ToggleRowWithDesc("记住按钮位置（退出后仍保留）", "使用 SharedPreferences 持久化浮动按钮坐标", state.rememberPosition, tc) { state.rememberPosition = it }
            ToggleRowWithDesc("显示时间戳", "在每条日志左侧显示 HH:mm:ss 时间", state.showTimestamp, tc) { state.showTimestamp = it }
            ToggleRowWithDesc("显示日志来源", "在每条日志显示调用来源（如 console.warn）", state.showSource, tc) { state.showSource = it }
        }
        }

        // 行为设置
        item(key = "section_behavior") {
        SettingsSection("行为", tc) {
            ToggleRowWithDesc("异步渲染", "批量延迟投递日志（约16ms），降低主线程压力", state.asyncRendering, tc) { state.asyncRendering = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("启用 JS 执行", "允许在「片段」标签中运行自定义 JavaScript 代码", state.enableJsExecution, tc) { state.enableJsExecution = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("捕获全局错误", "监听 window.onerror 和 unhandledrejection 事件", state.captureGlobalErrors, tc) { state.captureGlobalErrors = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("覆盖控制台方法", "替换 console.log/warn/error 等方法以捕获输出", state.overrideConsole, tc) { state.overrideConsole = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("发生错误时自动展开", "捕获到 ERROR 级别日志时自动打开调试面板", state.autoShowOnError, tc) { state.autoShowOnError = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("暂停时停止接收日志", "点击「暂停」后同时停止接收新的日志和网络请求", state.pauseOnBackground, tc) { state.pauseOnBackground = it }
        }
        }

        // 网络设置
        item(key = "section_network") {
        SettingsSection("网络", tc) {
            ToggleRowWithDesc("显示完整 URL", "展示请求的完整路径，否则仅显示文件名", state.networkFullUrl, tc) { state.networkFullUrl = it }
            ToggleRowWithDesc("显示 pending 请求", "在列表中显示尚未完成的进行中请求", state.showPendingRequests, tc) { state.showPendingRequests = it }
            ToggleRowWithDesc("高亮错误请求", "4xx / 5xx / ERR 请求使用红色背景突出显示", state.highlightErrorRequests, tc) { state.highlightErrorRequests = it }
        }
        }

        // DOM & 资源
        item(key = "section_dom") {
        SettingsSection("DOM & 资源", tc) {
            ToggleRowWithDesc("显示额外信息", "在「信息」标签中显示屏幕、CPU、内存等扩展数据", state.showExtraInfo, tc) { state.showExtraInfo = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("显示不可枚举属性", "序列化对象时使用 Object.getOwnPropertyNames() 暴露隐藏属性", state.showNonEnumerable, tc) { state.showNonEnumerable = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("获取访问器值（Getter）", "自动调用 getter 取值，可能触发副作用，谨慎开启", state.getAccessorValues, tc) { state.getAccessorValues = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("捕获事件监听器", "通过 monkey-patch addEventListener 追踪页面事件绑定", state.captureEventListeners, tc) { state.captureEventListeners = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("资源性能监控", "收集 performance.getEntriesByType('resource') 加载数据", state.resourcesEnabled, tc) { state.resourcesEnabled = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("自动刷新元素树", "使用 MutationObserver 监听 DOM 变化并防抖刷新（800ms）", state.autoRefreshElements, tc) { state.autoRefreshElements = it; state.reinjectTrigger++ }
            ToggleRowWithDesc("显示源码行号", "在「源码」标签左侧显示行号", state.showLineNumbers, tc) { state.showLineNumbers = it }
        }
        }

        // 日志限制
        item(key = "section_logs") {
        SettingsSection("日志", tc) {
            ToggleRowWithDesc("不限制日志数量", "关闭后日志超出上限时自动裁剪最旧的条目", state.unlimitedLogs, tc) { state.unlimitedLogs = it }
            if (!state.unlimitedLogs) {
                Text("最大日志数量：${state.maxLogs}", fontSize = 10.sp, color = tc.onSurfaceVar)
                Slider(
                    value = state.maxLogs.toFloat(),
                    onValueChange = { state.updateMaxLogs(it.roundToInt()) },
                    valueRange = 50f..2000f
                )
            }
            ToggleRowWithDesc("滚动到最新日志", "新日志到来时自动滚动列表到底部", state.autoScrollLogs, tc) { state.autoScrollLogs = it }
        }
        }

        item(key = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

// ─────────────────────────────────────────────
// 辅助 Composable
// ─────────────────────────────────────────────
@Composable
private fun SettingsSection(title: String, tc: ThemeColors, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(10.dp), color = tc.surfaceVariant) {
        Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = tc.onSurface)
            HorizontalDivider(color = tc.outline.copy(alpha = 0.15f))
            content()
        }
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, tc: ThemeColors, onSelectedChange: (Boolean) -> Unit) {
    Surface(
        onClick = { onSelectedChange(true) },
        shape = RoundedCornerShape(999.dp),
        color = if (selected) tc.primaryCont else tc.surface,
        border = if (selected) BorderStroke(1.dp, tc.primary.copy(alpha = 0.4f))
                 else BorderStroke(1.dp, tc.outline.copy(alpha = 0.3f))
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            fontSize = 11.sp,
            color = if (selected) tc.primary else tc.onSurfaceVar,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, tc: ThemeColors, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = tc.onSurface)
        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ToggleRowWithDesc(title: String, desc: String, checked: Boolean, tc: ThemeColors, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = tc.onSurface)
            Text(desc, fontSize = 9.sp, color = tc.onSurfaceVar.copy(alpha = 0.75f), lineHeight = 12.sp)
        }
        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MetricCard(title: String, value: String, tc: ThemeColors, accentColor: Color? = null, modifier: Modifier = Modifier) {
    Surface(color = tc.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 10.sp, color = tc.onSurfaceVar)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = accentColor ?: tc.onSurface)
        }
    }
}

@Composable
private fun EmptyState(text: String, tc: ThemeColors) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = tc.onSurfaceVar, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}
