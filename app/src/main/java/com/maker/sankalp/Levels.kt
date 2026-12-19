package com.maker.sankalp

class Level(
    val id: Int,
    val name: String,
    val tag: String,
    val removeHours: Int,
    val downgradeDays: Int,
    val morning: Boolean,
    val evening: Boolean,
    val terms: List<String>
)

object Levels {
    val all = listOf(
        Level(
            1, "Be Good", "Shuruaat: blocker + streak", 24, 0, false, false,
            listOf(
                "Sankalp hi default keyboard rahega.",
                "Blocklist se keyword 24 ghante wait ke baad hi hat sakta hai.",
                "Relapse ho to chhupaunga nahi, log karunga.",
                "Ye sabse chhota level hai, isse neeche koi level nahi."
            )
        ),
        Level(
            2, "Be a Hero", "Good + roz sham ka journal + habits", 48, 3, false, true,
            listOf(
                "Be Good ki saari shartein.",
                "Roz sham 6 baje ke baad journal likhunga: aaj kya achieve kiya.",
                "Kam se kam 1 atomic habit roz karunga.",
                "Social media / browser / video app ka 30 min alert ignore nahi karunga.",
                "Keyword hatane ka wait 48 ghante. Level neeche aane ka wait 3 din."
            )
        ),
        Level(
            3, "Be a Man", "Hero + fixed routine + exercise", 72, 7, false, true,
            listOf(
                "Be a Hero ki saari shartein.",
                "Sone aur jagne ka time fixed rakhunga (habit banegi).",
                "Roz exercise ya bodybuilding habit karunga.",
                "Kam se kam 3 habits track karunga.",
                "Keyword hatane ka wait 72 ghante. Level neeche aane ka wait 7 din."
            )
        ),
        Level(
            4, "Be a Superhero", "Man + subah aur sham dono journal", 168, 30, true, true,
            listOf(
                "Be a Man ki saari shartein.",
                "Roz subah aaj ke targets likhunga, roz sham ko achievements.",
                "Hafte mein ek baar apna progress review karunga.",
                "Keyword hatane ka wait 7 din. Level neeche aane ka wait 30 din."
            )
        )
    )

    fun get(id: Int): Level? = all.firstOrNull { it.id == id }
}
