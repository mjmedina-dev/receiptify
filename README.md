<div align="center">

<h1><img src="https://raw.githubusercontent.com/mjmedina-dev/receiptify/assets/receiptify-logo.png" alt="Receiptify logo" width="36" height="36" align="top" /> Receiptify</h1>

### Know your total before the counter does.

A fast, minimalist **Grocery Price Scanner & Receipt Tracker** for Android — point your camera at the price tags in the aisle and watch your total add up as you shop, without ads, subscriptions, or sign-ups.

<a href="https://github.com/mjmedina-dev/receiptify/releases/latest"><img src="https://raw.githubusercontent.com/mjmedina-dev/receiptify/assets/receiptify-download.png" alt="Download the APK: free, Android 8.0 or later, about 53 MB" width="250" /></a>

[![Platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](#download)
[![Privacy](https://img.shields.io/badge/On--Device%20Scanning-Zero%20Ads-111111?style=for-the-badge)](#what-you-can-do-with-receiptify)

<br />

![Receiptify screens](https://raw.githubusercontent.com/mjmedina-dev/receiptify/assets/receiptify-preview.png)

</div>

---

## Why Receiptify?

You pick up a few things, guess the total in your head, and the counter says something else.

**Receiptify** keeps count while you shop. Scan a tag, and the product's name and price go straight onto your receipt, so you know what you'll pay before you line up. Everything stays on your phone, and there's no account to make.

---

## What You Can Do with Receiptify

- **Scan price tags in the aisle** — Point the camera at a price tag and Receiptify reads the name and the price. Shelf tags, tall clothes tags, round stickers, even tags that are sideways or upside down. No camera, or a tag it can't read? Type the item in instead.
- **Know your total as you go** — Set an optional budget for a trip and see what's left of it with every item you add.
- **Count the promos** — Percent off, amount off, buy-one-take-one, bundles like 3 for ₱100, and wholesale prices are worked out for you, with your savings on the receipt.
- **Shop almost anywhere** — Pick from 48 countries for the right currency and price style. Tags in Latin, Chinese, Japanese, Korean, Thai, Arabic and Cyrillic letters can be read. (Prices in Arabic numerals, like ٤٢٫٥٠, can't be read yet.)
- **See where your money goes** — Look back at your spending, your savings and the stores you spend the most in.
- **Make it yours** — Choose from Light, Dark, Pink and Coastal themes, and six receipt designs: Classic, Modern, Boutique, Ticket, Notebook and Kraft.
- **Private by design** — No account. No ads. Tags are read on your phone, and your pictures and receipts are never uploaded. Google's ML Kit, which reads the tags, may send Google technical information such as the device model and error codes. Back up your data or export it to CSV anytime.

---

## Download

1. Go to the [**Latest Release**](https://github.com/mjmedina-dev/receiptify/releases/latest).
2. Download `Receiptify-25.11.7.apk` (~53 MB).
3. Open the file on your Android phone (Android 8.0+) to install. If Android asks, allow your browser or file manager to install apps.

**Already have Receiptify?** Install the new APK over the app you have. Your receipts stay.

---

## Building from Source

```bash
# macOS / Linux
./gradlew assembleRelease

# Windows (PowerShell)
.\gradlew.bat assembleRelease
```

You need JDK 21 and the Android SDK. Without a signing key of your own, the app is signed with your computer's debug key.

---

## Credits & License

Parts of Receiptify's interface are adapted from [**Barya**](https://github.com/mjmedina-dev/barya) and from the Android port of [**Dime**](https://github.com/rafsoh/dimeApp) by [Rafael Soh](https://github.com/rafsoh).  
Receiptify is free and open-source software licensed under the **GNU General Public License v3.0** (see [LICENSE](LICENSE)). The bundled fonts are licensed under the SIL Open Font License 1.1 and the Apache License 2.0 (see [`licenses/`](licenses/)). Text and barcode recognition uses Google ML Kit, which has its own [terms](https://developers.google.com/ml-kit/terms).
