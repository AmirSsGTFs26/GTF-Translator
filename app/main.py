import customtkinter as ctk
from tkinter import messagebox
import argostranslate.translate as argos_translate
import json
from pathlib import Path
from datetime import datetime

APP_DIR = Path(__file__).resolve().parent
DATA_DIR = APP_DIR / "data"
DATA_DIR.mkdir(exist_ok=True)
HISTORY_FILE = DATA_DIR / "history.json"

LANGUAGES = {
    "تشخیص خودکار": None,
    "فارسی": "fa",
    "English": "en",
    "日本語": "ja",
    "العربية": "ar",
    "Deutsch": "de",
    "Français": "fr",
    "Español": "es",
    "Русский": "ru",
    "한국어": "ko",
    "中文": "zh",
}

STYLES = {
    "عامیانه": "محاوره‌ای و روزمره",
    "دوستانه": "طبیعی، صمیمی و مؤدبانه",
    "رسمی": "رسمی و محترمانه",
}

ctk.set_appearance_mode("dark")
ctk.set_default_color_theme("blue")


def detect_language(text):
    for ch in text:
        code = ord(ch)
        if 0x3040 <= code <= 0x30FF or 0x4E00 <= code <= 0x9FFF:
            return "ja"
        if 0x0600 <= code <= 0x06FF:
            if any(c in text for c in "پچژگکی"):
                return "fa"
            return "ar"
    return "en"


def load_history():
    try:
        data = json.loads(HISTORY_FILE.read_text(encoding="utf-8"))
        return data if isinstance(data, list) else []
    except (OSError, json.JSONDecodeError):
        return []


def save_history(items):
    HISTORY_FILE.write_text(
        json.dumps(items[-200:], ensure_ascii=False, indent=2),
        encoding="utf-8"
    )


def translate_offline(text, source_code, target_code):
    """Translate directly, or through English when both language packs exist."""
    installed = argos_translate.get_installed_languages()
    by_code = {language.code: language for language in installed}

    if source_code not in by_code or target_code not in by_code:
        raise RuntimeError(
            "بسته زبانی مبدأ یا مقصد نصب نیست. ابتدا مدل‌های لازم را دریافت و نصب کن."
        )

    source_lang = by_code[source_code]
    target_lang = by_code[target_code]

    direct_error = None
    try:
        return source_lang.get_translation(target_lang).translate(text)
    except Exception as exc:
        direct_error = exc
        if source_code == "en" or target_code == "en":
            raise RuntimeError(
                "مدل مستقیم این جفت‌زبان نصب نیست. مدل مناسب را نصب کن."
            ) from direct_error

    if "en" not in by_code:
        raise RuntimeError(
            "برای ترجمه بین این دو زبان، مدل‌های واسطه انگلیسی لازم است."
        ) from direct_error

    english = by_code["en"]
    try:
        first = source_lang.get_translation(english).translate(text)
        return english.get_translation(target_lang).translate(first)
    except Exception as route_error:
        raise RuntimeError(
            "مسیر ترجمه از طریق انگلیسی در مدل‌های نصب‌شده پیدا نشد."
        ) from route_error


class GTFTranslator(ctk.CTk):
    def __init__(self):
        super().__init__()
        self.title("GTF Translator")
        self.geometry("1000x720")
        self.minsize(820, 620)
        self.history = load_history()
        self._build_ui()

    def _build_ui(self):
        self.grid_columnconfigure(0, weight=1)
        self.grid_rowconfigure(2, weight=1)

        header = ctk.CTkFrame(self, corner_radius=18)
        header.grid(row=0, column=0, padx=22, pady=(22, 12), sticky="ew")
        header.grid_columnconfigure(0, weight=1)

        ctk.CTkLabel(
            header, text="GTF TRANSLATOR",
            font=ctk.CTkFont(size=27, weight="bold")
        ).grid(row=0, column=0, padx=22, pady=(18, 2), sticky="w")
        ctk.CTkLabel(
            header, text="مترجم چندزبانه آفلاین | Offline Translation",
            font=ctk.CTkFont(size=13), text_color=("gray35", "gray70")
        ).grid(row=1, column=0, padx=23, pady=(0, 17), sticky="w")

        controls = ctk.CTkFrame(self, corner_radius=16)
        controls.grid(row=1, column=0, padx=22, pady=8, sticky="ew")
        for col in range(3):
            controls.grid_columnconfigure(col, weight=1)

        self.source = ctk.CTkOptionMenu(
            controls, values=list(LANGUAGES.keys()), width=220
        )
        self.source.set("تشخیص خودکار")
        self.source.grid(row=0, column=0, padx=12, pady=16, sticky="ew")

        ctk.CTkButton(
            controls, text="⇄", width=48, command=self.swap_languages
        ).grid(row=0, column=1, padx=8, pady=16)

        self.target = ctk.CTkOptionMenu(
            controls, values=[k for k in LANGUAGES if k != "تشخیص خودکار"],
            width=220
        )
        self.target.set("فارسی")
        self.target.grid(row=0, column=2, padx=12, pady=16, sticky="ew")

        body = ctk.CTkFrame(self, corner_radius=16)
        body.grid(row=2, column=0, padx=22, pady=8, sticky="nsew")
        body.grid_columnconfigure((0, 1), weight=1)
        body.grid_rowconfigure(1, weight=1)

        ctk.CTkLabel(
            body, text="متن ورودی",
            font=ctk.CTkFont(size=15, weight="bold")
        ).grid(row=0, column=0, padx=16, pady=(15, 7), sticky="w")
        ctk.CTkLabel(
            body, text="ترجمه",
            font=ctk.CTkFont(size=15, weight="bold")
        ).grid(row=0, column=1, padx=16, pady=(15, 7), sticky="w")

        self.input_box = ctk.CTkTextbox(body, corner_radius=12, wrap="word")
        self.input_box.grid(
            row=1, column=0, padx=(14, 7), pady=(0, 14), sticky="nsew"
        )
        self.output_box = ctk.CTkTextbox(body, corner_radius=12, wrap="word")
        self.output_box.grid(
            row=1, column=1, padx=(7, 14), pady=(0, 14), sticky="nsew"
        )
        self.output_box.configure(state="disabled")

        footer = ctk.CTkFrame(self, corner_radius=16)
        footer.grid(row=3, column=0, padx=22, pady=(8, 22), sticky="ew")
        footer.grid_columnconfigure(1, weight=1)

        ctk.CTkLabel(footer, text="سبک ترجمه:").grid(
            row=0, column=0, padx=(14, 8), pady=14
        )
        self.style = ctk.CTkSegmentedButton(
            footer, values=list(STYLES.keys())
        )
        self.style.set("دوستانه")
        self.style.grid(row=0, column=1, padx=8, pady=14, sticky="ew")

        ctk.CTkButton(
            footer, text="ترجمه", width=130, command=self.translate
        ).grid(row=0, column=2, padx=8, pady=14)
        ctk.CTkButton(
            footer, text="کپی ترجمه", width=110, command=self.copy_result
        ).grid(row=0, column=3, padx=8, pady=14)
        ctk.CTkButton(
            footer, text="تاریخچه", width=95, command=self.show_history,
            fg_color=("gray70", "gray25"), text_color=("gray10", "white")
        ).grid(row=0, column=4, padx=(8, 14), pady=14)

        self.status = ctk.CTkLabel(
            self, text="آماده | ترجمه با بسته‌های زبانی نصب‌شده انجام می‌شود",
            text_color=("gray35", "gray70"), font=ctk.CTkFont(size=12)
        )
        self.status.grid(row=4, column=0, padx=24, pady=(0, 12), sticky="w")

    def set_output(self, text):
        self.output_box.configure(state="normal")
        self.output_box.delete("1.0", "end")
        self.output_box.insert("1.0", text)
        self.output_box.configure(state="disabled")

    def translate(self):
        text = self.input_box.get("1.0", "end").strip()
        if not text:
            messagebox.showinfo("GTF Translator", "ابتدا متن موردنظر را وارد کن.")
            return

        source_name = self.source.get()
        target_name = self.target.get()
        source_code = LANGUAGES[source_name] or detect_language(text)
        target_code = LANGUAGES[target_name]

        if source_code == target_code:
            messagebox.showwarning("زبان یکسان", "زبان مبدأ و مقصد یکسان هستند.")
            return

        try:
            result = translate_offline(text, source_code, target_code)
            self.set_output(result)
            self.status.configure(
                text=f"ترجمه انجام شد | {source_name} ← {target_name} | سبک انتخابی: {self.style.get()}"
            )
            self.history.append({
                "time": datetime.now().strftime("%Y-%m-%d %H:%M"),
                "source": source_name,
                "target": target_name,
                "style": self.style.get(),
                "input": text,
                "output": result,
            })
            save_history(self.history)
        except Exception as exc:
            self.status.configure(text="ترجمه انجام نشد")
            messagebox.showwarning("بسته زبانی لازم است", str(exc))

    def swap_languages(self):
        source_name = self.source.get()
        target_name = self.target.get()
        if source_name == "تشخیص خودکار":
            messagebox.showinfo(
                "توجه", "برای جابه‌جایی، ابتدا زبان مبدأ را مشخص کن."
            )
            return
        self.source.set(target_name)
        self.target.set(source_name)

    def copy_result(self):
        result = self.output_box.get("1.0", "end").strip()
        if result:
            self.clipboard_clear()
            self.clipboard_append(result)
            self.status.configure(text="ترجمه کپی شد.")

    def show_history(self):
        win = ctk.CTkToplevel(self)
        win.title("تاریخچه ترجمه‌ها")
        win.geometry("760x520")
        box = ctk.CTkTextbox(win, wrap="word")
        box.pack(fill="both", expand=True, padx=14, pady=14)
        if not self.history:
            box.insert("end", "هنوز ترجمه‌ای ذخیره نشده است.")
        else:
            for item in reversed(self.history[-100:]):
                box.insert(
                    "end",
                    f"{item.get('time', '')} | {item.get('source', '')} → "
                    f"{item.get('target', '')} | {item.get('style', '')}\n"
                    f"ورودی: {item.get('input', '')}\n"
                    f"خروجی: {item.get('output', '')}\n"
                    + "─" * 55 + "\n"
                )
        box.configure(state="disabled")


if __name__ == "__main__":
    app = GTFTranslator()
    app.mainloop()
