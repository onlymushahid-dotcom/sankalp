package com.maker.sankalp

object Urge {
    class Reason(val label: String, val tips: List<String>)

    val reasons = listOf(
        Reason(
            "Job nahi hai",
            listOf(
                "Abhi 5 jagah apply karo ya 3 logon ko kaam ke liye message bhejo.",
                "CV ya portfolio mein ek cheez update karo.",
                "30 min koi skill practice karo jo paisa kamane mein kaam aaye.",
                "Rejection personal nahi hota, numbers ka khel hai."
            )
        ),
        Reason(
            "Girlfriend chhod gayi",
            listOf(
                "Dard asli hai. Isse dabane se wo double hokar wapas aata hai.",
                "Kisi dost ya bhai ko abhi call karo, akele mat raho.",
                "Tez walk ya gym: dard ko body se nikalo.",
                "Aaj uski photos aur chats se door raho."
            )
        ),
        Reason(
            "Career ki tension",
            listOf(
                "Aaj ka ek chhota kaam chuno aur 25 min bina phone ke karo.",
                "Apna target list kholo aur agla ek step likho.",
                "Tension ka matlab hai tumhe fark padta hai. Use kaam mein lagao."
            )
        ),
        Reason(
            "Akelapan",
            listOf(
                "Ghar se bahar niklo, kisi bhi bhid wali jagah jao.",
                "Kisi purane dost ko message karo.",
                "Akele band kamre mein phone ke saath mat baitho."
            )
        ),
        Reason(
            "Bore ho raha hoon",
            listOf(
                "20 pushups, phir 1 glass paani.",
                "Thanda paani se nahao.",
                "Apni habit list kholo, sabse chhoti habit abhi karo."
            )
        ),
        Reason(
            "Stress ya gussa",
            listOf(
                "Box breathing 2 min: 4 andar, 4 roko, 4 bahar, 4 roko.",
                "10 min tez walk, phone ghar par chhod ke.",
                "Journal mein 5 line likho: kya hua aur kya control mein hai."
            )
        ),
        Reason(
            "Raat ko neend nahi",
            listOf(
                "Phone bedroom se bahar rakho, ye sabse bada trigger hai.",
                "Uth ke kamre ki light jalao, bistar par phone mat chalao.",
                "Kal subah ka fixed uthne ka time yaad karo."
            )
        )
    )

    const val DOPAMINE =
        "Aksar maza pehle 5-10 minute mein khatam ho jaata hai. Uske baad dimaag aur bada dose maangta hai, " +
            "aur har baar kick kam hoti jaati hai. Kachra dopamine chhodke healthy dopamine par aao: " +
            "fixed sone-jagne ka time, exercise, kaam mein roz ka progress."
}
