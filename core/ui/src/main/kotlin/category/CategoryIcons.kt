package com.usesecuro.core.ui.category

import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.BakeryDining
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DesignServices
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Icecream
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPizza
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.Motorcycle
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.OutdoorGrill
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.SetMeal
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsBar
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material.icons.rounded.Vaccines
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.usesecuro.core.ui.R

/** One icon a category can use: Securo stores its lucide [name], the app draws a Material [vector]. */
@Immutable
data class CategoryIcon(val name: String, val vector: ImageVector, @StringRes val label: Int)

@Immutable
data class CategoryIconSection(@StringRes val title: Int, val icons: List<CategoryIcon>)

/** The web's category icons (`CATEGORY_ICONS`), in its sections and order. */
val CategoryIconSections: List<CategoryIconSection> = listOf(
    CategoryIconSection(
        R.string.core_ui_icon_section_home,
        listOf(
            CategoryIcon("house", Icons.Rounded.Home, R.string.core_ui_icon_house),
            CategoryIcon("lightbulb", Icons.Rounded.Lightbulb, R.string.core_ui_icon_lightbulb),
            CategoryIcon("droplets", Icons.Rounded.WaterDrop, R.string.core_ui_icon_droplets),
            CategoryIcon("flame", Icons.Rounded.LocalFireDepartment, R.string.core_ui_icon_flame),
            CategoryIcon("wifi", Icons.Rounded.Wifi, R.string.core_ui_icon_wifi),
            CategoryIcon("tv", Icons.Rounded.Tv, R.string.core_ui_icon_tv),
            CategoryIcon("refrigerator", Icons.Rounded.Kitchen, R.string.core_ui_icon_refrigerator),
            CategoryIcon("sofa", Icons.Rounded.Weekend, R.string.core_ui_icon_sofa),
            CategoryIcon(
                "spray-can",
                Icons.Rounded.CleaningServices,
                R.string.core_ui_icon_spray_can
            ),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_food,
        listOf(
            CategoryIcon(
                "utensils-crossed",
                Icons.Rounded.Restaurant,
                R.string.core_ui_icon_utensils_crossed
            ),
            CategoryIcon("coffee", Icons.Rounded.LocalCafe, R.string.core_ui_icon_coffee),
            CategoryIcon("beer", Icons.Rounded.SportsBar, R.string.core_ui_icon_beer),
            CategoryIcon("pizza", Icons.Rounded.LocalPizza, R.string.core_ui_icon_pizza),
            CategoryIcon("salad", Icons.Rounded.Eco, R.string.core_ui_icon_salad),
            CategoryIcon("croissant", Icons.Rounded.BakeryDining, R.string.core_ui_icon_croissant),
            CategoryIcon("cake", Icons.Rounded.Cake, R.string.core_ui_icon_cake),
            CategoryIcon(
                "ice-cream-cone",
                Icons.Rounded.Icecream,
                R.string.core_ui_icon_ice_cream_cone
            ),
            CategoryIcon("apple", Icons.Rounded.ShoppingBasket, R.string.core_ui_icon_apple),
            CategoryIcon("beef", Icons.Rounded.OutdoorGrill, R.string.core_ui_icon_beef),
            CategoryIcon("fish", Icons.Rounded.SetMeal, R.string.core_ui_icon_fish),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_transport,
        listOf(
            CategoryIcon("car", Icons.Rounded.DirectionsCar, R.string.core_ui_icon_car),
            CategoryIcon("fuel", Icons.Rounded.LocalGasStation, R.string.core_ui_icon_fuel),
            CategoryIcon("bus", Icons.Rounded.DirectionsBus, R.string.core_ui_icon_bus),
            CategoryIcon("train", Icons.Rounded.Train, R.string.core_ui_icon_train),
            CategoryIcon("plane", Icons.Rounded.Flight, R.string.core_ui_icon_plane),
            CategoryIcon("bike", Icons.Rounded.PedalBike, R.string.core_ui_icon_bike),
            CategoryIcon("motorbike", Icons.Rounded.Motorcycle, R.string.core_ui_icon_motorbike),
            CategoryIcon(
                "car-taxi-front",
                Icons.Rounded.LocalTaxi,
                R.string.core_ui_icon_car_taxi_front
            ),
            CategoryIcon("bed-double", Icons.Rounded.Hotel, R.string.core_ui_icon_bed_double),
            CategoryIcon("luggage", Icons.Rounded.Luggage, R.string.core_ui_icon_luggage),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_shopping,
        listOf(
            CategoryIcon(
                "shopping-cart",
                Icons.Rounded.ShoppingCart,
                R.string.core_ui_icon_shopping_cart
            ),
            CategoryIcon(
                "shopping-bag",
                Icons.Rounded.ShoppingBag,
                R.string.core_ui_icon_shopping_bag
            ),
            CategoryIcon("gift", Icons.Rounded.CardGiftcard, R.string.core_ui_icon_gift),
            CategoryIcon("package", Icons.Rounded.Inventory2, R.string.core_ui_icon_package),
            CategoryIcon("shirt", Icons.Rounded.Checkroom, R.string.core_ui_icon_shirt),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_health,
        listOf(
            CategoryIcon("pill", Icons.Rounded.Medication, R.string.core_ui_icon_pill),
            CategoryIcon(
                "stethoscope",
                Icons.Rounded.MedicalServices,
                R.string.core_ui_icon_stethoscope
            ),
            CategoryIcon("syringe", Icons.Rounded.Vaccines, R.string.core_ui_icon_syringe),
            CategoryIcon("cross", Icons.Rounded.LocalHospital, R.string.core_ui_icon_cross),
            CategoryIcon("heart", Icons.Rounded.Favorite, R.string.core_ui_icon_heart),
            CategoryIcon("brain", Icons.Rounded.Psychology, R.string.core_ui_icon_brain),
            CategoryIcon("dumbbell", Icons.Rounded.FitnessCenter, R.string.core_ui_icon_dumbbell),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_leisure,
        listOf(
            CategoryIcon("gamepad-2", Icons.Rounded.SportsEsports, R.string.core_ui_icon_gamepad_2),
            CategoryIcon("music", Icons.Rounded.MusicNote, R.string.core_ui_icon_music),
            CategoryIcon("film", Icons.Rounded.Movie, R.string.core_ui_icon_film),
            CategoryIcon(
                "party-popper",
                Icons.Rounded.Celebration,
                R.string.core_ui_icon_party_popper
            ),
            CategoryIcon("ticket", Icons.Rounded.ConfirmationNumber, R.string.core_ui_icon_ticket),
            CategoryIcon("trophy", Icons.Rounded.EmojiEvents, R.string.core_ui_icon_trophy),
            CategoryIcon("camera", Icons.Rounded.PhotoCamera, R.string.core_ui_icon_camera),
            CategoryIcon("newspaper", Icons.Rounded.Newspaper, R.string.core_ui_icon_newspaper),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_tech,
        listOf(
            CategoryIcon("smartphone", Icons.Rounded.Smartphone, R.string.core_ui_icon_smartphone),
            CategoryIcon(
                "credit-card",
                Icons.Rounded.CreditCard,
                R.string.core_ui_icon_credit_card
            ),
            CategoryIcon("laptop", Icons.Rounded.Laptop, R.string.core_ui_icon_laptop),
            CategoryIcon("monitor", Icons.Rounded.Monitor, R.string.core_ui_icon_monitor),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_education,
        listOf(
            CategoryIcon(
                "book-open",
                Icons.AutoMirrored.Rounded.MenuBook,
                R.string.core_ui_icon_book_open
            ),
            CategoryIcon(
                "graduation-cap",
                Icons.Rounded.School,
                R.string.core_ui_icon_graduation_cap
            ),
            CategoryIcon("school", Icons.Rounded.Backpack, R.string.core_ui_icon_school),
            CategoryIcon(
                "pencil-ruler",
                Icons.Rounded.DesignServices,
                R.string.core_ui_icon_pencil_ruler
            ),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_work,
        listOf(
            CategoryIcon("briefcase", Icons.Rounded.Work, R.string.core_ui_icon_briefcase),
            CategoryIcon("building-2", Icons.Rounded.Business, R.string.core_ui_icon_building_2),
            CategoryIcon("landmark", Icons.Rounded.AccountBalance, R.string.core_ui_icon_landmark),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_finance,
        listOf(
            CategoryIcon(
                "wallet",
                Icons.Rounded.AccountBalanceWallet,
                R.string.core_ui_icon_wallet
            ),
            CategoryIcon("banknote", Icons.Rounded.Payments, R.string.core_ui_icon_banknote),
            CategoryIcon("piggy-bank", Icons.Rounded.Savings, R.string.core_ui_icon_piggy_bank),
            CategoryIcon(
                "trending-up",
                Icons.AutoMirrored.Rounded.TrendingUp,
                R.string.core_ui_icon_trending_up
            ),
            CategoryIcon(
                "trending-down",
                Icons.AutoMirrored.Rounded.TrendingDown,
                R.string.core_ui_icon_trending_down
            ),
            CategoryIcon("hand-coins", Icons.Rounded.Toll, R.string.core_ui_icon_hand_coins),
            CategoryIcon("receipt", Icons.Rounded.Receipt, R.string.core_ui_icon_receipt),
            CategoryIcon(
                "arrow-left-right",
                Icons.Rounded.SwapHoriz,
                R.string.core_ui_icon_arrow_left_right
            ),
            CategoryIcon(
                "heart-handshake",
                Icons.Rounded.VolunteerActivism,
                R.string.core_ui_icon_heart_handshake
            ),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_family,
        listOf(
            CategoryIcon("baby", Icons.Rounded.ChildCare, R.string.core_ui_icon_baby),
            CategoryIcon("dog", Icons.Rounded.Pets, R.string.core_ui_icon_dog),
            CategoryIcon("cat", Icons.Rounded.Pets, R.string.core_ui_icon_cat),
            CategoryIcon("paw-print", Icons.Rounded.Pets, R.string.core_ui_icon_paw_print),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_services,
        listOf(
            CategoryIcon("scissors", Icons.Rounded.ContentCut, R.string.core_ui_icon_scissors),
            CategoryIcon("wrench", Icons.Rounded.Build, R.string.core_ui_icon_wrench),
            CategoryIcon("hammer", Icons.Rounded.Handyman, R.string.core_ui_icon_hammer),
        ),
    ),
    CategoryIconSection(
        R.string.core_ui_icon_section_other,
        listOf(
            CategoryIcon("tree-pine", Icons.Rounded.Park, R.string.core_ui_icon_tree_pine),
            CategoryIcon("trees", Icons.Rounded.Forest, R.string.core_ui_icon_trees),
            CategoryIcon("umbrella", Icons.Rounded.Umbrella, R.string.core_ui_icon_umbrella),
            CategoryIcon("globe", Icons.Rounded.Public, R.string.core_ui_icon_globe),
            CategoryIcon("sparkles", Icons.Rounded.AutoAwesome, R.string.core_ui_icon_sparkles),
            CategoryIcon(
                "circle-help",
                Icons.AutoMirrored.Rounded.HelpOutline,
                R.string.core_ui_icon_circle_help
            ),
        ),
    ),
)

private val ByName: Map<String, CategoryIcon> =
    CategoryIconSections.flatMap { it.icons }.associateBy { it.name }

/** The lucide name Securo uses for categories without an icon. */
const val DEFAULT_CATEGORY_ICON = "circle-help"

/** The web's default for groups. */
const val DEFAULT_GROUP_ICON = "folder"

/**
 * The Material icon for a lucide name; unknown names show the question mark, like the web.
 * "folder" (groups' default), "home" (lucide's old name for "house") and "user" (a personal
 * workspace's default; it showed the question mark) are understood too.
 */
fun categoryIcon(name: String?): ImageVector = when (name) {
    DEFAULT_GROUP_ICON -> Icons.Rounded.Folder
    "home" -> Icons.Rounded.Home
    "user" -> Icons.Rounded.Person
    else -> ByName[name]?.vector ?: Icons.AutoMirrored.Rounded.HelpOutline
}

/** The highest ASCII code point; lucide names and the defaults stay within it. */
private const val MAX_ASCII = 0x7F

/**
 * Whether the icon is an emoji rather than a lucide name (Securo 0.21 lets a category use an emoji,
 * #1555). Lucide names and the defaults are pure ASCII, so any icon string with a character beyond
 * ASCII is an emoji, which the app draws as text instead of looking up an icon for.
 */
fun isEmojiIcon(name: String?): Boolean =
    !name.isNullOrBlank() && name.any { it.code > MAX_ASCII }

/** One emoji the picker offers. [keywords] are English search terms, never shown to the user. */
@Immutable
data class CategoryEmoji(val emoji: String, val keywords: String)

/** A titled group of emoji in the picker, mirroring the icon picker's sections. */
@Immutable
data class EmojiSection(val title: Int, val emojis: List<CategoryEmoji>)

/**
 * The quick-pick emoji, grouped into sections like the icons so the grid is browsable (#1555). Any
 * emoji set on the web still displays; this is only the picker's curated set.
 */
val CategoryEmojiSections: List<EmojiSection> = listOf(
    EmojiSection(
        R.string.core_ui_icon_section_finance,
        listOf(
            CategoryEmoji("💰", "money cash savings income salary"),
            CategoryEmoji("💵", "money cash dollar bills"),
            CategoryEmoji("💳", "card credit debit payment"),
            CategoryEmoji("🏦", "bank finance account"),
            CategoryEmoji("💸", "spending expense money flying"),
            CategoryEmoji("🪙", "coin money savings crypto"),
            CategoryEmoji("📈", "investment stocks growth profit"),
            CategoryEmoji("📉", "loss decline stocks"),
            CategoryEmoji("🧾", "receipt bill invoice tax"),
            CategoryEmoji("🐷", "piggy bank savings"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_home,
        listOf(
            CategoryEmoji("🏠", "home house rent mortgage"),
            CategoryEmoji("🏡", "home house garden"),
            CategoryEmoji("💡", "electricity power light utilities"),
            CategoryEmoji("🔌", "electricity power plug utilities"),
            CategoryEmoji("🚿", "water shower utilities"),
            CategoryEmoji("🔥", "gas heating fire utilities"),
            CategoryEmoji("🧹", "cleaning chores housekeeping"),
            CategoryEmoji("🛋️", "furniture sofa home"),
            CategoryEmoji("🛏️", "furniture bed bedroom home"),
            CategoryEmoji("🧺", "laundry washing home"),
            CategoryEmoji("🔑", "keys home rent deposit"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_food,
        listOf(
            CategoryEmoji("🍔", "food dining burger fast food"),
            CategoryEmoji("🍕", "food dining pizza"),
            CategoryEmoji("🌮", "food dining tacos mexican"),
            CategoryEmoji("🍣", "food dining sushi japanese"),
            CategoryEmoji("🍜", "food dining noodles ramen"),
            CategoryEmoji("🥗", "food dining salad healthy"),
            CategoryEmoji("🍳", "food cooking breakfast eggs"),
            CategoryEmoji("🛒", "groceries shopping supermarket"),
            CategoryEmoji("🍎", "groceries fruit food"),
            CategoryEmoji("☕", "coffee cafe drink"),
            CategoryEmoji("🍺", "beer drinks alcohol bar"),
            CategoryEmoji("🍷", "wine drinks alcohol bar"),
            CategoryEmoji("🍰", "dessert cake sweets"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_transport,
        listOf(
            CategoryEmoji("🚗", "car transport driving auto"),
            CategoryEmoji("🚕", "taxi cab transport ride"),
            CategoryEmoji("🚌", "bus transport public"),
            CategoryEmoji("🚆", "train transport rail metro"),
            CategoryEmoji("✈️", "flight travel plane airport"),
            CategoryEmoji("🚲", "bike bicycle cycling transport"),
            CategoryEmoji("🛵", "scooter moped transport"),
            CategoryEmoji("⛽", "fuel gas petrol car"),
            CategoryEmoji("🅿️", "parking car transport"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_shopping,
        listOf(
            CategoryEmoji("🛍️", "shopping retail bags clothes"),
            CategoryEmoji("👕", "clothes shirt apparel shopping"),
            CategoryEmoji("👗", "clothes dress apparel shopping"),
            CategoryEmoji("👟", "shoes sneakers apparel shopping"),
            CategoryEmoji("👜", "bag purse accessories shopping"),
            CategoryEmoji("💄", "makeup cosmetics beauty"),
            CategoryEmoji("⌚", "watch accessories gadget"),
            CategoryEmoji("💍", "jewelry ring gift"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_health,
        listOf(
            CategoryEmoji("🏥", "health hospital medical clinic"),
            CategoryEmoji("💊", "health medicine pharmacy pills"),
            CategoryEmoji("🩺", "health doctor medical checkup"),
            CategoryEmoji("🦷", "dentist teeth dental health"),
            CategoryEmoji("👓", "glasses optician eyes health"),
            CategoryEmoji("🧘", "wellness yoga meditation health"),
            CategoryEmoji("❤️", "health heart love care"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_leisure,
        listOf(
            CategoryEmoji("🎵", "music streaming song audio"),
            CategoryEmoji("🎬", "movies cinema film entertainment"),
            CategoryEmoji("🎮", "games gaming video games fun"),
            CategoryEmoji("🎸", "music guitar instrument hobby"),
            CategoryEmoji("🎨", "art hobby painting craft"),
            CategoryEmoji("📚", "books reading education learning"),
            CategoryEmoji("🎟️", "tickets events entertainment"),
            CategoryEmoji("📺", "tv streaming television entertainment"),
            CategoryEmoji("🎧", "music headphones audio streaming"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_emoji_section_sport,
        listOf(
            CategoryEmoji("⚽", "sport football soccer fitness"),
            CategoryEmoji("🏀", "sport basketball fitness"),
            CategoryEmoji("🎾", "sport tennis fitness"),
            CategoryEmoji("🏋️", "gym fitness workout exercise"),
            CategoryEmoji("🚴", "cycling sport fitness exercise"),
            CategoryEmoji("🏊", "swimming sport fitness"),
            CategoryEmoji("⛳", "golf sport hobby"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_emoji_section_travel,
        listOf(
            CategoryEmoji("🏖️", "beach holiday travel vacation"),
            CategoryEmoji("🏕️", "camping travel outdoors holiday"),
            CategoryEmoji("🧳", "travel luggage trip vacation"),
            CategoryEmoji("🏨", "hotel travel accommodation stay"),
            CategoryEmoji("🗺️", "travel map trip tourism"),
            CategoryEmoji("🎡", "amusement park fun leisure"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_work,
        listOf(
            CategoryEmoji("💼", "work business job office"),
            CategoryEmoji("💻", "work computer laptop tech software"),
            CategoryEmoji("📱", "phone mobile tech subscription"),
            CategoryEmoji("🖥️", "computer tech desktop work"),
            CategoryEmoji("🎓", "education graduation school tuition"),
            CategoryEmoji("🏫", "school education tuition"),
            CategoryEmoji("🏢", "office work business building"),
            CategoryEmoji("🖊️", "stationery office writing supplies"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_family,
        listOf(
            CategoryEmoji("👶", "baby child kids family"),
            CategoryEmoji("👨‍👩‍👧", "family kids household"),
            CategoryEmoji("🎁", "gift present birthday"),
            CategoryEmoji("🎂", "birthday cake celebration gift"),
            CategoryEmoji("🎉", "party celebration event fun"),
            CategoryEmoji("💐", "flowers gift celebration"),
            CategoryEmoji("🐶", "pet dog animal"),
            CategoryEmoji("🐱", "pet cat animal"),
            CategoryEmoji("🐾", "pet animal paws vet"),
            CategoryEmoji("🌳", "nature tree garden outdoors"),
            CategoryEmoji("🌱", "plant garden nature growth"),
            CategoryEmoji("🌸", "flower nature garden"),
        ),
    ),
    EmojiSection(
        R.string.core_ui_icon_section_services,
        listOf(
            CategoryEmoji("📶", "internet phone wifi utilities bill"),
            CategoryEmoji("☎️", "phone call bill utilities"),
            CategoryEmoji("📬", "mail post shipping delivery"),
            CategoryEmoji("🔧", "repair tools maintenance fix"),
            CategoryEmoji("🔨", "repair tools maintenance diy"),
            CategoryEmoji("🧰", "tools repair maintenance diy"),
            CategoryEmoji("⭐", "favorite starred important"),
            CategoryEmoji("🎯", "goal target savings plan"),
        ),
    ),
)

/** Every offered emoji, flattened (for search and membership checks). */
val CategoryEmojis: List<CategoryEmoji> = CategoryEmojiSections.flatMap { it.emojis }

/** Whether [name] is one of the icons the picker offers. */
fun isKnownCategoryIcon(name: String?): Boolean = name != null && name in ByName
