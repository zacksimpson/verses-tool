package com.zacksimpson.verses

/** which backend a [Translation] is fetched through, so [VerseFetcher] branches on the api
 *  and not on each translation. it also holds the caching note shown in copyright info,
 *  since that depends on the backend. */
sealed interface TranslationSource {
    val usageNote: String

    data object Esv : TranslationSource {
        override val usageNote = "Verse text is fetched from the official ESV API " +
            "(api.esv.org) once per day and cached on-device so the tool works offline; only the " +
            "current day's verse is kept, and it's replaced the next time a new verse is fetched, " +
            "under Crossway's terms for free, non-commercial use."
    }

    data class YouVersion(val versionId: Int) : TranslationSource {
        override val usageNote = "Verse text is fetched through the YouVersion Platform, under the " +
            "publisher's terms for free, non-commercial use, once per day and cached on-device the " +
            "same way as above."
    }

    data class ApiBible(val bibleId: String) : TranslationSource {
        override val usageNote = "Verse text is fetched through API.Bible, under the publisher's " +
            "terms for free, non-commercial use, once per day and cached on-device the same way as " +
            "above."
    }

    /** public domain text, unlike esv/youversion has no rate limit or storage
     *  restriction, so it's the only source that supports fetching a whole chapter.
     *  both providers come from bible.helloao.org under different translation ids. */
    data class PublicDomain(val provider: PublicDomainProvider) : TranslationSource {
        override val usageNote = provider.usageNote
    }
}

enum class PublicDomainProvider(val translationId: String, val usageNote: String) {
    KJV(
        translationId = "eng_kjv",
        usageNote = "Verse text is fetched from bible.helloao.org, a free service hosting " +
            "the King James Version. No usage restrictions apply.",
    ),
    BSB(
        translationId = "BSB",
        usageNote = "Verse text is fetched from bible.helloao.org, a free service hosting " +
            "the Berean Standard Bible. No usage restrictions apply.",
    ),
}

/** [abbreviation] is the same for every edition of a family. [family], [familyName] and
 *  [edition] drive the grouped picker row, and [label] adds the edition back for settings. */
enum class Translation(
    val abbreviation: String,
    val displayName: String,
    val source: TranslationSource,
    val copyrightNotice: String,
    val trademarkNotice: String,
    val family: String = abbreviation,
    val familyName: String = displayName,
    val edition: String? = null,
) {
    ESV(
        abbreviation = "ESV",
        displayName = "English Standard Version",
        source = TranslationSource.Esv,
        copyrightNotice = "Scripture quotations are from the ESV® Bible " +
            "(The Holy Bible, English Standard Version®), copyright © 2001 by Crossway, a publishing " +
            "ministry of Good News Publishers. Used by permission. All rights reserved.",
        trademarkNotice = "\"ESV\" and \"English Standard Version\" are registered trademarks of Crossway.",
    ),
    NIV(
        abbreviation = "NIV",
        displayName = "New International Version",
        source = TranslationSource.YouVersion(versionId = 111),
        copyrightNotice = "Scripture quotations taken from The Holy Bible, New " +
            "International Version® NIV® Copyright © 1973, 1978, 1984, 2011 by Biblica, Inc.™ Used by " +
            "permission. All rights reserved worldwide.",
        trademarkNotice = "\"NIV\" and \"New International Version\" are trademarks registered in the " +
            "United States Patent and Trademark Office by Biblica, Inc.",
    ),
    NASB(
        abbreviation = "NASB",
        displayName = "New American Standard Bible 2020",
        family = "NASB",
        familyName = "New American Standard Bible",
        edition = "2020",
        source = TranslationSource.YouVersion(versionId = 2692),
        copyrightNotice = "Scripture quotations taken from the (NASB®) New " +
            "American Standard Bible®, Copyright © 1960, 1971, 1977, 1995, 2020 by The Lockman " +
            "Foundation. Used by permission. All rights reserved. www.Lockman.org",
        trademarkNotice = "\"NASB\" and \"New American Standard Bible\" are registered trademarks of " +
            "The Lockman Foundation.",
    ),
    NASB95(
        abbreviation = "NASB",
        displayName = "New American Standard Bible 1995",
        family = "NASB",
        familyName = "New American Standard Bible",
        edition = "1995",
        source = TranslationSource.YouVersion(versionId = 100),
        copyrightNotice = "Scripture quotations taken from the (NASB®) New " +
            "American Standard Bible®, Copyright © 1960, 1971, 1977, 1995 by The Lockman " +
            "Foundation. Used by permission. All rights reserved. www.Lockman.org",
        trademarkNotice = "\"NASB\" and \"New American Standard Bible\" are registered trademarks of " +
            "The Lockman Foundation.",
    ),
    NLT(
        abbreviation = "NLT",
        displayName = "New Living Translation",
        source = TranslationSource.ApiBible(bibleId = "d6e14a625393b4da-01"),
        copyrightNotice = "Scripture quotations are from the Holy Bible, New Living Translation, " +
            "copyright © 1996, 2004, 2015 by Tyndale House Foundation. Used by permission of Tyndale " +
            "House Publishers, Carol Stream, Illinois 60188. All rights reserved.",
        trademarkNotice = "\"NLT\" and \"New Living Translation\" are registered trademarks of " +
            "Tyndale House Publishers.",
    ),
    CSB(
        abbreviation = "CSB",
        displayName = "Christian Standard Bible",
        source = TranslationSource.ApiBible(bibleId = "a556c5305ee15c3f-01"),
        copyrightNotice = "Scripture quotations marked CSB have been taken from the Christian " +
            "Standard Bible®, copyright © 2017 by Holman Bible Publishers. Used by permission.",
        trademarkNotice = "\"Christian Standard Bible\" and \"CSB\" are federally registered " +
            "trademarks of Holman Bible Publishers.",
    ),
    NKJV(
        abbreviation = "NKJV",
        displayName = "New King James Version",
        source = TranslationSource.ApiBible(bibleId = "63097d2a0a2f7db3-01"),
        copyrightNotice = "Scripture quotations are taken from the New King James Version®, " +
            "copyright © 1982 by Thomas Nelson. Used by permission. All rights reserved.",
        trademarkNotice = "\"NKJV\" and \"New King James Version\" are registered trademarks of " +
            "Thomas Nelson.",
    ),
    KJV(
        abbreviation = "KJV",
        displayName = "King James Version",
        source = TranslationSource.PublicDomain(PublicDomainProvider.KJV),
        copyrightNotice = "The King James Version (Authorized Version) of the Bible is in the " +
            "public domain in the United States.",
        trademarkNotice = "The King James Version has no trademark or copyright holder; it is " +
            "freely available for any use.",
    ),
    BSB(
        abbreviation = "BSB",
        displayName = "Berean Standard Bible",
        source = TranslationSource.PublicDomain(PublicDomainProvider.BSB),
        copyrightNotice = "The Berean Standard Bible was dedicated to the public domain by its " +
            "publisher, Bible Hub, on April 30, 2023. All uses are freely permitted.",
        trademarkNotice = "The Berean Standard Bible has no trademark or copyright holder; it is " +
            "freely available for any use.",
    );

    val label: String get() = if (edition == null) abbreviation else "$abbreviation $edition"

    companion object {
        val DEFAULT = ESV

        /** entries grouped by family, in declaration order */
        val families: List<List<Translation>> = entries.groupBy { it.family }.values.toList()

        /** what a new install starts on, needs no api key */
        val FIRST_RUN = BSB

        /** old caches, notes and bookmarks have no stored translation,
         *  treat those as ESV since it was the only option then. */
        fun fromNameOrDefault(name: String?): Translation =
            name?.let { stored -> entries.firstOrNull { it.name == stored } } ?: DEFAULT
    }
}
