package bg.anastasov.izsledvaniya.data

import java.time.LocalDate

/**
 * Лекарства, които не вървят заедно. Търси по думи в името (търговско или активно вещество).
 * Това е подсказка за разговор с лекаря или фармацевта, не забрана.
 */
object Interactions {
    enum class Level { HIGH, MID, LOW }
    class Hit(val a: String, val b: String, val text: String, val level: Level)
    private class Rule(val a: List<String>, val b: List<String>, val text: String, val level: Level)

    private val anticoag = listOf("варфарин", "warfarin", "синтром", "аценокумарол", "ксарелто", "ривароксабан", "еликвис", "апиксабан", "прадакса", "дабигатран")
    private val nsaid = listOf("ибупрофен", "нурофен", "диклофенак", "волтарен", "кетопрофен", "кеторол", "напроксен", "налгезин", "нимезулид", "аулин", "мелоксикам", "мовалис", "аспирин", "ацетилсалицил", "аналгин", "метамизол", "декскетопрофен", "дексофен")
    private val aspirin = listOf("аспирин", "ацетилсалицил", "аспирин протект", "кардиомагнил", "акард", "ацекор")
    private val ppi = listOf("омепразол", "пантопразол", "езомепразол", "контролок", "нексиум", "лосек", "ланзопразол")
    private val iron = listOf("желязо", "фероглобин", "тардиферон", "сорбифер", "малтофер", "ферум")
    private val calcium = listOf("калций", "calcium", "калцимакс")
    private val thyro = listOf("тироксин", "левотироксин", "l-тироксин", "еутирокс", "euthyrox", "letrox")
    private val ace = listOf("еналаприл", "ензикс", "лизиноприл", "периндоприл", "престариум", "рамиприл", "тритаце", "каптоприл", "лозартан", "лориста", "валсартан", "телмисартан", "кандесартан")
    private val ksparing = listOf("спиронолактон", "верошпирон", "еплеренон", "калий", "kalium", "аспаркам", "панангин")
    private val statin = listOf("статин", "аторвастатин", "розувастатин", "симвастатин", "торвакард", "роксера", "сортис", "крестор")
    private val macrolide = listOf("кларитромицин", "клацид", "еритромицин")
    private val ssri = listOf("сертралин", "золофт", "есциталопрам", "ципралекс", "флуоксетин", "пароксетин", "циталопрам", "венлафаксин", "дулоксетин")
    private val tramadol = listOf("трамадол", "трамал", "залдиар")
    private val quinolone = listOf("ципрофлоксацин", "ципринол", "левофлоксацин", "таваник", "моксифлоксацин")
    private val tetra = listOf("доксициклин", "тетрациклин", "миноциклин")
    private val magnesium = listOf("магнезий", "magnesium", "магне b6")
    private val zinc = listOf("цинк", "zinc")
    private val metformin = listOf("метформин", "глюкофаж", "сиофор")
    private val sedative = listOf("алпразолам", "ксанакс", "диазепам", "бромазепам", "лексотан", "лоразепам", "золпидем", "хидроксизин", "атаракс")
    private val opioid = listOf("трамадол", "кодеин", "морфин", "оксикодон", "фентанил")
    private val clopi = listOf("клопидогрел", "плавикс", "зилт")
    private val stjohn = listOf("жълт кантарион", "кантарион", "hypericum")
    private val gingko = listOf("гинко", "ginkgo")
    private val omega = listOf("омега", "рибено масло", "fish oil")
    private val pill = listOf("противозачат", "контрацеп")
    private val methotrexate = listOf("метотрексат")
    private val allopurinol = listOf("алопуринол", "милурит")
    private val digoxin = listOf("дигоксин")
    private val diuretic = listOf("фуроземид", "хидрохлоротиазид", "индапамид", "тертенсиф", "торасемид")
    private val lithium = listOf("литий")

    private val rules = listOf(
        Rule(anticoag, nsaid, "Повишен риск от кървене. Не ги комбинирай без лекар — за болка по-безопасен е парацетамолът.", Level.HIGH),
        Rule(anticoag, aspirin, "Двойно разреждане на кръвта — риск от кървене. Само ако лекарят го е назначил.", Level.HIGH),
        Rule(anticoag, clopi, "Двойно разреждане на кръвта — риск от кървене. Само ако лекарят го е назначил.", Level.HIGH),
        Rule(anticoag, gingko + omega, "Гинко и много омега-3 засилват разреждането на кръвта.", Level.MID),
        Rule(anticoag, macrolide + quinolone, "Някои антибиотици засилват варфарина — може да е нужна проверка на INR.", Level.HIGH),
        Rule(clopi, ppi, "Омепразол и езомепразол отслабват клопидогрела. Пантопразолът е по-подходящ — питай лекаря.", Level.MID),
        Rule(nsaid, nsaid, "Две болкоуспокояващи от един вид (НСПВС) заедно — натоварват стомаха и бъбреците.", Level.MID),
        Rule(nsaid, ace + diuretic, "Болкоуспокояващите (НСПВС) отслабват лекарството за кръвно и натоварват бъбреците.", Level.MID),
        Rule(ace, ksparing, "Може да вдигне калия твърде много. Следи калия в изследванията.", Level.HIGH),
        Rule(thyro, iron + calcium + magnesium + ppi, "Пречи на усвояването на тироксина. Тироксинът сутрин на гладно, другото поне 4 часа по-късно.", Level.MID),
        Rule(iron, calcium, "Калцият пречи на усвояването на желязото. Пий ги поне 2 часа разлика.", Level.LOW),
        Rule(iron, ppi, "Лекарствата за киселини намаляват усвояването на желязото.", Level.LOW),
        Rule(quinolone + tetra, iron + calcium + magnesium + zinc, "Антибиотикът се свързва с минерала и не действа. Поне 2 часа разлика (антибиотикът първо).", Level.MID),
        Rule(statin, macrolide, "Кларитромицин/еритромицин вдигат нивото на статина — риск за мускулите. Питай дали да спреш статина за курса.", Level.HIGH),
        Rule(ssri, tramadol, "Риск от серотонинов синдром (възбуда, треперене, температура).", Level.HIGH),
        Rule(ssri, nsaid + aspirin + anticoag, "Повишен риск от кървене, особено от стомаха.", Level.MID),
        Rule(ssri + pill + anticoag + digoxin, stjohn, "Жълтият кантарион отслабва или засилва много лекарства (вкл. противозачатъчни).", Level.HIGH),
        Rule(sedative, opioid, "Двете заедно подтискат дишането. Опасно, особено с алкохол.", Level.HIGH),
        Rule(sedative, sedative, "Две успокоителни/приспивателни заедно — силна сънливост, риск от падане.", Level.MID),
        Rule(methotrexate, nsaid + aspirin, "НСПВС вдигат токсичността на метотрексата.", Level.HIGH),
        Rule(allopurinol, listOf("азатиоприн", "имуран"), "Опасна комбинация — нужна е много по-малка доза азатиоприн.", Level.HIGH),
        Rule(digoxin, diuretic, "Диуретикът сваля калия, а ниският калий прави дигоксина опасен. Следи калия.", Level.MID),
        Rule(lithium, ace + diuretic + nsaid, "Вдига лития в кръвта — нужно е проследяване.", Level.HIGH),
        Rule(metformin, listOf("алкохол"), "Алкохолът с метформин рядко води до лактатна ацидоза.", Level.LOW),
    )

    private fun has(name: String, words: List<String>) = name.lowercase().let { n -> words.any { n.contains(it) } }

    /** Всички двойки с проблем в този списък от имена. */
    fun check(names: List<String>): List<Hit> {
        val out = ArrayList<Hit>()
        val list = names.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        for (i in list.indices) for (j in i + 1 until list.size) {
            val a = list[i]; val b = list[j]
            rules.firstOrNull { r -> (has(a, r.a) && has(b, r.b)) || (has(b, r.a) && has(a, r.b)) }
                ?.let { out += Hit(a, b, it.text, it.level) }
        }
        return out.sortedBy { it.level.ordinal }
    }

    /** Проблемите на едно лекарство с останалите. */
    fun with(name: String, others: List<String>): List<Hit> =
        check(listOf(name) + others.filter { !it.equals(name, true) }).filter { it.a.equals(name, true) || it.b.equals(name, true) }
}

/** Кои изследвания да следиш, когато взимаш дадено лекарство, и на колко месеца. */
object MedWatch {
    class Item(val markers: List<String>, val months: Int, val why: String)
    private class Rule(val words: List<String>, val item: Item)

    private val rules = listOf(
        Rule(listOf("статин", "аторвастатин", "розувастатин", "симвастатин", "торвакард", "роксера", "сортис", "крестор"),
            Item(listOf("ldl", "chol", "alt", "ck"), 6, "Холестеролът показва дали действа, АЛАТ и CK — дали понася статина.")),
        Rule(listOf("метформин", "глюкофаж", "сиофор"),
            Item(listOf("hba1c", "glu", "crea", "b12"), 6, "HbA1c показва контрола на захарта; бъбреците и B12 — веднъж годишно.")),
        Rule(listOf("тироксин", "левотироксин", "l-тироксин", "еутирокс", "euthyrox", "letrox"),
            Item(listOf("tsh", "ft4"), 6, "ТСХ показва дали дозата е точна (6–8 седмици след смяна на дозата).")),
        Rule(listOf("тиамазол", "метизол", "пропицил"),
            Item(listOf("tsh", "ft4", "wbc", "alt"), 3, "Хормоните за дозата; левкоцитите и черния дроб — за безопасност.")),
        Rule(listOf("варфарин", "синтром", "аценокумарол"),
            Item(listOf("inr"), 1, "INR всеки месец (по-често при смяна на дозата или антибиотик).")),
        Rule(listOf("еналаприл", "ензикс", "лизиноприл", "периндоприл", "престариум", "рамиприл", "тритаце", "лозартан", "лориста", "валсартан", "телмисартан", "кандесартан"),
            Item(listOf("k", "crea", "egfr"), 12, "Калий и бъбреци веднъж годишно (и 2 седмици след началото).")),
        Rule(listOf("спиронолактон", "верошпирон", "еплеренон"),
            Item(listOf("k", "na", "crea"), 6, "Може да вдигне калия.")),
        Rule(listOf("фуроземид", "хидрохлоротиазид", "индапамид", "тертенсиф", "торасемид"),
            Item(listOf("k", "na", "crea", "ua"), 6, "Диуретиците свалят калия и натрия и вдигат пикочната киселина.")),
        Rule(listOf("омепразол", "пантопразол", "езомепразол", "контролок", "нексиум", "лосек"),
            Item(listOf("b12", "mg", "fe"), 12, "При дълъг прием свалят B12, магнезия и желязото.")),
        Rule(listOf("алопуринол", "милурит", "фебуксостат"),
            Item(listOf("ua", "crea", "alt"), 6, "Пикочната киселина показва дали действа.")),
        Rule(listOf("метотрексат"), Item(listOf("wbc", "plt", "alt", "crea"), 3, "Кръвна картина, черен дроб и бъбреци — редовно.")),
        Rule(listOf("кортизон", "преднизолон", "метилпреднизолон", "медрол", "дексаметазон"),
            Item(listOf("glu", "k"), 3, "Кортикостероидите вдигат захарта и свалят калия.")),
        Rule(listOf("желязо", "фероглобин", "тардиферон", "сорбифер", "малтофер"),
            Item(listOf("ferr", "hgb"), 3, "Феритинът показва дали запасите се пълнят (за 2–3 месеца).")),
        Rule(listOf("витамин d", "d3", "вит. d", "вигантол", "детрикс"),
            Item(listOf("vitd", "ca"), 6, "Витамин D — дали дозата е достатъчна; калций — да не е твърде много.")),
        Rule(listOf("b12", "в12", "метилкобаламин"), Item(listOf("b12"), 6, "Дали нивото се е вдигнало.")),
        Rule(listOf("литий"), Item(listOf("tsh", "crea", "ca"), 6, "Щитовидна жлеза, бъбреци и калций.")),
        Rule(listOf("амиодарон", "кордарон"), Item(listOf("tsh", "ft4", "alt"), 6, "Амиодаронът засяга щитовидната и черния дроб.")),
        Rule(listOf("тестостерон"), Item(listOf("hct", "hgb", "psa", "testo"), 6, "Хематокритът не бива да е много висок.")),
        Rule(listOf("противозачат", "контрацеп"), Item(listOf("chol", "tg", "alt"), 12, "Липиди и черен дроб веднъж годишно.")),
    )

    fun of(name: String): Item? = name.lowercase().let { n -> rules.firstOrNull { r -> r.words.any { n.contains(it) } }?.item }

    class Due(val marker: String, val last: String?, val dueOn: LocalDate)

    /** Кои показатели вече трябва да се изследват отново заради лекарството. */
    fun due(profileId: String, name: String): List<Due> {
        val it = of(name) ?: return emptyList()
        val today = LocalDate.now()
        return it.markers.mapNotNull { m ->
            val last = Store.history(profileId, m).lastOrNull()?.second?.date
            val dueOn = last?.let { d -> runCatching { LocalDate.parse(d).plusMonths(it.months.toLong()) }.getOrNull() } ?: today
            if (dueOn.isAfter(today)) null else Due(m, last, dueOn)
        }
    }
}

/** Показател, който 3 поредни изследвания се движи към края на нормата или извън нея. */
object Drift {
    class Hit(val markerId: String, val values: List<Double>, val up: Boolean, val outside: Boolean, val lastTest: LabTest) {
        /** Влошавал се е до последно, но оттогава не е мерен – не е тревога за днес, а повод да се провери пак. */
        val old get() = !Recent.ok(lastTest.date)
    }

    /** Къде е стойността спрямо нормата: 0 = средата, ±1 = границата. */
    private fun pos(r: Reading): Double? {
        val lo = r.lo; val hi = r.hi
        return when {
            lo != null && hi != null && hi > lo -> (r.value - (lo + hi) / 2) / ((hi - lo) / 2)
            hi != null && hi > 0 -> r.value / hi            // само горна граница: 1 = границата
            lo != null && lo > 0 -> -(lo / r.value.coerceAtLeast(1e-6)) // само долна: -1 = границата
            else -> null
        }
    }

    fun of(profileId: String): List<Hit> = Store.latest(profileId).keys.mapNotNull { id ->
        val hist = Store.history(profileId, id).filter { it.first.text == null }.takeLast(3)
        if (hist.size < 3) return@mapNotNull null
        val p = hist.map { pos(it.first) ?: return@mapNotNull null }
        val up = p[2] > p[1] && p[1] > p[0]
        val down = p[2] < p[1] && p[1] < p[0]
        if (!up && !down) return@mapNotNull null
        // Само ако се отдалечава от средата и вече е близо до границата (или извън нея).
        val away = if (up) p[2] > 0 && p[2] > 0.6 else p[2] < 0 && p[2] < -0.6
        if (!away) return@mapNotNull null
        val last = hist[2].first
        val outside = (last.lo != null && last.value < last.lo) || (last.hi != null && last.value > last.hi)
        Hit(id, hist.map { it.first.value }, up, outside, hist[2].second)
    }.sortedWith(compareBy({ it.old }, { !it.outside }))
}
