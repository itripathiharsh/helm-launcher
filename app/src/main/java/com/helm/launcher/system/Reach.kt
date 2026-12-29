package com.helm.launcher.system

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.helm.launcher.data.Person
import com.helm.launcher.data.Words
import java.util.Locale
import java.util.TimeZone

/** Messages Dashscape writes and the driver sends: the text is ready, and the last tap is always theirs. */
object Reach {
    private val whatsapp = listOf("com.whatsapp", "com.whatsapp.w4b")

    /** The number as WhatsApp wants it: country first, digits only. Null when that can't be told. */
    fun international(number: String, region: String): String? {
        val plain = number.trim()
        val digits = plain.filter(Char::isDigit)
        if (plain.startsWith("+")) return digits.takeIf { it.length in 8..15 }
        if (plain.startsWith("00")) return digits.drop(2).takeIf { it.length in 8..15 }
        // Indian numbers are written with a zero, with 91, or with neither.
        if (region == "IN") return when { digits.length == 10 -> "91$digits"; digits.length == 11 && digits[0] == '0' -> "91" + digits.drop(1); digits.length == 12 && digits.startsWith("91") -> digits; else -> null }
        return runCatching { PhoneNumberUtils.formatNumberToE164(plain, region) }.getOrNull()?.drop(1)
    }

    fun region(context: Context): String = when {
        TimeZone.getDefault().id.let { it == "Asia/Kolkata" || it == "Asia/Calcutta" } -> "IN"
        else -> runCatching { context.getSystemService(TelephonyManager::class.java)?.networkCountryIso }.getOrNull()?.takeIf { it.length == 2 }?.uppercase(Locale.ROOT) ?: Locale.getDefault().country
    }

    /** Opens a chat with [person] in WhatsApp with [text] filled in, or an SMS where there is no WhatsApp. */
    fun write(context: Context, apps: AppsRepo, person: Person, text: String): Boolean {
        val number = international(person.number, region(context))
        if (number != null) for (p in whatsapp) {
            if (apps.start(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$number?text=${Uri.encode(text)}")).setPackage(p))) return true
        }
        return apps.start(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", person.number, null)).putExtra("sms_body", text)) || share(apps, text)
    }

    fun share(apps: AppsRepo, text: String): Boolean =
        apps.start(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), Words.tr("Send with")))

    fun arriving(where: String?, time: String): String {
        val place = where?.trim()?.takeIf { it.isNotEmpty() }
        return if (Words.hindi) "$time बजे तक ${place?.let(Words::name) ?: "वहाँ"} पहुँचने की उम्मीद है।"
        else "I should ${if (place == "Home") "be home" else if (place == "Work") "be at work" else if (place != null) "reach $place" else "be there"} at $time."
    }

    fun here(lat: Double, lon: Double): String =
        (if (Words.hindi) "मैं यहाँ हूँ: " else "I'm here: ") + String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", lat, lon)

    private val clock = Regex("""(?<![\d:])(?:[01]?\d|2[0-3]):[0-5]\d(?:\s?[AaPp]\.?\s?[Mm]\.?)?(?![\d:])""")

    /** The arrival time in another app's notification: the only clock time those carry. */
    fun arrivalIn(turn: NextTurn): String? = listOf(turn.summary, turn.detail, turn.headline).firstNotNullOfOrNull { clock.find(it)?.value?.trim() }
}
