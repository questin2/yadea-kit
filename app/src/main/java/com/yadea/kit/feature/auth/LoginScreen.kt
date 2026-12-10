package com.yadea.kit.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yadea.kit.BuildConfig
import com.yadea.kit.AppViewModel
import com.yadea.kit.core.auth.LoginMode
import com.yadea.kit.core.data.AppState
import com.yadea.kit.core.design.LocalTokens
import com.yadea.kit.ui.Glyph
import com.yadea.kit.ui.YChip
import com.yadea.kit.ui.YIcon

/**
 * 连接引导页。
 *
 * 主路径是**借登录态**：模块挂在官方 App 的 okhttp 上，从它请求头里读出
 * `Authorization: Bearer …`，我们再拿这个 token 调云端接口。
 * 全程不要密码，也不碰官方 App 的会话。
 *
 * 密码登录只作兜底，折叠在页面底部 —— 雅迪一个账号只允许一处在线，
 * 一旦用它登录，手机上的雅迪智行就被顶下线，而投屏导航还得靠它。
 */
@Composable
fun LoginScreen(vm: AppViewModel, state: AppState) {
    val t = LocalTokens.current
    var agree by remember { mutableStateOf(true) }
    var waiting by remember { mutableStateOf(false) }

    var usePassword by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var showPwd by remember { mutableStateOf(false) }

    val onPri = if (t.isLight) Color.White else Color(0xFF04100D)

    // 借到 token（或模块回话说抓不到）就收起等待态，别让按钮一直转
    LaunchedEffect(state.tokenReady, state.authError) {
        if (state.tokenReady || state.authError != null) waiting = false
    }

    Box(Modifier.fillMaxSize().background(t.bg)) {
        // 顶部一层很淡的主色光晕，避免大面积纯黑空
        Box(
            Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(t.pri.copy(alpha = 0.13f), t.bg.copy(alpha = 0f))
                    )
                )
        )

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 26.dp)
        ) {
            Spacer(Modifier.height(58.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(13.dp))
                        .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) { YIcon(Glyph.BOLT, 21.dp, t.pri) }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("雅迪车况台", color = t.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(
                        "YADEA KIT · 非官方工具",
                        color = t.dim, fontSize = 8.5.sp, letterSpacing = 1.2.sp,
                        modifier = Modifier.padding(top = 3.dp)
                    )
                }
                if (usePassword) YChip("密码登录", t.warm) else YChip("借登录态", t.pri)
            }

            Spacer(Modifier.height(38.dp))
            Text(
                if (usePassword) "用密码登录" else "连接雅迪智行",
                color = t.text, fontSize = 27.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(7.dp))
            Text(
                if (usePassword)
                    "这是兜底路径。雅迪一个账号只允许一处在线，在这里登录会把手机上的雅迪智行顶下线。"
                else
                    "本应用不索取你的密码。雅迪一个账号只允许一处在线，任何新登录都会把手机上的雅迪智行顶下线" +
                        " —— 投屏导航还得靠它，所以我们只借用它已经登录的状态。",
                color = t.sub, fontSize = 11.5.sp, lineHeight = 18.sp
            )

            if (!usePassword) {
                Spacer(Modifier.height(24.dp))
                StepRow(1, "打开雅迪智行", "确认你已经登录，并且 App 在前台跑着")
                Spacer(Modifier.height(10.dp))
                StepRow(2, "点下面的按钮", "我们从雅迪智行的网络请求里读出登录 token")
                Spacer(Modifier.height(10.dp))
                StepRow(3, "自动进入", "车辆、电量、续航都从账号里读，只显示你名下的车")
            } else {
                Spacer(Modifier.height(22.dp))
                AuthField(
                    label = "手机号",
                    value = phone,
                    placeholder = "雅迪智行 App 的登录手机号",
                    keyboard = KeyboardType.Phone
                ) { v ->
                    phone = v.filter { it.isDigit() }.take(11)
                    if (state.authError != null) vm.clearAuthError()
                }

                Spacer(Modifier.height(12.dp))
                AuthField(
                    label = "密码",
                    value = secret,
                    placeholder = "雅迪智行 App 的登录密码",
                    keyboard = KeyboardType.Password,
                    secret = true,
                    showSecret = showPwd,
                    trailing = {
                        Box(
                            Modifier.size(24.dp).clickable { showPwd = !showPwd },
                            contentAlignment = Alignment.Center
                        ) { YIcon(Glyph.KEY, 14.dp, if (showPwd) t.pri else t.dim) }
                    }
                ) { v ->
                    secret = v.take(32)
                    if (state.authError != null) vm.clearAuthError()
                }

                // 单会话提醒：这条不能省，不然用户手机上的官方 App 突然掉线会以为是我们搞坏了
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                        .background(t.warmDim).border(1.dp, t.warmLine, RoundedCornerShape(11.dp))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    YIcon(Glyph.INFO, 13.dp, t.warm)
                    Text(
                        "登录成功后，手机上的雅迪智行会被顶下线，退出后用手机重新登录即可恢复。",
                        color = t.warm, fontSize = 10.sp, lineHeight = 15.sp
                    )
                }
            }

            if (state.authError != null) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                        .background(t.dangerDim).border(1.dp, t.dangerLine, RoundedCornerShape(11.dp))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    YIcon(Glyph.INFO, 13.dp, t.danger)
                    Spacer(Modifier.width(7.dp))
                    Text(state.authError, color = t.danger, fontSize = 10.5.sp, lineHeight = 15.sp)
                }
            }

            Spacer(Modifier.height(22.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (state.authBusy || waiting) t.card3 else t.pri)
                    .clickable(enabled = !state.authBusy && !waiting) {
                        if (!agree) {
                            vm.notice("请先阅读并同意用户协议与隐私政策")
                            return@clickable
                        }
                        if (usePassword) {
                            vm.login(phone, secret, LoginMode.CLOUD)
                            secret = ""
                        } else {
                            waiting = true
                            vm.requestToken()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.authBusy || waiting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = t.sub,
                            strokeWidth = 1.8.dp
                        )
                        Spacer(Modifier.width(9.dp))
                    }
                    Text(
                        when {
                            state.authBusy -> "正在向雅迪云端验证…"
                            waiting -> "正在读取登录态…"
                            usePassword -> "登录并读取我的车辆"
                            else -> "读取登录态并进入"
                        },
                        color = if (state.authBusy || waiting) t.sub else onPri,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 1.dp)
                        .size(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (agree) t.priDim else Color.Transparent)
                        .border(1.dp, if (agree) t.priLine else t.line2, RoundedCornerShape(4.dp))
                        .clickable { agree = !agree },
                    contentAlignment = Alignment.Center
                ) {
                    if (agree) YIcon(Glyph.CHECK, 9.dp, t.pri, 1.6.dp)
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (usePassword)
                        "已阅读并同意《用户协议》与《隐私政策》。密码只用于本次登录，不落盘；本机只保存会话 token 与车辆缓存。"
                    else
                        "已阅读并同意《用户协议》与《隐私政策》。我们不索取你的密码；token 只驻留内存，不落盘、不写日志。",
                    color = t.dim, fontSize = 9.5.sp, lineHeight = 14.sp
                )
            }

            if (!usePassword) {
                Spacer(Modifier.height(22.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp))
                        .background(t.card).border(1.dp, t.line, RoundedCornerShape(15.dp))
                        .padding(13.dp)
                ) {
                    Text("读不到登录态？", color = t.pri, fontSize = 10.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "token 藏在雅迪智行的请求头里，它不发请求我们就读不到。" +
                            "把雅迪智行切到前台，随便点进一个页面（车辆、行程、我的都行），再回来点按钮。" +
                            "仍然不行就说明车机端没有安装外部数据模块 —— 去「我的 → 极客台」看模块日志。",
                        color = t.dim, fontSize = 9.5.sp, lineHeight = 15.sp
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                if (usePassword) "← 回去借登录态（不会顶掉雅迪智行）"
                else "借不到？用密码登录（会把雅迪智行顶下线）",
                color = t.pri, fontSize = 10.5.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        usePassword = !usePassword
                        secret = ""
                        waiting = false
                        vm.clearAuthError()
                    }
                    .padding(vertical = 6.dp)
            )

            Spacer(Modifier.height(30.dp))
        }

        Text(
            "v${BuildConfig.VERSION_NAME} · 车辆读取自雅迪云端（只读）",
            color = t.faint, fontSize = 9.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp)
        )
    }
}

@Composable
private fun StepRow(n: Int, title: String, desc: String) {
    val t = LocalTokens.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp))
            .background(t.card).border(1.dp, t.line, RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
                .background(t.priDim).border(1.dp, t.priLine, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("$n", color = t.pri, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = t.text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(desc, color = t.dim, fontSize = 9.5.sp, lineHeight = 14.sp)
        }
    }
}

@Composable
private fun AuthField(
    label: String,
    value: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    showSecret: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
    onValueChange: (String) -> Unit
) {
    val t = LocalTokens.current
    Column(modifier) {
        Text(label, color = t.dim, fontSize = 10.sp, letterSpacing = 0.8.sp)
        Spacer(Modifier.height(7.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(t.card)
                .border(1.dp, t.line2, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(placeholder, color = t.faint, fontSize = 13.sp)
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = t.text, fontSize = 14.sp),
                    cursorBrush = SolidColor(t.pri),
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done),
                    visualTransformation = if (secret && !showSecret) PasswordVisualTransformation()
                    else VisualTransformation.None,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
    }
}
