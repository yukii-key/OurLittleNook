package com.codetrio.spatialflow.nook

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One question per day for the two of you. Both phones pick the same one from the date. */
object NookQuestions {

    val ALL = listOf(
        "What is a tiny thing I do that makes you smile?",
        "What is your favourite memory of us so far?",
        "If we could teleport anywhere for one day, where would we go?",
        "What song reminds you of me?",
        "What is one thing you want us to try together this year?",
        "When did you first know you liked me?",
        "What is your comfort food when you are sad?",
        "What is the sweetest thing someone has done for you?",
        "What would our perfect lazy Sunday look like?",
        "What is something you are proud of this week?",
        "What nickname of mine do you like the most?",
        "What is a dream you have never told anyone?",
        "What is one small thing I could do to make your day better?",
        "Which movie would you watch with me again and again?",
        "What is your favourite thing about our chats?",
        "What was your first impression of me?",
        "What is a place that feels like home to you?",
        "What is one fear you want me to know about?",
        "If we had a free weekend and no limits, what would we do?",
        "What is a habit of mine that you secretly love?",
        "What do you want us to be doing in five years?",
        "What is your favourite way for me to say I love you?",
        "What is the best gift you have ever received?",
        "Which of our inside jokes is your favourite?",
        "What is something new you learned about yourself recently?",
        "What is your favourite smell, and why?",
        "What is the funniest thing that happened to you this month?",
        "What is one thing you want to thank me for?",
        "Which of my songs on our playlist is your favourite?",
        "What does a perfect date night look like for you?",
        "What is something you are looking forward to?",
        "What is a childhood memory that makes you smile?",
        "What is the most beautiful place you have ever been?",
        "What makes you feel most loved?",
        "What is one thing you would change about today?",
        "If our love story was a movie, what would it be called?",
        "What is your favourite photo of us, and why?",
        "What is something you want to cook together?",
        "What is a goal you want me to cheer you on for?",
        "What do you do when you miss me?",
        "What is your favourite thing about the way I talk?",
        "Which season reminds you of us?",
        "What is one adventure we have not had yet?",
        "What is a quality you admire in me?",
        "What is your dream holiday for the two of us?",
        "What is something silly you would love to do with me?",
        "What was the best part of your day?",
        "What is a secret talent you have?",
        "If you could relive one day with me, which would it be?",
        "What is a word that describes how I make you feel?",
        "What is your favourite way to relax with me?",
        "What do you think we will laugh about when we are old?",
        "What is one thing you always want me to remember?",
        "Which emoji is the most us?",
        "What is a tradition you want us to start?",
        "What is the kindest thing I have said to you?",
        "What made you smile today?",
        "What is one thing you want to say to me right now?",
        "What is your favourite sound in the world?",
        "If you could give me one wish, what would it be?"
    )

    private fun tzOffset(now: Long) = TimeZone.getDefault().getOffset(now).toLong()

    /** Today's date as yyyy-MM-dd in the phone's own time zone. */
    fun todayId(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** Days since 1970 in the phone's time zone: the same number on both phones on the same day. */
    fun todayIndex(): Int {
        val now = System.currentTimeMillis()
        val day = (now + tzOffset(now)) / 86_400_000L
        return (day % ALL.size).toInt()
    }

    fun forToday(): String = ALL[todayIndex()]

    fun forIndex(i: Int): String = ALL[((i % ALL.size) + ALL.size) % ALL.size]
}
