package bg.anastasov.izsledvaniya.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.data.Store

/** Кратко въведение при първо пускане: какво може приложението – три екрана и „Добави първото изследване“. */
object Intro {
    var show by mutableStateOf(false)
    fun init(ctx: android.content.Context) {
        show = !ctx.getSharedPreferences("ui", 0).getBoolean("intro", false) && Store.tests.isEmpty()
    }
    fun done(ctx: android.content.Context) {
        show = false
        ctx.getSharedPreferences("ui", 0).edit().putBoolean("intro", true).apply()
    }
}

private class Page(val icon: String, val title: String, val text: String)

private val pages = listOf(
    Page(Ico.FLASK, "Всички изследвания на едно място", "Снимай листа от лабораторията, качи PDF или ги вземи направо от сайта ѝ."),
    Page(Ico.CHART, "Разбираш какво значи всяка стойност", "Обяснение на прост език, графика във времето и какво да питаш лекаря."),
    Page(Ico.PILL, "Лекарствата под контрол", "Аптечка със срокове, напомняне и отмятане на всяко хапче от началния екран."),
)

@Composable
fun IntroOverlay() {
    val ctx = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxSize().background(C.sky).tap(scaleTo = 1f) { }.statusBarsPadding().navigationBarsPadding().padding(24.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T("Изследвания", 15.sp, 900, C.ink, spacing = 0.5.sp)
            Spacer(Modifier.weight(1f))
            T("Пропусни", 15.sp, 700, C.ink, Modifier.clip(CircleShape).tap { Intro.done(ctx) }.padding(horizontal = 12.dp, vertical = 8.dp))
        }
        AnimatedContent(
            targetState = page, modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val fwd = targetState > initialState
                (slideInHorizontally(tween(320)) { if (fwd) it / 2 else -it / 2 } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(260)) { if (fwd) -it / 3 else it / 3 } + fadeOut(tween(200)))
            }, label = "intro"
        ) { i ->
            val p = pages[i]
            val pop = remember { Animatable(0.6f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(112.dp).scale(pop.value).clip(RoundedCornerShape(34.dp)).background(C.ink), contentAlignment = Alignment.Center) {
                    Icon(p.icon, Color.White, 52.dp, 2.2f)
                }
                T(p.title, 38.sp, 900, C.ink, Modifier.padding(top = 32.dp), line = 42.sp, spacing = (-1).sp)
                T(p.text, 18.sp, 500, C.ink, Modifier.padding(top = 14.dp), line = 26.sp)
            }
        }
        // Точките: активната е издължена.
        Row(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 22.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.indices.forEach { i ->
                val w by animateDpAsState(if (i == page) 28.dp else 8.dp, spring(Spring.DampingRatioMediumBouncy), label = "dot")
                Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(if (i == page) C.ink else Color.White.copy(alpha = 0.5f)))
            }
        }
        val last = page == pages.lastIndex
        Box(
            Modifier.fillMaxWidth().height(60.dp).clip(CircleShape).background(C.ink).tap {
                if (last) { Intro.done(ctx); Ui.sheet = true } else page++
            },
            contentAlignment = Alignment.Center
        ) { T(if (last) "Добави първото изследване" else "Напред", 17.sp, 900, C.paper) }
        T(
            if (last) "Ще разгледам сам" else "Всичко остава само на твоя телефон.",
            14.sp, if (last) 700 else 500, C.ink,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).clip(CircleShape)
                .then(if (last) Modifier.tap { Intro.done(ctx) } else Modifier).padding(horizontal = 14.dp, vertical = 10.dp),
            align = TextAlign.Center
        )
    }
}
