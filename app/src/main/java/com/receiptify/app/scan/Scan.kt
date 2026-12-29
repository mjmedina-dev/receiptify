package com.receiptify.app.scan

import android.graphics.Bitmap
import com.receiptify.app.data.Promo

/** One tag the person chose to add: what was read off it, a picture of the tag, and maybe of the product. */
data class Scan(
    val tagName: String?,
    val cents: Long,
    val promo: Promo?,
    val barcode: FoundBarcode?,
    val photo: Bitmap?,
    /** A photo of the product itself, when one was taken before adding it. */
    val productPhoto: Bitmap? = null,
    /** The price is per kilo; [grams] is how much was chosen. */
    val perKilo: Boolean = false,
    val grams: Int? = null,
    /** The other way to read the price, offered on the snapshot. */
    val alt: Long? = null,
    /** The tag's other price, such as the one with the store's card. */
    val choice: Choice? = null,
    val deposit: Long = 0,
) {
    /** What the barcode says as a store's sticker for weighed goods, when it's one. */
    val weighed: BarcodeKinds.Weighed? get() = barcode?.let { BarcodeKinds.weighedFor(it.value, listOfNotNull(cents, alt, choice?.cents), perKilo) }

    val barcodeKey: String? get() = barcode?.let { BarcodeKinds.key(it.value, it.format, weighed) }

    /** Remembers an item by the name printed on its tag, for tags read without a barcode. */
    val tagKey: String? get() = tagName?.let { TAG_KEY + TagText.nameKey(it) }?.takeIf { it.length > TAG_KEY.length + 2 }

    /** The key the item is saved under: its barcode when one was read, else its tag's name. */
    val key: String? get() = barcodeKey ?: tagKey

    companion object {
        const val TAG_KEY = "TAG:"
        fun isTagKey(key: String?) = key?.startsWith(TAG_KEY) == true
    }
}
