package com.johan.liberty

data class Question(
    val text: String,
    val options: List<String>,
    val answer: Int,
    val explain: String
)

val questions = listOf(
    Question(
        "Aapko lagta hai dost aapse jalta hai, aur ab uski har baat mein aapko jalan dikhti hai. Ye kya hai?",
        listOf("Halo Effect", "Confirmation Bias", "Anchoring Bias"),
        1,
        "Confirmation Bias: hum wahi dekhte hain jo pehle se maante hain."
    ),
    Question(
        "Smart kapde pehne salesman par aap turant bharosa kar lete ho. Ye kya hai?",
        listOf("Negativity Bias", "Bandwagon Effect", "Halo Effect"),
        2,
        "Halo Effect: ek achchi khoobi se hum baaki cheezein bhi achchi maan lete hain."
    ),
    Question(
        "Plane crash ki khabar baar baar dekhkar aapko hawai safar bahut khatarnak lagta hai. Ye kya hai?",
        listOf("Anchoring Bias", "Availability Heuristic", "Dunning-Kruger Effect"),
        1,
        "Availability Heuristic: jo aasani se yaad aata hai, use hum zyada common maan lete hain."
    ),
    Question(
        "Dukaan mein pehle 5000 ka tag dikha, phir 2000 ki keemat sasti lagi. Ye kya hai?",
        listOf("Bandwagon Effect", "Anchoring Bias", "Halo Effect"),
        1,
        "Anchoring Bias: pehli dikhi keemat hamare faisle par asar daalti hai."
    ),
    Question(
        "10 logon ne tareef ki, 1 ne burai, aur raat bhar wahi ek comment yaad aaya. Ye kya hai?",
        listOf("Negativity Bias", "Confirmation Bias", "Availability Heuristic"),
        0,
        "Negativity Bias: bure anubhav dimaag par zyada asar karte hain."
    ),
    Question(
        "Koi late aaye to aap use laparwah kehte ho, khud late ho to traffic ko doshi maante ho. Ye kya hai?",
        listOf("Halo Effect", "Anchoring Bias", "Fundamental Attribution Error"),
        2,
        "Fundamental Attribution Error: doosre ki galti swabhav ki, apni galti halaat ki."
    ),
    Question(
        "Do video dekhkar khud ko expert samajhna kis se juda hai?",
        listOf("Bandwagon Effect", "Dunning-Kruger Effect", "Negativity Bias"),
        1,
        "Dunning-Kruger Effect: kam seekhne par kabhi kabhi hum apni kabiliyat zyada aank lete hain."
    ),
    Question(
        "Sab log ek trend follow kar rahe hain, isliye aap bhi bina soche karte ho. Ye kya hai?",
        listOf("Bandwagon Effect", "Halo Effect", "Confirmation Bias"),
        0,
        "Bandwagon Effect: jab bahut log kuch kar rahe hon, hum use sahi maan lete hain."
    )
)
