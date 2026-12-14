package com.animeflow.tv.core.companion

import com.animeflow.tv.core.database.SourceRuleDao
import com.animeflow.tv.core.database.SourceRuleEntity
import com.animeflow.tv.core.model.AppLogBuffer
import com.animeflow.tv.core.model.CrawlConfigItem
import com.animeflow.tv.core.model.RuleApiLevel
import com.animeflow.tv.core.model.RuleCompatibility
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveChannel
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.toByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean

@Serializable
private data class CompanionSearchPayload(val keyword: String = "")

@Serializable
private data class CompanionDanmakuPayload(
    val text: String = "",
    val type: Int = 1,
    val color: Int = 0xFFFFFF,
)

@Serializable
private data class CompanionAuthPayload(val code: String = "")

/**
 * Embedded Ktor CIO LAN HTTP server enabling zero-friction phone-to-TV input:
 * - `/search` -> push search keyword
 * - `/trace` -> upload anime screenshot for trace.moe
 * - `/danmaku` -> send live danmaku to TV player
 * - `/rules` -> import AnimeFlow XPath / API JSON rules directly into Room
 * - `/logs` & `/api/logs.txt` -> view/copy/download runtime & crash logs on phone
 */
class LanCompanionServer(
    private val eventBus: CompanionEventBus,
    private val sourceRuleDao: SourceRuleDao,
    private val json: Json,
    val port: Int = DEFAULT_PORT,
) {
    private var server: EmbeddedServer<*, *>? = null
    private val running = AtomicBoolean(false)

    val isRunning: Boolean get() = running.get()

    fun baseUrl(): String = "http://${resolveLanIpv4()}:$port"
    fun routeUrl(path: String): String = "${baseUrl()}/${path.trimStart('/')}"

    fun start() {
        if (!running.compareAndSet(false, true)) return
        runCatching {
            server = embeddedServer(CIO, host = "0.0.0.0", port = port) {
                routing {
                    get("/") { call.respondText(buildMobileWebHtml("search"), ContentType.Text.Html) }
                    get("/search") { call.respondText(buildMobileWebHtml("search"), ContentType.Text.Html) }
                    get("/trace") { call.respondText(buildMobileWebHtml("trace"), ContentType.Text.Html) }
                    get("/danmaku") { call.respondText(buildMobileWebHtml("danmaku"), ContentType.Text.Html) }
                    get("/rules") { call.respondText(buildMobileWebHtml("rules"), ContentType.Text.Html) }
                    get("/logs") { call.respondText(buildLogsWebHtml(AppLogBuffer.exportAllText()), ContentType.Text.Html) }

                    get("/api/logs.txt") {
                        call.response.header(
                            HttpHeaders.ContentDisposition,
                            "attachment; filename=\"AnimeFlowTV-logs.txt\"",
                        )
                        call.respondText(AppLogBuffer.exportAllText(), ContentType.Text.Plain)
                    }

                    post("/api/search") {
                        val raw = call.receiveText()
                        val payload = runCatching { json.decodeFromString<CompanionSearchPayload>(raw) }.getOrNull()
                        val keyword = payload?.keyword?.trim().orEmpty()
                        if (keyword.isEmpty()) {
                            call.respondText("""{"ok":false,"error":"empty keyword"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        eventBus.emit(CompanionEvent.SearchKeywordReceived(keyword))
                        call.respondText("""{"ok":true}""", ContentType.Application.Json)
                    }

                    post("/api/trace") {
                        val bytes = call.receiveChannel().toByteArray()
                        if (bytes.isEmpty()) {
                            call.respondText("""{"ok":false,"error":"empty image"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        val mime = call.request.headers["Content-Type"]?.substringBefore(';')?.ifBlank { "image/jpeg" } ?: "image/jpeg"
                        eventBus.emit(CompanionEvent.TraceImageReceived(bytes, mime))
                        call.respondText("""{"ok":true}""", ContentType.Application.Json)
                    }

                    post("/api/danmaku") {
                        val raw = call.receiveText()
                        val payload = runCatching { json.decodeFromString<CompanionDanmakuPayload>(raw) }.getOrNull()
                        val text = payload?.text?.trim().orEmpty()
                        if (text.isEmpty()) {
                            call.respondText("""{"ok":false,"error":"empty danmaku"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        eventBus.emit(
                            CompanionEvent.DanmakuSendReceived(
                                text = text,
                                type = payload?.type ?: 1,
                                colorRgb24 = (payload?.color ?: 0xFFFFFF) and 0xFFFFFF,
                            ),
                        )
                        call.respondText("""{"ok":true}""", ContentType.Application.Json)
                    }

                    post("/api/rules") {
                        val raw = call.receiveText()
                        val parsed = validateRuleJson(raw, json)
                        if (parsed == null) {
                            call.respondText("""{"ok":false,"error":"invalid or unsupported rule JSON"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        sourceRuleDao.upsert(
                            SourceRuleEntity(
                                name = parsed.name,
                                version = parsed.version,
                                apiLevel = parsed.api,
                                rawJson = raw,
                                enabled = true,
                            ),
                        )
                        eventBus.emit(CompanionEvent.RuleImported(parsed.name))
                        call.respondText("""{"ok":true,"name":"${parsed.name}"}""", ContentType.Application.Json)
                    }

                    post("/api/auth/bangumi") {
                        val raw = call.receiveText()
                        val payload = runCatching { json.decodeFromString<CompanionAuthPayload>(raw) }.getOrNull()
                        val code = payload?.code?.trim().orEmpty()
                        if (code.isEmpty()) {
                            call.respondText("""{"ok":false,"error":"empty code"}""", ContentType.Application.Json, HttpStatusCode.BadRequest)
                            return@post
                        }
                        eventBus.emit(CompanionEvent.BangumiAuthCodeReceived(code))
                        call.respondText("""{"ok":true}""", ContentType.Application.Json)
                    }
                }
            }.start(wait = false)
            AppLogBuffer.log("Companion", "局域网服务已启动: ${baseUrl()}")
        }.onFailure {
            AppLogBuffer.log("Companion", "局域网服务启动失败", it)
            running.set(false)
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        runCatching { server?.stop(300, 800) }
        server = null
    }

    companion object {
        const val DEFAULT_PORT = 8989

        fun validateRuleJson(rawJson: String, json: Json): CrawlConfigItem? {
            val item = runCatching { json.decodeFromString(CrawlConfigItem.serializer(), rawJson) }.getOrNull()
                ?: return null
            if (item.name.isBlank() || item.baseUrl.isBlank()) return null
            if (RuleApiLevel.check(item.api) != RuleCompatibility.Compatible) return null
            return item
        }

        fun resolveLanIpv4(): String {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                interfaces.asSequence()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.inetAddresses.toList().asSequence() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
                    ?.hostAddress
            }.getOrNull() ?: "127.0.0.1"
        }

        private fun escapeHtml(raw: String): String =
            raw.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")

        private fun buildLogsWebHtml(logText: String): String = """
            <!doctype html>
            <html lang="zh-CN">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>AnimeFlow TV 诊断日志导出</title>
              <style>
                body{font-family:system-ui,-apple-system,sans-serif;background:#080A10;color:#F8FAFC;margin:0;padding:18px}
                h1{font-size:19px;margin:0 0 12px;color:#38BDF8}
                .actions{display:flex;gap:10px;margin-bottom:12px}
                button,a.btn{flex:1;text-align:center;text-decoration:none;border-radius:10px;padding:12px;font-size:15px;font-weight:700;border:none;cursor:pointer}
                button{background:#38BDF8;color:#081018}
                a.btn{background:#1E293B;color:#F8FAFC;border:1px solid #334155}
                pre{background:#111622;border:1px solid #263044;border-radius:12px;padding:14px;font-size:12px;line-height:1.45;overflow-x:auto;white-space:pre-wrap;word-break:break-all;max-height:72vh}
                .status{font-size:13px;color:#F59E0B;margin-bottom:8px;min-height:18px}
              </style>
            </head>
            <body>
              <h1>AnimeFlow TV 运行与崩溃日志</h1>
              <div class="actions">
                <button onclick="copyLogs()">一键复制全部日志</button>
                <a class="btn" href="/api/logs.txt" download="AnimeFlowTV-logs.txt">下载 .txt 文件</a>
              </div>
              <div id="st" class="status"></div>
              <pre id="logbox">${escapeHtml(logText)}</pre>
              <script>
                async function copyLogs(){
                  const txt = document.getElementById('logbox').innerText;
                  try {
                    await navigator.clipboard.writeText(txt);
                    document.getElementById('st').textContent = '已复制到手机剪贴板，可直接粘贴发送！';
                  } catch(e) {
                    const ta = document.createElement('textarea');
                    ta.value = txt; document.body.appendChild(ta); ta.select();
                    document.execCommand('copy'); document.body.removeChild(ta);
                    document.getElementById('st').textContent = '已复制到手机剪贴板！';
                  }
                }
              </script>
            </body>
            </html>
        """.trimIndent()

        private fun buildMobileWebHtml(defaultTab: String): String = """
            <!doctype html>
            <html lang="zh-CN">
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>AnimeFlow TV 手机协同</title>
              <style>
                body{font-family:system-ui,-apple-system,sans-serif;background:#0D1017;color:#F8FAFC;margin:0;padding:20px}
                .card{background:#161B26;border:1px solid #262E3F;border-radius:14px;padding:18px;margin-bottom:16px}
                h1{font-size:20px;margin:0 0 12px;color:#38BDF8}
                h2{font-size:16px;margin:0 0 10px}
                input,textarea,button,a.btn{width:100%;box-sizing:border-box;border-radius:10px;border:1px solid #334155;padding:12px;font-size:15px;margin-bottom:10px;background:#0F141F;color:#F8FAFC;display:block;text-align:center;text-decoration:none}
                button{background:#38BDF8;color:#081018;font-weight:700;border:none;cursor:pointer}
                .status{font-size:13px;color:#F59E0B;min-height:18px}
              </style>
            </head>
            <body>
              <h1>AnimeFlow TV 局域网协同 (${defaultTab})</h1>
              <div class="card">
                <h2>诊断与崩溃日志导出</h2>
                <a class="btn" href="/logs">查看 / 复制 / 下载运行与崩溃日志</a>
              </div>
              <div class="card">
                <h2>推送搜索关键词</h2>
                <input id="kw" placeholder="输入番剧名称..."/>
                <button onclick="sendSearch()">发送到电视搜索</button>
                <div id="st-kw" class="status"></div>
              </div>
              <div class="card">
                <h2>trace.moe 截图识番</h2>
                <input id="img" type="file" accept="image/*"/>
                <button onclick="sendTrace()">上传截图到电视识番</button>
                <div id="st-img" class="status"></div>
              </div>
              <div class="card">
                <h2>发送实时弹幕</h2>
                <input id="dm" placeholder="输入弹幕内容..."/>
                <button onclick="sendDanmaku()">发送弹幕</button>
                <div id="st-dm" class="status"></div>
              </div>
              <div class="card">
                <h2>导入 XPath / API 数据源规则 JSON</h2>
                <textarea id="rule" rows="6" placeholder='粘贴 AnimeFlow 规则 JSON...'></textarea>
                <button onclick="sendRule()">导入到电视</button>
                <div id="st-rule" class="status"></div>
              </div>
              <script>
                async function sendSearch(){
                  const r = await fetch('/api/search',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({keyword:document.getElementById('kw').value})});
                  document.getElementById('st-kw').textContent = r.ok ? '已推送至电视搜索' : '发送失败';
                }
                async function sendTrace(){
                  const f = document.getElementById('img').files[0]; if(!f) return;
                  const r = await fetch('/api/trace',{method:'POST',headers:{'Content-Type':f.type||'image/jpeg'},body:f});
                  document.getElementById('st-img').textContent = r.ok ? '截图已上传，电视正在识番' : '上传失败';
                }
                async function sendDanmaku(){
                  const r = await fetch('/api/danmaku',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({text:document.getElementById('dm').value,type:1,color:16777215})});
                  document.getElementById('st-dm').textContent = r.ok ? '弹幕已发送' : '发送失败';
                }
                async function sendRule(){
                  const r = await fetch('/api/rules',{method:'POST',headers:{'Content-Type':'application/json'},body:document.getElementById('rule').value});
                  document.getElementById('st-rule').textContent = r.ok ? '规则已导入并启用' : '规则 JSON 格式错误或版本不兼容';
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }
}
