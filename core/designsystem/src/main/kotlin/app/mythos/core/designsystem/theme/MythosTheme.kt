package app.mythos.core.designsystem.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mythos.core.model.AccentTheme
import app.mythos.core.model.AppFontOption
import app.mythos.core.model.AppLanguageOption
import app.mythos.core.model.GlassUiIntensity

/**
 * MYTHOS Cinema OLED Palette.
 * Pure #000000 void canvas with crisp elevated obsidian planes and hairline specular rims
 * so artwork, typography, and hero billboards pop with Netflix-grade contrast.
 */
object MythosColors {
    val Void = Color(0xFF000000)
    val Abyss = Color(0xFF101014)
    val Mist = Color(0xFF1A1A21)
    val Elevated = Color(0xFF25252E)
    val Scrim = Color(0xCC000000)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8BCC8)
    val TextMuted = Color(0xFF7D8394)
    val HairlineSubtle = Color(0x1BFFFFFF)
    val HairlineStrong = Color(0x33FFFFFF)
    val LivePulse = Color(0xFFE50914)
    val GoldRating = Color(0xFFF5C518)
    val PositiveMatch = Color(0xFF46D369)
}

enum class MythosWidthClass {
    COMPACT,   // Phone portrait (< 600dp)
    MEDIUM,    // Small tablet portrait / phone landscape (600..839dp)
    EXPANDED,  // Rotated tablet / large tablet / desktop (>= 840dp)
}

/**
 * Responsive layout metrics derived purely from current viewport size.
 * Updates live during tablet rotation without activity recreation.
 */
@Immutable
data class MythosLayoutSpec(
    val widthDp: Int = 412,
    val heightDp: Int = 915,
    val widthClass: MythosWidthClass = MythosWidthClass.COMPACT,
    /**
     * How much room the bottom dock takes, measured from the dock's own settings rather than
     * assumed. The dock is tunable — an 84dp bar under a 96dp orb with a 30dp lift is 134dp before
     * the navigation inset, so a fixed 132dp put the last row of every list behind it at exactly
     * the settings the settings screen invites.
     */
    val dockClearanceDp: Float = 132f,
) {
    val isLandscape: Boolean get() = widthDp > heightDp
    val isMediumOrWider: Boolean get() = widthClass != MythosWidthClass.COMPACT
    val isExpanded: Boolean get() = widthClass == MythosWidthClass.EXPANDED
    val isWideBillboard: Boolean get() = (isExpanded || (isMediumOrWider && isLandscape))
    val isShortLandscape: Boolean get() = isLandscape && heightDp < 520

    val edgePadding: Dp
        get() = when {
            isShortLandscape -> 20.dp
            widthClass == MythosWidthClass.COMPACT -> 16.dp
            widthClass == MythosWidthClass.MEDIUM -> 24.dp
            else -> 34.dp
        }

    val posterWidth: Dp
        get() = when {
            isShortLandscape -> 108.dp
            widthClass == MythosWidthClass.COMPACT -> 114.dp
            widthClass == MythosWidthClass.MEDIUM -> 138.dp
            else -> 158.dp
        }

    val landscapeCardWidth: Dp
        get() = when {
            isShortLandscape -> 196.dp
            widthClass == MythosWidthClass.COMPACT -> 212.dp
            widthClass == MythosWidthClass.MEDIUM -> 252.dp
            else -> 288.dp
        }

    val cwCardWidth: Dp
        get() = when {
            isShortLandscape -> 192.dp
            widthClass == MythosWidthClass.COMPACT -> 196.dp
            widthClass == MythosWidthClass.MEDIUM -> 236.dp
            else -> 272.dp
        }

    val posterGridMinSize: Dp
        get() = when {
            isShortLandscape -> 90.dp
            widthClass == MythosWidthClass.COMPACT -> 82.dp
            widthClass == MythosWidthClass.MEDIUM -> 104.dp
            else -> 116.dp
        }

    val landscapeGridMinSize: Dp
        get() = when {
            isShortLandscape -> 148.dp
            widthClass == MythosWidthClass.COMPACT -> 140.dp
            widthClass == MythosWidthClass.MEDIUM -> 168.dp
            else -> 192.dp
        }

    val heroHeight: Dp
        get() = when {
            isShortLandscape -> (heightDp * 0.80f).coerceIn(260f, 360f).dp
            isWideBillboard -> (heightDp * 0.60f).coerceIn(380f, 520f).dp
            isMediumOrWider -> (heightDp * 0.54f).coerceIn(400f, 520f).dp
            else -> (heightDp * 0.54f).coerceIn(390f, 500f).dp
        }

    val detailsHeroHeight: Dp
        get() = when {
            isShortLandscape -> (heightDp * 0.78f).coerceIn(260f, 360f).dp
            isWideBillboard -> (heightDp * 0.56f).coerceIn(340f, 480f).dp
            isMediumOrWider -> (widthDp * 0.52f).coerceIn(320f, 460f).dp
            else -> (widthDp * 0.60f).coerceIn(236f, 340f).dp
        }

    /**
     * Clearance for the bottom pill dock — the same on phones, tablets and foldables. The dock is
     * tunable now, and a 96dp orb with its lift makes a bar 127dp tall; 112dp of clearance left the
     * last row of a list sitting under it.
     */
    val bottomContentPadding: Dp
        get() = dockClearanceDp.dp.coerceAtLeast(132.dp)
}

@Composable
fun rememberMythosLayoutSpec(dockClearance: Dp = 132.dp): MythosLayoutSpec {
    val cfg = LocalConfiguration.current
    val w = cfg.screenWidthDp
    val h = cfg.screenHeightDp
    val cls = when {
        w >= 840 -> MythosWidthClass.EXPANDED
        w >= 600 -> MythosWidthClass.MEDIUM
        else -> MythosWidthClass.COMPACT
    }
    return androidx.compose.runtime.remember(w, h, cls, dockClearance) {
        MythosLayoutSpec(
            widthDp = w,
            heightDp = h,
            widthClass = cls,
            dockClearanceDp = dockClearance.value,
        )
    }
}

@Immutable
data class MythosTokens(
    val accent: Color = Color(0xFFE50914),
    val accentDeep: Color = Color(0xFF7F1D1D),
    val ambientHeroTint: Color = Color(0xFF280608),
    val canvasColor: Color = MythosColors.Void,
    val surfaceColor: Color = MythosColors.Abyss,
    val mistColor: Color = MythosColors.Mist,
    val elevatedColor: Color = MythosColors.Elevated,
    val backgroundMode: app.mythos.core.model.BackgroundMode = app.mythos.core.model.BackgroundMode.AMOLED,
    val glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    val dynamicBackgroundEnabled: Boolean = true,
    val catalogAccentUnderline: Boolean = false,
    val screenEdgePadding: Dp = 18.dp,
    val railItemGap: Dp = 10.dp,
)

val LocalMythosTokens = staticCompositionLocalOf { MythosTokens() }
val LocalMythosLayout = staticCompositionLocalOf { MythosLayoutSpec() }
val LocalMythosStrings = staticCompositionLocalOf { mythosStringsFor(AppLanguageOption.ENGLISH) }

@Immutable
data class MythosStrings(
    val settingsTitle: String = "Settings",
    val searchPlaceholder: String = "Search settings...",
    val groupYou: String = "You",
    val groupLook: String = "Look",
    val groupWatch: String = "Watch",
    val groupServices: String = "Services",
    val groupSystem: String = "System",
    val catAccount: String = "Account",
    val catAppearance: String = "Appearance",
    val catLayout: String = "Layout",
    val catContentDiscovery: String = "Content & Discovery",
    val catPlayback: String = "Playback",
    val catDownloads: String = "Downloads",
    val catIntegrations: String = "Integrations",
    val catTracking: String = "Tracking",
    val catNotifications: String = "Notifications",
    val catAdvanced: String = "Advanced",
    val catAbout: String = "About",
    val catCollections: String = "Collections",
    val catCatalogs: String = "Catalogs",
    val catSearch: String = "Search & Discover",
    val save: String = "Save",
    val update: String = "Update",
    val clear: String = "Clear",
    val cancel: String = "Cancel",
    val pasteJson: String = "Paste JSON",
    val languageAndFont: String = "Language & Font",
)

fun mythosStringsFor(language: AppLanguageOption): MythosStrings = when (language) {
    AppLanguageOption.ENGLISH -> MythosStrings()
    AppLanguageOption.BANGLA -> MythosStrings(
        settingsTitle = "সেটিংস",
        searchPlaceholder = "সেটিংস খুঁজুন...",
        groupYou = "আপনি",
        groupLook = "চেহারা",
        groupWatch = "দেখা",
        groupServices = "সার্ভিস",
        groupSystem = "সিস্টেম",
        catAccount = "অ্যাকাউন্ট",
        catAppearance = "অ্যাপিয়ারেন্স",
        catLayout = "লেআউট",
        catContentDiscovery = "কন্টেন্ট ও ডিসকভারি",
        catPlayback = "প্লেব্যাক",
        catDownloads = "ডাউনলোড",
        catIntegrations = "ইন্টিগ্রেশন",
        catTracking = "ট্র্যাকিং",
        catNotifications = "নোটিফিকেশন",
        catAdvanced = "অ্যাডভান্সড",
        catAbout = "সম্পর্কে",
        catCollections = "কালেকশন",
        catCatalogs = "ক্যাটালগ",
        catSearch = "সার্চ ও ডিসকভার",
        save = "সেভ",
        update = "আপডেট",
        clear = "মুছুন",
        cancel = "বাতিল",
        pasteJson = "JSON পেস্ট করুন",
        languageAndFont = "ভাষা ও ফন্ট",
    )
    AppLanguageOption.HINDI -> MythosStrings(
        settingsTitle = "सेटिंग्स",
        searchPlaceholder = "सेटिंग्स खोजें...",
        groupYou = "आप",
        groupLook = "रूप",
        groupWatch = "देखें",
        groupServices = "सेवाएँ",
        groupSystem = "सिस्टम",
        catAccount = "खाता",
        catAppearance = "दिखावट",
        catLayout = "लेआउट",
        catContentDiscovery = "सामग्री और खोज",
        catPlayback = "प्लेबैक",
        catDownloads = "डाउनलोड",
        catIntegrations = "एकीकरण",
        catTracking = "ट्रैकिंग",
        catNotifications = "सूचनाएँ",
        catAdvanced = "उन्नत",
        catAbout = "परिचय",
        catCollections = "कलेक्शन",
        catCatalogs = "कैटलॉग",
        catSearch = "खोज और डिस्कवर",
        save = "सहेजें",
        update = "अपडेट",
        clear = "साफ़ करें",
        cancel = "रद्द करें",
        pasteJson = "JSON पेस्ट करें",
        languageAndFont = "भाषा और फ़ॉन्ट",
    )
    AppLanguageOption.SPANISH -> MythosStrings(
        settingsTitle = "Ajustes",
        searchPlaceholder = "Buscar ajustes...",
        groupYou = "Tú",
        groupLook = "Aspecto",
        groupWatch = "Ver",
        groupServices = "Servicios",
        groupSystem = "Sistema",
        catAccount = "Cuenta",
        catAppearance = "Apariencia",
        catLayout = "Diseño",
        catContentDiscovery = "Contenido y Descubrimiento",
        catPlayback = "Reproducción",
        catDownloads = "Descargas",
        catIntegrations = "Integraciones",
        catTracking = "Seguimiento",
        catNotifications = "Notificaciones",
        catAdvanced = "Avanzado",
        catAbout = "Acerca de",
        catCollections = "Colecciones",
        catCatalogs = "Catálogos",
        catSearch = "Buscar y Descubrir",
        save = "Guardar",
        update = "Actualizar",
        clear = "Limpiar",
        cancel = "Cancelar",
        pasteJson = "Pegar JSON",
        languageAndFont = "Idioma y Fuente",
    )
    AppLanguageOption.FRENCH -> MythosStrings(
        settingsTitle = "Paramètres",
        searchPlaceholder = "Rechercher...",
        groupYou = "Vous",
        groupLook = "Apparence",
        groupWatch = "Regarder",
        groupServices = "Services",
        groupSystem = "Système",
        catAccount = "Compte",
        catAppearance = "Apparence",
        catLayout = "Disposition",
        catContentDiscovery = "Contenu et Découverte",
        catPlayback = "Lecture",
        catDownloads = "Téléchargements",
        catIntegrations = "Intégrations",
        catTracking = "Suivi",
        catNotifications = "Notifications",
        catAdvanced = "Avancé",
        catAbout = "À propos",
        catCollections = "Collections",
        catCatalogs = "Catalogues",
        catSearch = "Recherche et Découverte",
        save = "Enregistrer",
        update = "Mettre à jour",
        clear = "Effacer",
        cancel = "Annuler",
        pasteJson = "Coller JSON",
        languageAndFont = "Langue et Police",
    )
    AppLanguageOption.GERMAN -> MythosStrings(
        settingsTitle = "Einstellungen",
        searchPlaceholder = "Einstellungen suchen...",
        groupYou = "Du",
        groupLook = "Optik",
        groupWatch = "Ansehen",
        groupServices = "Dienste",
        groupSystem = "System",
        catAccount = "Konto",
        catAppearance = "Erscheinungsbild",
        catLayout = "Layout",
        catContentDiscovery = "Inhalt & Entdecken",
        catPlayback = "Wiedergabe",
        catDownloads = "Downloads",
        catIntegrations = "Integrationen",
        catTracking = "Tracking",
        catNotifications = "Benachrichtigungen",
        catAdvanced = "Erweitert",
        catAbout = "Über",
        catCollections = "Sammlungen",
        catCatalogs = "Kataloge",
        catSearch = "Suche & Entdecken",
        save = "Speichern",
        update = "Aktualisieren",
        clear = "Löschen",
        cancel = "Abbrechen",
        pasteJson = "JSON einfügen",
        languageAndFont = "Sprache & Schrift",
    )
    AppLanguageOption.ARABIC -> MythosStrings(
        settingsTitle = "الإعدادات",
        searchPlaceholder = "ابحث في الإعدادات...",
        groupYou = "أنت",
        groupLook = "المظهر",
        groupWatch = "المشاهدة",
        groupServices = "الخدمات",
        groupSystem = "النظام",
        catAccount = "الحساب",
        catAppearance = "المظهر",
        catLayout = "التخطيط",
        catContentDiscovery = "المحتوى والاستكشاف",
        catPlayback = "التشغيل",
        catDownloads = "التنزيلات",
        catIntegrations = "التكاملات",
        catTracking = "التتبع",
        catNotifications = "الإشعارات",
        catAdvanced = "متقدم",
        catAbout = "حول",
        catCollections = "المجموعات",
        catCatalogs = "الكتالوجات",
        catSearch = "البحث والاستكشاف",
        save = "حفظ",
        update = "تحديث",
        clear = "مسح",
        cancel = "إلغاء",
        pasteJson = "لصق JSON",
        languageAndFont = "اللغة والخط",
    )
    AppLanguageOption.JAPANESE -> MythosStrings(
        settingsTitle = "設定",
        searchPlaceholder = "設定を検索...",
        groupYou = "アカウント",
        groupLook = "外観",
        groupWatch = "視聴",
        groupServices = "サービス",
        groupSystem = "システム",
        catAccount = "アカウント",
        catAppearance = "外観",
        catLayout = "レイアウト",
        catContentDiscovery = "コンテンツと探索",
        catPlayback = "再生",
        catDownloads = "ダウンロード",
        catIntegrations = "連携",
        catTracking = "トラッキング",
        catNotifications = "通知",
        catAdvanced = "詳細",
        catAbout = "アプリ情報",
        catCollections = "コレクション",
        catCatalogs = "カタログ",
        catSearch = "検索と探索",
        save = "保存",
        update = "更新",
        clear = "クリア",
        cancel = "キャンセル",
        pasteJson = "JSON を貼り付け",
        languageAndFont = "言語とフォント",
    )
    AppLanguageOption.KOREAN -> MythosStrings(
        settingsTitle = "설정",
        searchPlaceholder = "설정 검색...",
        groupYou = "계정",
        groupLook = "화면",
        groupWatch = "시청",
        groupServices = "서비스",
        groupSystem = "시스템",
        catAccount = "계정",
        catAppearance = "테마 및 모양",
        catLayout = "레이아웃",
        catContentDiscovery = "콘텐츠 및 탐색",
        catPlayback = "재생",
        catDownloads = "다운로드",
        catIntegrations = "연동",
        catTracking = "트래킹",
        catNotifications = "알림",
        catAdvanced = "고급",
        catAbout = "정보",
        catCollections = "컬렉션",
        catCatalogs = "카탈로그",
        catSearch = "검색 및 탐색",
        save = "저장",
        update = "업데이트",
        clear = "지우기",
        cancel = "취소",
        pasteJson = "JSON 붙여넣기",
        languageAndFont = "언어 및 글꼴",
    )
}

private fun buildMythosTypography(appFont: AppFontOption): Typography {
    val family = when (appFont) {
        AppFontOption.DEFAULT -> FontFamily.Default
        AppFontOption.INTER -> FontFamily.SansSerif
        AppFontOption.SERIF -> FontFamily.Serif
        AppFontOption.MONO -> FontFamily.Monospace
    }
    val trackingScale = if (appFont == AppFontOption.MONO) 0.2f else 1.0f
    return Typography(
        displayLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Black,
            fontSize = 46.sp,
            lineHeight = 48.sp,
            letterSpacing = (-1.8f * trackingScale).sp,
            color = MythosColors.TextPrimary,
        ),
        displaySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 28.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.9f * trackingScale).sp,
            color = MythosColors.TextPrimary,
        ),
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 26.sp,
            lineHeight = 32.sp,
            letterSpacing = (-0.4f * trackingScale).sp,
            color = MythosColors.TextPrimary,
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            lineHeight = 24.sp,
            letterSpacing = (-0.35f * trackingScale).sp,
            color = MythosColors.TextPrimary,
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            lineHeight = 24.sp,
            color = MythosColors.TextPrimary,
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            letterSpacing = (-0.15f * trackingScale).sp,
            color = MythosColors.TextPrimary,
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MythosColors.TextPrimary,
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = MythosColors.TextSecondary,
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MythosColors.TextSecondary,
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = MythosColors.TextPrimary,
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.1.sp,
            color = MythosColors.TextSecondary,
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = 0.35.sp,
            color = MythosColors.TextMuted,
        ),
    )
}

@Composable
fun MythosTheme(
    accentTheme: AccentTheme = AccentTheme.CRIMSON,
    backgroundMode: app.mythos.core.model.BackgroundMode = app.mythos.core.model.BackgroundMode.AMOLED,
    ambientHeroTint: Color = Color(accentTheme.primaryHex).copy(alpha = 0.16f),
    glassIntensity: GlassUiIntensity = GlassUiIntensity.BALANCED,
    dynamicBackgroundEnabled: Boolean = true,
    catalogAccentUnderline: Boolean = false,
    appFont: AppFontOption = AppFontOption.DEFAULT,
    appLanguage: AppLanguageOption = AppLanguageOption.ENGLISH,
    dockClearance: Dp = 132.dp,
    content: @Composable () -> Unit,
) {
    val layout = rememberMythosLayoutSpec(dockClearance)
    val tokens = androidx.compose.runtime.remember(
        accentTheme,
        backgroundMode,
        ambientHeroTint,
        glassIntensity,
        dynamicBackgroundEnabled,
        catalogAccentUnderline,
        layout.edgePadding,
    ) {
        MythosTokens(
            accent = Color(accentTheme.primaryHex),
            accentDeep = Color(accentTheme.secondaryHex),
            ambientHeroTint = ambientHeroTint,
            canvasColor = Color(backgroundMode.canvasHex),
            surfaceColor = Color(backgroundMode.surfaceHex),
            mistColor = Color(backgroundMode.mistHex),
            elevatedColor = Color(backgroundMode.elevatedHex),
            backgroundMode = backgroundMode,
            glassIntensity = glassIntensity,
            dynamicBackgroundEnabled = dynamicBackgroundEnabled,
            catalogAccentUnderline = catalogAccentUnderline,
            screenEdgePadding = layout.edgePadding,
        )
    }

    val colorScheme = androidx.compose.runtime.remember(accentTheme, backgroundMode) {
        val primaryColor = Color(accentTheme.primaryHex)
        val lum = primaryColor.red * 0.299f + primaryColor.green * 0.587f + primaryColor.blue * 0.114f
        val onPrimaryColor = if (lum > 0.58f) Color(0xFF101014) else Color.White
        darkColorScheme(
            primary = primaryColor,
            onPrimary = onPrimaryColor,
            secondary = Color(accentTheme.secondaryHex),
            onSecondary = Color.White,
            background = Color(backgroundMode.canvasHex),
            onBackground = MythosColors.TextPrimary,
            surface = Color(backgroundMode.surfaceHex),
            onSurface = MythosColors.TextPrimary,
            surfaceVariant = Color(backgroundMode.mistHex),
            onSurfaceVariant = MythosColors.TextSecondary,
            outline = MythosColors.HairlineStrong,
            outlineVariant = MythosColors.HairlineSubtle,
        )
    }
    val typography = androidx.compose.runtime.remember(appFont) { buildMythosTypography(appFont) }
    val strings = androidx.compose.runtime.remember(appLanguage) { mythosStringsFor(appLanguage) }
    val layoutDirection = if (appLanguage == AppLanguageOption.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalMythosTokens provides tokens,
        LocalMythosLayout provides layout,
        LocalMythosStrings provides strings,
        LocalLayoutDirection provides layoutDirection,
        // MaterialTheme does not set LocalContentColor; only Surface does, through
        // contentColorFor(). This app draws every screen on a plain Box over a black canvas, so
        // every Text and Icon without an explicit colour was rendered in Material's default
        // LocalContentColor — pure black — i.e. invisible: the back arrow on Settings → AI & API
        // keys, the screen title, and every provider name in every list. Providing it here is what
        // Surface would have done, once, for the whole app.
        LocalContentColor provides colorScheme.onSurface,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
