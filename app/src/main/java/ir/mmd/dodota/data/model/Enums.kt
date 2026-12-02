package ir.mmd.dodota.data.model

import androidx.annotation.StringRes
import ir.mmd.dodota.R

enum class TransactionType(val title: String, @StringRes val titleRes: Int) {
    INCOME("درآمد", R.string.enum_tx_income),
    EXPENSE("هزینه", R.string.enum_tx_expense),
    TRANSFER("انتقال", R.string.enum_tx_transfer)
}

enum class AccountType(val title: String, @StringRes val titleRes: Int, val defaultIconName: String) {
    WALLET("کیف پول", R.string.enum_acc_wallet, "wallet"),
    CASH("پول نقد", R.string.enum_acc_cash, "cash"),
    BANK_CARD("کارت بانکی", R.string.enum_acc_bank_card, "card"),
    BANK_ACCOUNT("حساب بانکی", R.string.enum_acc_bank_account, "account"),
    SAVINGS("پس‌انداز", R.string.enum_acc_savings, "savings"),
    CUSTOM("حساب دلخواه", R.string.enum_acc_custom, "custom")
}

enum class DebtType(val title: String, @StringRes val titleRes: Int) {
    DEBT_I_OWE("بدهی", R.string.enum_debt_owe),
    RECEIVABLE_OWED_TO_ME("طلب", R.string.enum_debt_receivable)
}

enum class DebtStatus(val title: String, @StringRes val titleRes: Int) {
    ACTIVE("فعال", R.string.enum_debt_status_active),
    SETTLED("تسویه‌شده", R.string.enum_debt_status_settled),
    OVERDUE("عقب‌افتاده", R.string.enum_debt_status_overdue)
}

enum class RecurrenceInterval(val title: String, @StringRes val titleRes: Int) {
    DAILY("روزانه", R.string.enum_rec_daily),
    WEEKLY("هفتگی", R.string.enum_rec_weekly),
    MONTHLY("ماهانه", R.string.enum_rec_monthly),
    YEARLY("سالانه", R.string.enum_rec_yearly),
    CUSTOM("دوره‌ای", R.string.enum_rec_custom)
}

enum class ReminderTargetType(val title: String, @StringRes val titleRes: Int) {
    DEBT("بدهی/طلب", R.string.enum_rem_debt),
    INSTALLMENT("قسط وام", R.string.enum_rem_installment),
    RECURRING("پرداخت دوره‌ای", R.string.enum_rem_recurring),
    BUDGET("هشدار بودجه", R.string.enum_rem_budget),
    CUSTOM("یادآور دلخواه", R.string.enum_rem_custom)
}

enum class AssetType(val title: String, @StringRes val titleRes: Int) {
    GOLD("طلا و سکه", R.string.enum_asset_gold),
    CAR("خودرو", R.string.enum_asset_car),
    PROPERTY("املاک و زمین", R.string.enum_asset_property),
    ELECTRONICS("کالای دیجیتال", R.string.enum_asset_electronics),
    INVESTMENT("بورس و سرمایه‌گذاری", R.string.enum_asset_investment),
    OTHER("سایر دارایی‌ها", R.string.enum_asset_other)
}

enum class AppCurrency(
    val title: String,
    @StringRes val titleRes: Int,
    val unitName: String,
    val code: String,
    val isEnglishDigits: Boolean
) {
    TOMAN("تومان (ارقام فارسی)", R.string.enum_curr_toman, "تومان", "IRT", false),
    RIAL("ریال (ارقام فارسی)", R.string.enum_curr_rial, "ریال", "IRR", false),
    TOMAN_ENGLISH("تومان با ارقام انگلیسی", R.string.enum_curr_toman_en, "تومان", "IRT_EN", true),
    RIAL_ENGLISH("ریال با ارقام انگلیسی", R.string.enum_curr_rial_en, "ریال", "IRR_EN", true)
}

enum class AppThemeMode(
    val title: String,
    val subtitle: String = "",
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int
) {
    VIP_RED("VIP Red (شیشه‌ای و قرمز اسپرت)", "طراحی اختصاصی مشکی-قرمز با حالت شیشه‌ای لوکس", R.string.enum_theme_vip_red, R.string.enum_theme_vip_red_sub),
    SYSTEM("خودکار سیستم", "هماهنگ با تنظیمات حالت شب/روز گوشی", R.string.enum_theme_system, R.string.enum_theme_system_sub),
    LIGHT("روز (روشن)", "تم روشن تمیز و استاندارد", R.string.enum_theme_light, R.string.enum_theme_light_sub),
    DARK("شب (تاریک)", "تم تیره و مدرن برای محیط‌های کم‌نور", R.string.enum_theme_dark, R.string.enum_theme_dark_sub),
    BLUBANK("بلو رویال (ترکیبی)", "ترکیب آبی نئون و سرمه‌ای پریمیوم", R.string.enum_theme_blubank, R.string.enum_theme_blubank_sub),
    EMERALD("زمرد و مینت (ترکیبی)", "ترکیب سبز زمردی و نعنایی شیک", R.string.enum_theme_emerald, R.string.enum_theme_emerald_sub),
    SUNSET("غروب نئونی (ترکیبی)", "ترکیب ارغوانی و نارنجی درخشان", R.string.enum_theme_sunset, R.string.enum_theme_sunset_sub),
    GOLD("طلایی کریپتو (ترکیبی)", "ترکیب طلایی لوکس با پس‌زمینه زغالی", R.string.enum_theme_gold, R.string.enum_theme_gold_sub),
    PURPLE("بنفش کهکشانی (ترکیبی)", "ترکیب بنفش سلطنتی و یاسی", R.string.enum_theme_purple, R.string.enum_theme_purple_sub),
    BLACK("مشکی اولد (OLED)", "سیاه خالص جهت صرفه‌جویی باتری", R.string.enum_theme_black, R.string.enum_theme_black_sub)
}

enum class PriorityLevel(val title: String, @StringRes val titleRes: Int, val colorHex: String) {
    URGENT("فوری و ضروری", R.string.enum_prio_urgent, "#EF4444"),
    HIGH("مهم و اولویت‌دار", R.string.enum_prio_high, "#F59E0B"),
    MEDIUM("عادی", R.string.enum_prio_medium, "#3B82F6"),
    LOW("کم‌اهمیت", R.string.enum_prio_low, "#64748B")
}

enum class AppFontFamilyOption(
    val title: String,
    val subtitle: String,
    val badge: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    @StringRes val badgeRes: Int
) {
    VAZIRMATN("وزیرمتن (پیش‌فرض)", "مدرن، خوانا و استاندارد برای محیط‌های مالی", "پیشنهادی", R.string.enum_font_vazirmatn, R.string.enum_font_vazirmatn_sub, R.string.enum_font_vazirmatn_badge),
    CAIRO("کایرو (Cairo)", "طراحی هندسی، شیک و مدرن مناسب داشبوردهای دیجیتال", "فین‌تک", R.string.enum_font_cairo, R.string.enum_font_cairo_sub, R.string.enum_font_cairo_badge),
    ALMARAI("المراعی (Almarai)", "ظریف، مینیمال و بسیار تمیز برای اعداد و جداول", "مینیمال", R.string.enum_font_almarai, R.string.enum_font_almarai_sub, R.string.enum_font_almarai_badge),
    RUBIK("روبیک (Rubik)", "لبه‌های گرد و نرم با حس صمیمی و مدرن", "فانتزی مدرن", R.string.enum_font_rubik, R.string.enum_font_rubik_sub, R.string.enum_font_rubik_badge),
    LALEZAR("لاله‌زار (Lalezar)", "ضخیم، گرافیکی و پرانرژی برای نمایش درشت و بولد", "گرافیکی", R.string.enum_font_lalezar, R.string.enum_font_lalezar_sub, R.string.enum_font_lalezar_badge),
    MARKAZI("مرکزی (Markazi)", "کلاسیک، رسمی و مناسب متون طولانی و گزارش‌ها", "رسمی", R.string.enum_font_markazi, R.string.enum_font_markazi_sub, R.string.enum_font_markazi_badge),
    MIRZA("میرزا (Mirza)", "سبک خوشنویسی و اصیل ایرانی با جلوه هنری", "هنری", R.string.enum_font_mirza, R.string.enum_font_mirza_sub, R.string.enum_font_mirza_badge),
    NOTO_NASKH("نسخ (Noto Naskh)", "فونت سنتی و مطبوعاتی با خوانایی بسیار بالا", "کلاسیک", R.string.enum_font_noto, R.string.enum_font_noto_sub, R.string.enum_font_noto_badge)
}

enum class AppFontSizePreset(
    val title: String,
    @StringRes val titleRes: Int,
    val scale: Float
) {
    EXTRA_SMALL("خیلی کوچک", R.string.enum_font_size_xs, 0.85f),
    SMALL("کوچک", R.string.enum_font_size_s, 0.92f),
    NORMAL("استاندارد", R.string.enum_font_size_n, 1.00f),
    MEDIUM_LARGE("نسبتاً درشت", R.string.enum_font_size_ml, 1.08f),
    LARGE("درشت", R.string.enum_font_size_l, 1.16f),
    EXTRA_LARGE("خیلی درشت", R.string.enum_font_size_xl, 1.25f);

    companion object {
        fun fromScale(scale: Float): AppFontSizePreset {
            return entries.minByOrNull { kotlin.math.abs(it.scale - scale) } ?: NORMAL
        }
    }
}

enum class AppDesignMode(
    val title: String,
    val subtitle: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int
) {
    CLASSIC("کلاسیک دودوتا", "طراحی اختصاصی فعلی و تم‌های رنگی کلاسیک", R.string.enum_design_classic, R.string.enum_design_classic_sub),
    LIQUID_GLASS("لیکوئید گلس", "شیشه زنده بازتاب‌دار، پس‌زمینه پویا و نوار شناور", R.string.enum_design_glass, R.string.enum_design_glass_sub)
}

enum class GlassMaterial(val title: String, @StringRes val titleRes: Int) {
    Clear("شفاف (Clear)", R.string.enum_glass_mat_clear),
    Tinted("مات رنگی (Tinted)", R.string.enum_glass_mat_tinted)
}

enum class GlassAppearanceMode(val title: String, @StringRes val titleRes: Int) {
    Automatic("خودکار سیستم", R.string.enum_glass_app_auto),
    Light("روشن", R.string.enum_glass_app_light),
    Dark("تاریک", R.string.enum_glass_app_dark)
}

enum class GlassWallpaper(val title: String, @StringRes val titleRes: Int) {
    Live("زنده (مه)", R.string.enum_glass_wp_live),
    Lagoon("تالاب آبی", R.string.enum_glass_wp_lagoon),
    Dusk("گرگ‌ومیش", R.string.enum_glass_wp_dusk),
    Graphite("گرافیت", R.string.enum_glass_wp_graphite),
    Plain("ساده", R.string.enum_glass_wp_plain)
}

enum class GlassTint(val title: String, @StringRes val titleRes: Int) {
    Blue("آبی", R.string.enum_tint_blue),
    Indigo("نیلی", R.string.enum_tint_indigo),
    Purple("بنفش", R.string.enum_tint_purple),
    Pink("صورتی", R.string.enum_tint_pink),
    Red("قرمز", R.string.enum_tint_red),
    Orange("نارنجی", R.string.enum_tint_orange),
    Green("سبز", R.string.enum_tint_green),
    Mint("نعنایی", R.string.enum_tint_mint),
    Teal("فیروزه‌ای", R.string.enum_tint_teal),
    Cyan("آسمانی", R.string.enum_tint_cyan),
    Brown("قهوه‌ای", R.string.enum_tint_brown),
    Graphite("طوسی", R.string.enum_tint_graphite)
}

data class GlassPrefs(
    val material: GlassMaterial = GlassMaterial.Clear,
    val appearance: GlassAppearanceMode = GlassAppearanceMode.Automatic,
    val wallpaper: GlassWallpaper = GlassWallpaper.Live,
    val tint: GlassTint = GlassTint.Blue,
    val glassLists: Boolean = true,
    val shrinkTabBar: Boolean = true,
    val motionHighlights: Boolean = false,
    val reduceTransparency: Boolean = false,
    val homeGauges: Boolean = true,
    val homeSparklines: Boolean = true,
    val homeAccountsStrip: Boolean = true,
    val homeToolsGrid: Boolean = true
)


