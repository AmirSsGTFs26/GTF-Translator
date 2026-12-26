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
import com.google.mlkit.nl.translate.*
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification

class MainActivity : Activity() {
    private val languages = listOf(
        Language("تشخیص خودکار", "auto"),
        Language("فارسی", "fa"),
        Language("English", "en"),
        Language("日本語", "ja"),
        Language("العربية", "ar"),
        Language("Deutsch", "de"),
        Language("Français", "fr"),
        Language("Español", "es"),
        Language("Русский", "ru"),
        Language("한국어", "ko"),
        Language("中文", "zh")
    )
    private lateinit var source: Spinner
    private lateinit var target: Spinner
    private lateinit var input: EditText
    private lateinit var output: TextView
    private lateinit var status: TextView
    private lateinit var historyView: TextView
    private lateinit var style: Spinner
    private var dark = false
    private val history = mutableListOf<String>()

    data class Language(val title: String, val code: String)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dark = getPreferences(MODE_PRIVATE).getBoolean("dark", false)
        buildScreen()
    }

    private fun buildScreen() {
        val bg = if (dark) Color.rgb(22, 25, 32) else Color.rgb(245, 247, 251)
        val fg = if (dark) Color.WHITE else Color.rgb(28, 35, 48)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 18, 18, 18)
            setBackgroundColor(bg)
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 12)
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        content.addView(label("GTF TRANSLATOR", 25, fg, true))
        content.addView(label("مترجم آفلاین چندزبانه", 15, fg, false))
        content.addView(label("زبان مبدأ", 14, fg, true))
        source = spinner(languages.map { it.title }, 0)
        content.addView(source)
        content.addView(label("زبان مقصد", 14, fg, true))
        target = spinner(languages.drop(1).map { it.title }, 0)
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

        content.addView(label("سبک ترجمه", 14, fg, true))
        style = spinner(listOf("دوستانه", "عامیانه", "رسمی"), 0)
        content.addView(style)
        content.addView(label("انتخاب سبک فعلاً نمایشی است و هنوز لحن خروجی را تغییر نمی‌دهد.", 12, fg, false))

        content.addView(label("متن ورودی", 14, fg, true))
        input = EditText(this).apply {
            hint = "متن موردنظر برای ترجمه را بنویس..."
            minLines = 4
            gravity = Gravity.TOP or Gravity.START
            setTextColor(fg)
            setHintTextColor(if (dark) Color.LTGRAY else Color.GRAY)
            setBackgroundColor(if (dark) Color.rgb(39, 44, 54) else Color.WHITE)
            setPadding(12, 12, 12, 12)
        }
        content.addView(input, LinearLayout.LayoutParams(-1, 150))
        content.addView(Button(this).apply {
            text = "ترجمه"
            setOnClickListener { startTranslation() }
        })

        content.addView(label("نتیجه ترجمه", 14, fg, true))
        output = TextView(this).apply {
            text = "ترجمه اینجا نمایش داده می‌شود."
            textSize = 17f
            setTextColor(fg)
            setPadding(14, 14, 14, 14)
            setBackgroundColor(if (dark) Color.rgb(39, 44, 54) else Color.WHITE)
            minHeight = 120
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        content.addView(output, LinearLayout.LayoutParams(-1, -2))

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Button(this).apply {
            text = "کپی"
            setOnClickListener {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("GTF Translation", output.text))
                toast("ترجمه کپی شد")
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Button(this).apply {
            text = "تاریخچه"
            setOnClickListener {
                historyView.visibility = if (historyView.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        actions.addView(Button(this).apply {
            text = if (dark) "روشن" else "تاریک"
            setOnClickListener {
                dark = !dark
                getPreferences(MODE_PRIVATE).edit().putBoolean("dark", dark).apply()
                buildScreen()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(actions)

        historyView = label("", 13, fg, false).apply { visibility = View.GONE }
        content.addView(historyView)
        status = label("آماده | در اولین ترجمه، مدل زبان دانلود می‌شود.", 12, fg, false)
        root.addView(status)
        setContentView(root)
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
        val targetLanguage = languages[target.selectedItemPosition + 1]
        status.text = "در حال تشخیص زبان و آماده‌سازی مدل..."
        val sourceChoice = languages[source.selectedItemPosition]
        if (sourceChoice.code == "auto") {
            val identifier = LanguageIdentification.getClient()
            identifier.identifyLanguage(text)
                .addOnSuccessListener { detected ->
                    identifier.close()
                    if (detected == "und") {
                        status.text = "زبان متن تشخیص داده نشد؛ زبان مبدأ را دستی انتخاب کن."
                    } else {
                        translateWith(detected, targetLanguage.code, text)
                    }
                }
                .addOnFailureListener {
                    identifier.close()
                    status.text = "تشخیص زبان ناموفق بود. زبان مبدأ را دستی انتخاب کن."
                }
        } else {
            translateWith(sourceChoice.code, targetLanguage.code, text)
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
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceTag)
            .setTargetLanguage(targetTag)
            .build()
        val translator = Translation.getClient(options)
        val conditions = DownloadConditions.Builder().build()
        status.text = "در حال بررسی/دریافت مدل زبان؛ لطفاً صبر کن..."
        translator.downloadModelIfNeeded(conditions)
            .addOnSuccessListener {
                status.text = "مدل آماده شد؛ در حال ترجمه..."
                translator.translate(text)
                    .addOnSuccessListener { translated ->
                        output.text = translated
                        status.text = "ترجمه انجام شد؛ مدل برای استفاده آفلاین روی گوشی می‌ماند."
                        history.add(0, "$text\n→ $translated")
                        if (history.size > 30) history.removeAt(history.lastIndex)
                        historyView.text = history.joinToString("\n\n──────────\n\n")
                        translator.close()
                    }
                    .addOnFailureListener {
                        status.text = "ترجمه انجام نشد: " + (it.localizedMessage ?: "خطای نامشخص")
                        translator.close()
                    }
            }
            .addOnFailureListener {
                status.text = "دریافت مدل ناموفق بود. اینترنت را بررسی و دوباره تلاش کن."
                translator.close()
            }
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
