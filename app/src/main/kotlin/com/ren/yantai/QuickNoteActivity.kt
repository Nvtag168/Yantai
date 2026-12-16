package com.ren.yantai

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * 控制中心磁贴点开的全屏速记页。
 *
 * 磁贴不走悬浮窗：控制中心肯不肯收起、有没有给悬浮窗权限，都不影响这一页。
 * 写进去的还是 Store 那一份 snips.json，和速记页、摇一摇浮窗同一条。
 */
class QuickNoteActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            QuickNotePage(onClose = { finish() })
        }
    }
}

@Composable
private fun QuickNotePage(onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext

    fun save() {
        val t = text.trim()
        if (t.isEmpty()) return
        // 和速记页写的是同一个文件、同一份内存；写完会通知主界面刷新
        if (!Store.get(appCtx).add(t, Tags.all.first())) return
        Toast.makeText(appCtx, "存进砚台速记了", Toast.LENGTH_SHORT).show()
        onClose()
    }

    Box(
        Modifier.fillMaxSize().background(T.paper)
            .systemBarsPadding().imePadding()
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "速记", fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        fontFamily = T.serif, color = T.ink
                    )
                    Spacer(Modifier.height(3.dp))
                    Text("写一句就存下，回头在速记页里能找到", fontSize = Ty.note, color = T.faint)
                }
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(17.dp))
                        .background(T.card)
                        .pressClickable { onClose() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("×", fontSize = 17.sp, color = T.ink)
                }
            }

            Spacer(Modifier.height(14.dp))

            PaperCard(modifier = Modifier.weight(1f)) {
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().weight(1f)
                        .focusRequester(focus)
                        .clip(RoundedCornerShape(12.dp))
                        .background(T.cardSolid)
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    textStyle = TextStyle(
                        fontSize = 16.sp, color = T.ink, fontFamily = T.serif, lineHeight = 26.sp
                    ),
                    cursorBrush = SolidColor(T.ac),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxSize()) {
                            if (text.isEmpty()) {
                                Text(
                                    "想到什么就写下来", fontSize = 15.sp,
                                    color = T.faint, fontFamily = T.serif
                                )
                            }
                            inner()
                        }
                    }
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth()) {
                    GhostButton("取消", Modifier.weight(1f)) { onClose() }
                    Spacer(Modifier.width(10.dp))
                    PButton("存下", enabled = text.isNotBlank(), modifier = Modifier.weight(1f)) { save() }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
    }
}
