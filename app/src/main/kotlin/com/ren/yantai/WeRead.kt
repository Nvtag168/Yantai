package com.ren.yantai

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 微信读书官方 Agent Skill 接口（只读）。
 * 砚台只接划线和笔记（想法），不接书架、阅读统计那些跟写作没关系的。
 * Key 由用户在齿轮里填，只存本机 SharedPreferences，不进代码仓库。
 * 文档：github.com/Tencent/WeChatReading
 */
object WeRead {
    private const val PREF = "weread"
    private const val KEY = "api_key"

    fun getKey(ctx: Context): String =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "") ?: ""

    fun setKey(ctx: Context, key: String) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY, key.trim()).apply()
    }

    data class Book(val bookId: String, val title: String, val author: String, val notes: Int)
    data class Highlight(val text: String, val chapter: String, val kind: String = "划线")

    private fun call(key: String, api: String, params: Map<String, Any> = emptyMap()): JSONObject {
        val body = JSONObject()
        body.put("api_name", api)
        body.put("skill_version", "1.0.6")
        params.forEach { (k, v) -> body.put(k, v) }
        val conn = URL("https://i.weread.qq.com/api/agent/gateway")
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.setRequestProperty("Content-Type", "application/json")
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val text = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText() ?: ""
        val json = JSONObject(text.ifBlank { "{}" })
        val err = json.optInt("errcode", 0)
        if (err != 0) throw IllegalStateException(json.optString("errmsg", "接口报错 $err"))
        return json
    }

    suspend fun notebooks(key: String): List<Book> = withContext(Dispatchers.IO) {
        val json = call(key, "/user/notebooks", mapOf("count" to 50))
        val arr = json.optJSONArray("books") ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
            val item = arr.getJSONObject(i)
            val book = item.optJSONObject("book") ?: JSONObject()
            Book(
                bookId = item.optString("bookId", book.optString("bookId")),
                title = book.optString("title", "无题"),
                author = book.optString("author"),
                notes = item.optInt("noteCount") + item.optInt("reviewCount")
            )
        }.filter { it.bookId.isNotBlank() }
    }

    /** 一本书的划线 + 笔记（想法）一起拉。哪边拉失败就先给另一边，两边都失败才报错。 */
    suspend fun notes(key: String, bookId: String): List<Highlight> =
        withContext(Dispatchers.IO) {
            val marks = runCatching { highlights(key, bookId) }
            val thoughts = runCatching { thoughts(key, bookId) }
            if (marks.isFailure && thoughts.isFailure) {
                throw marks.exceptionOrNull() ?: thoughts.exceptionOrNull()
                    ?: IllegalStateException("拉取失败")
            }
            (marks.getOrDefault(emptyList()) + thoughts.getOrDefault(emptyList()))
                .distinctBy { it.kind + it.text }
        }

    private fun highlights(key: String, bookId: String): List<Highlight> {
        val json = call(key, "/book/bookmarklist", mapOf("bookId" to bookId))
        val chapters = mutableMapOf<String, String>()
        json.optJSONArray("chapters")?.let { arr ->
            for (i in 0 until arr.length()) {
                val c = arr.getJSONObject(i)
                chapters[c.optString("chapterUid")] = c.optString("title")
            }
        }
        val arr = json.optJSONArray("updated") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val item = arr.getJSONObject(i)
            Highlight(
                text = item.optString("markText").trim(),
                chapter = chapters[item.optString("chapterUid")] ?: "",
                kind = "划线"
            )
        }.filter { it.text.isNotBlank() }
    }

    /** 自己写的想法/笔记：/review/list/mine，字段多套一层，按几种常见写法都认 */
    private fun thoughts(key: String, bookId: String): List<Highlight> {
        val out = mutableListOf<Highlight>()
        var synckey = 0
        repeat(5) {
            val json = call(
                key, "/review/list/mine",
                mapOf("bookid" to bookId, "synckey" to synckey, "count" to 100)
            )
            val arr = json.optJSONArray("reviews") ?: return out
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                val review = item.optJSONObject("review") ?: item
                val inner = review.optJSONObject("review") ?: review
                val raw = listOf("content", "text", "htmlContent")
                    .firstNotNullOfOrNull { f -> inner.optString(f).takeIf { it.isNotBlank() } }
                    ?: continue
                val text = raw.replace(Regex("<[^>]+>"), "").trim()
                if (text.isBlank()) continue
                val chapter = listOf("chapterName", "chapterTitle")
                    .firstNotNullOfOrNull { f ->
                        inner.optString(f).takeIf { it.isNotBlank() }
                            ?: review.optString(f).takeIf { it.isNotBlank() }
                    } ?: ""
                out.add(Highlight(text = text, chapter = chapter, kind = "笔记"))
            }
            val next = json.optInt("synckey", synckey)
            if (json.optInt("hasMore", 0) != 1 || next == synckey) return out
            synckey = next
        }
        return out
    }
}

/**
 * 从微信读书导入：先选书，再挑划线或笔记。
 * onPick(划线原文, 出处) —— 出处形如《书名》· 作者 · 章节
 */
@Composable
fun WeReadImportSheet(onClose: () -> Unit, onPick: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var books by remember { mutableStateOf<List<WeRead.Book>?>(null) }
    var picked by remember { mutableStateOf<WeRead.Book?>(null) }
    var highlights by remember { mutableStateOf<List<WeRead.Highlight>?>(null) }
    var error by remember { mutableStateOf("") }
    val key = remember { WeRead.getKey(ctx) }

    LaunchedEffect(Unit) {
        if (key.isBlank()) {
            error = "还没填微信读书 Key。去「我的」右上角齿轮里填，Key 在微信读书 App「我 → 设置 → 微信读书 Skill」里复制。"
            return@LaunchedEffect
        }
        runCatching { WeRead.notebooks(key) }
            .onSuccess { books = it }
            .onFailure { error = "拉书架失败：${it.message ?: "网络不通"}。检查 Key 对不对、网通不通。" }
    }

    Box(
        Modifier.fillMaxSize().background(T.ink.copy(alpha = 0.35f))
            .pressClickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(T.paper)
                .pressClickable { }
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (picked == null) "微信读书 · 选一本书" else "《${picked!!.title}》的划线和笔记",
                    fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = T.serif, color = T.ink
                )
                Box(
                    Modifier.size(32.dp).clip(RoundedCornerShape(16.dp))
                        .border(1.dp, T.cline, RoundedCornerShape(16.dp))
                        .pressClickable { onClose() },
                    contentAlignment = Alignment.Center
                ) { Text("×", fontSize = 16.sp, color = T.ink) }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (picked == null) "只列有划线或笔记的书。点一本看。" else "点一条就导入，带书名出处。",
                fontSize = Ty.note, color = T.faint
            )
            Spacer(Modifier.height(14.dp))
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
                when {
                    error.isNotBlank() -> Text(error, fontSize = Ty.body, color = T.ink2, lineHeight = 22.sp)
                    picked == null && books == null -> Text("正在拉你的笔记本…", fontSize = Ty.body, color = T.faint)
                    picked == null && books!!.isEmpty() -> Text("微信读书里还没有划线或笔记。先去划几条再来。", fontSize = Ty.body, color = T.ink2)
                    picked == null -> books!!.forEachIndexed { i, book ->
                        Box(Modifier.pressClickable {
                            picked = book
                            highlights = null
                            scope.launch {
                                runCatching { WeRead.notes(key, book.bookId) }
                                    .onSuccess { highlights = it }
                                    .onFailure { error = "拉划线和笔记失败：${it.message ?: "网络不通"}" }
                            }
                        }) {
                            RowLine(
                                left = "《${book.title}》" + if (book.author.isNotBlank()) " · ${book.author}" else "",
                                right = "${book.notes} 条",
                                last = i == books!!.lastIndex
                            )
                        }
                    }
                    highlights == null -> Text("正在拉划线和笔记…", fontSize = Ty.body, color = T.faint)
                    highlights!!.isEmpty() -> Text("这本书没有划线或笔记。", fontSize = Ty.body, color = T.ink2)
                    else -> highlights!!.forEachIndexed { i, hl ->
                        Box(Modifier.pressClickable {
                            val source = "《${picked!!.title}》" +
                                (if (picked!!.author.isNotBlank()) " · ${picked!!.author}" else "") +
                                (if (hl.chapter.isNotBlank()) " · ${hl.chapter}" else "")
                            onPick(hl.text, source)
                        }) {
                            RowLine(left = hl.text, right = hl.kind + if (hl.chapter.isNotBlank()) " · ${hl.chapter}" else "", last = i == highlights!!.lastIndex)
                        }
                    }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
    }
}
