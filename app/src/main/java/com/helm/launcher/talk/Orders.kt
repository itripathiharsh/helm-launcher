package com.helm.launcher.talk

import com.helm.launcher.data.PaperKind
import java.text.Normalizer

enum class Fact { Time, Weather, Arrival, Today, Song, Mileage, Service, Speed, Limit, Tag, Health }
enum class Room { Map, Music, Phone, Board, Apps, Settings, Car, Engine }

/** One thing the driver asked for. */
sealed interface Order {
    data class Play(val what: String) : Order
    data object PlayTop : Order
    data object PinSong : Order
    data object Pause : Order
    data object Resume : Order
    data object NextSong : Order
    data object LastSong : Order
    /** In percent. */
    data class Volume(val level: Int) : Order
    data class Louder(val up: Boolean) : Order
    data object Mute : Order
    data class Brighter(val up: Boolean) : Order
    /** Null follows the sun. */
    data class Look(val night: Boolean?) : Order
    data class Go(val where: String) : Order
    data class Via(val where: String) : Order
    data class Near(val tag: String) : Order
    data object StartRoute : Order
    data object EndRoute : Order
    data class Tolls(val avoid: Boolean) : Order
    data object Park : Order
    data object FindCar : Order
    data class Call(val who: String) : Order
    data object Answer : Order
    data object HangUp : Order
    data object ReadOut : Order
    data class Reply(val text: String) : Order
    data class Write(val who: String, val text: String) : Order
    data class ShareArrival(val who: String?) : Order
    data class ShareSpot(val who: String?) : Order
    data object Sos : Order
    data class Show(val room: Room) : Order
    data class Open(val app: String) : Order
    data class Tell(val fact: Fact) : Order
    /** When a car paper runs out; null means the next one that does. */
    data class Paper(val kind: PaperKind?) : Order
    /** Back to Dashscape's own first page. */
    data object Front : Order
    data class Filled(val cost: Double, val litres: Double, val full: Boolean = false) : Order
    data class Driver(val name: String) : Order
    data object Yes : Order
    data object No : Order
    data object Hints : Order
    data class Unknown(val text: String) : Order
}

/**
 * Turns what was said into orders, on the unit itself and in an instant. Understands English, Hindi, and Hindi in Latin
 * letters, which is what speech recognisers write down for most Indian drivers.
 */
object Orders {
    /** "Play Sindoor Se and take me home" is two orders; "call Mum and Dad" is one. */
    fun all(said: String): List<Order> {
        val words = said.trim().split(SPACE).filter { it.isNotEmpty() }
        val whole = one(said)
        // Whatever comes after "tell Ravi that" is the message, however it is worded.
        if (whole is Order.Reply || whole is Order.Write || whole is Order.Filled) return listOf(whole)
        for (i in 1 until words.size - 1) if (fold(words[i]) in AND) {
            var next = i + 1
            if (next < words.lastIndex && fold(words[next]) in THEN) next++
            val first = one(words.take(i).joinToString(" "))
            val rest = all(words.drop(next).joinToString(" "))
            if (first !is Order.Unknown && rest.none { it is Order.Unknown }) return listOf(first) + rest
        }
        return listOf(whole)
    }

    private fun one(said: String): Order {
        val raw = ArrayList<String>()
        val clean = ArrayList<String>()
        for (w in tidy(said).split(SPACE)) fold(w).let { if (it.isNotEmpty()) { raw += w.trim(',', '.', '?', '!', '।', '"', ';', ':'); clean += it } }
        fun drop(n: Int, end: Boolean = false) = repeat(n) { val i = if (end) raw.lastIndex else 0; raw.removeAt(i); clean.removeAt(i) }
        var again = true
        while (again) {
            again = false
            val line = clean.joinToString(" ")
            POLITE.firstOrNull { line.startsWith("$it ") }?.let { drop(it.count { c -> c == ' ' } + 1); again = true }
                ?: TAIL.firstOrNull { line.endsWith(" $it") }?.let { drop(it.count { c -> c == ' ' } + 1, true); again = true }
        }
        val line = clean.joinToString(" ")
        if (line.isEmpty()) return Order.Unknown(said.trim())
        filled(line)?.let { return it }
        for ((find, make) in RULES) {
            val m = find.matchEntire(line) ?: continue
            // Groups are found in the tidied text but handed on as they were said, with their capitals and apostrophes.
            make { g ->
                m.groups[g]?.takeIf { it.value.isNotBlank() }?.let { part ->
                    val from = line.take(part.range.first).count { it == ' ' }
                    raw.subList(from, (from + part.value.trim().count { it == ' ' } + 1).coerceAtMost(raw.size)).joinToString(" ")
                }.orEmpty()
            }?.let { return it }
        }
        return Order.Unknown(raw.joinToString(" "))
    }

    private fun tidy(s: String) = s.replace(Regex("(?<=\\d),(?=\\d)"), "").replace(Regex("₹\\s*(\\d+(?:\\.\\d+)?)"), "$1 rupees").replace("%", " percent").replace('-', ' ')

    /** Small letters, no punctuation, and one spelling for the Hindi letters that are typed in two ways. */
    fun fold(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).filter { it != '\u093C' && it !in '\u0300'..'\u036F' }
        .replace('ँ', 'ं').replace(Regex("['’`]"), "").replace(Regex("[^\\p{L}\\p{M}\\p{N}. ]"), " ").replace(Regex("\\.(?!\\d)|(?<!\\d)\\."), "").trim()

    private fun filled(line: String): Order? {
        if (FUEL.none { " $line ".contains(" $it ") }) return null
        fun amount(units: String) = Regex("(\\d+(?:\\.\\d+)?) ?(?:$units)(?: |$)").find(line)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val cost = amount("rupees?|rs|rupaye|rupay|rupaiye|रुपये|रुपए|रुपय")
        val litres = amount("litres?|liters?|ltr|l|लीटर|kg|kilos?")
        return if (cost > 0 || litres > 0) Order.Filled(cost, litres, Regex("\\b(?:full|tank full)\\b|फुल").containsMatchIn(line)) else null
    }

    private val SPACE = Regex("\\s+")
    private val AND = listOf("and", "then", "aur", "phir", "fir", "और", "फिर").map(::fold)
    private val THEN = listOf("then", "phir", "also", "फिर").map(::fold)
    private val POLITE = listOf("hey dashscape", "ok dashscape", "okay dashscape", "hello dashscape", "dashscape", "hey dash scape", "dash scape", "hey helm", "ok helm", "okay helm", "hello helm", "helm", "please", "can you", "could you", "would you", "will you", "i want you to", "i want to", "i would like to", "id like to", "kripya", "zara", "jara", "bhai", "कृपया", "जरा", "भाई", "प्लीज").map(::fold)
    private val TAIL = listOf("please", "for me", "now", "right now", "yaar", "na", "bhai", "abhi", "प्लीज", "ना", "भाई", "यार", "अभी").map(::fold)
    private val FUEL = listOf("fuel", "petrol", "diesel", "cng", "filled", "tel", "bharwaya", "पेट्रोल", "डीजल", "सीएनजी", "तेल", "भरवाया").map(::fold)

    private val PLACES = listOf(
        "amenity:fuel" to "petrol pump|petrol|petrol station|fuel|fuel station|gas station|diesel|cng|cng pump|पेट्रोल पंप|पेट्रोल|डीजल|सीएनजी",
        "amenity:parking" to "parking|car park|parking place|पार्किंग",
        "amenity:restaurant" to "food|restaurant|restaurants|something to eat|dhaba|khana|hotel khana|खाना|ढाबा|रेस्टोरेंट|रेस्तरां|होटल",
        "amenity:charging_station" to "charging station|ev charger|charger|charging|चार्जिंग स्टेशन|चार्जिंग",
        "amenity:hospital" to "hospital|hospitals|doctor|clinic|aspatal|अस्पताल|हॉस्पिटल",
        "amenity:atm" to "atm|cash|cash machine|एटीएम",
        "amenity:pharmacy" to "pharmacy|chemist|medical store|medical shop|medicine|dawai|मेडिकल|मेडिकल स्टोर|दवाई",
    )

    private class Rules : ArrayList<Pair<Regex, ((Int) -> String) -> Order?>>() {
        fun on(vararg say: String, make: ((Int) -> String) -> Order?) { say.forEach { add(Regex(fold2(it)) to make) } }
        fun on(order: Order, vararg say: String) = on(*say) { order }
        /** The same folding for the patterns, but their brackets have to stay. */
        private fun fold2(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).filter { it != '\u093C' }.replace('ँ', 'ं')
    }

    private const val PAPER = "(insurance|bima|puc|p u c|pollution(?: certificate| check)?|(?:driving )?licen[cs]e|dl|rc|registration|papers|documents|इंश्योरेंस|बीमा|पीयूसी|पॉल्यूशन|(?:ड्राइविंग )?लाइसेंस|आरसी|कागज|कागजात)"
    private fun paper(said: String): PaperKind? = fold(said).let { s ->
        when {
            listOf("insurance", "bima", "इंश्योरेंस", "बीमा").any { fold(it) in s } -> PaperKind.Insurance
            listOf("puc", "p u c", "pollution", "पीयूसी", "पॉल्यूशन").any { fold(it) in s } -> PaperKind.Puc
            listOf("licen", "dl", "लाइसेंस").any { fold(it) in s } -> PaperKind.Licence
            listOf("rc", "registration", "आरसी").any { fold(it) in s } -> PaperKind.Registration
            else -> null
        }
    }

    private const val SONG = "(?:song|songs|track|music|gana|gaana|gane|गाना|गाने|म्यूजिक|संगीत|सॉन्ग)"
    private const val MSG = "(?:message|messages|msg|text|texts|sms|whatsapp|whatsapp message|whatsapp messages|sandesh|मैसेज|संदेश|व्हाट्सएप|व्हाट्सऐप|वॉट्सऐप)"
    private const val DO = "(?:karo|kar do|kardo|kare|karna|करो|कर दो|करें|करना|करदो)"
    private const val PUT = "(?:lagao|laga do|lagado|milao|mila do|लगाओ|लगा दो|मिलाओ|मिला दो)"

    private val RULES = Rules().apply {
        on(Order.Sos, "sos|emergency|help|help me|i need help|madad|madad karo|bachao|(?:call )?(?:the |an )?(?:police|ambulance)(?: bulao)?|call (?:112|100|108)|(?:there was an |i had an )?accident(?: ho gaya)?", "मदद(?: करो| चाहिए)?|बचाओ|इमरजेंसी|एमरजेंसी|एंबुलेंस(?: बुलाओ)?|पुलिस(?: बुलाओ)?|एक्सीडेंट हो गया")
        on(Order.Hints, "what can (?:you do|i say|i ask)|commands|kya kar sakte ho|क्या कर सकते हो")
        on(Order.StartRoute, "start|lets go|let us go|go|start (?:the )?(?:navigation|route|trip|driving|guiding)|chalo|shuru $DO|navigation shuru $DO|चलो|शुरू $DO|नेविगेशन शुरू $DO")
        on(Order.Yes, "yes|yeah|yep|yup|ok|okay|sure|do it|send|send it|yes send it|haan|han|ha|haa|ji|ji haan|haan bhejo|bhejo|bhej do|हां|हा|जी|जी हां|भेजो|भेज दो|हां भेजो|हां भेज दो")
        on(Order.No, "no|nope|cancel|never mind|nevermind|dont send|do not send|dont|nahi|nahin|nai|mat bhejo|rehne do|नहीं|नही|मत भेजो|रहने दो|कैंसिल|रद्द $DO")

        // Calls
        on(Order.Answer, "(?:answer|accept|pick up|take|receive)(?: it| the call| the phone| call| phone)?|(?:phone|call|fon) (?:uthao|utha lo|uthaao)|uthao|(?:फोन |कॉल )?(?:उठाओ|उठा लो)|(?:फोन|कॉल) रिसीव $DO")
        on(Order.HangUp, "hang up|(?:end|cut|decline|reject|disconnect|finish)(?: it| the call| the phone| call| phone)|decline|reject|(?:phone|call|fon) (?:kaato|kato|kaat do|kat do|rakho|rakh do)|(?:फोन|कॉल) (?:काटो|काट दो|रखो|रख दो)")

        // The arrival time and the place, before "tell" and "send" are taken as messages
        on("(?:share|send|tell)(?: me)?(?: my| the)? (?:arrival(?: time)?|eta|e t a)(?: (?:to|with) (.+))?") { g -> Order.ShareArrival(g(1).ifEmpty { null }) }
        on("(?:tell|message|text|let) (.+?)(?: know)? when (?:i will|ill|i|we|we will) (?:reach|arrive|be there|get there|come|reach home)", "(.+?) ko (?:batao|bata do|bolo) (?:main |mai |mein )?kab (?:tak )?pahu?n?ch.*", "(.+?) को (?:बताओ|बता दो|बोलो) (?:मैं |हम )?कब (?:तक )?पहुंच.*") { g -> Order.ShareArrival(g(1)) }
        on("(?:share|send)(?: me)?(?: my)? (?:location|live location|position|where i am)(?: (?:to|with) (.+))?") { g -> Order.ShareSpot(g(1).ifEmpty { null }) }
        on("(?:(.+?) ko )?(?:meri )?location (?:bhejo|bhej do|share $DO)", "(?:(.+?) को )?(?:मेरी )?लोकेशन (?:भेजो|भेज दो|शेयर $DO)") { g -> Order.ShareSpot(g(1).ifEmpty { null }) }

        // Messages
        on(Order.ReadOut, "(?:read|read out|read me|play|show)(?: me)?(?: my| the)?(?: new| last| latest| unread)? $MSG(?: aloud| out)?|(?:mere |meri |naye )?$MSG (?:padho|padh do|sunao|suna do|padh ke sunao|padhkar sunao)|(?:naya |नया |नए |मेरे |मेरा )?$MSG (?:पढ़ो|पढ़ दो|सुनाओ|सुना दो|पढ़कर सुनाओ|पढ़ के सुनाओ)|any (?:new )?$MSG")
        on("(?:reply|respond)(?: back)?(?: with| that| saying)? (.+)", "(?:jawab do|jawaab do|reply $DO)(?: ki)? (.+)", "(?:जवाब दो|जवाब में लिखो|रिप्लाई $DO)(?: कि)? (.+)", "(.+?) (?:reply $DO|रिप्लाई $DO)") { g -> Order.Reply(g(1)) }
        on(
            "send (?:a |an )?$MSG to (.+?) (?:saying|that) (.+)", "(?:message|text|whatsapp|tell) (.+?) (?:saying|that|ki) (.+)", "(.+?) ko $MSG (?:$DO|bhejo|bhej do|likho)(?: ki)? (.+)", "(.+?) को $MSG (?:$DO|भेजो|भेज दो|लिखो)(?: कि)? (.+)",
            "(.+?) ko (?:bolo|bol do|batao|bata do)(?: ki)? (.+)", "(.+?) को (?:बोलो|बोल दो|बताओ|बता दो)(?: कि)? (.+)", "send (?:a |an )?$MSG to (\\S+) (.+)", "(?:message|text|whatsapp|tell) (\\S+) (.+)",
        ) { g -> if (fold(g(1)) in listOf("me", "us", "mujhe", "मुझे")) null else Order.Write(g(1), g(2)) }

        // Calls by name, after everything that only sounds like one
        on("(?:call|phone|fon) (?:$DO|$PUT) (.+?)(?: ko| को)?", "(?:call|dial|phone|ring|telephone|make a call to|call up|कॉल|फोन) (?!(?:$DO|$PUT|kholo|खोलो)$)(.+)", "(.+?)(?: ko| को)? (?:call|phone|fon|कॉल|फोन) (?:$DO|$PUT)") { g -> g(1).ifEmpty { null }?.let(Order::Call) }

        // The road
        on(Order.EndRoute, "(?:stop|end|cancel|exit|close|quit)(?: the| my)? (?:navigation|navigating|route|trip|guidance|directions|guiding)|(?:navigation|route|rasta|नेविगेशन|रास्ता|रूट) (?:band $DO|roko|hatao|बंद $DO|रोको|हटाओ)")
        on(Order.Tolls(true), "(?:avoid|no|without|skip)(?: the| any)? tolls?(?: roads?)?|toll (?:mat lo|avoid $DO|hatao|se bacho|bachao)|(?:bina|without) toll.*", "टोल (?:से बचो|मत लो|हटाओ|बचाओ|अवॉइड $DO)|बिना टोल.*")
        on(Order.Tolls(false), "(?:allow|use|take)(?: the)? tolls?(?: roads?)?|toll (?:chalega|le lo)|टोल (?:चलेगा|ले लो)")
        on(Order.FindCar, "(?:where is|wheres|find|take me to|take me back to|navigate to|guide me to)(?: my| the)? (?:car|parked car|parking spot)|where (?:did i park|i parked|have i parked).*|(?:meri )?(?:gaadi|gadi|car) kaha+n? (?:hai|he|khadi hai|park hai)", "(?:मेरी )?(?:गाड़ी|कार) कहां (?:है|खड़ी है|पार्क है)")
        on(Order.Park, "(?:save|remember)(?: this| my| the| where)?(?: car)? (?:parking|spot|parking spot|parking place|i parked|car|place)(?: here)?|i(?: have|ve)? parked(?: here)?|(?:parking|gaadi|gadi) (?:yaad rakho|save $DO|yaha+n? khadi hai)", "(?:पार्किंग|गाड़ी) (?:याद रखो|सेव $DO|यहां खड़ी है)")
        for ((tag, names) in PLACES) on(Order.Near(tag),
            "(?:(?:find|show|search|search for|look for|where is|wheres|go to|take me to|i need|nearest|closest|a nearby|nearby|koi|paas ka|paas wala|sabse paas ka|mujhe) )*(?:me )?(?:a |an |the |some |any )?(?:nearest |closest |good )?(?:$names)(?: (?:near me|nearby|near by|near here|around here|around|close by|paas mein|paas me|aas paas|kaha hai|kahan hai|dhundo|dhoondo|dikhao|batao|chahiye|chalo|le chalo))*",
            "(?:(?:पास का|पास वाला|सबसे पास का|नजदीकी|कोई|मुझे|आसपास) )*(?:$names)(?: (?:ढूंढो|ढूंढ दो|ढूंढें|खोजो|खोज दो|खोजें|दिखाओ|बताओ|कहां है|चाहिए|पास में|आसपास|चलो|ले चलो))*")
        on("(?:add|make)(?: a)? stop(?: at| in| to| by)? (.+)", "stop (?:at|by|in|over at) (.+)", "(.+?) (?:par|pe|पर|पे) (?:ruko|rukna hai|rukenge|रुको|रुकना है|रुकेंगे)") { g -> Order.Via(g(1)) }

        // Screens, before "go to" is taken as a place
        fun room(r: Room, names: String) = on(Order.Show(r), "(?:(?:show|open|go to|switch to|show me|back to|go back to) )?(?:the |my )?(?:$names)(?: (?:kholo|khol do|dikhao|dikha do|open $DO|खोलो|खोल दो|दिखाओ|दिखा दो))?")
        room(Room.Map, "map|navigation|मैप|नक्शा"); room(Room.Music, "music|player|music player|म्यूजिक"); room(Room.Phone, "phone|contacts|people|calls|फोन|कॉन्टैक्ट"); room(Room.Board, "board|dashboard|widgets|बोर्ड|डैशबोर्ड")
        room(Room.Apps, "apps|all apps|app list|ऐप्स|सारे ऐप"); room(Room.Engine, "engine|engine page|car data|engine data|live data|इंजन|गाड़ी का डेटा"); room(Room.Settings, "settings|setting|सेटिंग|सेटिंग्स"); room(Room.Car, "trips|trip history|fuel log|car page|fuel page|my car page|ट्रिप|सफर")

        // Music
        on(Order.PlayTop, "play(?: me)?(?: my)? (?:favou?rites?|favou?rite songs?|most played(?: songs?)?|top songs?)|(?:mere )?(?:favou?rite|pasandida) $SONG (?:chalao|bajao|lagao|play $DO)", "(?:मेरे )?(?:पसंदीदा|फेवरेट) $SONG (?:चलाओ|बजाओ|लगाओ|सुनाओ)")
        on(Order.PinSong, "(?:pin|save|like|keep)(?: this| the| it)(?: $SONG)?|(?:ye|yeh|is) (?:gana|gaana|gane ko) (?:pin|save) $DO|(?:यह|ये) गाना (?:पिन|सेव) $DO")
        on(Order.NextSong, "(?:play )?(?:the )?(?:next|skip)(?: (?:the |this )?(?:$SONG|one|it))?|(?:change|badlo)(?: the| this)?(?: $SONG)?|(?:gana|gaana|song) badlo|(?:agla|aagla|dusra|doosra|next)(?: $SONG)?(?: (?:$PUT|chalao|chala do|bajao|baja do|play $DO))?", "(?:अगला|दूसरा|नेक्स्ट)(?: $SONG)?(?: (?:लगाओ|लगा दो|चलाओ|चला दो|बजाओ|बजा दो))?|गाना (?:बदलो|बदल दो)")
        on(Order.LastSong, "(?:play )?(?:the )?(?:previous|last)(?: (?:$SONG|one))?|go back|(?:pichla|pichhla|pehle wala)(?: $SONG)?(?: (?:$PUT|chalao|chala do|bajao|baja do|play $DO))?", "(?:पिछला|पहले वाला)(?: $SONG)?(?: (?:लगाओ|लगा दो|चलाओ|चला दो|बजाओ|बजा दो))?")
        on(Order.Pause, "(?:pause|stop|quiet)(?: the| this)?(?: (?:$SONG|playing|it|playback))?|(?:turn off|switch off)(?: the)? $SONG|(?:$SONG )?(?:ko )?(?:band $DO|roko|rok do|ruko|pause $DO|bas)", "(?:$SONG )?(?:को )?(?:बंद $DO|रोको|रोक दो|रुको|पॉज $DO|बस)")
        on(Order.Resume, "(?:resume|continue|play|unpause|start)(?: the| some| my)?(?: (?:$SONG|it|playing|playback))?|(?:koi )?$SONG (?:chalao|chala do|bajao|baja do|sunao|suna do|lagao|laga do|chalu $DO|play $DO|shuru $DO)", "(?:कोई )?$SONG (?:चलाओ|चला दो|बजाओ|बजा दो|सुनाओ|सुना दो|लगाओ|लगा दो|चालू $DO|शुरू $DO)")

        // Sound and light
        on("(?:(?:set|turn|put|make) )?(?:the )?(?:volume|sound|awaaz|awaz|aawaz|वॉल्यूम|वॉल्युम|आवाज)(?: level)?(?: to| at| ko| को)? (\\d{1,3})(?: percent| प्रतिशत)?(?: $DO| par $DO| पर $DO)?") { g -> g(1).toIntOrNull()?.takeIf { it <= 100 }?.let(Order::Volume) }
        on(Order.Louder(true), "(?:turn |make )?(?:the )?(?:volume|it|$SONG|sound) (?:up|louder)|louder|volume up|(?:increase|raise|turn up)(?: the)? (?:volume|sound|$SONG)|(?:awaaz|awaz|aawaz|volume|sound) (?:badhao|badha do|badhaao|tez $DO|tej $DO|zyada $DO|jyada $DO|up $DO)", "(?:आवाज|वॉल्यूम|वॉल्युम) (?:बढ़ाओ|बढ़ा दो|तेज $DO|ज्यादा $DO)")
        on(Order.Louder(false), "(?:turn |make )?(?:the )?(?:volume|it|$SONG|sound) (?:down|quieter|softer)|quieter|softer|volume down|(?:decrease|lower|reduce|turn down)(?: the)? (?:volume|sound|$SONG)|(?:awaaz|awaz|aawaz|volume|sound) (?:kam $DO|ghatao|ghata do|dheere $DO|dheemi $DO|down $DO)", "(?:आवाज|वॉल्यूम|वॉल्युम) (?:कम $DO|घटाओ|घटा दो|धीमी $DO|धीरे $DO)")
        on(Order.Mute, "mute|unmute|be quiet|silence|chup|(?:awaaz|awaz|volume) band $DO|mute $DO|(?:आवाज|वॉल्यूम) (?:बंद|चालू) $DO|चुप|म्यूट(?: $DO)?")
        on(Order.Brighter(true), "(?:make )?(?:the )?(?:screen |it )?brighter|(?:increase|raise|turn up)(?: the)? brightness|brightness (?:up|badhao|badha do|zyada $DO)|(?:ब्राइटनेस|रोशनी) (?:बढ़ाओ|बढ़ा दो|ज्यादा $DO)")
        on(Order.Brighter(false), "(?:make )?(?:the )?(?:screen |it )?(?:dimmer|darker)|dim(?: the)?(?: screen)?|(?:decrease|lower|reduce|turn down)(?: the)? brightness|brightness (?:down|kam $DO|ghatao)|(?:ब्राइटनेस|रोशनी) (?:कम $DO|घटाओ)")
        fun look(night: Boolean?, names: String) = on(Order.Look(night), "(?:(?:switch to|turn on|use|change to|set) )?(?:the )?(?:$names)(?: mode| theme| look| मोड| थीम)(?: on)?(?: (?:$DO|lagao|on $DO|लगाओ|ऑन $DO))?")
        look(true, "night|dark|raat|नाइट|डार्क|रात"); look(false, "day|light|din|डे|लाइट|दिन"); look(null, "auto|automatic|ऑटो")

        // Questions
        on(Order.Tell(Fact.Song), "(?:what|which)(?: is|s)?(?: the| this)? $SONG(?: is)?(?: this| playing| on| it)*|whats (?:this $SONG|playing|on)|who (?:sings|is singing|sang)(?: this)?.*|(?:ye|yeh|kaun sa|kaunsa) (?:kaun ?sa )?(?:gana|gaana)(?: hai| chal raha hai)?", "(?:यह |ये )?कौन सा गाना(?: है| चल रहा है)?")
        on(Order.Tell(Fact.Today), "how (?:far|much|many \\S+)(?: did| have)? (?:i|we)(?: have)? (?:drive|driven|drove|travel|travelled|go|gone|come)(?: today)?|(?:todays|my) (?:trip|distance|drive)|aaj (?:kitna|kitne|kitni) .*", "आज (?:कितना|कितने|कितनी) .*")
        on(Order.Tell(Fact.Time), "(?:what is|whats|tell me|what)(?: the)? time(?: is it| now)?|time|(?:kitne|kitna) (?:baje|baj gaye|time hua)(?: hai| hain| he)?|(?:time|samay) (?:kya|kitna)(?: hua)?(?: hai)?|(?:समय|टाइम) (?:क्या|कितना)(?: हुआ)?(?: है)?|कितने बजे(?: हैं| है)?|कितना बजा है")
        on(Order.Tell(Fact.Weather), "(?:how is|hows|what is|whats|tell me|show me)?(?: ?the)? ?(?:weather|temperature|forecast)(?: like)?(?: today| outside| now)?|(?:will|is) it (?:rain|raining|going to rain|hot|cold)(?: today| outside)?|(?:aaj ka )?(?:mausam|temperature)(?: kaisa| kya)?(?: hai| batao)?|(?:kya )?(?:aaj )?(?:baarish|barish) hogi(?: kya)?", "(?:आज का )?(?:मौसम|तापमान)(?: कैसा| क्या)?(?: है| बताओ)?|(?:क्या )?(?:आज )?बारिश होगी(?: क्या)?")
        on(Order.Tell(Fact.Arrival), "when (?:will|do|are) (?:i|we) (?:reach|arrive|get|be|going).*|how (?:long|far|much time|much longer|much further|much more).*|(?:whats |what is )?(?:my |the )?(?:eta|e t a|arrival time)|(?:kab|kitne baje) (?:tak )?pahu?n?ch.*|kitn[aie] (?:time|der|dur|door|samay|km|kilometre|kilometer).*", "(?:कब|कितने बजे) (?:तक )?पहुंच.*|(?:और )?कितनी (?:देर|दूर|दूरी).*|(?:और )?कितना (?:समय|टाइम|वक्त|दूर).*")
        on(Order.Tell(Fact.Mileage), "(?:whats |what is |tell me |show )?(?:my |the |car )?(?:mileage|fuel average|average|fuel economy)(?: (?:kya|kitna)(?: hai)?| batao)?|(?:gaadi |gadi )?(?:kitna|kya) (?:average|mileage) (?:deti hai|de rahi hai|hai)", "(?:गाड़ी का |मेरा )?(?:माइलेज|एवरेज)(?: (?:क्या|कितना)(?: है)?| बताओ)?")
        on(Order.Tell(Fact.Service), "(?:when|whens|kab|कब).*(?:service|servicing|सर्विस).*|(?:is )?(?:the |my |car )*(?:service|servicing|सर्विस) (?:due|kab|कब).*")
        on(Order.Tell(Fact.Limit), "(?:whats |what is )?(?:the )?speed limit(?: here| on this road| of this road| now)?(?: (?:kya|kitni|kitna)(?: hai)?)?", "(?:यहां )?(?:की )?(?:स्पीड|गति) (?:लिमिट|सीमा)(?: (?:क्या|कितनी)(?: है)?)?")
        on(Order.Tell(Fact.Tag), "(?:whats |what is |tell me |show |check )?(?:my |the )?(?:fastag|fast tag|fas tag)(?: mein| me)?(?: ka)?(?: balance)?(?: left)?(?: (?:kya|kitna)(?: bacha)?(?: hai)?)?", "(?:मेरा |मेरे )?(?:फास्टैग|फास्टटैग|फास्ट टैग)(?: में| का)?(?: बैलेंस)?(?: (?:क्या|कितना)(?: बचा)?(?: है)?)?")
        on(Order.Tell(Fact.Health), "(?:how is|hows|check)(?: my| the)? (?:car|engine)(?: health| doing)?|(?:car|engine|gaadi|gadi) (?:health|check|check karo|problem)|is (?:my |the )?(?:car|engine) (?:ok|okay|fine|all right|alright)|(?:kya )?(?:gaadi|gadi|engine) (?:theek|thik|sahi) hai(?: kya)?", "(?:क्या )?(?:गाड़ी|इंजन) (?:ठीक|सही) है(?: क्या)?|(?:गाड़ी|इंजन) चेक करो")
        on("(?:when (?:does|do|is|will) |tell me (?:when )?)?(?:my |the |car )*$PAPER(?: (?:expire|expires|run out|runs out|end|ends|valid|due|over|expiry|date|validity|kab|kitne din|khatam).*)", "(?:मेरा |मेरी |गाड़ी का |गाड़ी की )*$PAPER (?:कब|कितने दिन|खत्म).*") { g -> Order.Paper(paper(g(1))) }
        on(Order.Front, "(?:come|go) back(?: to (?:dash ?scape|helm))?|back(?: to (?:dash ?scape|helm))?|(?:open|show|launch)(?: me)? (?:dash ?scape|helm|the launcher|launcher)|wapas(?: helm pe| helm par)? (?:aao|aa jao|chalo|lao)|(?:helm )?kholo", "वापस (?:आओ|आ जाओ|चलो|लाओ)|(?:हेल्म )?खोलो")
        on(Order.Tell(Fact.Speed), "(?:whats |what is |how )?(?:my |the )?(?:speed|fast am i(?: going| driving)?)|(?:speed|स्पीड) (?:kya|kitni|क्या|कितनी)(?: hai| है)?")

        // Names of any kind come last, because they match nearly everything
        on("(?:switch|change)(?: the)? driver(?: to)? (.+)", "(.+?) is (?:driving|the driver)", "(.+?) (?:gaadi|gadi) chala (?:raha|rahi) (?:hai|hu|hoon)", "(.+?) गाड़ी चला (?:रहा|रही) (?:है|हूं)") { g -> Order.Driver(g(1)) }
        on("(?:take me|drive me|get me|bring me|lets go|let us go|go|navigate|navigate me|drive|guide me|head)(?: back)?(?: to| towards)? (.+)", "(?:show me |give me |get )?(?:the )?(?:directions?|route|way|navigation|rasta)(?: to| for) (.+)") { g -> Order.Go(g(1)) }
        on("(?:mujhe |mujhko |hume |chalo )?(.+?)(?: tak| ke liye)? (?:le chalo|le chal|chalo|chalna hai|chalte hai|chalte hain|jana hai|jaana hai|le jao|leke chalo|ka rasta(?: dikhao| batao)?|navigate $DO)", "chalo (.+)", "(?:मुझे |हमें |चलो )?(.+?)(?: तक| के लिए)? (?:ले चलो|चलो|चलना है|चलते हैं|जाना है|ले जाओ|लेकर चलो|का रास्ता(?: दिखाओ| बताओ)?|नेविगेट $DO)", "चलो (.+)") { g -> Order.Go(g(1)) }
        on("(?:play|put on|listen to|start playing|play me)(?: the| some| a)?(?: songs by| songs of| music by| song by| song| songs| playlist| album)? (.+?)(?: songs?)?(?: on spotify| in spotify| from spotify| on youtube music)?", "(.+?)(?: ka| ke| ki| wala| का| के| की| वाला)?(?: $SONG)? (?:bajao|baja do|bajaao|chalao|chala do|lagao|laga do|play $DO|sunao|suna do|बजाओ|बजा दो|चलाओ|चला दो|लगाओ|लगा दो|प्ले $DO|सुनाओ|सुना दो)") { g ->
            g(1).takeIf { it.isNotEmpty() && fold(it) !in NOT_SONGS }?.let(Order::Play)
        }
        on("(?:open|launch|start|run|show me|show)(?: the| my)? (.+?)(?: app)?", "(.+?)(?: app| ऐप)? (?:kholo|khol do|open $DO|chalu $DO|shuru $DO|खोलो|खोल दो|ओपन $DO|चालू $DO)") { g -> Order.Open(g(1)) }
    }

    /** Things in a car that Dashscape has no wire to. Better to say so than to play a song called "AC". */
    private val NOT_SONGS = listOf("ac", "a c", "air conditioner", "fan", "wiper", "lights", "light", "heater", "gaadi", "gadi", "car", "एसी", "पंखा", "लाइट", "गाड़ी", "हीटर").map(::fold).toSet()
}
