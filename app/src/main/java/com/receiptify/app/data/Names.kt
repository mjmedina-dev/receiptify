package com.receiptify.app.data

/** Shelf tags drop vowels to fit ("LNCHN MT"). The common ones, written out again. */
object Names {
    private val words = mapOf(
        "LNCHN" to "LUNCHEON", "CHKN" to "CHICKEN", "CHCKN" to "CHICKEN", "CHK" to "CHICKEN", "BF" to "BEEF", "PRK" to "PORK", "FSH" to "FISH", "PRWN" to "PRAWN",
        "SHMP" to "SHAMPOO", "SHMPO" to "SHAMPOO", "CNDTNR" to "CONDITIONER", "DSHWSHNG" to "DISHWASHING", "LNDRY" to "LAUNDRY", "DTRGNT" to "DETERGENT",
        "PWDR" to "POWDER", "PWD" to "POWDER", "LQD" to "LIQUID", "LIQ" to "LIQUID", "TOOTHPST" to "TOOTHPASTE", "TTHPST" to "TOOTHPASTE", "TSSUE" to "TISSUE", "SFT" to "SOFT",
        "INST" to "INSTANT", "NDL" to "NOODLE", "NDLS" to "NOODLES", "NOODL" to "NOODLE", "CRN" to "CORN", "CRND" to "CORNED", "CHPS" to "CHIPS", "PTATO" to "POTATO", "PTTO" to "POTATO",
        "BSCT" to "BISCUIT", "CRCKR" to "CRACKER", "CRKR" to "CRACKER", "CRKRS" to "CRACKERS", "BRST" to "BREAST", "FLLT" to "FILLET", "ALKLN" to "ALKALINE", "DNDRF" to "DANDRUFF", "CRNCHY" to "CRUNCHY", "TMT" to "TOMATO", "CRCKRS" to "CRACKERS", "CRM" to "CREAM", "SNDWCH" to "SANDWICH", "VNLL" to "VANILLA", "VNLA" to "VANILLA", "CHOCO" to "CHOCOLATE", "CHOC" to "CHOCOLATE",
        "STRWBRY" to "STRAWBERRY", "STRAWB" to "STRAWBERRY", "BNN" to "BANANA", "BNNA" to "BANANA", "MLK" to "MILK", "FRSH" to "FRESH", "GRK" to "GREEK", "YGRT" to "YOGURT", "YOG" to "YOGURT", "CHS" to "CHEESE", "CHDR" to "CHEDDAR",
        "BTTR" to "BUTTER", "PNUT" to "PEANUT", "SPRD" to "SPREAD", "SARDNS" to "SARDINES", "SRDNS" to "SARDINES", "FLKS" to "FLAKES", "TMTO" to "TOMATO", "TOM" to "TOMATO", "SCE" to "SAUCE", "SCNG" to "SEASONING", "SSNG" to "SEASONING",
        "VNGR" to "VINEGAR", "SGR" to "SUGAR", "SLT" to "SALT", "FLR" to "FLOUR", "BRD" to "BREAD", "WHT" to "WHITE", "BRWN" to "BROWN", "BLK" to "BLACK", "GRN" to "GREEN", "RD" to "RED", "LMN" to "LEMON", "ORNG" to "ORANGE",
        "JCE" to "JUICE", "DRNK" to "DRINK", "WTR" to "WATER", "COFF" to "COFFEE", "ORIG" to "ORIGINAL", "ORGNL" to "ORIGINAL", "REGLR" to "REGULAR", "SWT" to "SWEET", "SPCY" to "SPICY", "HT" to "HOT", "SLCD" to "SLICED", "SMKD" to "SMOKED",
        "FRZN" to "FROZEN", "CNND" to "CANNED", "BNLS" to "BONELESS", "SKNLS" to "SKINLESS", "PRMIUM" to "PREMIUM", "PRMM" to "PREMIUM", "PREM" to "PREMIUM", "FLRL" to "FLORAL", "MNT" to "MINT", "BTTRY" to "BATTERY", "MLT" to "MALT",
        "PCNTN" to "PANCIT CANTON", "CHLMNSI" to "CHILIMANSI", "KLMNSI" to "KALAMANSI", "ASST" to "ASSORTED", "ASSTD" to "ASSORTED", "FLVR" to "FLAVOR", "FLVD" to "FLAVORED", "UNSLTD" to "UNSALTED", "VEG" to "VEGETABLE", "ORG" to "ORGANIC",
    )
    // Too short to be sure of by themselves: only next to the word they go with.
    private val pairs = mapOf("LUNCHEON MT" to "LUNCHEON MEAT", "GROUND MT" to "GROUND MEAT", "SOY SC" to "SOY SAUCE", "EVAP MILK" to "EVAPORATED MILK", "COND MILK" to "CONDENSED MILK",
        // The soup has no tomato in its name.
        "TOMATO YUM" to "TOM YUM", "TOMATO YAM" to "TOM YAM").map { (a, b) -> Regex("""\b$a\b""") to b }

    /** "LNCHN MT ORIG 340G" → "LUNCHEON MEAT ORIGINAL 340G". Words it doesn't know stay as printed. */
    fun full(name: String): String {
        val out = name.split(" ").joinToString(" ") { w -> w.split("-").joinToString("-") { words[it] ?: it } }
        return pairs.fold(out) { s, (a, b) -> s.replace(a, b) }
    }
}
