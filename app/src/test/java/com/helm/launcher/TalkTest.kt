package com.helm.launcher

import com.helm.launcher.data.PaperKind
import com.helm.launcher.talk.Alike
import com.helm.launcher.talk.Fact
import com.helm.launcher.talk.Order
import com.helm.launcher.talk.Order.*
import com.helm.launcher.talk.Orders
import com.helm.launcher.talk.Room
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TalkTest {
    /** Every line is checked before the test fails, so one run shows all that is misunderstood. */
    private fun check(vararg lines: Pair<String, Any>) {
        val wrong = lines.mapNotNull { (said, want) ->
            val got = Orders.all(said)
            val expected = if (want is List<*>) want else listOf(want)
            if (got == expected) null else "\"$said\" gave $got, not $expected"
        }
        assertTrue(wrong.joinToString("\n", "\n"), wrong.isEmpty())
    }

    @Test fun music() = check(
        "play Sindoor Se" to Play("Sindoor Se"), "Hey Dashscape, please play Kesariya." to Play("Kesariya"), "Play some songs by Arijit Singh" to Play("Arijit Singh"),
        "play the song Tum Hi Ho on Spotify" to Play("Tum Hi Ho on Spotify"), "Sindoor Se bajao" to Play("Sindoor Se"), "Kesariya gana chalao" to Play("Kesariya"), "Arijit Singh ke gane lagao" to Play("Arijit Singh"),
        "सिंदूर से चलाओ" to Play("सिंदूर से"), "केसरिया गाना बजाओ" to Play("केसरिया"), "अरिजीत सिंह के गाने सुनाओ" to Play("अरिजीत सिंह"),
        "next song" to NextSong, "skip" to NextSong, "skip this song" to NextSong, "agla gana" to NextSong, "अगला गाना लगाओ" to NextSong, "gana badlo" to NextSong,
        "previous song" to LastSong, "pichla gana chalao" to LastSong, "पिछला गाना" to LastSong,
        "pause" to Pause, "stop the music" to Pause, "gana band karo" to Pause, "गाना बंद करो" to Pause, "stop" to Pause,
        "play" to Resume, "play music" to Resume, "gaana chalao" to Resume, "गाना चलाओ" to Resume, "koi gana bajao" to Resume,
        "play my favourites" to PlayTop, "play my favorite songs" to PlayTop, "pin this song" to PinSong, "play rock and roll" to Play("rock and roll"),
        "AC chalao" to Unknown("AC chalao"), "एसी चलाओ" to Unknown("एसी चलाओ"),
    )

    @Test fun road() = check(
        "take me home" to Go("home"), "navigate to Hazratganj" to Go("Hazratganj"), "Let's go to Phoenix Mall" to Go("Phoenix Mall"), "directions to Charbagh railway station" to Go("Charbagh railway station"),
        "ghar chalo" to Go("ghar"), "ghar le chalo" to Go("ghar"), "mujhe Kanpur jana hai" to Go("Kanpur"), "Hazratganj ka rasta dikhao" to Go("Hazratganj"),
        "घर ले चलो" to Go("घर"), "मुझे कानपुर जाना है" to Go("कानपुर"), "हज़रतगंज का रास्ता दिखाओ" to Go("हज़रतगंज"),
        "find a petrol pump" to Near("amenity:fuel"), "petrol pump near me" to Near("amenity:fuel"), "पास का पेट्रोल पंप" to Near("amenity:fuel"), "petrol pump kahan hai" to Near("amenity:fuel"), "nearest hospital" to Near("amenity:hospital"),
        "parking" to Near("amenity:parking"), "I need an ATM" to Near("amenity:atm"), "खाना चाहिए" to Near("amenity:restaurant"),
        "add a stop at Lulu Mall" to Via("Lulu Mall"), "Lulu Mall par ruko" to Via("Lulu Mall"), "लुलु मॉल पर रुको" to Via("लुलु मॉल"),
        "avoid tolls" to Tolls(true), "toll mat lo" to Tolls(true), "टोल से बचो" to Tolls(true), "stop navigation" to EndRoute, "नेविगेशन बंद करो" to EndRoute, "start" to StartRoute, "chalo" to StartRoute,
        "where is my car" to FindCar, "meri gaadi kahan hai" to FindCar, "मेरी गाड़ी कहाँ है" to FindCar, "take me to my car" to FindCar, "remember where I parked" to Park, "I parked here" to Park, "save this parking spot" to Park,
    )

    @Test fun people() = check(
        "call Mum" to Call("Mum"), "Call Ravi Mehta please" to Call("Ravi Mehta"), "mummy ko call karo" to Call("mummy"), "Ravi ko phone lagao" to Call("Ravi"), "मम्मी को कॉल करो" to Call("मम्मी"), "रवि को फ़ोन लगाओ" to Call("रवि"), "call 98765 43210" to Call("98765 43210"),
        "answer" to Answer, "pick up the phone" to Answer, "phone uthao" to Answer, "फ़ोन उठाओ" to Answer, "hang up" to HangUp, "cut the call" to HangUp, "phone kaat do" to HangUp, "फोन काट दो" to HangUp,
        "read my messages" to ReadOut, "message padho" to ReadOut, "मैसेज पढ़ो" to ReadOut,
        "reply I'm on my way" to Reply("I'm on my way"), "reply that I'll be late and hungry" to Reply("I'll be late and hungry"), "जवाब दो मैं आ रहा हूँ" to Reply("मैं आ रहा हूँ"),
        "tell Ravi that I'm running late" to Write("Ravi", "I'm running late"), "message Mum I'll call you later" to Write("Mum", "I'll call you later"), "send a message to Ravi Mehta saying start without me" to Write("Ravi Mehta", "start without me"),
        "Ravi ko message karo ki main aa raha hu" to Write("Ravi", "main aa raha hu"), "रवि को मैसेज करो कि मैं आ रहा हूँ" to Write("रवि", "मैं आ रहा हूँ"),
        "share my arrival time with Mum" to ShareArrival("Mum"), "tell Mum when I will reach" to ShareArrival("Mum"), "send my ETA" to ShareArrival(null), "share my location with Ravi" to ShareSpot("Ravi"),
        "sos" to Sos, "emergency" to Sos, "call the police" to Sos, "call 112" to Sos, "मदद करो" to Sos, "yes" to Yes, "haan bhej do" to Unknown("haan bhej do"), "भेज दो" to Yes, "no" to No, "नहीं" to No,
        "call Mum and Dad" to Call("Mum and Dad"),
    )

    @Test fun carAndScreen() = check(
        "volume up" to Louder(true), "turn it down" to Louder(false), "awaaz badhao" to Louder(true), "आवाज़ कम करो" to Louder(false), "set the volume to 40%" to Volume(40), "volume 60" to Volume(60), "mute" to Mute,
        "night mode" to Look(true), "switch to day theme" to Look(false), "brightness kam karo" to Brighter(false),
        "open YouTube" to Open("YouTube"), "youtube kholo" to Open("youtube"), "यूट्यूब खोलो" to Open("यूट्यूब"), "open music" to Show(Room.Music), "show the map" to Show(Room.Map), "settings kholo" to Show(Room.Settings), "show my trips" to Show(Room.Car),
        "what time is it" to Tell(Fact.Time), "kitne baje hain" to Tell(Fact.Time), "what's the weather like" to Tell(Fact.Weather), "मौसम कैसा है" to Tell(Fact.Weather), "will it rain today" to Tell(Fact.Weather),
        "when will I reach" to Tell(Fact.Arrival), "how long until we arrive" to Tell(Fact.Arrival), "kab pahunchenge" to Tell(Fact.Arrival), "कब पहुँचेंगे" to Tell(Fact.Arrival), "aur kitni door hai" to Unknown("aur kitni door hai"), "kitni door hai" to Tell(Fact.Arrival),
        "how far did I drive today" to Tell(Fact.Today), "aaj kitna chala" to Tell(Fact.Today), "what song is this" to Tell(Fact.Song), "ye kaun sa gana hai" to Tell(Fact.Song), "what's my mileage" to Tell(Fact.Mileage), "when is the service due" to Tell(Fact.Service),
        "I filled petrol for 1,000 rupees, 9.6 litres" to Filled(1000.0, 9.6), "petrol ₹500" to Filled(500.0, 0.0), "पेट्रोल 1000 रुपये 10 लीटर" to Filled(1000.0, 10.0),
        "switch driver to Asha" to Driver("Asha"), "Asha is driving" to Driver("Asha"), "what can I say" to Hints,
    )

    @Test fun comingBack() = check(
        "go back to Dashscape" to Front, "Hey Dashscape, come back" to Front, "open Dashscape" to Front, "Dashscape kholo" to Front, "wapas aao" to Front, "वापस आओ" to Front, "back" to Front, "hey helm open spotify" to Open("spotify"), "open the launcher" to Front,
    )

    @Test fun carAndPapers() = check(
        "what's the speed limit" to Tell(Fact.Limit), "speed limit here" to Tell(Fact.Limit), "speed limit kya hai" to Tell(Fact.Limit), "यहाँ की स्पीड लिमिट क्या है" to Tell(Fact.Limit), "how fast am I going" to Tell(Fact.Speed),
        "FASTag balance" to Tell(Fact.Tag), "what's my FASTag balance" to Tell(Fact.Tag), "fastag mein kitna bacha hai" to Tell(Fact.Tag), "फास्टैग में कितना बैलेंस है" to Unknown("फास्टैग में कितना बैलेंस है"), "फास्टैग का बैलेंस कितना है" to Tell(Fact.Tag),
        "is my car okay" to Tell(Fact.Health), "check the engine" to Tell(Fact.Health), "gaadi theek hai" to Tell(Fact.Health), "गाड़ी ठीक है क्या" to Tell(Fact.Health),
        "when does my insurance expire" to Paper(PaperKind.Insurance), "insurance kab khatam hoga" to Paper(PaperKind.Insurance), "PUC kab tak hai" to Paper(PaperKind.Puc), "when is my driving licence due" to Paper(PaperKind.Licence), "बीमा कब खत्म होगा" to Paper(PaperKind.Insurance), "when do my papers expire" to Paper(null),
        "play Insurance" to Play("Insurance"), "call insurance office" to Call("insurance office"),
    )

    @Test fun severalAtOnce() = check(
        "play Sindoor Se and take me home" to listOf(Play("Sindoor Se"), Go("home")), "take me home and then call Mum" to listOf(Go("home"), Call("Mum")),
        "ghar chalo aur gana bajao" to listOf(Go("ghar"), Resume), "घर चलो और आवाज़ बढ़ाओ" to listOf(Go("घर"), Louder(true)), "avoid tolls, take me to Kanpur and volume 50" to listOf(Unknown("avoid tolls take me to Kanpur and volume 50")),
        "mute and night mode and next song" to listOf(Mute, Look(true), NextSong),
    )

    @Test fun nothingIsMadeUp() = check(
        "Hazratganj" to Unknown("Hazratganj"), "tell me a joke" to Unknown("tell me a joke"), "the quick brown fox" to Unknown("the quick brown fox"), "" to Unknown(""), "..." to Unknown("..."),
    )

    @Test fun namesByEar() {
        val people = listOf("Mum", "Ravi Mehta", "Priya", "Papa", "Office", "Dr. Sharma")
        fun who(said: String) = Alike.find(said, people) { it }
        assertEquals("Mum", who("mummy")); assertEquals("Mum", who("मम्मी")); assertEquals("Mum", who("माँ")); assertEquals("Papa", who("पापा")); assertEquals("Papa", who("dad"))
        assertEquals("Ravi Mehta", who("ravi")); assertEquals("Ravi Mehta", who("रवि मेहता")); assertEquals("Ravi Mehta", who("Ravi Mehtha")); assertEquals("Priya", who("प्रिया")); assertEquals("Dr. Sharma", who("dr sharma")); assertEquals("Dr. Sharma", who("शर्मा"))
        assertNull(who("Karan")); assertNull(who("Rahul")); assertNull(who("pizza"))
        val apps = listOf("Spotify", "YouTube", "YouTube Music", "WhatsApp", "Maps", "Camera")
        fun app(said: String) = Alike.find(said, apps) { it }
        assertEquals("YouTube", app("you tube")); assertEquals("YouTube", app("यूट्यूब")); assertEquals("YouTube Music", app("youtube music")); assertEquals("WhatsApp", app("whats app")); assertEquals("WhatsApp", app("व्हाट्सएप")); assertEquals("Spotify", app("स्पॉटिफाई")); assertNull(app("calculator"))
    }
}
