package com.example.data.local

import com.example.i18n.AppLanguage
import java.util.Calendar

data class GradeOption(
    val key: String,
    val labelAr: String,
    val labelEn: String
)

data class SchoolTypeOption(
    val key: String,
    val labelAr: String,
    val labelEn: String
)

object CurriculumCatalog {

    val grades: List<GradeOption> = listOf(
        GradeOption("prim_4", "الصف الرابع الابتدائي", "Grade 4 Primary"),
        GradeOption("prim_5", "الصف الخامس الابتدائي", "Grade 5 Primary"),
        GradeOption("prim_6", "الصف السادس الابتدائي", "Grade 6 Primary"),
        GradeOption("prep_1", "أولى إعدادي", "1st Preparatory"),
        GradeOption("prep_2", "تانية إعدادي", "2nd Preparatory"),
        GradeOption("prep_3", "تالتة إعدادي (الشهادة)", "3rd Preparatory"),
        GradeOption("sec_1", "أولى ثانوي", "1st Secondary"),
        GradeOption("sec_2_sci", "تانية ثانوي (علمي)", "2nd Secondary (Science)"),
        GradeOption("sec_2_lit", "تانية ثانوي (أدبي)", "2nd Secondary (Arts)"),
        GradeOption("sec_3_sci", "تالتة ثانوي (علمي علوم)", "3rd Secondary (Biology/Chem)"),
        GradeOption("sec_3_math", "تالتة ثانوي (علمي رياضة)", "3rd Secondary (Math/Physics)"),
        GradeOption("sec_3_lit", "تالتة ثانوي (أدبي)", "3rd Secondary (Arts)"),
        GradeOption("uni", "مرحلة جامعية", "University")
    )

    val schoolTypes: List<SchoolTypeOption> = listOf(
        SchoolTypeOption("gov", "حكومي", "Public (Arabic)"),
        SchoolTypeOption("private", "خاص عربي", "Private (Arabic)"),
        SchoolTypeOption("lang", "تجريبي / لغات", "Languages (English)"),
        SchoolTypeOption("azhar", "أزهري", "Al-Azhar")
    )

    fun gradeLabel(key: String, lang: AppLanguage): String {
        val g = grades.firstOrNull { it.key == key } ?: grades[4]
        return if (lang == AppLanguage.AR) g.labelAr else g.labelEn
    }

    fun schoolTypeLabel(key: String, lang: AppLanguage): String {
        val t = schoolTypes.firstOrNull { it.key == key } ?: schoolTypes[0]
        return if (lang == AppLanguage.AR) t.labelAr else t.labelEn
    }

    fun subjectsForGrade(gradeKey: String, schoolTypeKey: String): List<String> {
        val base = when (gradeKey) {
            "prim_4", "prim_5", "prim_6" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "الرياضيات",
                "العلوم", "الدراسات الاجتماعية", "التربية الدينية", "تكنولوجيا المعلومات"
            )
            "prep_1", "prep_2", "prep_3" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "الرياضيات (جبر وهندسة)",
                "العلوم", "الدراسات الاجتماعية", "التربية الدينية", "الحاسب الآلي"
            )
            "sec_1" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "اللغة الثانية",
                "الرياضيات", "العلوم المتكاملة", "التاريخ", "الفلسفة والمنطق"
            )
            "sec_2_sci" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "اللغة الثانية",
                "الرياضيات", "الفيزياء", "الكيمياء", "الأحياء"
            )
            "sec_2_lit" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "اللغة الثانية",
                "التاريخ", "الجغرافيا", "علم النفس والاجتماع", "الفلسفة والمنطق"
            )
            "sec_3_sci" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "الفيزياء",
                "الكيمياء", "الأحياء", "الجيولوجيا"
            )
            "sec_3_math" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "الفيزياء",
                "الكيمياء", "الرياضيات البحتة", "الرياضيات التطبيقية"
            )
            "sec_3_lit" -> listOf(
                "اللغة العربية", "اللغة الإنجليزية", "التاريخ",
                "الجغرافيا", "الإحصاء"
            )
            else -> listOf(
                "مادة عامة", "الرياضيات", "العلوم والهندسة",
                "اللغة الإنجليزية", "اللغة العربية", "الحاسب الآلي"
            )
        }.toMutableList()

        if (schoolTypeKey == "azhar") {
            base.add("القرآن الكريم")
            base.add("الفقه والتوحيد")
            base.add("النحو والصرف")
        }
        return base
    }

    /**
     * Determines response language instruction strictly matching the subject & school track.
     */
    fun subjectLanguageRule(subjectName: String, schoolTypeKey: String): String {
        val lower = subjectName.lowercase()
        return when {
            lower.contains("إنجليز") || lower.contains("انجليز") || lower.contains("english") ->
                "MANDATORY LANGUAGE RULE: The subject is English. You MUST write the entire explanation, questions, options, answers, and feedback in clear, natural ENGLISH only (no Arabic)."
            lower.contains("عرب") || lower.contains("قرآن") || lower.contains("فقه") ||
                lower.contains("توحيد") || lower.contains("نحو") || lower.contains("دين") ||
                lower.contains("تاريخ") || lower.contains("جغرافيا") || lower.contains("دراسات") ||
                lower.contains("فلسفة") || lower.contains("علم نفس") || lower.contains("arabic") ->
                "MANDATORY LANGUAGE RULE: This is an Arabic/Humanities/Religion subject. You MUST write everything in clear, accurate ARABIC only."
            schoolTypeKey == "lang" && (
                lower.contains("math") || lower.contains("رياض") || lower.contains("علوم") ||
                    lower.contains("science") || lower.contains("فيزياء") || lower.contains("physics") ||
                    lower.contains("كيمياء") || lower.contains("chem") || lower.contains("أحياء") ||
                    lower.contains("bio") || lower.contains("تكنولوجيا") || lower.contains("حاسب")
                ) ->
                "MANDATORY LANGUAGE RULE: The student is in a Languages (English-medium) school track studying a Math/Science/Tech subject. Respond in ENGLISH matching the student's question language (use Arabic only if the student explicitly wrote the question in Arabic)."
            else ->
                "MANDATORY LANGUAGE RULE: Match the exact language of the subject and student's input: if English -> reply in English; if Arabic -> reply in Arabic. Never mix languages unnecessarily inside one sentence."
        }
    }

    fun dailyStudyTip(lang: AppLanguage): String {
        val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val tipsAr = listOf(
            "هدف اليوم: ذاكر ٢٥ دقيقة بتركيز كامل وخذ ٥ دقائق راحة بعيداً عن الموبايل.",
            "معلومة يومية: شرح الدرس لنفسك بصوت عالٍ يثبّت المعلومة ٣ أضعاف القراءة الصامتة.",
            "هدف اليوم: ابدأ بأصعب مادة في بداية مذاكرتك بينما عقلك في قمة نشاطه.",
            "معلومة يومية: حل سؤالين بعد كل درس أهم من إعادة قراءة الدرس خمس مرات.",
            "هدف اليوم: راجع بنك الأخطاء لمدة ١٠ دقائق فقط قبل النوم لترسيخ الإجابات الصحيحة.",
            "معلومة يومية: شرب كوب ماء وتهوية الغرفة يرفع تركيزك فوراً أثناء المذاكرة.",
            "هدف اليوم: قسّم الدرس الكبير إلى ٣ أجزاء صغيرة وكافئ نفسك بعد كل جزء."
        )
        val tipsEn = listOf(
            "Today's goal: Focus for 25 minutes straight, then take a 5-minute screen-free break.",
            "Daily tip: Explaining a lesson aloud locks it into memory 3× better than rereading.",
            "Today's goal: Start with your hardest subject while your mind is freshest.",
            "Daily tip: Solving 2 practice questions beats rereading the same page five times.",
            "Today's goal: Review your Mistake Bank for 10 minutes before sleep.",
            "Daily tip: Drink water and open a window — oxygen directly boosts focus.",
            "Today's goal: Split any long chapter into 3 mini wins and celebrate each one."
        )
        val list = if (lang == AppLanguage.AR) tipsAr else tipsEn
        return list[dayOfYear % list.size]
    }
}
