package com.felria.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** An additional, local feature-authorization secret; not an Android APK signing key. */
internal class UpgradeKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("upgrade_key_v1", Context.MODE_PRIVATE)
    private val alias = "felria_upgrade_verifier_v1"
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private val random = SecureRandom()
    // Public, fixed vocabulary. A memorable local confirmation word is not a
    // strong standalone password; fresh Android authentication is mandatory.
    private val words = """
        AIRPLANE BANANA ABILITY ABSENCE ACACIA ACCENT ACORNS ACTION ACTIVE ADMIRAL ADVENTURE AEROBIC
        AEROPLANE ALMOND ALPINE ANCHOR ANIMAL ANTELOPE ANTHEM ANYWHERE APOLLO APRICOT ARCADE ARCHWAY
        ARCTIC ARMCHAIR ARTWORK ASCEND ASPARAGUS AURORA AUTUMN AVOCADO BALANCE BALCONY BALLOON BAMBOO
        BARLEY BASALT BASKET BATTERY BEACHES BEACON BEEHIVE BEETLE BICYCLE BIRCHES BIRTHDAY BISCUIT
        BLACKBIRD BLANKET BLUEBELL BLUEBERRY BOBTAIL BONFIRE BOOKCASE BOOKMARK BOTTLE BOUQUET BRANCH BREEZE
        BRIDGE BRIGHT BROCCOLI BROWNIE BUBBLE BUCKET BUTTERFLY BUTTON CABINET CACTUS CALENDAR CAMELLIA
        CAMERA CAMPFIRE CANDLE CANYON CARAVAN CARDINAL CARPET CARROT CASCADE CASHEW CASTLE CATTAIL
        CAVERN CELERY CEREAL CHAMBER CHEEKY CHEERFUL CHERRY CHESTNUT CHICKEN CHIMNEY CINNAMON CIRCLE
        CITRUS CLARINET CLOVER COBALT COCONUT COMPASS CONCERT COTTAGE COTTON COYOTE CRICKET CRIMSON
        CROCODILE CRYSTAL CUPCAKE CURTAIN CYCLONE DAFFODIL DAHLIA DANDELION DAYBREAK DAYLIGHT DESERT DIAMOND
        DOLPHIN DOMINO DRAGON DRAGONFLY DRIZZLE DUMPLING EARRING ECLIPSE ELDERBERRY ELEPHANT EMERALD ENGINE
        EQUINOX EVERGREEN FALCON FEATHER FENNEL FESTIVAL FIREFLY FLAMINGO FLANNEL FLOWER FOREST FOUNTAIN
        FOXGLOVE FREESIA FROSTED GADGET GALAXY GARDEN GARLAND GAZELLE GINGER GIRAFFE GLACIER GLOWWORM
        GOLDEN GOLDFISH GONDOLA GRANITE GRAPES GRASSLAND GRAVITY GUITAR HAMMOCK HAMSTER HARBOR HARMONY
        HARVEST HAZELNUT HERBAL HIBISCUS HICKORY HIGHLAND HILLSIDE HOLIDAY HONEYBEE HORIZON HOTCAKE HURRICANE
        HYACINTH ICEBERG ICICLE IMPALA INDIGO ISLAND JASMINE JUBILEE JUNIPER KARATE KAYAKING KESTREL
        KETTLE KIWIFRUIT LADYBUG LAGOON LANTERN LAVENDER LEOPARD LETTUCE LIBRARY LIGHTHOUSE LIZARD LOBSTER
        LOCUST LOTUSES LULLABY MAGENTA MAGNET MAGNOLIA MARBLE MARIGOLD MEADOW MELODY MERMAID METEOR
        MIDNIGHT MISTLETOE MONARCH MONKEY MOONBEAM MOONLIGHT MOSAIC MOUNTAIN MUSHROOM MUSTARD NECTAR NECTARINE
        NICKEL NOODLE NOTEBOOK NOVEMBER NUTMEG OATMEAL OCEANIC OCTOBER OCTOPUS OLEANDER OMELET ORANGE
        ORCHARD ORCHID ORIOLE OSTRICH OYSTER PALACE PALMTREE PANCAKE PANTHER PAPAYA PAPERCLIP PAPRIKA
        PARADISE PARROT PARSNIP PEBBLE PELICAN PENGUIN PEPPERMINT PETUNIA PHEASANT PHOENIX PICNIC PIGEON
        PINEAPPLE PINECONE PIONEER PISTACHIO PLANET PLATINUM POCKET POPCORN POPLAR PORPOISE POSSUM PRAIRIE
        PRIMROSE PUMPKIN QUARTZ QUINCE RACCOON RADIANT RADISH RAINBOW RAINDROP RAINFALL RAINSTORM RASPBERRY
        RAVINE REDWOOD REINDEER RIBBON RIVERBANK ROCKET ROSEBUD ROSEMARY SADDLE SAFARI SAFFRON SAILBOAT
        SALMON SANDAL SANDSTONE SAPPHIRE SATURN SCALLOP SCARLET SEAHORSE SEASHELL SEASIDE SEAWATER SEEDLING
        SEQUOIA SHAMROCK SHERBET SHORELINE SILVER SKYLARK SKYLINE SNOWBALL SNOWFLAKE SNOWMAN SNOWDROP SPARROW
        SPINACH SPRING SQUIRREL STARFISH STARLIGHT STRAWBERRY SUMMER SUNBEAM SUNFLOWER SUNRISE SUNSET SURFBOARD
        SWALLOW SWEATER SYCAMORE TADPOLE TANGERINE TEACUP TEAPOT TEMPEST THISTLE THUNDER TIMBER TOADSTOOL
        TOMATO TORCHLIGHT TORTOISE TOUCAN TRAVEL TREETOP TRILLIUM TROPICAL TRUFFLE TRUMPET TULIPS TUNDRA
        TURTLE TWILIGHT UMBRELLA UNICORN VALLEY VANILLA VELVET VERVAIN VIOLET WALNUT WALRUS WARBLER
        WARMTH WATERFALL WATERCRESS WATERLILY WATERMELON WEDDING WHIRLPOOL WILDFLOWER WILLOW WINDMILL WINTER WISTERIA
        WOODLAND WOODPECKER WREATH YELLOW YOGURT ZEPHYR ZINNIA ZUCCHINI
    """.trim().split(Regex("\\s+")).distinct()

    fun hasKey(): Boolean = prefs.contains("verifier")
    fun isBlocked(): Boolean = prefs.getInt("failures", 0) >= 5
    fun requiresActivation(version: Long): Boolean = !hasKey() || prefs.getLong("approved_version", -1L) != version

    /** Called only after the current key and platform authentication succeeded. */
    @Synchronized
    fun approveVersion(version: Long) {
        check(hasKey())
        check(prefs.edit().putLong("approved_version", version).commit())
    }

    private fun secret(create: Boolean): SecretKey {
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create) { "Verifier unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setKeySize(256).setDigests(KeyProperties.DIGEST_SHA256).build())
            generateKey()
        }
    }

    private fun verifier(value: String, create: Boolean): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(secret(create))
            doFinal(("FELRIA:upgrade:v1:" + value).toByteArray(Charsets.UTF_8))
        }

    /** Call only after fresh platform authentication and explicit setup or recovery. */
    @Synchronized
    fun generate(rotate: Boolean, version: Long): String {
        check(rotate || !hasKey()) { "Key already exists" }
        check(words.size >= 300 && words.all { it.matches(Regex("[A-Z]{6,10}")) })
        val old = prefs.getString("verifier", null)
        var value: String
        var encoded: String
        do {
            value = words[random.nextInt(words.size)]
            encoded = Base64.encodeToString(verifier(value, true), Base64.NO_WRAP)
        } while (encoded == old)
        val edit = prefs.edit().putString("verifier", encoded).putInt("failures", 0)
        if (!rotate) edit.putLong("approved_version", version)
        check(edit.commit())
        return value
    }

    @Synchronized
    fun verify(input: String): Boolean {
        if (!hasKey() || isBlocked()) return false
        // Persist the attempt before evaluating; restarting the app cannot reset the limit.
        val count = prefs.getInt("failures", 0) + 1
        check(prefs.edit().putInt("failures", count).commit())
        val normalized = input.trim().uppercase(Locale.ROOT)
        if (!normalized.matches(Regex("[A-Z]{6,10}"))) return false
        val expected = Base64.decode(prefs.getString("verifier", "") ?: "", Base64.NO_WRAP)
        val valid = MessageDigest.isEqual(expected, verifier(normalized, false))
        if (valid) check(prefs.edit().putInt("failures", 0).commit())
        return valid
    }
}
