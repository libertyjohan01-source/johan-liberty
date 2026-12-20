package com.johan.liberty

data class Lesson(
    val title: String,
    val category: String,
    val summary: String,
    val example: String,
    val tip: String
)

val facts = listOf(
    "Neend ke dauran dimaag din bhar ki yaadon ko pakka karta hai. Isliye padhne ke baad achchi neend yaad rakhne mein madad karti hai.",
    "Ek hi baar lambe time tak ratne se behtar hai ki thodi thodi der mein kai baar dohrao. Ise spacing effect kehte hain.",
    "Pehli impression bahut jaldi ban jaati hai, lekin wo aksar adhoori jaankari par hoti hai.",
    "Kisi doosre ko samjhane ki koshish karne se aapki apni samajh pakki hoti hai.",
    "Thakan ya tanaav mein sochne ki kshamata aksar kam ho jaati hai, isliye bade faisle shaant dimaag se lo."
)

val lessons = listOf(
    Lesson(
        "Confirmation Bias",
        "Cognitive Bias",
        "Hum wahi jaankari zyada dhyan se dekhte hain jo humari pehle se maani hui baat ko sahi thehraye, aur ulti jaankari ko ignore kar dete hain.",
        "Aapko lagta hai ki mera dost mujhse jalta hai. Ab uski har chhoti baat mein aapko jalan dikhti hai, aur uski achchi baatein yaad hi nahi rehti.",
        "Khud se poochho: mujhe kaunsa saboot galat sabit kar sakta hai?"
    ),
    Lesson(
        "Halo Effect",
        "Cognitive Bias",
        "Kisi ek achchi khoobi ki wajah se hum uski baaki cheezon ko bhi achchi maan lete hain.",
        "Smart kapdon wala salesman hume zyada bharosemand lagta hai, jabki kapde uski imaandari nahi batate.",
        "Har khoobi ko alag se parkho."
    ),
    Lesson(
        "Availability Heuristic",
        "Cognitive Bias",
        "Jo baat aasani se yaad aati hai, hum use zyada common ya zyada khatarnak maan lete hain.",
        "Plane crash ki khabar bahut dikhti hai, isliye kai log hawai safar se darte hain, jabki aam taur par sadak ke haadse zyada hote hain.",
        "Yaad aane ki aasani ko saboot mat samjho. Asli aankde dekho."
    ),
    Lesson(
        "Anchoring Bias",
        "Cognitive Bias",
        "Pehli sunni hui sankhya ya keemat hamare faisle par zyada asar daalti hai, chahe wo sahi na ho.",
        "Dukaan par jacket par 5000 rupaye kata hua likha hai aur 2000 mein mil raha hai. 2000 sasta lagta hai, bhale hi jacket ki asli keemat 1500 ho.",
        "Kharidne se pehle khud research karke apni keemat tay karo."
    ),
    Lesson(
        "Negativity Bias",
        "Cognitive Bias",
        "Bure anubhav hamare dimaag par achchi baaton se zyada asar chhodte hain.",
        "10 logon ne tareef ki aur 1 ne criticize kiya, par raat bhar wahi ek comment yaad aata hai.",
        "Din ke end mein 3 achchi baatein likho."
    ),
    Lesson(
        "Fundamental Attribution Error",
        "Cognitive Bias",
        "Doosron ki galti ko hum unke swabhav ka kasoor maante hain, par apni galti ko halaat ka.",
        "Koi late aaye to hum kehte hain ki wo laparwah hai. Khud late ho jaayein to kehte hain ki traffic bahut tha.",
        "Doosre ke liye bhi ek halaat wali wajah socho."
    ),
    Lesson(
        "Dunning-Kruger Effect",
        "Cognitive Bias",
        "Jab kisi kaam mein hume kam aata hai, tab kabhi kabhi hum apni kabiliyat ko zyada aank lete hain. Is par research mein bahas bhi hai ki ye kitna aur kaise hota hai.",
        "Do video dekhkar khud ko expert samajhna.",
        "Seekhte raho aur doosron se feedback maango."
    ),
    Lesson(
        "Bandwagon Effect",
        "Cognitive Bias",
        "Jab bahut log kuch kar rahe hon, hum use sahi maan kar apna lete hain.",
        "Sab ek naya trend follow kar rahe hain to hum bina soche wahi kar dete hain.",
        "Poochho: agar koi nahi karta, tab bhi kya mujhe ye chahiye?"
    )
)
