package com.helm.launcher.talk

import com.helm.launcher.BuildConfig
import com.helm.launcher.data.CarBook
import com.helm.launcher.data.Fill
import com.helm.launcher.data.Papers
import com.helm.launcher.data.Person
import com.helm.launcher.data.Place
import com.helm.launcher.data.Space
import com.helm.launcher.data.ThemeMode
import com.helm.launcher.data.Words
import com.helm.launcher.map.Guide
import com.helm.launcher.map.Trek
import com.helm.launcher.system.AppInfo
import com.helm.launcher.system.Comms
import com.helm.launcher.system.LinkState
import com.helm.launcher.system.Obd
import com.helm.launcher.system.posted
import com.helm.launcher.system.Reach
import com.helm.launcher.ui.Cockpit
import com.helm.launcher.ui.SettingsPage
import com.helm.launcher.ui.clockTime
import com.helm.launcher.ui.reaching
import com.helm.launcher.ui.temp
import com.helm.launcher.ui.toDisplaySpeed
import kotlin.math.roundToInt

/** Something the driver may pick from an answer. [plain] names are shown as they are. */
class Pick(val title: String, val plain: Boolean = false, val run: () -> Unit)

/** What Dashscape says back. All of it is written in English and translated as it is shown or spoken. */
class Answer(
    val lines: List<String>, val aloud: Boolean = false, val picks: List<Pick> = emptyList(),
    /** Dashscape asked something, so it listens again by itself. */
    val asks: Boolean = false, val asksPlace: Boolean = false,
) {
    constructor(line: String, aloud: Boolean = false, picks: List<Pick> = emptyList(), asks: Boolean = false, asksPlace: Boolean = false) : this(listOf(line), aloud, picks, asks, asksPlace)

    val english: String get() = lines.joinToString(". ")
    val shown: String get() = lines.joinToString(if (Words.hindi) "। " else ". ") { Words.tr(it) }

    companion object { val None = Answer(emptyList()) }
}

/** Carries out what the driver said, using nothing but the buttons the cockpit already has. */
class Butler(private val k: Cockpit) {
    /** What "yes" would do. */
    private var pending: (() -> Unit)? = null

    fun forget() { pending = null }

    /** [readings] are the recogniser's guesses, best first. The first one that makes sense wins. */
    suspend fun handle(readings: List<String>, place: Boolean = false): Answer {
        val all = readings.map { it to Orders.all(it) }
        // "Open geo savan" makes sense too, but the reading with an app that is really there is the better one.
        val (said, orders) = all.firstOrNull { (_, o) -> o.none { it is Order.Unknown || it is Order.Open && app(it.app) == null } } ?: all.firstOrNull { (_, o) -> o.none { it is Order.Unknown } } ?: all.firstOrNull() ?: return Answer("I didn't hear anything")
        // Asked "where to?", a bare name is the answer.
        if (place && orders.singleOrNull() is Order.Unknown && said.isNotBlank()) return go(said.trim())
        if (orders.none { it == Order.Yes || it == Order.No }) pending = null
        // An app's name alone, or "open JioSaavn and play Kesariya".
        if (orders.singleOrNull() is Order.Unknown) readings.firstNotNullOfOrNull { r -> k.allApps.firstOrNull { named(r, it) >= 0.9 } }?.let { k.launch(it); return Answer.None }
        (orders.firstOrNull() as? Order.Open)?.let { o -> (orders.getOrNull(1) as? Order.Play)?.let { p -> musicApp(o.app)?.let { return play(p.what, it) } } }
        val answers = orders.map { run(it) }
        if (answers.size == 1) return answers[0]
        return Answer(answers.flatMap { it.lines }, answers.any { it.aloud }, answers.flatMap { it.picks }, answers.last().asks, answers.last().asksPlace)
    }

    private suspend fun run(o: Order): Answer = when (o) {
        is Order.Play -> play(o.what)
        Order.PlayTop -> k.songs().firstOrNull()?.let { k.playSong(it); Answer("Playing ${it.shortTitle}") } ?: Answer("Dashscape doesn't know your favourites yet. Play some music first.")
        Order.PinSong -> if (k.pinCurrent()) Answer("Pinned to your songs") else Answer("Nothing is playing")
        Order.Pause -> { k.pauseMusic(); Answer("Paused") }
        Order.Resume -> { k.resumeMusic(); Answer("Playing") }
        Order.NextSong -> { k.mediaNext(); Answer("Next song") }
        Order.LastSong -> { k.mediaPrevious(); Answer("Previous song") }
        is Order.Volume -> { k.setVolume(o.level / 100f); Answer("Volume ${o.level}%") }
        is Order.Louder -> { val v = (k.volume() + if (o.up) 0.15f else -0.15f).coerceIn(0f, 1f); k.setVolume(v); Answer("Volume ${(v * 100).roundToInt()}%") }
        Order.Mute -> { k.toggleMute(); Answer("Done") }
        is Order.Brighter -> { val b = (k.brightness() + if (o.up) 0.2f else -0.2f).coerceIn(0.04f, 1f); k.setBrightness(b); Answer("Brightness ${(b * 100).roundToInt()}%") }
        is Order.Look -> { k.setThemeMode(when (o.night) { true -> ThemeMode.Night; false -> ThemeMode.Day; null -> ThemeMode.Auto }); Answer(when (o.night) { true -> "Night look"; false -> "Day look"; null -> "The look follows the sun" }) }

        is Order.Go -> go(o.where)
        is Order.Via -> when {
            k.trek() is Trek.Going || k.trek() is Trek.Ready -> { k.addStop(known(o.where) ?: Place(cap(o.where), o.where)); Answer("Adding a stop at ${cap(o.where)}") }
            k.nextTurn() != null -> Answer("Stops only work with Dashscape's own map", aloud = true)
            else -> go(o.where)
        }
        is Order.Near -> { k.nearby(o.tag); Answer("Here is what's near you") }
        Order.StartRoute -> if (k.trek() is Trek.Ready) { k.startTrek(); Answer("Let's go") } else Answer("Where to?", aloud = true, asks = true, asksPlace = true)
        Order.EndRoute -> when {
            k.trek() !is Trek.Idle -> { k.stopTrek(); Answer("Navigation stopped") }
            k.nextTurn() != null -> if (k.stopOutside()) Answer("Navigation stopped") else { k.openNavigation(); Answer("Stop it in your navigation app") }
            else -> Answer("No navigation is running")
        }
        is Order.Tolls -> if (k.config.navApp != null) Answer("Tolls are set in your navigation app", aloud = true) else { k.avoidTolls(o.avoid); Answer(if (o.avoid) "Avoiding tolls" else "Tolls are fine again") }
        Order.Park -> { val live = k.drive().let { it.speedMps != null && it.lat != null }; k.parkHere(); Answer(if (live) "Parking spot saved" else "Dashscape can't tell where you are yet", aloud = true) }
        Order.FindCar -> k.config.parked?.let { k.goNow(it); Answer("Taking you to your car") } ?: Answer("No parking spot is saved", aloud = true)

        is Order.Call -> call(o.who)
        Order.Answer -> if (k.call()?.ringing == true) { k.answer(); Answer.None } else Answer("Nobody is calling")
        Order.HangUp -> if (k.call() != null) { k.hangUp(); Answer.None } else Answer("There is no call right now")
        Order.ReadOut -> read()
        is Order.Reply -> k.messages().firstOrNull { it.reply != null }?.let { m -> confirm("Send \"${o.text}\" to ${m.from}?") { k.reply(m, o.text) } } ?: Answer("There is no message to reply to", aloud = true)
        is Order.Write -> write(o)
        is Order.ShareArrival -> k.reaching()?.let { (time, where) -> send(o.who, Reach.arriving(where, time)) { k.shareArrival() } } ?: Answer("Start navigation first, then Dashscape knows when you arrive", aloud = true)
        is Order.ShareSpot -> k.drive().let { d -> if (d.lat == null || d.lon == null) Answer("Dashscape can't tell where you are yet", aloud = true) else send(o.who, Reach.here(d.lat, d.lon)) { k.share(Reach.here(d.lat, d.lon)) } }
        Order.Sos -> { k.sos(); Answer.None }

        is Order.Show -> {
            when (o.room) {
                Room.Map -> k.show(Space.Map); Room.Music -> k.show(Space.Music); Room.Phone -> k.show(Space.Phone); Room.Board -> k.show(Space.Board); Room.Apps -> k.show(Space.Apps)
                Room.Settings -> k.openSettings(null); Room.Car -> k.openSettings(SettingsPage.Car); Room.Engine -> k.openEngine()
            }
            Answer.None
        }
        is Order.Open -> app(o.app)?.let { k.launch(it); Answer.None } ?: Answer("There is no app called ${o.app}", aloud = true)
        is Order.Tell -> tell(o.fact)
        is Order.Paper -> {
            val now = System.currentTimeMillis()
            k.config.papers.filter { o.kind == null || it.kind == o.kind }.minByOrNull { it.until }?.let { Answer(Papers.say(it, now), aloud = true) }
                ?: Answer("That date isn't saved yet", aloud = true, picks = listOf(Pick("Add it") { k.openSettings(SettingsPage.Car) }))
        }
        Order.Front -> { k.show(k.config.openOn); Answer.None }
        is Order.Filled -> {
            val f = Fill(System.currentTimeMillis(), o.cost, o.litres, full = o.full)
            k.logFuel(f)
            Answer("Fuel saved", aloud = true, picks = listOf(Pick("Undo") { k.unlogFuel(f) }, Pick("Open My car") { k.openSettings(SettingsPage.Car) }))
        }
        is Order.Driver -> {
            val i = Alike.find(o.name, k.config.drivers.indices.toList()) { k.config.drivers[it].name }
            when {
                k.config.drivers.isEmpty() -> Answer("Only one driver is set up", aloud = true, picks = listOf(Pick("Add a driver") { k.editDrivers() }))
                i == null -> Answer("There is no driver called ${o.name}", aloud = true)
                else -> { k.useDriver(i); Answer("Hello ${k.config.drivers[i].name}", aloud = true) }
            }
        }
        Order.Yes -> pending?.let { pending = null; it(); Answer("Done") } ?: Answer("There is nothing to confirm")
        Order.No -> { pending = null; Answer("Okay, cancelled") }
        Order.Hints -> Answer(HINTS.take(4).map { Words.tr(it) })
        is Order.Unknown -> if (o.text.isBlank()) Answer("I didn't hear anything") else Answer(
            "I didn't understand that", aloud = true, picks = listOf(Pick("Find it on the map") { k.goNow(Place(cap(o.text), o.text)) }, Pick("Play it") { k.playWords(o.text) }),
        )
    }

    private fun play(said: String, asked: AppInfo? = null): Answer {
        // "Play JioSaavn" means the app, and "play Kesariya on JioSaavn" names both.
        if (asked == null) k.musicApps.firstOrNull { named(said, it) >= 0.9 }?.let { k.launch(it); return Answer.None }
        val both = if (asked != null) null else ON.find(said)?.let { m -> musicApp(m.groupValues[2])?.let { m.groupValues[1] to it } } ?: AT.find(said)?.let { m -> musicApp(m.groupValues[1])?.let { m.groupValues[2] to it } }
        // An app that isn't here is still no part of the song's name.
        val what = both?.first ?: ON.find(said)?.takeIf { it.groupValues[2].lowercase() in APPS }?.groupValues?.get(1) ?: said
        val on = asked?.pkg ?: both?.second?.pkg
        val known = Alike.find(what, k.songs().filter { it.pkg == (on ?: k.playerInUse ?: it.pkg) }) { it.shortTitle }
        if (known != null) { k.playSong(known); return Answer("Playing ${known.shortTitle}") }
        return if (k.playWords(what, on)) Answer("Looking for ${cap(what)}") else Answer("There is no music app on this unit", aloud = true)
    }

    private fun named(said: String, app: AppInfo): Double = maxOf(Alike.score(said, app.label), if (NICK[app.pkg].orEmpty().any { Alike.sound(it) == Alike.sound(said) }) 1.0 else 0.0)
    private fun best(said: String, all: List<AppInfo>) = all.map { it to named(said, it) }.filter { it.second >= 0.76 }.maxByOrNull { it.second }?.first
    private fun app(said: String) = best(said, k.allApps)
    private fun musicApp(said: String) = best(said, k.musicApps)

    /** A saved place, the parked car, or a recent place with exactly that name. */
    private fun known(where: String): Place? =
        Alike.find(where, k.config.places.filter { it.isSet }) { it.name } ?: k.config.recent.firstOrNull { Alike.score(where, it.name) >= 0.97 }

    private suspend fun go(where: String): Answer {
        known(where)?.let { k.goNow(it); return Answer("Taking you to ${Words.name(it.name)}") }
        for (name in listOf("Home", "Work")) if (Alike.score(where, name) >= 0.95) return Answer("$name isn't saved yet", aloud = true, picks = listOf(Pick("Add it") { k.editPlaces() }))
        // Another navigation app has the better search, so it gets the words as they were said.
        if (k.config.navApp != null) { k.goNow(Place(cap(where), where)); return Answer("Taking you to ${cap(where)}") }
        val found = k.search(where) ?: return Answer("Couldn't search. Check your internet connection.", aloud = true)
        val best = found.firstOrNull() ?: return Answer("I can't find ${cap(where)}", aloud = true)
        k.goNow(best.place)
        val others = found.drop(1).filter { it.place.name != best.place.name || it.detail != best.detail }.take(2)
        return Answer(listOf("Taking you to ${best.place.name}") + listOfNotNull(best.detail.ifBlank { null }), picks = others.map { f -> Pick(listOf(f.place.name, f.detail).filter(String::isNotBlank).joinToString(", "), plain = true) { k.goNow(f.place) } })
    }

    private fun person(who: String): Person? = Alike.find(who, k.config.people.filter { it.isSet }) { it.name }

    private fun call(who: String): Answer {
        val number = who.filter { it.isDigit() || it == '+' }
        if (number in Comms.EMERGENCY) { k.sos(); return Answer.None }
        if (number.length >= 5 && who.none { it.isLetter() }) { k.ring(number); return Answer("Calling $who") }
        val p = person(who) ?: return Answer("$who isn't in your people yet", aloud = true, picks = listOf(Pick("Add people") { k.editPeople() }))
        k.ring(p.number)
        return Answer(if (k.config.callNow) "Calling ${p.name}" else "Press call to ring ${p.name}", aloud = !k.config.callNow)
    }

    private fun read(): Answer {
        val list = k.messages().take(3)
        if (list.isEmpty()) return Answer(if (BuildConfig.LIGHT) "The light Dashscape can't show messages" else "No new messages", aloud = true)
        k.show(Space.Phone)
        return Answer(list.map { "${it.from} says: ${it.text}" }, aloud = true)
    }

    private fun confirm(question: String, yes: () -> Unit): Answer {
        pending = yes
        return Answer(question, aloud = true, picks = listOf(Pick("Send") { pending = null; yes() }, Pick("Cancel") { pending = null }), asks = true)
    }

    private fun write(o: Order.Write): Answer {
        // An open chat can be answered from here. Anyone else gets the text ready in WhatsApp.
        val open = k.messages().filter { it.reply != null }.let { l -> Alike.find(o.who, l) { it.from } }
        if (open != null) return confirm("Send \"${o.text}\" to ${open.from}?") { k.reply(open, o.text) }
        return send(o.who, o.text) { }
    }

    private fun send(who: String?, text: String, anyone: () -> Unit): Answer {
        if (who == null) { anyone(); return Answer.None }
        val p = person(who) ?: return Answer("$who isn't in your people yet", aloud = true, picks = listOf(Pick("Add people") { k.editPeople() }, Pick("Send to someone else") { k.share(text) }))
        k.write(p, text)
        return Answer("Press send to share it with ${p.name}", aloud = true)
    }

    private fun tell(f: Fact): Answer {
        val c = k.config
        fun far(m: Double) = Guide.shown(m, c.speedUnit).let { (v, u) -> "$v $u" }
        val trips = k.trips()
        return Answer(when (f) {
            Fact.Time -> "It's ${k.clockTime(System.currentTimeMillis())}"
            Fact.Weather -> k.weather()?.takeIf { c.weatherEnabled }?.let { w ->
                val rain = w.hours.firstOrNull { it.rainChance >= 50 }
                return Answer(listOf("It's ${c.temp(w.tempC)}, ${w.sky.label}", if (rain != null) "Rain is likely around ${rain.hour}:00" else "High ${c.temp(w.highC)}, low ${c.temp(w.lowC)}"), aloud = true)
            } ?: "Turn on the weather in Settings first"
            Fact.Arrival -> k.reaching()?.let { (time, _) ->
                val left = (k.trek() as? Trek.Going)?.progress?.left ?: return Answer("You arrive at $time", aloud = true)
                "You arrive at $time, ${far(left)} to go"
            } ?: "No navigation is running"
            Fact.Today -> "You drove ${far(CarBook.sum(trips, CarBook.startOfDay(System.currentTimeMillis())).meters)} today"
            Fact.Song -> k.now().takeIf { it.hasTrack }?.let { if (it.artist.isBlank()) "This is ${it.title}" else "This is ${it.title} by ${it.artist}" } ?: "Nothing is playing"
            Fact.Mileage -> CarBook.mileage(c.fills, trips).firstOrNull()?.let { "${"%.1f".format(it.kmPerLitre)} km per litre" } ?: "Save two full tanks in My car, then Dashscape can tell you"
            Fact.Service -> CarBook.due(c.service, CarBook.odometer(c.odo, trips))?.let { d ->
                val days = ((d.at - System.currentTimeMillis()) / CarBook.DAY).toInt()
                if (d.km <= 0 || days <= 0) "The service is due now" else if (d.km == Int.MAX_VALUE) "The service is due in $days days" else "The service is due in ${d.km} km or $days days"
            } ?: "Set the last service in My car first"
            Fact.Limit -> c.posted(k.road())?.let { "The limit here is $it ${c.speedUnit.label}" } ?: if (c.roadLimits) "The limit of this road isn't on the map" else "Turn on speed limits in Settings first"
            Fact.Tag -> c.tag?.let { "Your FASTag has ${CarBook.currency()}${it.balance.roundToInt()}" } ?: "Enter your FASTag balance in My car first"
            Fact.Health -> k.health().let { h ->
                val codes = h.codes
                when {
                    c.adapter == null && !k.hasEngine -> "Connect a car reader in My car first"
                    h.link == LinkState.On && h.demo -> "CarReadout is showing its demo car"
                    h.link != LinkState.On -> "The car reader doesn't answer"
                    codes == null -> "The car hasn't said anything yet"
                    codes.isEmpty() -> return Answer(listOfNotNull("No problems found", h.coolant?.let { "The engine is at ${c.temp(it.toFloat())}" }, h.volts?.let { "The battery has ${"%.1f".format(it)} V" }), aloud = true)
                    else -> return Answer(codes.take(2).map { "$it: ${Words.tr(h.words[it] ?: Obd.meaning(it))}" }, aloud = true)
                }
            }
            Fact.Speed -> k.drive().speedMps?.let { "${c.toDisplaySpeed(it).roundToInt()} ${c.speedUnit.label}" } ?: "There is no speed without GPS"
        }, aloud = true)
    }

    private fun cap(s: String) = s.trim().replaceFirstChar(Char::uppercase)

    companion object {
        private val ON = Regex("^(.+) (?:on|in|from|using|with|pe|par|mein|me|se|पर|पे|में|से) (.+?)(?: app| ऐप)?$", RegexOption.IGNORE_CASE)
        private val AT = Regex("^(.+?)(?: app| ऐप)? (?:pe|par|mein|me|se|पर|पे|में|से) (.+)$", RegexOption.IGNORE_CASE)
        private val APPS = setOf("spotify", "youtube music", "youtube", "jiosaavn", "jio saavn", "saavn", "gaana", "wynk")
        /** What the recogniser makes of names it doesn't know. */
        private val NICK = mapOf(
            "com.jio.media.jiobeats" to listOf("saavn", "savan", "sawan", "jio savan", "jio sawan", "geo savan", "geo sawan", "geo saavn", "jio seven", "jio 7", "geo seven", "jio music", "जियो सावन", "सावन"),
            "com.google.android.apps.youtube.music" to listOf("yt music", "you tube music"),
        )

        /** Shown while Dashscape listens and in Settings. */
        val HINTS = listOf(
            "Take me home", "Play Kesariya", "Call Mum", "Find a petrol pump", "Tell Mum when I'll reach", "Next song and volume 60", "Read my messages",
            "Reply I'm on my way", "Where is my car?", "Add a stop at Lulu Mall", "Petrol 1000 rupees, 10 litres", "What's the weather like?", "Open YouTube", "Stop navigation",
        )
    }
}
