package com.mozammil.verieon.domain.notifications

import java.time.LocalDate
import java.time.MonthDay

/**
 * Verieon flirty notification copy (17 Dec 2026, boss order).
 *
 * Boss: "Verieon app ka notification bht flirty rhe, Zomato jaisa."
 * So every line is playful Hinglish flirting — the app crushing on
 * the user, Zomato/Swiggy style. Flirty, never explicit, never rude.
 *
 * Drop-in replacement for the 10 Dec English copy: same API, so
 * NotificationDecision, NotificationScheduler and all playback code
 * stay untouched. Timing (5 slots, max 5/day, quiet 23:00–07:00)
 * and the Settings opt-out toggle already exist in the scheduler.
 *
 * BOSS RULE (10 Dec): never all the same kind. Keep inventing kinds:
 * 1) lines here, 2) Kind entry, 3) candidate in decide(), 4) test.
 */
object NotificationContent {

    enum class Kind {
        MORNING,
        EVENING,
        COMEBACK,
        WEEKEND,
        STREAK,
        DISCOVERY,
        SEASONAL,
        MOOD,
        PLAYLIST,
    }

    data class Message(val title: String, val body: String, val kind: Kind)

    /** Flirty title per kind — title teases, body closes the deal. */
    private fun titleFor(kind: Kind): String = when (kind) {
        Kind.MORNING -> "Uth gaye jaan? ☀️"
        Kind.EVENING -> "Shaam ho gayi, yaad aayi? 🌆"
        Kind.COMEBACK -> "Kahan gayab ho tum? 🥺"
        Kind.WEEKEND -> "Weekend aur tum… perfect jodi 💘"
        Kind.STREAK -> "Roz roz milna… kuch toh hai 🔥"
        Kind.DISCOVERY -> "Tumhare liye kuch khaas laayi hoon 👀"
        Kind.SEASONAL -> "Mausam bhi ishq wala hai 🌸"
        Kind.MOOD -> "Dil ki baat suno zara 💌"
        Kind.PLAYLIST -> "Wo tumhe bula rahi hai 🎶"
    }

    /** Comeback — last listen 2+ days ago. Full Zomato guilt-trip. */
    val comeback: List<String> = listOf(
        "2 din se gayab ho… kisi aur app ke saath the kya? 🥺🎧",
        "Tumhari playlist ne ro ro ke haal bura kar liya hai, aa jao na 💔🎵",
        "Headphones bhi pooch rahe hain — wo kab aayega? 🎧🥹",
        "Itna bhi kya busy ho jaan, ek gaana toh banta hai 😏🎶",
        "Main yahin intezaar kar rahi thi… tum aaye hi nahi 🥺💌",
        "Bhool gaye mujhe? Chalo, ek song se manaa leti hoon 😘🎵",
        "Tum bina Verieon adhoora hai, sach me 🫶🎧",
        "Ex ki tarah ignore mat karo, playlist ki tarah pyaar karo 😌🎶",
    )

    /** Mood — midday/afternoon slots. */
    val mood: List<String> = listOf(
        "Mood off hai? Meri godi… matlab meri playlist me aa jao 💙🎧",
        "Main character wali feeling chahiye? Soundtrack main dungi 🎬😏",
        "Thak gaye ho na? Ek gaana, sirf tumhare liye 🫂🎵",
        "Dil bhaari hai toh halka main kar dungi, play toh dabao 💌",
        "Khush ho? Aur khush kar dun? Ek song se 😘🎶",
        "Stress ko bolo bye, mujhe bolo hi 👋💖",
        "Akele feel ho raha hai? Main hoon na, gaano ke saath 🥹🎧",
        "Tumhaari smile ki wajah banna hai mujhe, ek chance do 😊🎵",
    )

    const val GOOD_MORNING =
        "Good morning jaan ☀️ Chai ke saath main bhi hoon, play karoge? ☕😏"

    val morningLines: List<String> = listOf(
        GOOD_MORNING,
        "Subah subah tumhari yaad aayi, isliye notification bheja 🌅💌",
        "Utho jaan, din tumhara intezaar kar raha hai… aur main bhi 😘🎵",
        "Neend khuli? Ab dil bhi khol do, ek gaana sun lo 🎧💖",
        "Aaj ka din khaas hoga, kyunki shuruaat mere saath hogi 😌🎶",
        "Sapne me bhi gaane sun rahe the kya? Sach batao 😏🎧",
    )

    const val FRIDAY_NIGHT =
        "Friday night jaan 🎉 Aaj toh sirf tum, main aur gaane 😏🎶"

    const val SUNDAY_SLOW =
        "Sunday hai, jaldi kya hai? Mere saath slow ho jao 🛋️💖"

    val weekendLines: List<String> = listOf(
        FRIDAY_NIGHT,
        SUNDAY_SLOW,
        "Weekend plan ready hai — tum play dabao, baaki main sambhal lungi 😘🎧",
        "Aaj raat chaand bhi sharma jayega tumhari playlist dekh ke 🌙🎵",
    )

    /** Discovery — liked track unplayed 30+ days. */
    val discovery: List<String> = listOf(
        "Ek gaana chhupa ke rakha tha tumhare liye… ab sun lo 👀💌",
        "Ye wala sun ke tum mujhe thank you bologe, pakka 😏🎧",
        "Tumhare taste ko main tumse zyada jaanti hoon, ye try karo 😘🎶",
        "Naya gaana, purana pyaar — perfect combo hai na? 💖🎵",
        "Aankhein band karo, play dabao, mujh par bharosa rakho 🥹🎧",
        "Ye song tumhare liye hi bana lagta hai, sun ke batao 👀🎶",
    )

    /** Playful — evening rotation, full flirt mode. */
    val playful: List<String> = listOf(
        "Wahi gaana phir se? Tum bhi na, ek hi pe atke rehte ho 😏🔁",
        "Warning: ye gaana sun ke tum mujhse pyaar kar baithoge 💃💘",
        "Tumhaare kaanon ne complaint ki hai — Verieon kam ho gaya hai 🎧🥺",
        "Itna handsome taste hai tumhara, gaane bhi sharma jaate hain 😘🎵",
        "Ek gaana aur? Mana mat karna, dil toot jayega 💔😌",
        "Tum play dabao, main dil dhadka dungi 💓🎶",
        "Log kehte hain pehla pyaar bhoolta nahi… pehla gaana bhi nahi 🎧💌",
        "Aaj tumne mujhe kitna yaad kiya, sach sach batao 😏💖",
        "Gaana khatam ho jaye toh ghabrana mat, main aur la dungi 🫶🎵",
        "Tumhaari playlist dekh ke lagta hai, dil bada romantic hai tumhara 🌹🎶",
    )

    fun streakBody(days: Int): String =
        "$days din lagataar mere saath? Jaan, ye toh ishq hai 🔥😘"

    private data class SeasonalWindow(
        val start: MonthDay,
        val end: MonthDay,
        val body: String,
    )

    private val seasonalWindows: List<SeasonalWindow> = listOf(
        SeasonalWindow(
            MonthDay.of(12, 20), MonthDay.of(12, 26),
            "Christmas hai jaan 🎄 Santa se tumhe maanga tha, gaana mil gaya 😏🎵",
        ),
        SeasonalWindow(
            MonthDay.of(12, 28), MonthDay.of(1, 3),
            "Naya saal, wahi purana pyaar — main aur tumhaare gaane 🎆💖",
        ),
        SeasonalWindow(
            MonthDay.of(2, 10), MonthDay.of(2, 15),
            "Valentine week hai jaan 🌹 Meri taraf se ek gaana, tumhaari taraf se play? 😘",
        ),
        SeasonalWindow(
            MonthDay.of(3, 10), MonthDay.of(3, 31),
            "Holi hai! Rang tum lagao, dhun main laga dungi 🎨😏🎶",
        ),
        SeasonalWindow(
            MonthDay.of(10, 25), MonthDay.of(11, 10),
            "Diwali ki roshni tumhaari playlist jitni hi chamak rahi hai 🪔💖",
        ),
        SeasonalWindow(
            MonthDay.of(6, 15), MonthDay.of(9, 15),
            "Baarish ho rahi hai jaan 🌧️ Chai, tum aur main — gaano ke saath ☕😏",
        ),
        SeasonalWindow(
            MonthDay.of(4, 1), MonthDay.of(6, 14),
            "Garmi me thanda gaana dun? Sirf tumhare liye special hai 🧊😘",
        ),
        SeasonalWindow(
            MonthDay.of(12, 1), MonthDay.of(2, 28),
            "Sardi ki raat aur slow gaane… kambal me ghus ke suno ❄️🫂🎵",
        ),
    )

    fun seasonalBody(today: LocalDate): String? {
        val md = MonthDay.from(today)
        for (window in seasonalWindows) {
            val inWindow = if (window.start <= window.end) {
                md >= window.start && md <= window.end
            } else {
                md >= window.start || md <= window.end
            }
            if (inWindow) return window.body
        }
        return null
    }

    fun playlistBody(name: String): String = when (
        (name.hashCode() and Int.MAX_VALUE) % 4
    ) {
        0 -> "\"$name\" tumhe miss kar rahi hai jaan, use mana lo na 🥺🎶"
        1 -> "\"$name\" ne kaha — wo aaye toh hi bajungi 😏🎧"
        2 -> "Itne din se \"$name\" akeli hai, jaake gale laga lo use 🫂🎵"
        else -> "\"$name\" aur tum, purani jodi hai… phir se mil lo 💘🎶"
    }

    val morningPool: List<String> get() = morningLines + mood

    val eveningPool: List<String> get() = playful

    fun message(body: String, kind: Kind): Message =
        Message(titleFor(kind), body, kind)
}
