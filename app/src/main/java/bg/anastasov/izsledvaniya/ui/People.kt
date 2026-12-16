package bg.anastasov.izsledvaniya.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import bg.anastasov.izsledvaniya.BuildConfig
import bg.anastasov.izsledvaniya.data.Status
import bg.anastasov.izsledvaniya.data.Store
import bg.anastasov.izsledvaniya.data.status

/** Family: each person has their own tests; tap one to switch the whole app to them. */
@Composable
fun FamilyScreen() {
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
                T("Семейство", 40.sp, 900, C.ink, line = 44.sp, spacing = (-1).sp)
                T("Всеки със своите изследвания", 15.sp, 500, C.muted, Modifier.padding(top = 2.dp, bottom = 16.dp))
            }
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Store.profiles.forEachIndexed { i, p ->
                    val on = p.id == Store.current.value
                    val tests = Store.testsOf(p.id)
                    val bad = Store.latest(p.id).values.count { it.first.status() == Status.LOW || it.first.status() == Status.HIGH }
                    val shape = RoundedCornerShape(22.dp)
                    Column(
                        Modifier.fillMaxWidth().appear(i).soft(shape).clip(shape).background(C.card)
                            .border(2.dp, if (on) C.sky else C.card, shape)
                            .tap(scaleTo = 0.98f) { Store.current.value = p.id; Store.save(); Ui.tab(Screen.Home) }.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) C.sky else C.blueSoft), contentAlignment = Alignment.Center) {
                                T(p.name.take(1).uppercase(), 20.sp, 900, C.ink)
                            }
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    T(p.name, 18.sp, 900, C.ink)
                                    BloodBadge(p.blood)
                                }
                                T(
                                    if (tests.isEmpty()) "Още няма изследвания" else "${tests.size} изследвания · " + (if (bad == 0) "всичко в норма" else "$bad за внимание"),
                                    13.sp, 500, if (bad > 0) C.redText else C.muted
                                )
                            }
                            Box(Modifier.size(40.dp).clip(CircleShape).background(C.blueSoft).tap { Ui.go(Screen.Profile(p.id)) }, contentAlignment = Alignment.Center) {
                                Icon(Ico.USER, C.blueText, 20.dp)
                            }
                            Box(Modifier.size(40.dp).clip(CircleShape).tap { editing = if (editing == p.id) null else p.id; name = p.name }, contentAlignment = Alignment.Center) {
                                Icon(Ico.EDIT, C.muted, 20.dp)
                            }
                        }
                        if (editing == p.id) {
                            Spacer(Modifier.height(12.dp))
                            Field("Име", name, { name = it })
                            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Pill("Запази", true, { if (name.isNotBlank()) Store.renameProfile(p.id, name); editing = null })
                                if (p.id != "me") Box(
                                    Modifier.height(40.dp).clip(CircleShape).border(2.dp, C.red, CircleShape).tap { Store.deleteProfile(p.id); editing = null }.padding(horizontal = 16.dp),
                                    contentAlignment = Alignment.Center
                                ) { T("Изтрий с изследванията", 14.sp, 700, C.redText) }
                            }
                        }
                    }
                }
                if (adding) {
                    Field("Име (например Мама)", name, { name = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Добави", true, { if (name.isNotBlank()) { Store.addProfile(name); name = ""; adding = false } })
                        Pill("Отказ", false, { adding = false; name = "" })
                    }
                } else {
                    val shape = RoundedCornerShape(22.dp)
                    Row(
                        Modifier.fillMaxWidth().height(64.dp).clip(shape).border(2.dp, C.line, shape).tap { adding = true; name = ""; editing = null },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Ico.PLUS, C.blueText, 20.dp, 2.4f)
                        T("  Добави човек", 15.sp, 700, C.blueText)
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
        BottomBar(active = "family")
    }
}

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
        ScreenTop("Настройки", "Версия ${BuildConfig.VERSION_NAME}", Ico.GEAR)
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("Изглед", 18.sp, 900, C.ink, Modifier.padding(top = 4.dp))
            val tctx = LocalContext.current
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("" to "Като телефона", "light" to "Светла", "dark" to "Тъмна").forEach { (k, t) ->
                    Pill(t, Theme.mode == k, { Theme.set(tctx, k) })
                }
            }
            T("Обновяване", 18.sp, 900, C.ink, Modifier.padding(top = 12.dp))
            if (Ui.update != null) UpdateCard()
            else BigButton(if (Ui.updChecking) "Проверявам…" else "Провери за нова версия", Ico.REFRESH, onClick = { Ui.checkUpdate(ctx, scope, silent = false) }, bg = C.ink, fg = C.paper)

            BackupSection()
            MarkerBaseSection()

            T("Напомняния", 18.sp, 900, C.ink, Modifier.padding(top = 12.dp))
            val me = Store.profile()
            T(
                (if (me.remindMonths > 0) "За ново изследване: на всеки ${me.remindMonths} месеца." else "За ново изследване: изключено.") +
                    " Промени го в профила.", 14.sp, 500, C.muted, line = 20.sp
            )
            Pill("Профил на ${me.name}", false, { Ui.go(Screen.Profile(me.id)) })
            Store.reminders.filter { it.profileId == me.id }.sortedBy { it.date }.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.card).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        T(r.text, 15.sp, 700, C.ink, maxLines = 1)
                        T(dateBg(r.date), 12.sp, 500, C.muted)
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).tap { Store.doneReminder(r.id) }, contentAlignment = Alignment.Center) { Icon(Ico.TRASH, C.muted, 18.dp) }
                }
            }

            T("Картончета", 18.sp, 900, C.ink, Modifier.padding(top = 12.dp))
            val slips = Store.slips.filter { it.profileId == Store.current.value }.sortedByDescending { it.added }
            if (slips.isEmpty()) T("Тук ще са картончетата, от които си взимал резултати — за да ги отвориш пак.", 14.sp, 500, C.muted, line = 20.sp)
            val glabSlips = slips.filter { bg.anastasov.izsledvaniya.data.GLab.handles(bg.anastasov.izsledvaniya.data.Labs.portal(it.lab)) && !it.badLogin }
            if (glabSlips.size > 1) {
                val scopeAll = rememberCoroutineScope(); val ctxAll = LocalContext.current
                BigButton("Вземи от всички картончета (${glabSlips.size})", Ico.DOWN, onClick = {
                    scopeAll.launch {
                        val (ok, bad) = bg.anastasov.izsledvaniya.data.GLab.importAll(ctxAll, Store.current.value) { Ui.busy = it }
                        Ui.busy = null
                        Ui.toast = (if (ok == 0) "Няма нови резултати" else "Внесох $ok изследвания") + if (bad > 0) " · $bad картончета вече не важат" else ""
                    }
                }, bg = C.blueSoft, fg = C.blueText)
            }
            slips.forEach { s ->
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier.fillMaxWidth().soft(shape).clip(shape).background(C.card).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        T(s.lab, 16.sp, 700, C.ink)
                        T(s.user.ifEmpty { "без потребител" } + (if (s.badLogin) " · входът не минава" else "") + " · " + dateBg(java.time.Instant.ofEpochMilli(s.added).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()),
                            13.sp, 500, if (s.badLogin) C.redText else C.muted, maxLines = 1)
                    }
                    if (bg.anastasov.izsledvaniya.data.GLab.handles(bg.anastasov.izsledvaniya.data.Labs.portal(s.lab)))
                        Box(Modifier.height(40.dp).clip(CircleShape).background(C.blueSoft).tap { Ui.go(Screen.LabHistory(s.id)) }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            T("Всички", 14.sp, 700, C.blueText)
                        }
                    Box(Modifier.height(40.dp).clip(CircleShape).background(C.ink).tap { Ui.go(Screen.Browser(s.lab, s.user, s.pass, s.id)) }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        T("Отвори", 14.sp, 700, C.paper)
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).tap { Store.deleteSlip(s.id) }, contentAlignment = Alignment.Center) { Icon(Ico.TRASH, C.muted, 18.dp) }
                }
            }

            T("Поверителност", 18.sp, 900, C.ink, Modifier.padding(top = 12.dp))
            T("Резултатите, паролите и снимките остават само на този телефон. Текстът се разпознава на самия телефон. Няма проследяване.", 14.sp, 500, C.muted, line = 20.sp)
            T("Приложението обяснява показателите, но не поставя диагнози. За решения питай лекаря си.", 14.sp, 500, C.muted, line = 20.sp)

            Spacer(Modifier.height(16.dp))
            T("Разработено от Ивайло Анастасов", 13.sp, 700, C.muted)
            T("Изследвания ${BuildConfig.VERSION_NAME}", 13.sp, 500, C.muted, Modifier.padding(bottom = 24.dp))
        }
    }
}

/** Everything in one file — to keep in Google Drive or move to a new phone. */
@Composable
private fun BackupSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<android.net.Uri?>(null) }
    val save = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) scope.launch {
            Ui.busy = "Правя копието…"
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { bg.anastasov.izsledvaniya.data.Backup.write(ctx, it) } }.isSuccess
            }
            Ui.busy = null
            Ui.toast = if (ok) "Копието е запазено" else "Не успях да запазя копието"
        }
    }
    val open = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pending = uri }
    // The weekly copy goes into a folder the person picks once.
    val folder = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            Store.backupDir = uri.toString(); Store.backupLast = ""; Store.save()
            scope.launch {
                Ui.busy = "Правя първото копие…"
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { bg.anastasov.izsledvaniya.data.Backup.auto(ctx) }
                Ui.busy = null
                Ui.toast = if (Store.backupLast.isNotEmpty()) "Готово — ще правя копие всяка седмица" else "Не успях да пиша в тази папка — избери друга"
            }
        }
    }
    T("Резервно копие", 18.sp, 900, C.ink, Modifier.padding(top = 12.dp))
    T("Всичко в един файл — хора, изследвания, прегледи със снимките и файловете им, бележки, цели. Паролите от картончетата не влизат.", 14.sp, 500, C.muted, line = 20.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigButton("Запази", Ico.DOWN, onClick = { save.launch(bg.anastasov.izsledvaniya.data.Backup.fileName()) }, modifier = Modifier.weight(1f), bg = C.ink, fg = C.paper)
        BigButton("Възстанови", Ico.UPLOAD, onClick = { open.launch(arrayOf("application/zip", "application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.weight(1f), bg = C.blueSoft, fg = C.blueText)
    }
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Автоматично всяка седмица", 15.sp, 700, C.ink)
        T(
            if (Store.backupDir.isEmpty()) "Избери папка — например в „Изтегляния“ или в Google Drive, ако се показва. Пазя последните 4 копия."
            else "Включено" + (if (Store.backupLast.isNotEmpty()) " · последно ${dateBg(Store.backupLast)}" else "") + ". Пазя последните 4 копия.",
            13.sp, 500, C.muted, line = 18.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (Store.backupDir.isEmpty()) "Избери папка" else "Смени папката", true, { folder.launch(null) })
            if (Store.backupDir.isNotEmpty()) Pill("Изключи", false, { Store.backupDir = ""; Store.save() })
        }
    }
    pending?.let { uri ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.redSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            T("Да заменя ли сегашните данни с тези от копието?", 15.sp, 700, C.redText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Не", false, { pending = null })
                Box(
                    Modifier.height(40.dp).clip(CircleShape).background(C.red).tap {
                        pending = null
                        scope.launch {
                            Ui.busy = "Възстановявам…"
                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                runCatching { bg.anastasov.izsledvaniya.data.Backup.read(ctx) { ctx.contentResolver.openInputStream(uri) } }.getOrDefault(false)
                            }
                            Ui.busy = null
                            Ui.toast = if (ok) "Възстановено: ${Store.tests.size} изследвания, ${Store.visits.size} прегледа" else "Това не е копие от Изследвания"
                        }
                    }.padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) { T("Замени", 14.sp, 700, Color.White) }
            }
        }
    }
}

/** The online base of markers, and the ones the app still does not know. */
@Composable
private fun MarkerBaseSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    val db = bg.anastasov.izsledvaniya.data.MarkerDb
    T("База с показатели", 18.sp, 900, C.ink, Modifier.padding(top = 12.dp))
    T(
        (if (db.version > 0) "Версия ${db.version} от GitHub · " else "Вградената база · ") +
            "${bg.anastasov.izsledvaniya.data.Markers.all.size} показателя. Обновява се сама при пускане.",
        14.sp, 500, C.muted, line = 20.sp
    )
    Pill(if (checking) "Проверявам…" else "Провери за нова база", false, {
        if (!checking) scope.launch {
            checking = true
            val got = db.refresh()
            checking = false
            Ui.toast = if (got) "Базата е обновена до версия ${db.version}" else "Базата е най-новата"
        }
    })
    if (Store.learned.isNotEmpty()) {
        T("Запомнени връзки", 16.sp, 900, C.ink, Modifier.padding(top = 8.dp))
        T("Имена, които си свързал с познат показател. „Махни“ връща показателя като непознат.", 13.sp, 500, C.muted, line = 18.sp)
        Store.learned.toList().sortedBy { it.first }.forEach { (key, id) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    T("„" + (Store.learnedNames[key] ?: key) + "“", 15.sp, 700, C.ink, maxLines = 1)
                    T("→ " + bg.anastasov.izsledvaniya.data.Markers.nameOf(id), 13.sp, 500, C.blueText, maxLines = 1)
                }
                Box(Modifier.height(36.dp).clip(CircleShape).border(2.dp, C.red, CircleShape).tap {
                    Store.unlearn(key); Ui.toast = "Махнах връзката"
                }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T("Махни", 13.sp, 700, C.redText) }
            }
        }
    }
    val unknown = Store.unknown()
    if (unknown.isNotEmpty()) {
        T("Непознати показатели", 16.sp, 900, C.ink, Modifier.padding(top = 8.dp))
        T("Свържи ги с познат показател или ги изпрати — ще ги добавя в базата с описание. Изпращат се само имената, без стойностите.", 13.sp, 500, C.muted, line = 18.sp)
        unknown.forEach { (name, unit, lab) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.card).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    T(name, 15.sp, 700, C.ink, maxLines = 1)
                    T(listOf(unit, lab).filter { it.isNotEmpty() }.joinToString(" · "), 12.sp, 500, C.muted, maxLines = 1)
                }
                Box(Modifier.height(36.dp).clip(CircleShape).background(C.blueSoft).tap {
                    val custom = "x:" + name.lowercase()
                    Ui.pick = name to { real -> Store.learn(custom, real); Ui.toast = "Запомних. Ако е грешка — „Махни“ по-долу" }
                }.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) { T("Какво е?", 13.sp, 700, C.blueText) }
            }
        }
        BigButton("Изпрати всички за добавяне", Ico.SHARE, onClick = { openUrl(ctx, bg.anastasov.izsledvaniya.data.MarkerDb.issueUrl(unknown)) }, bg = C.ink, fg = C.paper)
    }
}
