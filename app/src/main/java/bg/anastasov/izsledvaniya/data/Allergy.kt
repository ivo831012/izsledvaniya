package bg.anastasov.izsledvaniya.data

/** Алергия към едно лекарство често важи за цялата му група: „пеницилин“ значи и Аугментин, и Амоксицилин. */
object Allergy {
    private class Group(val title: String, val words: List<String>, val names: List<String> = emptyList())

    /** [words] са лекарствата, [names] – само как хората наричат групата. */
    private val groups = listOf(
        Group("пеницилините", listOf("пеницилин", "амоксицилин", "амоксиклав", "аугментин", "ампицилин", "оспамокс", "оспен", "уназин", "амоксил", "флемоксин", "флемоклав",
            "медоклав", "хиконцил", "тазоцин", "пиперацилин", "оксацилин", "сулбактам", "penicillin", "amoxi", "augmentin", "ampicillin", "ospamox", "ospen", "unasyn", "flemox")),
        Group("цефалоспорините", listOf("цефалоспорин", "цефуроксим", "зинат", "цефтриаксон", "роцефин", "цефиксим", "супракс", "цефалексин", "цефаклор", "цеклор", "цефподоксим", "цефдинир",
            "цефазолин", "цефотаксим", "cefurox", "zinnat", "ceftriax", "cefix", "suprax", "cefalex")),
        Group("нестероидните противовъзпалителни", listOf("аспирин", "ацетилсалицил", "ибупрофен", "нурофен", "диклофенак", "волтарен", "кетопрофен", "фастум", "напроксен", "налгезин",
            "нимезулид", "аулин", "мелоксикам", "мовалис", "кеторолак", "кетанов", "декскетопрофен", "дексофен", "индометацин", "пироксикам", "лорноксикам", "флурбипрофен",
            "aspirin", "ibuprofen", "nurofen", "diclofenac", "voltaren", "ketoprofen", "naproxen", "nimesulid", "aulin"), listOf("нспвс", "нпвс", "нестероидн")),
        Group("метамизола (аналгин)", listOf("аналгин", "метамизол", "бенталгин", "темпалгин", "спазмалгон", "analgin", "metamizol", "spasmalgon")),
        Group("сулфонамидите", listOf("бисептол", "ко-тримоксазол", "котримоксазол", "сулфаметоксазол", "сулфасалазин", "biseptol", "sulfameth"), listOf("сулфонамид", "сулфамид")),
        Group("макролидите", listOf("азитромицин", "сумамед", "азатрил", "кларитромицин", "клацид", "еритромицин", "макропен", "рокситромицин", "спирамицин", "ровамицин",
            "azithro", "sumamed", "clarithro", "klacid", "erythro"), listOf("макролид")),
        Group("хинолоните", listOf("ципрофлоксацин", "ципринол", "левофлоксацин", "таваник", "моксифлоксацин", "авелокс", "норфлоксацин", "нолицин", "офлоксацин", "ciproflox", "levoflox", "moxiflox"), listOf("хинолон")),
        Group("тетрациклините", listOf("доксициклин", "тетрациклин", "миноциклин", "doxycyclin", "tetracyclin")),
        Group("парацетамола", listOf("парацетамол", "ацетаминофен", "панадол", "ефералган", "колдрекс", "фервекс", "терафлу", "мексален", "далерон", "залдиар",
            "paracetamol", "panadol", "efferalgan", "coldrex", "fervex", "theraflu")),
    )

    /** Групата, към която е алергичен и в която е това лекарство („пеницилините“); null, ако няма. */
    fun group(allergies: String, med: String): String? {
        val a = allergies.lowercase(); val m = med.lowercase()
        if (a.isBlank() || m.isBlank()) return null
        return groups.firstOrNull { g -> g.words.any { m.contains(it) } && (g.words + g.names).any { a.contains(it) } }?.title
    }

    /** Пеницилин ↔ цефалоспорин: понякога реагират и към другата група – за въпрос към лекаря, не забрана. */
    fun cross(allergies: String, med: String): Boolean {
        val a = allergies.lowercase(); val m = med.lowercase()
        val (p, c) = groups[0] to groups[1]
        fun h(s: String, g: Group) = g.words.any { s.contains(it) }
        return (h(a, p) && h(m, c) && !h(a, c)) || (h(a, c) && h(m, p) && !h(a, p))
    }
}
