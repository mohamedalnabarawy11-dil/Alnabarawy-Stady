package com.example.core

import android.icu.util.IslamicCalendar
import com.example.i18n.AppLanguage
import java.util.Calendar

data class DualDateDisplay(
    val hijri: String,
    val gregorian: String,
    val dayName: String
)

object DateUtils {
    private val hijriMonthsAr = arrayOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
        "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
        "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )
    private val hijriMonthsEn = arrayOf(
        "Muharram", "Safar", "Rabi' I", "Rabi' II",
        "Jumada I", "Jumada II", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
    )
    private val gregorianMonthsAr = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    private val gregorianMonthsEn = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )
    private val daysAr = arrayOf(
        "", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )
    private val daysEn = arrayOf(
        "", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"
    )

    fun currentDualDate(lang: AppLanguage): DualDateDisplay {
        val greg = Calendar.getInstance()
        val dow = greg.get(Calendar.DAY_OF_WEEK).coerceIn(1, 7)
        val gDay = greg.get(Calendar.DAY_OF_MONTH)
        val gMonth = greg.get(Calendar.MONTH).coerceIn(0, 11)
        val gYear = greg.get(Calendar.YEAR)

        val islamic = IslamicCalendar()
        val hDay = islamic.get(IslamicCalendar.DAY_OF_MONTH)
        val hMonth = islamic.get(IslamicCalendar.MONTH).coerceIn(0, 11)
        val hYear = islamic.get(IslamicCalendar.YEAR)

        return if (lang == AppLanguage.AR) {
            DualDateDisplay(
                hijri = "$hDay ${hijriMonthsAr[hMonth]} $hYear هـ",
                gregorian = "$gDay ${gregorianMonthsAr[gMonth]} $gYear م",
                dayName = daysAr[dow]
            )
        } else {
            DualDateDisplay(
                hijri = "$hDay ${hijriMonthsEn[hMonth]} $hYear AH",
                gregorian = "$gDay ${gregorianMonthsEn[gMonth]} $gYear",
                dayName = daysEn[dow]
            )
        }
    }

    fun currentTermHint(lang: AppLanguage): String {
        val month = Calendar.getInstance().get(Calendar.MONTH) + 1 // 1..12
        return if (lang == AppLanguage.AR) {
            when (month) {
                9, 10 -> "الفصل الدراسي الأول — فترة التأسيس واختبارات الشهر الأول"
                11 -> "الفصل الدراسي الأول — مراجعة اختبارات نوفمبر"
                12 -> "الفصل الدراسي الأول — الاستعداد للامتحان العملي ونصف العام"
                1 -> "موسم امتحانات نصف العام الدراسي"
                2, 3 -> "الفصل الدراسي الثاني — متابعة الدروس واختبارات الشهر"
                4 -> "الفصل الدراسي الثاني — المراجعة النهائية والامتحان العملي"
                5, 6 -> "موسم امتحانات آخر العام الدراسي"
                else -> "فترة الإجازة الصيفية — وقت ممتاز للتأسيس والتفوق"
            }
        } else {
            when (month) {
                9, 10 -> "Term 1 — Foundations & first monthly tests"
                11 -> "Term 1 — Preparing for November assessments"
                12 -> "Term 1 — Practical exams & midterm prep"
                1 -> "Midyear examinations season"
                2, 3 -> "Term 2 — Active lessons & monthly quizzes"
                4 -> "Term 2 — Final revision & practical exams"
                5, 6 -> "Final year examinations season"
                else -> "Summer break — great time to get ahead"
            }
        }
    }
}
