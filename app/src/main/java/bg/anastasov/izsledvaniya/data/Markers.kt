package bg.anastasov.izsledvaniya.data

/** A body system the markers are grouped into on the home screen. */
enum class Sys(val title: String, val icon: String) {
    HEART("Сърце и съдове", "heart"),
    BLOOD("Кръв", "drop"),
    VITAMINS("Витамини", "sun"),
    LIVER("Черен дроб", "liver"),
    KIDNEY("Бъбреци", "kidney"),
    THYROID("Щитовидна", "thyroid"),
    SUGAR("Захар", "cube"),
    IRON("Желязо", "gem"),
    INFLAM("Възпаление", "flame"),
    HORMONES("Хормони", "wave"),
    MINERALS("Минерали", "diamond"),
    URINE("Урина", "drop"),
    REPRO("Спермограма", "wave"),
    OTHER("Други", "dots")
}

/** One lab marker the app knows: how labs write it, where it belongs and what it means. */
class Marker(
    val id: String,
    val name: String,
    val sys: Sys,
    val unit: String,
    val aliases: List<String>,
    val about: String,
    val low: String = "",
    val high: String = "",
    /** A fixed norm for sheets that write it in words (Kruger: "≤4% под норма; 5–13% гранична…"). */
    val refLo: Double? = null,
    val refHi: Double? = null
)

object Markers {
    /** The markers built into the app — the fallback when the online base is not downloaded yet. */
    val builtIn: List<Marker> = listOf(
        // Кръв
        Marker("hgb", "Хемоглобин", Sys.BLOOD, "g/L", listOf("хемоглобин", "hgb", "hb"),
            "Белтъкът в червените кръвни клетки, който носи кислорода.",
            "Нисък хемоглобин често значи анемия: умора, задух, бледост.", "Висок може да е от обезводняване или пушене."),
        Marker("rbc", "Еритроцити", Sys.BLOOD, "T/L", listOf("еритроцити", "rbc"),
            "Червените кръвни клетки — броят им показва колко кислород може да носи кръвта."),
        Marker("hct", "Хематокрит", Sys.BLOOD, "L/L", listOf("хематокрит", "hct"),
            "Каква част от кръвта са червените клетки."),
        Marker("wbc", "Левкоцити", Sys.BLOOD, "G/L", listOf("левкоцити", "wbc"),
            "Белите кръвни клетки — защитата срещу инфекции.",
            "Ниски може да има след вирус или от някои лекарства.", "Високи обикновено значат, че тялото се бори с инфекция или възпаление."),
        Marker("plt", "Тромбоцити", Sys.BLOOD, "G/L", listOf("тромбоцити", "plt"),
            "Клетките, които спират кървенето."),
        Marker("mcv", "Среден обем на еритроцита", Sys.BLOOD, "fL", listOf("обем на един еритроцит", "обем на еритроцитите", "mcv"),
            "Колко големи са червените клетки. Помага да се разбере вида на анемията."),
        Marker("mch", "Хемоглобин в еритроцита", Sys.BLOOD, "pg", listOf("хемоглобин в един еритроцит", "хемоглобин в еритроцит", "hgb. съдърж", "hgb съдърж", "среден хемоглобин", "mch"),
            "Колко хемоглобин има средно в една червена клетка."),
        Marker("mchc", "Концентрация на хемоглобин", Sys.BLOOD, "g/L", listOf("концентрация на хемоглобин", "конц. на hgb", "конц на hgb", "средна концентрация", "mchc"),
            "Колко наситени с хемоглобин са червените клетки."),
        Marker("rdw", "Разлика в размера на еритроцитите", Sys.BLOOD, "%", listOf("девиация на еритроцитното", "девиация на ер", "ширина на разпределение", "rdw"),
            "Колко различни по размер са червените клетки."),
        Marker("neu", "Неутрофили", Sys.BLOOD, "%", listOf("неутрофилни гранулоцити", "неутрофилни левкоцити", "неутрофили", "neu %", "neu%", "neu", "neut"),
            "Най-честите бели клетки — първата защита срещу бактерии."),
        Marker("lym", "Лимфоцити", Sys.BLOOD, "%", listOf("лимфоцити", "lym %", "lym%", "lym", "lymph"),
            "Белите клетки, които помнят инфекциите и се борят с вируси."),
        Marker("mon", "Моноцити", Sys.BLOOD, "%", listOf("моноцити", "mo %", "mon%", "mono", "mo abs"),
            "Бели клетки, които почистват тъканите."),
        Marker("eos", "Еозинофили", Sys.BLOOD, "%", listOf("еозинофилни гранулоцити", "еозинофилни левкоцити", "еозинофили", "eo %", "eos%", "eo%", "eos", "eo abs"),
            "Бели клетки, свързани с алергии и паразити."),
        Marker("bas", "Базофили", Sys.BLOOD, "%", listOf("базофилни гранулоцити", "базофилни левкоцити", "базофили", "baso %", "ba %", "bas%", "baso"),
            "Най-редките бели клетки, участват в алергичните реакции."),
        // Сърце и съдове
        Marker("chol", "Общ холестерол", Sys.HEART, "mmol/L", listOf("общ холестерол", "холестерол общ", "total cholesterol", "t cholesterol", "холестерол", "cholesterol", "chol"),
            "Цялото количество холестерол в кръвта.", "", "Висок холестерол с годините натоварва съдовете и сърцето."),
        Marker("ldl", "LDL холестерол", Sys.HEART, "mmol/L", listOf("ldl-холестерол", "ldl холестерол", "холестерол ldl", "холестерол-ldl", "ldl-c", "ldl"),
            "„Лошият“ холестерол — той се отлага по стените на съдовете.", "", "Високият LDL е най-важният холестерол за следене."),
        Marker("hdl", "HDL холестерол", Sys.HEART, "mmol/L", listOf("hdl-холестерол", "hdl холестерол", "холестерол hdl", "холестерол-hdl", "hdl-c", "hdl"),
            "„Добрият“ холестерол — изнася излишния холестерол от съдовете.", "Нисък HDL е по-малка защита за съдовете. Движението го вдига."),
        Marker("tg", "Триглицериди", Sys.HEART, "mmol/L", listOf("триглицериди", "триглицеридите", "tg", "trig"),
            "Мазнините в кръвта. Зависят силно от храната и алкохола.", "", "Високи са често от захар, бяло брашно и алкохол."),
        // Захар
        Marker("glu", "Глюкоза", Sys.SUGAR, "mmol/L", listOf("кръвна захар", "глюкоза", "glucose", "glu"),
            "Захарта в кръвта на гладно.", "", "Висока глюкоза на гладно може да е знак за преддиабет или диабет."),
        Marker("hba1c", "Гликиран хемоглобин", Sys.SUGAR, "%", listOf("гликиран хемоглобин", "hba1c", "hb a1c"),
            "Средната кръвна захар за последните 2–3 месеца."),
        Marker("ins", "Инсулин", Sys.SUGAR, "mU/L", listOf("инсулин", "insulin"),
            "Хормонът, който вкарва захарта в клетките."),
        // Черен дроб
        Marker("ast", "АСАТ", Sys.LIVER, "U/L", listOf("асат", "asat", "ast", "гот", "got"),
            "Ензим от черния дроб и мускулите.", "", "Висок може да е от черния дроб, алкохол или тежка тренировка."),
        Marker("alt", "АЛАТ", Sys.LIVER, "U/L", listOf("алат", "alat", "alt", "гпт", "gpt"),
            "Ензимът, който най-точно показва натоварване на черния дроб.", "", "Висок АЛАТ значи, че черният дроб е натоварен."),
        Marker("ggt", "ГГТ", Sys.LIVER, "U/L", listOf("ггт", "gamma gt", "ggt", "γ-gt", "y-gt"),
            "Ензим на черния дроб и жлъчката. Чувствителен към алкохол."),
        Marker("bil", "Общ билирубин", Sys.LIVER, "µmol/L", listOf("общ билирубин", "билирубин общ", "билирубин", "bilirubin", "t-bil"),
            "Жълтият пигмент от разграждането на старите червени клетки."),
        Marker("alp", "Алкална фосфатаза", Sys.LIVER, "U/L", listOf("алкална фосфатаза", "alkaline phosphatase", "alp"),
            "Ензим от черния дроб и костите."),
        Marker("alb", "Албумин", Sys.LIVER, "g/L", listOf("албумин", "albumin"),
            "Основният белтък в кръвта, който черният дроб прави."),
        Marker("tp", "Общ белтък", Sys.LIVER, "g/L", listOf("общ белтък", "total protein"),
            "Всички белтъци в кръвта."),
        // Бъбреци
        Marker("crea", "Креатинин", Sys.KIDNEY, "µmol/L", listOf("креатинин", "creatinine", "crea"),
            "Отпадък от мускулите, който бъбреците изчистват.", "", "Висок креатинин може да значи, че бъбреците чистят по-бавно."),
        Marker("urea", "Урея", Sys.KIDNEY, "mmol/L", listOf("урея", "urea", "bun"),
            "Отпадък от белтъците, който бъбреците изхвърлят."),
        Marker("ua", "Пикочна киселина", Sys.KIDNEY, "µmol/L", listOf("пикочна киселина", "uric acid"),
            "Отпадък от разграждането на някои храни.", "", "Висока може да води до подагра и камъни."),
        Marker("egfr", "eGFR", Sys.KIDNEY, "mL/min", listOf("egfr", "гломерулна филтрация"),
            "Колко бързо бъбреците чистят кръвта.", "Ниска eGFR значи, че бъбреците работят по-бавно."),
        Marker("k", "Калий", Sys.KIDNEY, "mmol/L", listOf("калий", "potassium"),
            "Минерал, важен за сърцето и мускулите."),
        Marker("na", "Натрий", Sys.KIDNEY, "mmol/L", listOf("натрий", "sodium"),
            "Минерал, който държи водния баланс."),
        // Щитовидна
        Marker("tsh", "ТСХ", Sys.THYROID, "mIU/L", listOf("тсх", "tsh"),
            "Хормонът, с който мозъкът управлява щитовидната жлеза.", "Нисък ТСХ може да значи, че щитовидната работи прекалено.", "Висок ТСХ може да значи, че щитовидната работи слабо."),
        Marker("ft4", "Свободен Т4", Sys.THYROID, "pmol/L", listOf("свободен т4", "ft4", "fт4"),
            "Основният хормон на щитовидната жлеза."),
        Marker("ft3", "Свободен Т3", Sys.THYROID, "pmol/L", listOf("свободен т3", "ft3", "fт3"),
            "Активната форма на хормона на щитовидната."),
        // Витамини
        Marker("vitd", "Витамин D", Sys.VITAMINS, "ng/mL", listOf("25-oh витамин d", "25(oh) витамин d", "витамин d3", "витамин d 25-oh", "витамин d (25-oh)", "витамин d", "витамин д", "vitamin d", "25-oh-d", "25(oh)d"),
            "Витаминът на слънцето. Важен за костите, мускулите и имунитета.", "Нисък витамин D е много чест през зимата. Слънцето и храната помагат, а лекарят може да предложи добавка."),
        Marker("b12", "Витамин B12", Sys.VITAMINS, "pmol/L", listOf("витамин b12", "витамин в12", "vitamin b12", "b12", "кобаламин"),
            "Важен за нервите и за червените кръвни клетки.", "Нисък B12 дава умора и изтръпване. Чест е при вегетарианци."),
        Marker("fol", "Фолиева киселина", Sys.VITAMINS, "nmol/L", listOf("фолиева киселина", "фолат", "folate", "folic"),
            "Витамин B9 — нужен за новите клетки."),
        // Желязо
        Marker("fe", "Желязо", Sys.IRON, "µmol/L", listOf("серумно желязо", "желязо", "iron", "fe"),
            "Желязото в кръвта в момента. Мени се през деня."),
        Marker("ferr", "Феритин", Sys.IRON, "µg/L", listOf("феритин", "ferritin"),
            "Запасът от желязо в тялото.", "Нисък феритин значи, че запасите от желязо са изчерпани, дори хемоглобинът още да е наред."),
        Marker("tibc", "ЖСК", Sys.IRON, "µmol/L", listOf("жск", "tibc", "железосвързващ"),
            "Колко желязо може да поеме кръвта."),
        // Възпаление
        Marker("crp", "CRP", Sys.INFLAM, "mg/L", listOf("c-реактивен протеин", "с-реактивен протеин", "hs-crp", "crp", "срп"),
            "Белтък, който се вдига бързо при възпаление или инфекция.", "", "Висок CRP значи, че някъде в тялото има възпаление."),
        Marker("esr", "СУЕ", Sys.INFLAM, "mm/h", listOf("скорост на утаяване", "суе", "esr", "ers"),
            "Колко бързо се утаяват червените клетки. Бавен показател за възпаление."),
        // Още от бланките
        Marker("mpv", "Среден обем на тромбоцит", Sys.BLOOD, "fL", listOf("обем на един тромбоцит", "обем на тромбоцитите", "среден обем на тромбоцит", "mpv"),
            "Колко големи са тромбоцитите."),
        Marker("pdw", "Разпределение на тромбоцитите", Sys.BLOOD, "%", listOf("девиация на тромбоцитно", "девиация на тромбоцитното", "pdw"), "Колко различни по размер са тромбоцитите."),
        Marker("fib", "Фибриноген", Sys.BLOOD, "g/L", listOf("фибриноген", "fibrinogen"), "Белтък за съсирването на кръвта, вдига се и при възпаление."),
        Marker("inr", "INR", Sys.BLOOD, "", listOf("inr"), "Колко бързо се съсирва кръвта. Важен при разреждащи лекарства."),
        Marker("pt", "Протромбиново време", Sys.BLOOD, "s", listOf("протромбиново време", "пв", "pt"), "Времето за съсирване на кръвта."),
        Marker("aptt", "АПТТ", Sys.BLOOD, "s", listOf("аптв", "aptt", "апттв"), "Друг тест за съсирването на кръвта."),
        Marker("ddim", "D-димер", Sys.BLOOD, "mg/L", listOf("d-димер", "д-димер", "d-dimer", "d-dimer"), "Показва дали в тялото се разграждат съсиреци."),
        Marker("nonhdl", "Не-HDL холестерол", Sys.HEART, "mmol/L", listOf("не-hdl", "non-hdl"), "Всички „лоши“ видове холестерол заедно."),
        Marker("bild", "Директен билирубин", Sys.LIVER, "µmol/L", listOf("директен билирубин", "билирубин директен", "билирубин свързан", "d-bil"),
            "Частта от билирубина, която черният дроб вече е преработил."),
        Marker("ldh", "ЛДХ", Sys.OTHER, "U/L", listOf("лдх", "ldh", "лактатдехидрогеназа"), "Ензим от много тъкани — вдига се при увреждане на клетки."),
        Marker("ck", "Креатинкиназа", Sys.OTHER, "U/L", listOf("креатинкиназа", "креатинфосфокиназа", "ck", "cpk", "кк"), "Ензим от мускулите. Вдига се след тренировка или травма."),
        Marker("amy", "Амилаза", Sys.OTHER, "U/L", listOf("алфа-амилаза", "амилаза", "amylase"), "Ензим от задстомашната жлеза и слюнката."),
        Marker("lip", "Липаза", Sys.OTHER, "U/L", listOf("липаза", "lipase"), "Ензим на задстомашната жлеза."),
        Marker("ca", "Калций", Sys.MINERALS, "mmol/L", listOf("общ калций", "калций", "calcium"), "Минералът на костите, важен и за мускулите и нервите."),
        Marker("mg", "Магнезий", Sys.MINERALS, "mmol/L", listOf("магнезий", "magnesium"), "Минерал за мускулите, нервите и съня."),
        Marker("p", "Фосфор", Sys.MINERALS, "mmol/L", listOf("неорганичен фосфор", "фосфор", "phosphorus"), "Минерал, който работи заедно с калция."),
        Marker("cl", "Хлориди", Sys.MINERALS, "mmol/L", listOf("хлориди", "хлор", "chloride"), "Солите, които държат водния баланс."),
        Marker("zn", "Цинк", Sys.MINERALS, "µmol/L", listOf("цинк", "zinc"), "Минерал за имунитета, кожата и косата."),
        Marker("trf", "Трансферин", Sys.IRON, "g/L", listOf("трансферин", "transferrin"), "Белтъкът, който носи желязото в кръвта."),
        Marker("tsat", "Насищане на трансферина", Sys.IRON, "%", listOf("насищане на трансферин", "сатурация", "tsat"), "Каква част от трансферина носи желязо."),
        Marker("hcy", "Хомоцистеин", Sys.HEART, "µmol/L", listOf("хомоцистеин", "homocysteine"), "Аминокиселина — високата натоварва съдовете. Зависи от B12 и фолиевата киселина."),
        Marker("prl", "Пролактин", Sys.HORMONES, "mIU/L", listOf("пролактин", "prolactin", "prl"), "Хормон от хипофизата."),
        Marker("testo", "Тестостерон", Sys.HORMONES, "nmol/L", listOf("тестостерон общ", "общ тестостерон", "тестостерон", "testosterone"), "Мъжкият полов хормон, важен и за енергията и мускулите."),
        Marker("e2", "Естрадиол", Sys.HORMONES, "pmol/L", listOf("естрадиол", "estradiol", "e2"), "Основният женски полов хормон."),
        Marker("prog", "Прогестерон", Sys.HORMONES, "nmol/L", listOf("прогестерон", "progesterone"), "Хормон, свързан с цикъла и бременността."),
        Marker("lh", "ЛХ", Sys.HORMONES, "IU/L", listOf("лутеинизиращ хормон", "лх", "lh"), "Хормон от хипофизата, който управлява половите жлези."),
        Marker("fsh", "ФСХ", Sys.HORMONES, "IU/L", listOf("фоликулостимулиращ хормон", "фсх", "fsh"), "Хормон от хипофизата, който управлява половите жлези."),
        Marker("cort", "Кортизол", Sys.HORMONES, "nmol/L", listOf("кортизол", "cortisol"), "Хормонът на стреса. Най-висок е сутрин."),
        Marker("pth", "Паратхормон", Sys.MINERALS, "pmol/L", listOf("паратхормон", "птх", "pth", "ipth"), "Хормонът, който управлява калция в кръвта."),
        Marker("tpo", "Анти-ТПО", Sys.THYROID, "IU/mL", listOf("анти-тпо", "anti-tpo", "атпо", "a-tpo", "тпо ат"), "Антитела срещу щитовидната жлеза."),
        Marker("atg", "Анти-ТГ", Sys.THYROID, "IU/mL", listOf("анти-тг", "anti-tg", "атг", "a-tg"), "Други антитела срещу щитовидната жлеза."),
        Marker("psa", "PSA", Sys.OTHER, "ng/mL", listOf("общ psa", "tpsa", "psa", "пса"), "Белтък от простатата. Следи се при мъже след 50."),
        Marker("rf", "Ревматоиден фактор", Sys.INFLAM, "IU/mL", listOf("ревматоиден фактор", "rf"), "Антитяло, което се търси при болки в ставите."),
        Marker("aso", "АСО", Sys.INFLAM, "IU/mL", listOf("антистрептолизин", "асо", "aslo", "aso"), "Показва скорошна стрептококова инфекция."),
        Marker("pct", "Тромбокрит", Sys.BLOOD, "L/L", listOf("тромбокрит", "platelet hematocrit", "pct"), "Каква част от кръвта са тромбоцитите."),
        Marker("vldl", "VLDL холестерол", Sys.HEART, "mmol/L", listOf("vldl-холестерол", "vldl холестерол", "vldl"), "Холестеролът, който носи триглицеридите."),
        // Брой (а не процент) на белите клетки
        Marker("neu_a", "Неутрофили (брой)", Sys.BLOOD, "G/L", emptyList(), "Колко неутрофила има в литър кръв."),
        Marker("lym_a", "Лимфоцити (брой)", Sys.BLOOD, "G/L", emptyList(), "Колко лимфоцита има в литър кръв."),
        Marker("mon_a", "Моноцити (брой)", Sys.BLOOD, "G/L", emptyList(), "Колко моноцита има в литър кръв."),
        Marker("eos_a", "Еозинофили (брой)", Sys.BLOOD, "G/L", emptyList(), "Колко еозинофила има в литър кръв."),
        Marker("bas_a", "Базофили (брой)", Sys.BLOOD, "G/L", emptyList(), "Колко базофила има в литър кръв."),
        // Урина
        Marker("u_ph", "pH на урината", Sys.URINE, "", listOf("ph"), "Колко кисела е урината. Зависи много от храната."),
        Marker("u_sg", "Относително тегло", Sys.URINE, "", listOf("относително тегло", "отн. тегло", "отн.тегло", "specific gravity"), "Колко концентрирана е урината — показва и колко вода пиеш."),
        Marker("u_pro", "Белтък в урината", Sys.URINE, "", listOf("белтък", "protein"), "В нормата няма белтък. Ако има, бъбреците трябва да се проверят."),
        Marker("u_glu", "Глюкоза в урината", Sys.URINE, "", listOf("глюкоза", "glucose"), "В нормата няма захар в урината."),
        Marker("u_ket", "Кетони", Sys.URINE, "", listOf("кетони", "кетон", "ketones", "ketone"), "Появяват се при глад, диета без въглехидрати или висока захар."),
        Marker("u_ubg", "Уробилиноген", Sys.URINE, "", listOf("уробилиноген", "urobilinogen", "urobillinogen"), "Свързан е с работата на черния дроб."),
        Marker("u_bil", "Билирубин в урината", Sys.URINE, "", listOf("билирубин", "bilirubin", "billirubin"), "В нормата няма билирубин в урината."),
        Marker("u_bld", "Кръв в урината", Sys.URINE, "", listOf("кръв", "blood"), "Следи от кръв в урината. Покажи на лекаря, ако се повтаря."),
        Marker("u_leu", "Левкоцити в урината", Sys.URINE, "", listOf("левкоцити", "leucocytes", "leukocytes"), "Бели клетки в урината — знак за възпаление, ако са много."),
        Marker("u_nit", "Нитрити", Sys.URINE, "", listOf("нитрити", "нитрит", "nitrites", "nitrite", "nytrites"), "Положителни нитрити често значат бактерии в урината."),
        Marker("u_ery", "Еритроцити в урината", Sys.URINE, "", listOf("еритроцити", "erythrocytes"), "Червени клетки в утайката на урината."),
        Marker("u_epi", "Плоски епителни клетки", Sys.URINE, "", listOf("плоски епителни", "епителни клетки", "squamous epithelial"), "Клетки от пикочните пътища — малко са нормални."),
        Marker("u_nsq", "Неплоски епителни клетки", Sys.URINE, "", listOf("неплоски епителни", "non-squamous"), "В нормата не се откриват."),
        Marker("u_hya", "Хиалинни цилиндри", Sys.URINE, "", listOf("хиалинни цилиндри", "hyaline casts"), "Малко са нормални, например след усилие."),
        Marker("u_gra", "Гранулирани цилиндри", Sys.URINE, "", listOf("гранулирани цилиндри", "granular casts"), "В нормата не се откриват."),
        Marker("u_cry", "Кристали", Sys.URINE, "", listOf("кристали", "crystals"), "Кристали от соли в урината."),
        Marker("u_bac", "Бактерии", Sys.URINE, "", listOf("бактерии", "bacteria"), "В нормата не се откриват."),
        Marker("u_yea", "Дрожди", Sys.URINE, "", listOf("дрожди", "yeasts"), "В нормата не се откриват."),
        Marker("u_sed", "Седимент", Sys.URINE, "", listOf("седимент"), "Какво се вижда под микроскопа в утайката на урината."),
        // Спермограма
        Marker("s_vol", "Обем", Sys.REPRO, "mL", listOf("обем (мл)", "обем"), "Количеството на пробата."),
        Marker("s_conc", "Концентрация", Sys.REPRO, "млн/mL", listOf("обща концентрация на сперматозоиди", "концентрация на сперматозоиди"), "Колко сперматозоида има в един милилитър."),
        Marker("s_prog", "Подвижни (A+B)", Sys.REPRO, "%", listOf("нормокинетични сперматозоиди (a + b)", "нормокинетични сперматозоиди (a+b)", "нормокинетични сперматозоиди"), "Каква част се движат напред — най-важната подвижност."),
        Marker("s_a", "Бързи (A)", Sys.REPRO, "%", listOf("a - с бързи", "с бързи линеарни"), "Сперматозоиди с бързо движение напред."),
        Marker("s_b", "Бавни (B)", Sys.REPRO, "%", listOf("b - с бавни", "с бавни линеарни"), "Сперматозоиди с бавно движение напред."),
        Marker("s_hypo", "Хипокинетични", Sys.REPRO, "%", listOf("хипокинетични"), "Движат се, но не напред."),
        Marker("s_akin", "Неподвижни", Sys.REPRO, "%", listOf("акинетични"), "Сперматозоиди, които не се движат."),
        Marker("s_nconc", "Концентрация на подвижните", Sys.REPRO, "млн/mL", listOf("концентрация на нормокинетични"), "Колко подвижни сперматозоида има в един милилитър."),
        Marker("s_total", "Общо подвижни в пробата", Sys.REPRO, "млн", listOf("общ брой нормокинетични"), "Всички подвижни сперматозоиди в цялата проба."),
        Marker("s_morph", "Нормална форма (Крюгер)", Sys.REPRO, "%", listOf("нормални (%)", "нормални"), "Каква част са с напълно нормална форма. Под 4% е под нормата, 5–13% е гранично, над 14% е в норма.", refLo = 5.0),
        Marker("s_abn", "С неправилна форма", Sys.REPRO, "%", listOf("абнормални"), "Каква част са с неправилна форма."),
        Marker("s_tzi", "Тератозооспермичен индекс", Sys.REPRO, "", listOf("тератозооспермичен индекс"), "Средно колко дефекта има всеки сперматозоид с неправилна форма."),
        Marker("s_di", "Деформационен индекс", Sys.REPRO, "", listOf("деформационен индекс"), "Друг показател за дефектите във формата."),
        Marker("s_visc", "Вискозитет", Sys.REPRO, "", listOf("вискозитет"), "Колко гъста е пробата.", refHi = 0.0),
        Marker("s_round", "Кръгли клетки", Sys.REPRO, "млн/mL", listOf("кръгли клетки"), "Незрели клетки или левкоцити в пробата."),
        Marker("s_ph", "pH", Sys.REPRO, "", listOf("ph"), "Киселинността на пробата."),
        Marker("ige", "Общ IgE", Sys.INFLAM, "IU/mL", listOf("общ ige", "ige"), "Антитела, свързани с алергиите.")
    )

    @Volatile var all: List<Marker> = builtIn; private set
    @Volatile var byId: Map<String, Marker> = all.associateBy { it.id }; private set

    /** Values the app does not know yet keep the lab's own name, under an id like "x:име". */
    fun isCustom(id: String) = id.startsWith("x:")
    fun nameOf(id: String): String = byId[id]?.name ?: id.removePrefix("x:").replaceFirstChar { it.uppercase() }
    fun sysOf(id: String): Sys = byId[id]?.sys ?: Sys.OTHER

    /** Aliases, normalized and longest first, so "ldl-холестерол" wins over "холестерол". */
    @Volatile var aliasIndex: List<Pair<String, Marker>> = emptyList(); private set
    /** Inside a urine section the same words (глюкоза, левкоцити…) mean the urine markers. */
    @Volatile var urineIndex: List<Pair<String, Marker>> = emptyList(); private set
    /** Used only when the sheet is a spermogram. */
    @Volatile var spermIndex: List<Pair<String, Marker>> = emptyList(); private set

    private fun index(list: List<Marker>) = list.flatMap { m -> m.aliases.map { Text.norm(it) to m } }.sortedByDescending { it.first.length }

    private var remote: List<Marker> = emptyList()
    /** Names the person connected by hand ("това е LDL"), normalized name → marker id. */
    private var learned: Map<String, String> = emptyMap()

    init { rebuild() }

    @Synchronized
    private fun rebuild() {
        val merged = LinkedHashMap<String, Marker>()
        builtIn.forEach { merged[it.id] = it }
        remote.forEach { r ->
            val old = merged[r.id]
            merged[r.id] = if (old == null) r else Marker(
                r.id, r.name.ifEmpty { old.name }, r.sys, r.unit.ifEmpty { old.unit }, (old.aliases + r.aliases).distinct(),
                old.about, old.low, old.high, r.refLo ?: old.refLo, r.refHi ?: old.refHi
            )
        }
        learned.forEach { (alias, id) ->
            merged[id]?.let { m -> merged[id] = Marker(m.id, m.name, m.sys, m.unit, (m.aliases + alias).distinct(), m.about, m.low, m.high, m.refLo, m.refHi) }
        }
        all = merged.values.toList()
        byId = all.associateBy { it.id }
        aliasIndex = index(all.filter { it.sys != Sys.URINE && it.sys != Sys.REPRO })
        urineIndex = index(all.filter { it.sys == Sys.URINE })
        spermIndex = index(all.filter { it.sys == Sys.REPRO })
    }

    fun setRemote(list: List<Marker>) { remote = list; rebuild() }
    fun setLearned(map: Map<String, String>) { learned = map; rebuild() }

    /** Differential counts come twice on a sheet: as a percent and as a count. */
    val diffAbs = mapOf("neu" to "neu_a", "lym" to "lym_a", "mon" to "mon_a", "eos" to "eos_a", "bas" to "bas_a")
}
