package com.mine.toolbox.feature.text.domain

import java.security.MessageDigest

internal suspend fun String.hash(algorithm: String): String = MessageDigest
    .getInstance(algorithm)
    .digest(utf8Bytes())
    .toLowercaseHex()
