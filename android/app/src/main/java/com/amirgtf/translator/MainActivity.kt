package com.amirgtf.translator

import android.app.Activity
import android.os.Bundle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.*
import com.google.mlkit.nl.languageid.LanguageIdentification

class MainActivity : Activity() {
    private val languages = listOf(
        Language("فارسی", "fa"), Language("English", "en"),
        Language("日本語", "ja"), Language("العربية", "ar"),
        Language("Deutsch", "de"), Language("Français", "fr"),
        Language("Español", "es"), Language("Русский", "ru"),
        Language("한국어", "ko"), Language("中文", "zh")
    )
    private lateinit var source: Spinner
    private lateinit var target: Spinner
    private lateinit var input: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var downloadsContent: LinearLayout
    private var dark = false
    private var currentPage = 0
    private val history = mutableListOf<String>()
    private val downloading = mutableSetOf<String>()

    data class Language(val title: String, val code: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dark = getPreferences(MODE_PRIVATE).getBoolean("dark", false)
        buildScreen()
    }

    private fun bg() = if (dark) Color.rgb(22, 25, 32) else Color.rgb(245, 247, 251)
    private fun fg() = if (dark) Color.WHITE else Color.rgb(28, 35, 48)
    private fun panel() = if (dark) Color.rgb(39, 44, 54) else Color.WHITE

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 8)
            setBackgroundColor(bg())
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 12)
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        when (currentPage) {
            0 -> buildTranslatePage(content)
            1 -> buildDownloadsPage(content)
            2 -> buildHistoryPage(content)
            else -> buildSettingsPage(content)
        }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        addNavButton(nav, "ترجمه", 0)
        addNavButton(nav, "دانلودها", 1)
        addNavButton(nav, "تاریخچه", 2)
        addNavButton(nav, "تنظیمات", 3)
        root.addView(nav)
        setContentView(root)
    }

    private fun buildTranslatePage(content: LinearLayout) {
        content.addView(label("GTF TRANSLATOR", 25, fg(), true))
        content.addView(label("مترجم آفلاین چندزبانه", 15, fg(), false))
        content.addView(label("زبان مبدأ", 14, fg(), true))
        source = spinner(listOf("تشخیص خودکار") + languages.map { it.title }, 0)
        content.addView(source)
        content.addView(label("زبان مقصد", 14, fg(), true))
        target = spinner(languages.map { it.title }, 0)
        content.addView(target)
        content.addView(Button(this).apply {
            text = "جابه‌جایی زبان‌ها ⇄"
            setOnClickListener {
                val s = source.selectedItemPosition
                val t = target.selectedItemPosition + 1
                if (s > 0) source.setSelection(t)
                target.setSelection(if (s == 0) 0 else s - 1)
            }
        })
        content.addView(label("متن ورودی", 14, fg(), true))
        input = EditText(this).apply {
            hint = "متن موردنظر برای ترجمه را بنویس..."
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            setTextColor(fg())
            setHintTextColor(if (dark) Color.LTGRAY else Color.GRAY)
            setBackgroundColor(panel())
            setPadding(12, 12, 12, 12)
        }
        content.addView(input, LinearLayout.LayoutParams(-1, 145))
        content.addView(Button(this).apply {
            text = "ترجمه"
            setOnClickListener { startTranslation() }
        })
        content.addView(label("نتیجه ترجمه", 14, fg(), true))
        output = TextView(this).apply {
            text = "ترجمه اینجا نمایش داده می‌شود."
            textSize = 17f
            setTextColor(fg())
            setPadding(14, 14, 14, 14)
            setBackgroundColor(panel())
            minHeight = 120
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        content.addView(output, LinearLayout.LayoutParams(-1, -2))
        content.addView(Button(this).apply {
            text = "کپی ترجمه"
            setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("GTF Translation", output.text))
                toast("ترجمه کپی شد")
            }
        })
        status = label("آماده | مدل زبان‌ها را از صفحه دانلودها دریافت کن.", 12, fg(), false)
        content.addView(status)
    }

    private fun buildDownloadsPage(content: LinearLayout) {
        content.addView(label("مدیریت دانلود زبان‌ها", 23, fg(), true))
        content.addView(label("مدل هر زبان را قبل از ترجمه دانلود کن. پس از دانلود، برای استفاده آفلاین روی گوشی باقی می‌ماند.", 14, fg(), false))
        content.addView(label("برای دانلود اولیه به اینترنت نیاز داری.", 12, fg(), false))
        downloadsContent = content
        refreshDownloadList()
    }

    private fun refreshDownloadList() {
        if (!::downloadsContent.isInitialized) return
        downloadsContent.removeViews(3, downloadsContent.childCount - 3)
        RemoteModelManager.getInstance()
            .getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { models ->
                val downloaded = models.map { it.language }.toSet()
                if (currentPage != 1 || !::downloadsContent.isInitialized) return@addOnSuccessListener
                languages.forEach { language -> addLanguageDownloadRow(language, downloaded.contains(language.code)) }
            }
            .addOnFailureListener {
                if (currentPage == 1) downloadsContent.addView(label("وضعیت دانلودها دریافت نشد. دوباره صفحه را باز کن.", 13, fg(), false))
            }
    }

    private fun addLanguageDownloadRow(language: Language, isDownloaded: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(10, 8, 4, 8)
            setBackgroundColor(panel())
        }
        row.addView(TextView(this).apply {
            text = language.title
            textSize = 16f
            setTextColor(fg())
        }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Button(this).apply {
            text = when {
                downloading.contains(language.code) -> "در حال دانلود..."
                isDownloaded -> "حذف مدل"
                else -> "دانلود"
            }
            isEnabled = !downloading.contains(language.code)
            setOnClickListener {
                if (isDownloaded) deleteLanguageModel(language) else downloadLanguageModel(language)
            }
        })
        downloadsContent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 })
        if (isDownloaded) downloadsContent.addView(label("✓ مدل آماده استفاده آفلاین است", 11, Color.rgb(35, 150, 90), false))
    }

    private fun downloadLanguageModel(language: Language) {
        val model = TranslateRemoteModel.Builder(language.code).build()
        downloading.add(language.code)
        refreshDownloadList()
        RemoteModelManager.getInstance().download(model, DownloadConditions.Builder().build())
            .addOnSuccessListener {
                downloading.remove(language.code)
                toast("مدل ${language.title} دانلود شد.")
                refreshDownloadList()
            }
            .addOnFailureListener { error ->
                downloading.remove(language.code)
                toast("دانلود ناموفق بود: " + (error.localizedMessage ?: "خطای نامشخص"))
                refreshDownloadList()
            }
    }

    private fun deleteLanguageModel(language: Language) {
        val model = TranslateRemoteModel.Builder(language.code).build()
        RemoteModelManager.getInstance().deleteDownloadedModel(model)
            .addOnSuccessListener {
                toast("مدل ${language.title} حذف شد.")
                refreshDownloadList()
            }
            .addOnFailureListener { error ->
                toast("حذف مدل ناموفق بود: " + (error.localizedMessage ?: "خطای نامشخص"))
            }
    }

    private fun buildHistoryPage(content: LinearLayout) {
        content.addView(label("تاریخچه ترجمه‌ها", 23, fg(), true))
        if (history.isEmpty()) {
            content.addView(label("هنوز ترجمه‌ای انجام نداده‌ای.", 14, fg(), false))
            return
        }
        content.addView(Button(this).apply {
            text = "پاک کردن تاریخچه"
            setOnClickListener { history.clear(); buildScreen() }
        })
        history.forEachIndexed { index, item ->
            content.addView(TextView(this).apply {
                text = "${index + 1}.  $item"
                textSize = 14f
                setTextColor(fg())
                setPadding(12, 12, 12, 12)
                setBackgroundColor(panel())
            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 8 })
        }
    }

    private fun buildSettingsPage(content: LinearLayout) {
        content.addView(label("تنظیمات", 23, fg(), true))
        content.addView(label("ظاهر برنامه", 15, fg(), true))
        content.addView(Button(this).apply {
            text = if (dark) "فعال‌کردن حالت روشن" else "فعال‌کردن حالت تاریک"
            setOnClickListener {
                dark = !dark
                getPreferences(MODE_PRIVATE).edit().putBoolean("dark", dark).apply()
                buildScreen()
            }
        })
        content.addView(label("درباره برنامه", 15, fg(), true))
        content.addView(label("GTF Translator\nمترجم چندزبانه با امکان استفاده آفلاین پس از دانلود مدل زبان‌ها.", 14, fg(), false))
    }

    private fun addNavButton(nav: LinearLayout, title: String, page: Int) {
        nav.addView(Button(this).apply {
            text = if (currentPage == page) "● $title" else title
            textSize = 11f
            setOnClickListener { currentPage = page; buildScreen() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(4, 10, 4, 8)
        }

    private fun spinner(items: List<String>, selected: Int): Spinner {
        val s = Spinner(this)
        s.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        s.setSelection(selected)
        return s
    }

    private fun startTranslation() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) {
            toast("ابتدا متن ورودی را بنویس.")
            return
        }
        val targetLanguage = languages[target.selectedItemPosition]
        status.text = "در حال تشخیص زبان..."
        val sourcePosition = source.selectedItemPosition
        if (sourcePosition == 0) {
            val identifier = LanguageIdentification.getClient()
            identifier.identifyLanguage(text)
                .addOnSuccessListener { detected ->
                    identifier.close()
                    if (detected == "und") status.text = "زبان متن تشخیص داده نشد؛ زبان مبدأ را دستی انتخاب کن."
                    else translateWith(detected, targetLanguage.code, text)
                }
                .addOnFailureListener {
                    identifier.close()
                    status.text = "تشخیص زبان ناموفق بود. زبان مبدأ را دستی انتخاب کن."
                }
        } else {
            translateWith(languages[sourcePosition - 1].code, targetLanguage.code, text)
        }
    }

    private fun translateWith(sourceCode: String, targetCode: String, text: String) {
        val sourceTag = TranslateLanguage.fromLanguageTag(sourceCode)
        val targetTag = TranslateLanguage.fromLanguageTag(targetCode)
        if (sourceTag == null || targetTag == null) {
            status.text = "این زبان در موتور ترجمه پشتیبانی نمی‌شود."
            return
        }
        if (sourceTag == targetTag) {
            output.text = text
            status.text = "زبان مبدأ و مقصد یکسان هستند."
            return
        }
        status.text = "در حال بررسی مدل‌های دانلودشده..."
        RemoteModelManager.getInstance()
            .getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { models ->
                val downloaded = models.map { it.language }.toSet()
                val missing = listOf(sourceCode, targetCode).distinct().filter { !downloaded.contains(it) }
                if (missing.isNotEmpty()) {
                    status.text = "مدل زبان مبدأ یا مقصد دانلود نشده است. ابتدا از صفحه دانلودها آن را دریافت کن."
                    toast("ابتدا مدل هر دو زبان را از بخش دانلودها دریافت کن.")
                    return@addOnSuccessListener
                }
                val translator = Translation.getClient(
                    TranslatorOptions.Builder().setSourceLanguage(sourceTag).setTargetLanguage(targetTag).build()
                )
                status.text = "مدل‌ها آماده‌اند؛ در حال ترجمه..."
                translator.translate(text)
                    .addOnSuccessListener { translated ->
                        output.text = translated
                        status.text = "ترجمه انجام شد."
                        history.add(0, "$text\n→ $translated")
                        if (history.size > 50) history.removeAt(history.lastIndex)
                        translator.close()
                    }
                    .addOnFailureListener {
                        status.text = "ترجمه انجام نشد: " + (it.localizedMessage ?: "خطای نامشخص")
                        translator.close()
                    }
            }
            .addOnFailureListener {
                status.text = "بررسی مدل‌های دانلودشده ناموفق بود."
            }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
