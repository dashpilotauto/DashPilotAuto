package com.dashpilotauto.app.engine

data class PracticeOffer212(val pay: Double, val miles: Double, val minutes: Int) {
    val perMile get() = pay / miles
    val perHour get() = pay * 60.0 / minutes
    fun passes(): Boolean = pay.isFinite() && miles.isFinite() && pay >= 0 && miles > 0 && minutes > 0 &&
        perMile >= 1.5 && perHour >= 20.0
}
object Training212 {
    val offers = listOf(PracticeOffer212(12.0,4.0,20), PracticeOffer212(4.0,8.0,25), PracticeOffer212(9.0,3.0,36))
    fun earnedBadge(answers: List<Boolean>): Boolean =
        answers.size == offers.size && answers.zip(offers).all { (answer, offer) -> answer == offer.passes() }
}
