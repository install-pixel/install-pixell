package com.blacklaunch.calories.domain

/**
 * Продукти з Open Food Facts і мої (скан, етикетка) не мають картинки. Підбираємо нашу ілюстрацію за назвою,
 * інакше лишається емодзі категорії (і салямі не виглядає як куряча ніжка).
 * Порядок важливий: конкретніше — вище («jogurt grecki» раніше за «jogurt», «rosół z kurczaka» раніше за «kurczak»).
 */
object ImageGuess {
    /** Межа слова з кирилицею: «\\b» на JVM лише для латиниці, а прапорець (?U) Android не підтримує. */
    private const val WB = "(?:(?<![\\p{L}\\p{N}])(?=[\\p{L}\\p{N}])|(?<=[\\p{L}\\p{N}])(?![\\p{L}\\p{N}]))"

    private val rules: List<Pair<Regex, String>> = listOf(
        // супи й страви — раніше за інгредієнти
        "rosol|бульйон" to "rosol", "zurek|журек" to "zurek", "barszcz|борщ" to "borscht", "pierog|вареник" to "pierogi_ruskie",
        "pizza|піца" to "pizza_margherita", "lasagn|лазань" to "lasagne", "hummus|хумус" to "hummus", "pesto" to "pesto",
        // ковбаси й м'ясо
        "salami|салямі" to "salami", "kabanos" to "kabanos", "parowk|frankfurt|sardelk|hot ?dog|сосиск" to "frankfurter",
        "kaszank" to "kaszanka", "kielbas|ковбас|wedlin" to "sausage", "szynk|poledwic|шинк" to "ham",
        "boczek|bekon|бекон" to "bacon", "pasztet|паштет" to "pate", "\\bsalo\\b|\\bсало\\b" to "salo",
        "tunczyk|тунець" to "tuna", "losos|лосос" to "salmon", "sledz|оселед" to "herring", "makrel|скумбр" to "mackerel",
        // молочне
        "jogurt grecki|грецьк\\w* йогурт" to "yogurt_greek", "jogurt naturaln|йогурт натурал" to "yogurt_natural",
        "skyr" to "skyr", "jogurt|йогурт" to "yogurt_fruit", "kefir|кефір" to "kefir", "maslank|маслянк" to "buttermilk",
        "mozzarell" to "mozzarella", "\\bfeta\\b|фета" to "feta", "parmez|parmesan|пармез" to "parmesan",
        "ser topion|serek topion|плавлен" to "processed_cheese", "serek wiejski|зернист" to "cottage",
        "serek homogeniz|serek waniliow|сирок" to "serek_vanilla", "twarog|творог|кисломолочн\\w* сир" to "twarog",
        "\\bser\\b|gouda|edam|cheddar|maasdam|гауда|\\bсир\\b" to "gouda",
        "smietan|сметан|вершк" to "sour_cream", "maslo orzech|арахісов\\w* паст" to "peanut_butter",
        "\\bmaslo\\b|масло вершк" to "butter", "mleko|молоко" to "milk_2",
        // солодке й снеки
        "nutell" to "nutella", "czekolada gorzk|чорн\\w* шоколад" to "choc_dark", "czekolad|шоколад" to "choc_milk",
        "baton|батончик" to "choc_bar", "ciastk|herbatnik|печиво" to "cookies", "wafel|wafl|вафл" to "wafers",
        "zelk|гумк|желейк|мармелад" to "gummies", "\\blody\\b|морозиво" to "icecream", "paczek|пончик" to "paczek",
        "chips|чіпс" to "chips", "paluszk" to "sticks", "krakers|крекер" to "crackers", "popcorn|попкорн" to "popcorn",
        "dzem|konfitur|джем|варення" to "jam", "\\bmiod|\\bмед\\b" to "honey", "orzeszki ziemn|арахіс" to "peanuts",
        // напої
        "cola|кола" to "cola", "sok pomarancz|апельсинов\\w* сік" to "juice_orange", "sok pomidor|томатн\\w* сік" to "juice_tomato",
        "\\bsok\\b|nektar|\\bсік\\b" to "juice_apple", "\\bpiwo\\b|пиво" to "beer", "woda|вода" to "water",
        "kawa|кава" to "coffee_black", "herbat|\\bчай\\b" to "tea",
        // крупи й хліб
        "chleb zytni|житн" to "bread_rye", "chleb|хліб" to "bread_white", "bulk|булк|булоч" to "roll",
        "makaron|макарон|спагет|spaghetti" to "pasta", "\\bryz\\b|\\bрис\\b" to "rice", "platki owsian|вівсян" to "oats_dry",
        "musli|muesli|granola|мюслі|гранол" to "granola", "kasza gryczan|гречк" to "buckwheat",
        // соуси
        "ketchup|кетчуп" to "ketchup", "majonez|майонез" to "mayo", "musztard|гірчиц" to "mustard",
    ).map { (p, k) -> Regex(p.replace("\\b", WB)) to k }

    private val pl = mapOf('ą' to 'a', 'ć' to 'c', 'ę' to 'e', 'ł' to 'l', 'ń' to 'n', 'ó' to 'o', 'ś' to 's', 'ź' to 'z', 'ż' to 'z')

    /** Нижній регістр, польські літери без діакритики; кирилиця як є. */
    private fun norm(s: String): String = s.lowercase().map { pl[it] ?: it }.joinToString("")

    fun guess(name: String): String? {
        val n = norm(name)
        return rules.firstOrNull { it.first.containsMatchIn(n) }?.second
    }
}
